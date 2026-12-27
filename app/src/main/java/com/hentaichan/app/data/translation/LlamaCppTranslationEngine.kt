package com.hentaichan.app.data.translation

import com.hentaichan.app.domain.translation.HardwareAccelerationMode
import com.hentaichan.app.domain.translation.LlmTranslationOutput
import dev.ffmpegkit.llama.Llama
import dev.ffmpegkit.llama.LlamaConfig
import dev.ffmpegkit.llama.LlamaModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LlamaCppTranslationEngine @Inject constructor() {

    private val mutex = Mutex()
    private var loadedModel: LlamaModel? = null
    private var loadedModelPath: String? = null
    private var loadedThreads: Int = 0

    fun activeBackendLabel(): String = "CPU (llama.cpp)"

    suspend fun prewarm(modelPath: String, threads: Int): String = withContext(Dispatchers.Default) {
        mutex.withLock {
            ensureLoaded(modelPath, threads)
            activeBackendLabel()
        }
    }

    suspend fun translateBatch(
        modelPath: String,
        threads: Int,
        systemPrompt: String,
        userPrompt: String,
        maxTokens: Int,
    ): LlmTranslationOutput = withContext(Dispatchers.Default) {
        mutex.withLock {
            val model = ensureLoaded(modelPath, threads)
            val result = Llama.complete(
                model = model,
                prompt = userPrompt,
                systemPrompt = systemPrompt,
                maxTokens = maxTokens.coerceIn(96, 1024),
            )
            LlmTranslationOutput(
                text = result.text,
                activeBackendLabel = activeBackendLabel(),
            )
        }
    }

    fun release() {
        val current = loadedModel
        loadedModel = null
        loadedModelPath = null
        loadedThreads = 0
        if (current != null) {
            runCatching { Llama.releaseModel(current) }
        }
    }

    private suspend fun ensureLoaded(modelPath: String, threads: Int): LlamaModel {
        val clampedThreads = threads.coerceIn(2, Runtime.getRuntime().availableProcessors().coerceAtLeast(2))
        val existing = loadedModel
        if (existing != null && loadedModelPath == modelPath && loadedThreads == clampedThreads) {
            return existing
        }
        val file = File(modelPath)
        if (!file.exists()) {
            error("번역 모델 파일이 설치되어 있지 않습니다.")
        }
        release()
        val config = LlamaConfig(
            contextSize = 2048,
            threads = clampedThreads,
            gpuLayers = 0,
            temperature = 0.15f,
            topP = 0.85f,
            topK = 20,
            seed = 42,
        )
        return try {
            val created = Llama.loadModel(modelPath = file.absolutePath, config = config)
            loadedModel = created
            loadedModelPath = modelPath
            loadedThreads = clampedThreads
            created
        } catch (e: UnsatisfiedLinkError) {
            error("이 기기의 CPU 아키텍처는 GGUF 로컬 엔진(arm64-v8a)을 지원하지 않습니다.")
        }
    }
}
