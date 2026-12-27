package com.hentaichan.app.data.translation

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.transformations
import coil3.toBitmap
import com.hentaichan.app.data.local.dao.PageTranslationDao
import com.hentaichan.app.data.local.entity.PageTranslationEntity
import com.hentaichan.app.data.preferences.SettingsRepository
import com.hentaichan.app.domain.model.GalleryPage
import com.hentaichan.app.domain.model.ReadMode
import com.hentaichan.app.domain.translation.BubbleDetectorEngine
import com.hentaichan.app.domain.translation.CharSpotMath
import com.hentaichan.app.domain.translation.DetectedBubble
import com.hentaichan.app.domain.translation.HardwareAccelerationMode
import com.hentaichan.app.domain.translation.LocalLlmEngine
import com.hentaichan.app.domain.translation.MangaOcrEngine
import com.hentaichan.app.domain.translation.MangaTranslationPromptCodec
import com.hentaichan.app.domain.translation.PageTranslationResult
import com.hentaichan.app.domain.translation.ReadingDirection
import com.hentaichan.app.domain.translation.TranslatedBubbleBlock
import com.hentaichan.app.presentation.viewer.AutoCropTransformation
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

@Singleton
class MangaTranslationOrchestrator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val modelManager: LocalModelManager,
    private val detectorEngine: BubbleDetectorEngine,
    private val ocrEngine: MangaOcrEngine,
    private val llmEngine: LocalLlmEngine,
    private val pageTranslationDao: PageTranslationDao,
    private val settingsRepository: SettingsRepository,
    private val json: Json,
) {
    private val pipelineMutex = Mutex()

    fun observeCachedPageCount(): Flow<Int> = pageTranslationDao.observeCount()

    suspend fun clearCache() = withContext(Dispatchers.IO) {
        pageTranslationDao.clearAll()
    }

    suspend fun prewarmIfReady(): String? = withContext(Dispatchers.IO) {
        val settings = settingsRepository.localTranslationSettings.first()
        if (!modelManager.isProfileReady(settings)) return@withContext null
        runCatching {
            llmEngine.prewarm(
                modelPath = modelManager.llmModelFile(settings).absolutePath,
                accelerationMode = settings.accelerationMode,
                threads = settings.threadCount,
            )
        }.getOrNull()
    }

    suspend fun getCachedTranslation(
        galleryId: Long,
        pageIndex: Int,
    ): PageTranslationResult? = withContext(Dispatchers.IO) {
        val settings = settingsRepository.localTranslationSettings.first()
        val signature = settings.modelSignature(modelManager.deviceAcceleratorInfo.socFamily)
        val cached = pageTranslationDao.get(galleryId, pageIndex, signature) ?: return@withContext null
        val blocks = runCatching {
            json.decodeFromString<List<TranslatedBubbleBlock>>(cached.blocksJson)
        }.getOrNull() ?: return@withContext null
        PageTranslationResult(
            galleryId = galleryId,
            pageIndex = pageIndex,
            modelSignature = signature,
            blocks = blocks,
            elapsedMs = 0L,
            fromCache = true,
            activeBackendLabel = "캐시",
        )
    }

    suspend fun translatePage(
        galleryId: Long,
        page: GalleryPage,
        readMode: ReadMode,
        autoCrop: Boolean,
        tagHintsKorean: List<String>,
        previousPageLines: List<String>,
        forceRefresh: Boolean = false,
        onStageChanged: (String) -> Unit = {},
        onPartialBlocks: (List<TranslatedBubbleBlock>) -> Unit = {},
    ): PageTranslationResult = withContext(Dispatchers.Default) {
        val settings = settingsRepository.localTranslationSettings.first()
        val signature = settings.modelSignature(modelManager.deviceAcceleratorInfo.socFamily)

        if (!forceRefresh) {
            getCachedTranslation(galleryId, page.index)?.let { return@withContext it }
        } else {
            withContext(Dispatchers.IO) {
                pageTranslationDao.deletePage(galleryId, page.index)
            }
        }

        if (!modelManager.isProfileReady(settings)) {
            error("로컬 번역 모델이 아직 설치되지 않았습니다.")
        }

        pipelineMutex.withLock {
            if (!forceRefresh) {
                getCachedTranslation(galleryId, page.index)?.let { return@withLock it }
            }

            val startMs = System.currentTimeMillis()
            coroutineContext.ensureActive()

            onStageChanged("이미지 준비 중")
            val pageBitmap = loadSoftwareBitmap(page, autoCrop)
                ?: error("번역할 페이지 이미지를 불러오지 못했습니다.")

            try {
                val pageW = pageBitmap.width.toFloat().coerceAtLeast(1f)
                val pageH = pageBitmap.height.toFloat().coerceAtLeast(1f)
                val direction = when (readMode) {
                    ReadMode.VERTICAL -> ReadingDirection.WEBTOON_VERTICAL
                    ReadMode.LTR -> ReadingDirection.COMIC_LTR
                    ReadMode.RTL, ReadMode.DOUBLE_PAGE -> ReadingDirection.MANGA_RTL
                }

                onStageChanged("말풍선 탐지 중")
                val bubbles = detectorEngine.detect(
                    modelPath = modelManager.detectorModelFile().absolutePath,
                    bitmap = pageBitmap,
                    confidenceThreshold = settings.confidenceThreshold,
                    direction = direction,
                    useHardwareAccelerator = settings.accelerationMode != HardwareAccelerationMode.CPU,
                )
                coroutineContext.ensureActive()

                if (bubbles.isEmpty()) {
                    val emptyResult = PageTranslationResult(
                        galleryId = galleryId,
                        pageIndex = page.index,
                        modelSignature = signature,
                        blocks = emptyList(),
                        elapsedMs = System.currentTimeMillis() - startMs,
                        fromCache = false,
                    )
                    saveToCache(emptyResult)
                    return@withLock emptyResult
                }

                onStageChanged("글자 인식 중 (${bubbles.size}개)")
                val ocrModelPath = modelManager.ocrModelFile().absolutePath
                val ocrVocabPath = modelManager.ocrVocabFile().absolutePath
                val recognized = ArrayList<Pair<Int, String>>(bubbles.size)
                val bubbleById = LinkedHashMap<Int, DetectedBubble>(bubbles.size)
                val paletteById = HashMap<Int, BubbleColorPalette>(bubbles.size)

                for (bubble in bubbles) {
                    coroutineContext.ensureActive()
                    val rect = CharSpotMath.clampCropRect(
                        bitmapWidth = pageBitmap.width,
                        bitmapHeight = pageBitmap.height,
                        left = bubble.left.roundToInt(),
                        top = bubble.top.roundToInt(),
                        right = bubble.right.roundToInt(),
                        bottom = bubble.bottom.roundToInt(),
                    ) ?: continue
                    val crop = Bitmap.createBitmap(pageBitmap, rect[0], rect[1], rect[2], rect[3])
                    val text = try {
                        ocrEngine.recognize(ocrModelPath, ocrVocabPath, crop)
                    } finally {
                        crop.recycle()
                    }
                    if (CharSpotMath.isTranslatableSourceText(text)) {
                        recognized.add(bubble.id to text)
                        bubbleById[bubble.id] = bubble
                        paletteById[bubble.id] = BubbleColorSampler.sample(pageBitmap, bubble)
                    }
                }

                if (recognized.isEmpty()) {
                    val emptyResult = PageTranslationResult(
                        galleryId = galleryId,
                        pageIndex = page.index,
                        modelSignature = signature,
                        blocks = emptyList(),
                        elapsedMs = System.currentTimeMillis() - startMs,
                        fromCache = false,
                    )
                    saveToCache(emptyResult)
                    return@withLock emptyResult
                }

                val expectedIds = recognized.map { it.first }
                fun buildBlocks(translatedMap: Map<Int, String>): List<TranslatedBubbleBlock> {
                    return recognized.mapNotNull { (id, originalText) ->
                        val bubble = bubbleById[id] ?: return@mapNotNull null
                        val translated = translatedMap[id]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        val palette = paletteById[id] ?: BubbleColorPalette(0xFFFFFFFF.toInt(), 0xFF141414.toInt())
                        TranslatedBubbleBlock(
                            id = id,
                            left = (bubble.left / pageW).coerceIn(0f, 1f),
                            top = (bubble.top / pageH).coerceIn(0f, 1f),
                            right = (bubble.right / pageW).coerceIn(0f, 1f),
                            bottom = (bubble.bottom / pageH).coerceIn(0f, 1f),
                            balloonLeft = bubble.balloonLeft?.let { (it / pageW).coerceIn(0f, 1f) },
                            balloonTop = bubble.balloonTop?.let { (it / pageH).coerceIn(0f, 1f) },
                            balloonRight = bubble.balloonRight?.let { (it / pageW).coerceIn(0f, 1f) },
                            balloonBottom = bubble.balloonBottom?.let { (it / pageH).coerceIn(0f, 1f) },
                            isFreeText = bubble.isFreeText,
                            originalText = originalText,
                            translatedText = translated,
                            backgroundColorArgb = palette.backgroundColorArgb,
                            textColorArgb = palette.textColorArgb,
                        )
                    }
                }

                onStageChanged("가속 번역 중 (0/${recognized.size})")
                val prompt = MangaTranslationPromptCodec.buildUserPrompt(
                    bubbles = recognized,
                    tagHintsKorean = tagHintsKorean,
                    previousPageContext = previousPageLines,
                    disableThinking = true,
                )
                val maxTokens = (recognized.sumOf { it.second.length } * 2 + 96).coerceIn(160, 768)
                var lastPartialCount = 0

                val llmOutput = llmEngine.translateBatch(
                    modelPath = modelManager.llmModelFile(settings).absolutePath,
                    accelerationMode = settings.accelerationMode,
                    threads = settings.threadCount,
                    systemPrompt = MangaTranslationPromptCodec.systemPrompt,
                    userPrompt = prompt,
                    maxTokens = maxTokens,
                    onPartialText = { partialRaw ->
                        val partialMap = MangaTranslationPromptCodec.parsePartialResponse(partialRaw, expectedIds)
                        if (partialMap.size > lastPartialCount) {
                            lastPartialCount = partialMap.size
                            val partialBlocks = buildBlocks(partialMap)
                            onPartialBlocks(partialBlocks)
                            onStageChanged("가속 번역 중 (${partialBlocks.size}/${recognized.size})")
                        }
                    },
                )
                coroutineContext.ensureActive()

                val translatedMap = MangaTranslationPromptCodec.parseBatchResponse(
                    rawOutput = llmOutput.text,
                    expectedIds = expectedIds,
                )
                val blocks = buildBlocks(translatedMap)

                val result = PageTranslationResult(
                    galleryId = galleryId,
                    pageIndex = page.index,
                    modelSignature = signature,
                    blocks = blocks,
                    elapsedMs = System.currentTimeMillis() - startMs,
                    fromCache = false,
                    activeBackendLabel = llmOutput.activeBackendLabel,
                )
                saveToCache(result)
                result
            } catch (cancel: CancellationException) {
                throw cancel
            } finally {
                if (!pageBitmap.isRecycled) {
                    pageBitmap.recycle()
                }
            }
        }
    }

    fun releaseMemory() {
        detectorEngine.release()
        ocrEngine.release()
        llmEngine.release()
    }

    private suspend fun saveToCache(result: PageTranslationResult) = withContext(Dispatchers.IO) {
        val encoded = json.encodeToString(result.blocks)
        pageTranslationDao.upsert(
            PageTranslationEntity(
                galleryId = result.galleryId,
                pageIndex = result.pageIndex,
                modelSignature = result.modelSignature,
                blocksJson = encoded,
                updatedAtMillis = System.currentTimeMillis(),
            ),
        )
    }

    private suspend fun loadSoftwareBitmap(page: GalleryPage, autoCrop: Boolean): Bitmap? =
        withContext(Dispatchers.IO) {
            val url = page.image.url
            if (url.startsWith("file://") && !autoCrop) {
                val path = Uri.parse(url).path
                if (!path.isNullOrBlank() && File(path).exists()) {
                    val decoded = BitmapFactory.decodeFile(path)
                    if (decoded != null) {
                        return@withContext ensureSoftwareArgb(decoded)
                    }
                }
            }
            val requestBuilder = ImageRequest.Builder(context)
                .data(url)
                .allowHardware(false)
            if (autoCrop) {
                requestBuilder.transformations(AutoCropTransformation())
            }
            val result = SingletonImageLoader.get(context).execute(requestBuilder.build())
            val bitmap = (result as? SuccessResult)?.image?.toBitmap() ?: return@withContext null
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
        }

    private fun ensureSoftwareArgb(source: Bitmap): Bitmap {
        if (source.config == Bitmap.Config.ARGB_8888) {
            return source
        }
        val copied = source.copy(Bitmap.Config.ARGB_8888, false)
        if (copied != null) {
            source.recycle()
            return copied
        }
        return source
    }
}
