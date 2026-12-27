package com.hentaichan.app.data.translation

import com.hentaichan.app.domain.translation.HardwareAccelerationMode
import com.hentaichan.app.domain.translation.LlmTranslationOutput
import com.hentaichan.app.domain.translation.LocalLlmEngine
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HybridLocalLlmEngine @Inject constructor(
    private val liteRtEngine: LiteRtLmTranslationEngine,
    private val llamaCppEngine: LlamaCppTranslationEngine,
) : LocalLlmEngine {

    @Volatile
    private var lastBackendLabel: String = ""

    override suspend fun prewarm(
        modelPath: String,
        accelerationMode: HardwareAccelerationMode,
        threads: Int,
    ): String {
        return if (isGgufPath(modelPath)) {
            liteRtEngine.release()
            llamaCppEngine.prewarm(modelPath, threads).also { lastBackendLabel = it }
        } else {
            llamaCppEngine.release()
            liteRtEngine.prewarm(modelPath, accelerationMode, threads).also { lastBackendLabel = it }
        }
    }

    override suspend fun translateBatch(
        modelPath: String,
        accelerationMode: HardwareAccelerationMode,
        threads: Int,
        systemPrompt: String,
        userPrompt: String,
        maxTokens: Int,
        onPartialText: (String) -> Unit,
    ): LlmTranslationOutput {
        return if (isGgufPath(modelPath)) {
            liteRtEngine.release()
            llamaCppEngine.translateBatch(
                modelPath = modelPath,
                threads = threads,
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                maxTokens = maxTokens,
            ).also { lastBackendLabel = it.activeBackendLabel }
        } else {
            llamaCppEngine.release()
            liteRtEngine.translateBatch(
                modelPath = modelPath,
                accelerationMode = accelerationMode,
                threads = threads,
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                maxTokens = maxTokens,
                onPartialText = onPartialText,
            ).also { lastBackendLabel = it.activeBackendLabel }
        }
    }

    override fun activeBackendLabel(): String = lastBackendLabel

    override fun release() {
        liteRtEngine.release()
        llamaCppEngine.release()
        lastBackendLabel = ""
    }

    private fun isGgufPath(path: String): Boolean = path.lowercase().endsWith(".gguf")
}
