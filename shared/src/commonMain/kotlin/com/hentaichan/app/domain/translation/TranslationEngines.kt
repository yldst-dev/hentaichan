package com.hentaichan.app.domain.translation

import com.hentaichan.app.platform.PlatformImage

interface BubbleDetectorEngine {
    suspend fun detect(
        modelPath: String,
        image: PlatformImage,
        confidenceThreshold: Float,
        direction: ReadingDirection,
        useHardwareAccelerator: Boolean = true,
    ): List<DetectedBubble>

    fun release()
}

interface MangaOcrEngine {
    suspend fun recognize(
        modelPath: String,
        vocabPath: String,
        crop: PlatformImage,
    ): String

    fun release()
}

interface LocalLlmEngine {
    suspend fun prewarm(
        modelPath: String,
        accelerationMode: HardwareAccelerationMode,
        threads: Int,
    ): String

    suspend fun translateBatch(
        modelPath: String,
        accelerationMode: HardwareAccelerationMode,
        threads: Int,
        systemPrompt: String,
        userPrompt: String,
        maxTokens: Int,
        onPartialText: (String) -> Unit = {},
    ): LlmTranslationOutput

    fun activeBackendLabel(): String

    fun release()
}

interface VisionBubbleTranslator {
    suspend fun translateBubbleSheet(
        gatewayUrl: String,
        apiKey: String,
        model: String,
        wireApi: CodexWireApi,
        systemPrompt: String,
        userPrompt: String,
        sheetJpegBytes: ByteArray,
        extraHeaders: Map<String, String> = emptyMap(),
        onPartialText: (String) -> Unit = {},
    ): LlmTranslationOutput

    suspend fun testConnection(
        gatewayUrl: String,
        apiKey: String,
        model: String,
        wireApi: CodexWireApi,
        extraHeaders: Map<String, String> = emptyMap(),
    ): Result<String>

    suspend fun fetchAvailableModels(
        gatewayUrl: String,
        apiKey: String,
        requireVision: Boolean = false,
        extraHeaders: Map<String, String> = emptyMap(),
    ): Result<List<CodexModelOption>>
}
