package com.hentaichan.app.domain.translation

import android.graphics.Bitmap

interface BubbleDetectorEngine {
    suspend fun detect(
        modelPath: String,
        bitmap: Bitmap,
        confidenceThreshold: Float,
        direction: ReadingDirection,
    ): List<DetectedBubble>

    fun release()
}

interface MangaOcrEngine {
    suspend fun recognize(
        modelPath: String,
        vocabPath: String,
        crop: Bitmap,
    ): String

    fun release()
}

interface LocalLlmEngine {
    suspend fun translateBatch(
        modelPath: String,
        threads: Int,
        systemPrompt: String,
        userPrompt: String,
        maxTokens: Int,
    ): String

    fun release()
}
