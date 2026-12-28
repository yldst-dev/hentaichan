package com.hentaichan.app.data.translation

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.MessageCallback
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import com.hentaichan.app.domain.translation.HardwareAccelerationMode
import com.hentaichan.app.domain.translation.LlmTranslationOutput
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Singleton
class LiteRtLmTranslationEngine @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val mutex = Mutex()
    private val pendingRelease = AtomicBoolean(false)
    private var activeEngine: Engine? = null
    private var loadedModelPath: String? = null
    private var loadedMode: HardwareAccelerationMode? = null
    private var loadedThreads: Int = 0

    @Volatile
    private var resolvedBackendLabel: String = ""

    fun activeBackendLabel(): String = resolvedBackendLabel

    suspend fun prewarm(
        modelPath: String,
        accelerationMode: HardwareAccelerationMode,
        threads: Int,
    ): String = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (pendingRelease.getAndSet(false)) {
                closeResourcesLocked()
            }
            try {
                ensureInitialized(modelPath, accelerationMode, threads)
                resolvedBackendLabel
            } finally {
                if (pendingRelease.getAndSet(false)) {
                    closeResourcesLocked()
                }
            }
        }
    }

    suspend fun translateBatch(
        modelPath: String,
        accelerationMode: HardwareAccelerationMode,
        threads: Int,
        systemPrompt: String,
        userPrompt: String,
        maxTokens: Int,
        onPartialText: (String) -> Unit = {},
    ): LlmTranslationOutput = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (pendingRelease.getAndSet(false)) {
                closeResourcesLocked()
            }
            try {
                val engine = ensureInitialized(modelPath, accelerationMode, threads)
                val convConfig = ConversationConfig(
                    systemInstruction = Contents.of(systemPrompt),
                    samplerConfig = SamplerConfig(
                        topK = 20,
                        topP = 0.85,
                        temperature = 0.15,
                        seed = 42,
                    ),
                    maxOutputToken = maxTokens.coerceIn(96, 1024),
                    thinkingConfig = ThinkingConfig(enableThinking = false, thinkingTokenBudget = 0),
                )
                val conversation = engine.createConversation(convConfig)
                try {
                    val text = suspendCancellableCoroutine<String> { cont ->
                        val buffer = StringBuilder()
                        conversation.sendMessageStream(
                            message = Message.user(userPrompt),
                            callback = object : MessageCallback {
                                override fun onMessage(message: Message) {
                                    if (!cont.isActive) return
                                    val chunk = message.toString()
                                    if (chunk.isNotEmpty()) {
                                        buffer.append(chunk)
                                        onPartialText(buffer.toString())
                                    }
                                }

                                override fun onDone() {
                                    if (cont.isActive) {
                                        cont.resume(buffer.toString())
                                    }
                                }

                                override fun onError(throwable: Throwable) {
                                    if (cont.isActive) {
                                        cont.resumeWithException(throwable)
                                    }
                                }
                            },
                            maxOutputToken = maxTokens.coerceIn(96, 1024),
                            thinkingConfig = ThinkingConfig(enableThinking = false, thinkingTokenBudget = 0),
                        )
                        cont.invokeOnCancellation {
                            runCatching { conversation.cancelProcess() }
                        }
                    }
                    LlmTranslationOutput(
                        text = text,
                        activeBackendLabel = resolvedBackendLabel,
                    )
                } finally {
                    runCatching { conversation.close() }
                }
            } finally {
                if (pendingRelease.getAndSet(false)) {
                    closeResourcesLocked()
                }
            }
        }
    }

    fun release() {
        pendingRelease.set(true)
        if (mutex.tryLock()) {
            try {
                pendingRelease.set(false)
                closeResourcesLocked()
            } finally {
                mutex.unlock()
            }
        }
    }

    private fun closeResourcesLocked() {
        val current = activeEngine
        activeEngine = null
        loadedModelPath = null
        loadedMode = null
        loadedThreads = 0
        resolvedBackendLabel = ""
        if (current != null) {
            runCatching { current.close() }
        }
    }

    private fun ensureInitialized(
        modelPath: String,
        accelerationMode: HardwareAccelerationMode,
        threads: Int,
    ): Engine {
        val safeThreads = threads.coerceIn(2, Runtime.getRuntime().availableProcessors().coerceAtLeast(2))
        val existing = activeEngine
        if (
            existing != null &&
            loadedModelPath == modelPath &&
            loadedMode == accelerationMode &&
            loadedThreads == safeThreads
        ) {
            return existing
        }

        val file = File(modelPath)
        if (!file.exists()) {
            error("번역 모델 파일이 설치되어 있지 않습니다.")
        }
        closeResourcesLocked()

        val cacheDir = File(context.cacheDir, "litert_cache").apply {
            if (!exists()) mkdirs()
        }
        val candidates = buildBackendCascade(
            modelFileName = file.name.lowercase(),
            mode = accelerationMode,
            threads = safeThreads,
        )

        var lastError: Throwable? = null
        for ((backend, label) in candidates) {
            val engineConfig = EngineConfig(
                modelPath = file.absolutePath,
                backend = backend,
                maxNumTokens = 2048,
                cacheDir = cacheDir.absolutePath,
            )
            val candidateEngine = Engine(engineConfig)
            val initialized = runCatching {
                candidateEngine.initialize()
                candidateEngine
            }
            if (initialized.isSuccess) {
                activeEngine = candidateEngine
                loadedModelPath = modelPath
                loadedMode = accelerationMode
                loadedThreads = safeThreads
                resolvedBackendLabel = label
                return candidateEngine
            } else {
                lastError = initialized.exceptionOrNull()
                runCatching { candidateEngine.close() }
            }
        }

        throw IllegalStateException(
            lastError?.localizedMessage ?: "LiteRT-LM 가속 엔진을 초기화하지 못했습니다.",
            lastError,
        )
    }

    private fun buildBackendCascade(
        modelFileName: String,
        mode: HardwareAccelerationMode,
        threads: Int,
    ): List<Pair<Backend, String>> {
        val nativeLibDir = context.applicationInfo.nativeLibraryDir.orEmpty()
        val isTensorModel = "tensor" in modelFileName
        val isAotNpuModel = isTensorModel || "npu" in modelFileName || "mt6993" in modelFileName

        return when (mode) {
            HardwareAccelerationMode.CPU -> listOf(
                Backend.CPU(threadCount = threads) to "CPU (YNNPACK)",
            )
            HardwareAccelerationMode.GPU -> listOf(
                Backend.GPU() to "GPU (OpenCL)",
                Backend.CPU(threadCount = threads) to "CPU (YNNPACK)",
            )
            HardwareAccelerationMode.NPU -> buildList {
                if (isTensorModel) {
                    add(Backend.GOOGLE_TENSOR() to "NPU (Tensor)")
                }
                add(Backend.NPU(nativeLibraryDir = nativeLibDir) to "NPU")
                add(Backend.GPU() to "GPU (OpenCL)")
                add(Backend.CPU(threadCount = threads) to "CPU (YNNPACK)")
            }
            HardwareAccelerationMode.AUTO -> buildList {
                if (isTensorModel) {
                    add(Backend.GOOGLE_TENSOR() to "NPU (Tensor)")
                }
                if (isAotNpuModel) {
                    add(Backend.NPU(nativeLibraryDir = nativeLibDir) to "NPU")
                }
                add(Backend.GPU() to "GPU (OpenCL)")
                add(Backend.CPU(threadCount = threads) to "CPU (YNNPACK)")
            }
        }
    }
}
