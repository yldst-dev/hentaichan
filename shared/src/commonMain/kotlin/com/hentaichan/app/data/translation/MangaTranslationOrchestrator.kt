package com.hentaichan.app.data.translation

import com.hentaichan.app.platform.PlatformEnvironment
import com.hentaichan.app.platform.PlatformImage
import com.hentaichan.app.platform.PlatformImageFactory
import com.hentaichan.app.platform.disableHardwareBitmaps
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.transformations
import coil3.size.Precision
import coil3.size.Size
import com.hentaichan.app.data.local.dao.GalleryGlossaryDao
import com.hentaichan.app.data.local.dao.PageTranslationDao
import com.hentaichan.app.data.local.entity.PageTranslationEntity
import com.hentaichan.app.data.preferences.SettingsRepository
import com.hentaichan.app.domain.model.GalleryPage
import com.hentaichan.app.domain.model.GalleryTag
import com.hentaichan.app.domain.model.ReadMode
import com.hentaichan.app.domain.translation.AlreadyInTargetLanguageException
import com.hentaichan.app.domain.translation.BubbleDetectorEngine
import com.hentaichan.app.domain.translation.CharSpotMath
import com.hentaichan.app.domain.translation.CodexAuthCodec
import com.hentaichan.app.domain.translation.CodexGatewaySource
import com.hentaichan.app.domain.translation.CodexModelOption
import com.hentaichan.app.domain.translation.CodexWireApi
import com.hentaichan.app.domain.translation.DetectedBubble
import com.hentaichan.app.domain.translation.GalleryLanguageGuard
import com.hentaichan.app.domain.translation.HardwareAccelerationMode
import com.hentaichan.app.domain.translation.LocalLlmEngine
import com.hentaichan.app.domain.translation.LocalTranslationSettings
import com.hentaichan.app.domain.translation.MangaOcrEngine
import com.hentaichan.app.domain.translation.MangaTranslationPromptCodec
import com.hentaichan.app.domain.translation.PageTranslationResult
import com.hentaichan.app.domain.translation.ParsedBubbleTranslation
import com.hentaichan.app.domain.translation.ReadingDirection
import com.hentaichan.app.domain.translation.TranslatedBubbleBlock
import com.hentaichan.app.domain.translation.TranslationBackendMode
import com.hentaichan.app.domain.translation.VisionBubbleTranslator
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
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

class MangaTranslationOrchestrator(
    private val environment: PlatformEnvironment,
    private val modelManager: LocalModelManager,
    private val detectorEngine: BubbleDetectorEngine,
    private val ocrEngine: MangaOcrEngine,
    private val llmEngine: LocalLlmEngine,
    private val visionBubbleTranslator: VisionBubbleTranslator,
    private val embeddedCodexGatewayServer: EmbeddedCodexGatewayServer,
    private val pageTranslationDao: PageTranslationDao,
    private val galleryGlossaryDao: GalleryGlossaryDao,
    private val settingsRepository: SettingsRepository,
    private val json: Json,
) {
    private val pipelineMutex = Mutex()
    private val detectorMutex = Mutex()

    fun observeCachedPageCount(): Flow<Int> = pageTranslationDao.observeCount()

    suspend fun clearCache() = withContext(Dispatchers.IO) {
        pageTranslationDao.clearAll()
    }

    fun stopEmbeddedGateway() {
        embeddedCodexGatewayServer.stop()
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
            extraHeaders = extraHeadersFor(gatewaySource),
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
            extraHeaders = extraHeadersFor(gatewaySource),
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

    suspend fun updateCachedBubbleText(
        galleryId: Long,
        pageIndex: Int,
        autoCrop: Boolean,
        bubbleId: Int,
        newTranslatedText: String,
    ): PageTranslationResult? = withContext(Dispatchers.IO) {
        val existing = getCachedTranslation(galleryId, pageIndex, autoCrop) ?: return@withContext null
        val trimmed = newTranslatedText.trim()
        val updatedBlocks = if (trimmed.isEmpty()) {
            existing.blocks.filterNot { it.id == bubbleId }
        } else {
            existing.blocks.map { block ->
                if (block.id == bubbleId) block.copy(translatedText = trimmed) else block
            }
        }
        val updated = existing.copy(blocks = updatedBlocks, fromCache = false)
        saveToCache(updated)
        updated
    }

    suspend fun retranslateSingleBubble(
        galleryId: Long,
        page: GalleryPage,
        autoCrop: Boolean,
        currentResult: PageTranslationResult,
        bubble: TranslatedBubbleBlock,
        tagHintsKorean: List<String>,
        customHint: String = "",
    ): Result<PageTranslationResult> = withContext(Dispatchers.Default) {
        runCatching {
            val settings = settingsRepository.localTranslationSettings.first()
            val glossary = loadGlossary(galleryId)
            val combinedSuffix = listOf(settings.customPromptSuffix.trim(), customHint.trim())
                .filter { it.isNotEmpty() }
                .joinToString("\n")
            val newTranslated = if (settings.backendMode == TranslationBackendMode.CODEX_GATEWAY) {
                val pageBitmap = loadSoftwareBitmap(page, autoCrop)
                    ?: error("페이지 이미지를 불러오지 못했습니다.")
                val chunk = try {
                    val detected = DetectedBubble(
                        id = bubble.id,
                        left = bubble.left * pageBitmap.width,
                        top = bubble.top * pageBitmap.height,
                        right = bubble.right * pageBitmap.width,
                        bottom = bubble.bottom * pageBitmap.height,
                        balloonLeft = bubble.balloonLeft?.times(pageBitmap.width),
                        balloonTop = bubble.balloonTop?.times(pageBitmap.height),
                        balloonRight = bubble.balloonRight?.times(pageBitmap.width),
                        balloonBottom = bubble.balloonBottom?.times(pageBitmap.height),
                        isFreeText = bubble.isFreeText,
                        confidence = 1f,
                    )
                    BubbleContactSheetBuilder.buildChunks(pageBitmap, listOf(detected)).firstOrNull()
                        ?: error("말풍선 이미지를 자르지 못했습니다.")
                } finally {
                    if (!pageBitmap.isRecycled) pageBitmap.recycle()
                }
                val (resolvedUrl, resolvedKey, resolvedWireApi) = resolveVisionEndpoint(settings)
                val systemPrompt = MangaTranslationPromptCodec.buildVisionSystemPrompt(
                    tone = settings.translationTone,
                    customPromptSuffix = combinedSuffix,
                    glossary = glossary,
                )
                val userPrompt = MangaTranslationPromptCodec.buildVisionBubbleUserPrompt(
                    bubbleIds = listOf(bubble.id),
                    tagHintsKorean = tagHintsKorean,
                    previousPageContext = emptyList(),
                )
                val output = visionBubbleTranslator.translateBubbleSheet(
                    gatewayUrl = resolvedUrl,
                    apiKey = resolvedKey,
                    model = settings.activeVisionModel,
                    wireApi = resolvedWireApi,
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    sheetJpegBytes = chunk.jpegBytes,
                    extraHeaders = extraHeadersFor(settings.codexGatewaySource),
                )
                MangaTranslationPromptCodec.parseBatchRichResponse(output.text, listOf(bubble.id))[bubble.id]
                    ?: error("재번역 응답을 해석하지 못했습니다.")
            } else {
                val sourceText = bubble.originalText.ifBlank { error("원문 텍스트가 없어 온디바이스 재번역을 수행할 수 없습니다.") }
                val modelPath = modelManager.llmModelFile(settings).absolutePath
                val systemPrompt = MangaTranslationPromptCodec.buildSystemPrompt(
                    tone = settings.translationTone,
                    customPromptSuffix = combinedSuffix,
                    glossary = glossary,
                )
                val userPrompt = MangaTranslationPromptCodec.buildUserPrompt(
                    bubbles = listOf(bubble.id to sourceText),
                    tagHintsKorean = tagHintsKorean,
                    disableThinking = "qwen" in modelPath.lowercase(),
                )
                val output = llmEngine.translateBatch(
                    modelPath = modelPath,
                    accelerationMode = settings.accelerationMode,
                    threads = settings.threadCount,
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    maxTokens = 160,
                )
                MangaTranslationPromptCodec.parseBatchRichResponse(output.text, listOf(bubble.id))[bubble.id]
                    ?: error("재번역 응답을 해석하지 못했습니다.")
            }

            val updatedBlocks = currentResult.blocks.map { item ->
                if (item.id == bubble.id) {
                    item.copy(
                        translatedText = newTranslated.translated,
                        originalText = newTranslated.original.ifBlank { item.originalText },
                    )
                } else {
                    item
                }
            }
            val updated = currentResult.copy(blocks = updatedBlocks, fromCache = false)
            saveToCache(updated)
            updated
        }
    }

    suspend fun translatePage(
        galleryId: Long,
        page: GalleryPage,
        readMode: ReadMode,
        autoCrop: Boolean,
        tagHintsKorean: List<String>,
        previousPageLines: List<String>,
        forceRefresh: Boolean = false,
        galleryTags: List<GalleryTag> = emptyList(),
        onStageChanged: (String) -> Unit = {},
        onPartialBlocks: (List<TranslatedBubbleBlock>) -> Unit = {},
    ): PageTranslationResult = withContext(Dispatchers.Default) {
        if (GalleryLanguageGuard.isTargetLanguageGallery(galleryTags)) {
            throw AlreadyInTargetLanguageException()
        }

        val settings = settingsRepository.localTranslationSettings.first()
        val signature = cacheSignatureFor(
            baseSignature = settings.modelSignature(modelManager.deviceAcceleratorInfo.socFamily),
            autoCrop = autoCrop,
        )

        if (!forceRefresh) {
            getCachedTranslation(galleryId, page.index, autoCrop)?.let { return@withContext it }
        } else {
            withContext(Dispatchers.IO) {
                pageTranslationDao.deletePageForSignature(galleryId, page.index, signature)
            }
        }

        if (!modelManager.isProfileReady(settings)) {
            error(modelManager.missingSetupMessage(settings))
        }

        val glossary = loadGlossary(galleryId)

        if (settings.backendMode == TranslationBackendMode.CODEX_GATEWAY) {
            return@withContext translatePageViaCodexVision(
                galleryId = galleryId,
                page = page,
                readMode = readMode,
                autoCrop = autoCrop,
                tagHintsKorean = tagHintsKorean,
                previousPageLines = previousPageLines,
                glossary = glossary,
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

            val pageW: Float
            val pageH: Float
            val recognized = ArrayList<Pair<Int, String>>()
            val bubbleById = LinkedHashMap<Int, DetectedBubble>()
            val paletteById = HashMap<Int, BubbleColorPalette>()
            var koreanBubbleCount = 0

            try {
                pageW = pageBitmap.width.toFloat().coerceAtLeast(1f)
                pageH = pageBitmap.height.toFloat().coerceAtLeast(1f)
                val direction = when (readMode) {
                    ReadMode.VERTICAL -> ReadingDirection.WEBTOON_VERTICAL
                    ReadMode.LTR -> ReadingDirection.COMIC_LTR
                    ReadMode.RTL, ReadMode.DOUBLE_PAGE -> ReadingDirection.MANGA_RTL
                }

                onStageChanged("말풍선 탐지 중")
                val bubbles = detectorEngine.detect(
                    modelPath = modelManager.detectorModelFile().absolutePath,
                    image = pageBitmap,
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
                    val crop = pageBitmap.crop(rect[0], rect[1], rect[2], rect[3])
                    val text = try {
                        ocrEngine.recognize(ocrModelPath, ocrVocabPath, crop)
                    } finally {
                        crop.recycle()
                    }
                    if (CharSpotMath.isTranslatableSourceText(text)) {
                        recognized.add(bubble.id to text)
                        bubbleById[bubble.id] = bubble
                        paletteById[bubble.id] = BubbleColorSampler.sample(pageBitmap, bubble)
                    } else if (GalleryLanguageGuard.isPredominantlyTargetLanguageText(text)) {
                        koreanBubbleCount++
                    }
                }
            } finally {
                if (!pageBitmap.isRecycled) {
                    pageBitmap.recycle()
                }
            }

            if (recognized.isEmpty()) {
                if (koreanBubbleCount > 0) {
                    throw AlreadyInTargetLanguageException("만화 대사가 이미 한국어여서 번역을 취소했습니다.")
                }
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

            try {
                onStageChanged("가속 번역 중 (0/${recognized.size})")
                val modelPath = modelManager.llmModelFile(settings).absolutePath
                val isQwenModel = "qwen" in modelPath.lowercase()
                val systemPrompt = MangaTranslationPromptCodec.buildSystemPrompt(
                    tone = settings.translationTone,
                    customPromptSuffix = settings.customPromptSuffix,
                    glossary = glossary,
                )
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
                    systemPrompt = systemPrompt,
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

                if (MangaTranslationPromptCodec.isAlreadyTargetLanguageResponse(llmOutput.text)) {
                    throw AlreadyInTargetLanguageException("AI가 이미 한국어 작품으로 판단해 번역을 취소했습니다.")
                }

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
        glossary: Map<String, String>,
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
                    image = pageBitmap,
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

        fun buildBlocks(translatedMap: Map<Int, ParsedBubbleTranslation>): List<TranslatedBubbleBlock> {
            return prepared.bubbles.mapNotNull { bubble ->
                val parsed = translatedMap[bubble.id] ?: return@mapNotNull null
                val translated = parsed.translated.takeIf { it.isNotBlank() } ?: return@mapNotNull null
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
                    originalText = parsed.original,
                    translatedText = translated,
                    backgroundColorArgb = palette.backgroundColorArgb,
                    textColorArgb = palette.textColorArgb,
                )
            }
        }

        val mergedTranslated = LinkedHashMap<Int, ParsedBubbleTranslation>(prepared.bubbles.size)
        val activeModel = settings.activeVisionModel
        val providerTitle = if (settings.codexGatewaySource == CodexGatewaySource.OPENROUTER) "OpenRouter" else "Codex"
        var backendLabel = "$providerTitle ($activeModel)"
        var sawExplicitEmptyJson = false
        var lastPartialCount = 0

        val (resolvedGatewayUrl, resolvedApiKey, resolvedWireApi) = resolveVisionEndpoint(settings)
        val systemPrompt = MangaTranslationPromptCodec.buildVisionSystemPrompt(
            tone = settings.translationTone,
            customPromptSuffix = settings.customPromptSuffix,
            glossary = glossary,
        )
        val headers = extraHeadersFor(settings.codexGatewaySource)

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
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                sheetJpegBytes = chunk.jpegBytes,
                extraHeaders = headers,
                onPartialText = { partialRaw ->
                    val partialMap = MangaTranslationPromptCodec.parsePartialRichResponse(partialRaw, chunk.bubbleIds)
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
            if (MangaTranslationPromptCodec.isAlreadyTargetLanguageResponse(output.text)) {
                throw AlreadyInTargetLanguageException("AI가 이미 한국어 작품으로 판단해 번역을 취소했습니다.")
            }
            val cleaned = MangaTranslationPromptCodec.stripThinkingAndFences(output.text)
            if (cleaned == "{}") {
                sawExplicitEmptyJson = true
            }
            val parsed = MangaTranslationPromptCodec.parseBatchRichResponse(
                rawOutput = output.text,
                expectedIds = chunk.bubbleIds,
            )
            mergedTranslated.putAll(parsed)
        }

        if (MangaTranslationPromptCodec.areParsedOriginalsTargetLanguage(mergedTranslated)) {
            throw AlreadyInTargetLanguageException("이미 한국어 대사로 확인되어 번역을 취소했습니다.")
        }

        val blocks = buildBlocks(mergedTranslated)
        if (blocks.isEmpty() && !sawExplicitEmptyJson) {
            error("$providerTitle 비전 번역 응답을 해석하지 못했습니다. 다시 시도해 주세요.")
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

    private fun resolveVisionEndpoint(settings: LocalTranslationSettings): Triple<String, String, CodexWireApi> {
        return when (settings.codexGatewaySource) {
            CodexGatewaySource.EMBEDDED -> Triple(
                embeddedCodexGatewayServer.ensureStarted(),
                "",
                CodexWireApi.RESPONSES,
            )
            CodexGatewaySource.OPENROUTER -> Triple(
                CodexAuthCodec.OPENROUTER_API_BASE_URL,
                settings.openRouterApiKey,
                CodexWireApi.CHAT_COMPLETIONS,
            )
            CodexGatewaySource.EXTERNAL -> Triple(
                settings.codexGatewayUrl,
                settings.codexApiKey,
                settings.codexWireApi,
            )
        }
    }

    private fun extraHeadersFor(gatewaySource: CodexGatewaySource): Map<String, String> {
        if (gatewaySource != CodexGatewaySource.EMBEDDED) return emptyMap()
        val token = embeddedCodexGatewayServer.sessionToken
        return if (token.isNotBlank()) {
            mapOf(EmbeddedCodexGatewayServer.SESSION_TOKEN_HEADER to token)
        } else {
            emptyMap()
        }
    }

    private suspend fun loadGlossary(galleryId: Long): Map<String, String> = withContext(Dispatchers.IO) {
        val raw = galleryGlossaryDao.get(galleryId)?.entriesJson ?: return@withContext emptyMap()
        runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())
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
        if (settingsRepository.isIncognitoEnabled()) return@withContext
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

    private suspend fun loadSoftwareBitmap(page: GalleryPage, autoCrop: Boolean): PlatformImage? =
        withContext(Dispatchers.IO) {
            val incognito = settingsRepository.isIncognitoEnabled()
            val requestBuilder = ImageRequest.Builder(environment.coilPlatformContext)
                .data(page.image.url)
                .disableHardwareBitmaps()
                .size(Size(MAX_DECODE_WIDTH, MAX_DECODE_HEIGHT))
                .precision(Precision.INEXACT)
            if (incognito) {
                requestBuilder.diskCachePolicy(CachePolicy.DISABLED)
            }
            if (autoCrop) {
                requestBuilder.transformations(PlatformImageFactory.createAutoCropTransformation())
            }
            val result = SingletonImageLoader.get(environment.coilPlatformContext).execute(requestBuilder.build())
            (result as? SuccessResult)?.image?.let { PlatformImageFactory.fromCoilImage(it) }
        }

    companion object {
        private const val MAX_DECODE_WIDTH = 2400
        private const val MAX_DECODE_HEIGHT = 3600

        fun cacheSignatureFor(baseSignature: String, autoCrop: Boolean): String {
            return if (autoCrop) "$baseSignature:crop" else baseSignature
        }
    }
}
