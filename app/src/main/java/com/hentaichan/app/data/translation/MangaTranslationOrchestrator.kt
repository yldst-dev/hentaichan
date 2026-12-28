package com.hentaichan.app.data.translation

import android.content.Context
import android.graphics.Bitmap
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
import com.hentaichan.app.domain.translation.CodexAuthCodec
import com.hentaichan.app.domain.translation.CodexGatewaySource
import com.hentaichan.app.domain.translation.CodexModelOption
import com.hentaichan.app.domain.translation.CodexWireApi
import com.hentaichan.app.domain.translation.DetectedBubble
import com.hentaichan.app.domain.translation.HardwareAccelerationMode
import com.hentaichan.app.domain.translation.LocalLlmEngine
import com.hentaichan.app.domain.translation.LocalTranslationSettings
import com.hentaichan.app.domain.translation.MangaOcrEngine
import com.hentaichan.app.domain.translation.MangaTranslationPromptCodec
import com.hentaichan.app.domain.translation.PageTranslationResult
import com.hentaichan.app.domain.translation.ReadingDirection
import com.hentaichan.app.domain.translation.TranslatedBubbleBlock
import com.hentaichan.app.domain.translation.TranslationBackendMode
import com.hentaichan.app.domain.translation.VisionBubbleTranslator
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
    private val visionBubbleTranslator: VisionBubbleTranslator,
    private val embeddedCodexGatewayServer: EmbeddedCodexGatewayServer,
    private val pageTranslationDao: PageTranslationDao,
    private val settingsRepository: SettingsRepository,
    private val json: Json,
) {
    private val pipelineMutex = Mutex()
    private val detectorMutex = Mutex()

    fun observeCachedPageCount(): Flow<Int> = pageTranslationDao.observeCount()

    suspend fun clearCache() = withContext(Dispatchers.IO) {
        pageTranslationDao.clearAll()
    }

    suspend fun testCodexGatewayConnection(
        gatewaySource: CodexGatewaySource,
        gatewayUrl: String,
        apiKey: String,
        model: String,
        wireApi: CodexWireApi,
    ): Result<String> {
        val (resolvedUrl, resolvedKey, resolvedWireApi) = when (gatewaySource) {
            CodexGatewaySource.EMBEDDED -> {
                val localUrl = runCatching { embeddedCodexGatewayServer.ensureStarted() }
                    .getOrElse { return Result.failure(it) }
                Triple(localUrl, "", CodexWireApi.RESPONSES)
            }
            CodexGatewaySource.OPENROUTER -> {
                Triple(CodexAuthCodec.OPENROUTER_API_BASE_URL, apiKey, CodexWireApi.CHAT_COMPLETIONS)
            }
            CodexGatewaySource.EXTERNAL -> {
                Triple(gatewayUrl, apiKey, wireApi)
            }
        }
        return visionBubbleTranslator.testConnection(
            gatewayUrl = resolvedUrl,
            apiKey = resolvedKey,
            model = model,
            wireApi = resolvedWireApi,
        )
    }

    suspend fun fetchCodexModels(
        gatewaySource: CodexGatewaySource,
        gatewayUrl: String,
        apiKey: String,
    ): Result<List<CodexModelOption>> {
        val (resolvedUrl, resolvedKey, requireVision) = when (gatewaySource) {
            CodexGatewaySource.EMBEDDED -> {
                val localUrl = runCatching { embeddedCodexGatewayServer.ensureStarted() }
                    .getOrElse { return Result.failure(it) }
                Triple(localUrl, "", false)
            }
            CodexGatewaySource.OPENROUTER -> {
                Triple(CodexAuthCodec.OPENROUTER_API_BASE_URL, apiKey, true)
            }
            CodexGatewaySource.EXTERNAL -> {
                Triple(gatewayUrl, apiKey, false)
            }
        }
        return visionBubbleTranslator.fetchAvailableModels(
            gatewayUrl = resolvedUrl,
            apiKey = resolvedKey,
            requireVision = requireVision,
        )
    }

    suspend fun prewarmIfReady(): String? = withContext(Dispatchers.IO) {
        val settings = settingsRepository.localTranslationSettings.first()
        if (settings.backendMode == TranslationBackendMode.CODEX_GATEWAY) {
            return@withContext null
        }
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
        autoCrop: Boolean = false,
    ): PageTranslationResult? = withContext(Dispatchers.IO) {
        val settings = settingsRepository.localTranslationSettings.first()
        val signature = cacheSignatureFor(
            baseSignature = settings.modelSignature(modelManager.deviceAcceleratorInfo.socFamily),
            autoCrop = autoCrop,
        )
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
        val signature = cacheSignatureFor(
            baseSignature = settings.modelSignature(modelManager.deviceAcceleratorInfo.socFamily),
            autoCrop = autoCrop,
        )

        if (!forceRefresh) {
            getCachedTranslation(galleryId, page.index, autoCrop)?.let { return@withContext it }
        } else {
            withContext(Dispatchers.IO) {
                pageTranslationDao.deletePage(galleryId, page.index)
            }
        }

        if (!modelManager.isProfileReady(settings)) {
            if (settings.backendMode == TranslationBackendMode.CODEX_GATEWAY) {
                val hint = when (settings.codexGatewaySource) {
                    CodexGatewaySource.EMBEDDED -> "말풍선 탐지 모델(11MB) 설치와 OpenAI Codex 로그인이 필요합니다."
                    CodexGatewaySource.OPENROUTER -> "말풍선 탐지 모델(11MB) 설치와 OpenRouter API 키 입력이 필요합니다."
                    CodexGatewaySource.EXTERNAL -> "말풍선 탐지 모델(11MB) 설치와 외부 게이트웨이 설정이 필요합니다."
                }
                error(hint)
            } else {
                error("로컬 번역 모델이 아직 설치되지 않았습니다.")
            }
        }

        if (settings.backendMode == TranslationBackendMode.CODEX_GATEWAY) {
            return@withContext translatePageViaCodexVision(
                galleryId = galleryId,
                page = page,
                readMode = readMode,
                autoCrop = autoCrop,
                tagHintsKorean = tagHintsKorean,
                previousPageLines = previousPageLines,
                settings = settings,
                signature = signature,
                onStageChanged = onStageChanged,
                onPartialBlocks = onPartialBlocks,
            )
        }

        pipelineMutex.withLock {
            if (!forceRefresh) {
                getCachedTranslation(galleryId, page.index, autoCrop)?.let { return@withLock it }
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
                val modelPath = modelManager.llmModelFile(settings).absolutePath
                val isQwenModel = "qwen" in modelPath.lowercase()
                val prompt = MangaTranslationPromptCodec.buildUserPrompt(
                    bubbles = recognized,
                    tagHintsKorean = tagHintsKorean,
                    previousPageContext = previousPageLines,
                    disableThinking = isQwenModel,
                )
                val maxTokens = (recognized.sumOf { it.second.length } * 2 + 96).coerceIn(160, 768)
                var lastPartialCount = 0

                val llmOutput = llmEngine.translateBatch(
                    modelPath = modelPath,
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
                if (blocks.isEmpty()) {
                    error("번역 응답을 해석하지 못했습니다. 다시 시도해 주세요.")
                }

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

    private suspend fun translatePageViaCodexVision(
        galleryId: Long,
        page: GalleryPage,
        readMode: ReadMode,
        autoCrop: Boolean,
        tagHintsKorean: List<String>,
        previousPageLines: List<String>,
        settings: LocalTranslationSettings,
        signature: String,
        onStageChanged: (String) -> Unit,
        onPartialBlocks: (List<TranslatedBubbleBlock>) -> Unit,
    ): PageTranslationResult {
        val startMs = System.currentTimeMillis()
        coroutineContext.ensureActive()

        val direction = when (readMode) {
            ReadMode.VERTICAL -> ReadingDirection.WEBTOON_VERTICAL
            ReadMode.LTR -> ReadingDirection.COMIC_LTR
            ReadMode.RTL, ReadMode.DOUBLE_PAGE -> ReadingDirection.MANGA_RTL
        }

        val prepared = detectorMutex.withLock {
            onStageChanged("이미지 준비 중")
            val pageBitmap = loadSoftwareBitmap(page, autoCrop)
                ?: error("번역할 페이지 이미지를 불러오지 못했습니다.")
            try {
                val pageW = pageBitmap.width.toFloat().coerceAtLeast(1f)
                val pageH = pageBitmap.height.toFloat().coerceAtLeast(1f)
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
                    PreparedVisionPage(pageW, pageH, emptyList(), emptyMap(), emptyList())
                } else {
                    val paletteById = HashMap<Int, BubbleColorPalette>(bubbles.size)
                    for (bubble in bubbles) {
                        paletteById[bubble.id] = BubbleColorSampler.sample(pageBitmap, bubble)
                    }
                    onStageChanged("말풍선 시트 생성 중 (${bubbles.size}개)")
                    val chunks = BubbleContactSheetBuilder.buildChunks(pageBitmap, bubbles)
                    PreparedVisionPage(pageW, pageH, bubbles, paletteById, chunks)
                }
            } finally {
                if (!pageBitmap.isRecycled) {
                    pageBitmap.recycle()
                }
            }
        }

        if (prepared.bubbles.isEmpty() || prepared.chunks.isEmpty()) {
            val emptyResult = PageTranslationResult(
                galleryId = galleryId,
                pageIndex = page.index,
                modelSignature = signature,
                blocks = emptyList(),
                elapsedMs = System.currentTimeMillis() - startMs,
                fromCache = false,
                activeBackendLabel = "Codex",
            )
            saveToCache(emptyResult)
            return emptyResult
        }

        fun buildBlocks(translatedMap: Map<Int, String>): List<TranslatedBubbleBlock> {
            return prepared.bubbles.mapNotNull { bubble ->
                val translated = translatedMap[bubble.id]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val palette = prepared.paletteById[bubble.id]
                    ?: BubbleColorPalette(0xFFFFFFFF.toInt(), 0xFF141414.toInt())
                TranslatedBubbleBlock(
                    id = bubble.id,
                    left = (bubble.left / prepared.pageW).coerceIn(0f, 1f),
                    top = (bubble.top / prepared.pageH).coerceIn(0f, 1f),
                    right = (bubble.right / prepared.pageW).coerceIn(0f, 1f),
                    bottom = (bubble.bottom / prepared.pageH).coerceIn(0f, 1f),
                    balloonLeft = bubble.balloonLeft?.let { (it / prepared.pageW).coerceIn(0f, 1f) },
                    balloonTop = bubble.balloonTop?.let { (it / prepared.pageH).coerceIn(0f, 1f) },
                    balloonRight = bubble.balloonRight?.let { (it / prepared.pageW).coerceIn(0f, 1f) },
                    balloonBottom = bubble.balloonBottom?.let { (it / prepared.pageH).coerceIn(0f, 1f) },
                    isFreeText = bubble.isFreeText,
                    originalText = "",
                    translatedText = translated,
                    backgroundColorArgb = palette.backgroundColorArgb,
                    textColorArgb = palette.textColorArgb,
                )
            }
        }

        val mergedTranslated = LinkedHashMap<Int, String>(prepared.bubbles.size)
        val activeModel = settings.activeVisionModel
        val providerTitle = if (settings.codexGatewaySource == CodexGatewaySource.OPENROUTER) "OpenRouter" else "Codex"
        var backendLabel = "$providerTitle ($activeModel)"
        var sawExplicitEmptyJson = false
        var lastPartialCount = 0

        val (resolvedGatewayUrl, resolvedApiKey, resolvedWireApi) =
            when (settings.codexGatewaySource) {
                CodexGatewaySource.EMBEDDED -> Triple(embeddedCodexGatewayServer.ensureStarted(), "", CodexWireApi.RESPONSES)
                CodexGatewaySource.OPENROUTER -> Triple(
                    CodexAuthCodec.OPENROUTER_API_BASE_URL,
                    settings.openRouterApiKey,
                    CodexWireApi.CHAT_COMPLETIONS,
                )
                CodexGatewaySource.EXTERNAL -> Triple(settings.codexGatewayUrl, settings.codexApiKey, settings.codexWireApi)
            }

        onStageChanged("$providerTitle 비전 번역 중 (0/${prepared.bubbles.size})")
        for (chunk in prepared.chunks) {
            coroutineContext.ensureActive()
            val userPrompt = MangaTranslationPromptCodec.buildVisionBubbleUserPrompt(
                bubbleIds = chunk.bubbleIds,
                tagHintsKorean = tagHintsKorean,
                previousPageContext = previousPageLines,
            )
            val output = visionBubbleTranslator.translateBubbleSheet(
                gatewayUrl = resolvedGatewayUrl,
                apiKey = resolvedApiKey,
                model = activeModel,
                wireApi = resolvedWireApi,
                systemPrompt = MangaTranslationPromptCodec.visionBubbleSystemPrompt,
                userPrompt = userPrompt,
                sheetJpegBytes = chunk.jpegBytes,
                onPartialText = { partialRaw ->
                    val partialMap = MangaTranslationPromptCodec.parsePartialResponse(partialRaw, chunk.bubbleIds)
                    if (partialMap.isNotEmpty()) {
                        val combined = LinkedHashMap(mergedTranslated).apply { putAll(partialMap) }
                        if (combined.size > lastPartialCount) {
                            lastPartialCount = combined.size
                            val partialBlocks = buildBlocks(combined)
                            onPartialBlocks(partialBlocks)
                            onStageChanged("$providerTitle 비전 번역 중 (${partialBlocks.size}/${prepared.bubbles.size})")
                        }
                    }
                },
            )
            backendLabel = output.activeBackendLabel
            val cleaned = MangaTranslationPromptCodec.stripThinkingAndFences(output.text)
            if (cleaned == "{}") {
                sawExplicitEmptyJson = true
            }
            val parsed = MangaTranslationPromptCodec.parseBatchResponse(
                rawOutput = output.text,
                expectedIds = chunk.bubbleIds,
            )
            mergedTranslated.putAll(parsed)
        }

        val blocks = buildBlocks(mergedTranslated)
        if (blocks.isEmpty() && !sawExplicitEmptyJson) {
            error("Codex 비전 번역 응답을 해석하지 못했습니다. 다시 시도해 주세요.")
        }

        val result = PageTranslationResult(
            galleryId = galleryId,
            pageIndex = page.index,
            modelSignature = signature,
            blocks = blocks,
            elapsedMs = System.currentTimeMillis() - startMs,
            fromCache = false,
            activeBackendLabel = backendLabel,
        )
        saveToCache(result)
        return result
    }

    private data class PreparedVisionPage(
        val pageW: Float,
        val pageH: Float,
        val bubbles: List<DetectedBubble>,
        val paletteById: Map<Int, BubbleColorPalette>,
        val chunks: List<BubbleContactSheetChunk>,
    )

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
            val requestBuilder = ImageRequest.Builder(context)
                .data(page.image.url)
                .allowHardware(false)
            if (autoCrop) {
                requestBuilder.transformations(AutoCropTransformation())
            }
            val result = SingletonImageLoader.get(context).execute(requestBuilder.build())
            val bitmap = (result as? SuccessResult)?.image?.toBitmap() ?: return@withContext null
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
        }

    companion object {
        fun cacheSignatureFor(baseSignature: String, autoCrop: Boolean): String {
            return if (autoCrop) "$baseSignature:crop" else baseSignature
        }
    }
}
