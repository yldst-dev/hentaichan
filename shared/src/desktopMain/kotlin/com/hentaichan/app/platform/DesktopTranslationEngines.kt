package com.hentaichan.app.platform

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.MessageCallback
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import com.hentaichan.app.domain.translation.BubbleDetectorEngine
import com.hentaichan.app.domain.translation.BubbleReadingOrderSorter
import com.hentaichan.app.domain.translation.CharSpotMath
import com.hentaichan.app.domain.translation.DetectedBubble
import com.hentaichan.app.domain.translation.HardwareAccelerationMode
import com.hentaichan.app.domain.translation.LlmTranslationOutput
import com.hentaichan.app.domain.translation.LocalLlmEngine
import com.hentaichan.app.domain.translation.MangaOcrEngine
import com.hentaichan.app.domain.translation.RawDetection
import com.hentaichan.app.domain.translation.ReadingDirection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

actual object PlatformTranslationFactory {
    actual fun createBubbleDetector(): BubbleDetectorEngine = DesktopRtDetrBubbleDetector()
    actual fun createMangaOcr(): MangaOcrEngine = DesktopCharSpotOcrEngine()
    actual fun createLocalLlm(environment: PlatformEnvironment): LocalLlmEngine =
        DesktopLiteRtLmTranslationEngine(environment)
}

private class DesktopRtDetrBubbleDetector : BubbleDetectorEngine {
    private val mutex = Mutex()
    private val pendingRelease = AtomicBoolean(false)
    private var env: OrtEnvironment? = null
    private var session: OrtSession? = null
    private var loadedPath: String? = null
    private var loadedWithHwAccel: Boolean = false

    override suspend fun detect(
        modelPath: String,
        image: PlatformImage,
        confidenceThreshold: Float,
        direction: ReadingDirection,
        useHardwareAccelerator: Boolean,
    ): List<DetectedBubble> = withContext(Dispatchers.Default) {
        if (image.width <= 0 || image.height <= 0) return@withContext emptyList()
        mutex.withLock {
            if (pendingRelease.getAndSet(false)) closeResourcesLocked()
            try {
                val activeSession = ensureSession(modelPath, useHardwareAccelerator) ?: return@withLock emptyList()
                val activeEnv = env ?: return@withLock emptyList()

                val scaled = if (image.width == INPUT_SIZE && image.height == INPUT_SIZE) {
                    image
                } else {
                    image.scale(INPUT_SIZE, INPUT_SIZE)
                }
                val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
                scaled.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
                if (scaled !== image) scaled.recycle()

                val chw = rgbPixelsToChwNormalized(pixels, INPUT_SIZE, INPUT_SIZE)
                val imagesTensor = OnnxTensor.createTensor(
                    activeEnv,
                    FloatBuffer.wrap(chw),
                    longArrayOf(1L, 3L, INPUT_SIZE.toLong(), INPUT_SIZE.toLong()),
                )
                val sizesTensor = OnnxTensor.createTensor(
                    activeEnv,
                    LongBuffer.wrap(longArrayOf(image.width.toLong(), image.height.toLong())),
                    longArrayOf(1L, 2L),
                )

                try {
                    activeSession.run(
                        mapOf("images" to imagesTensor, "orig_target_sizes" to sizesTensor),
                    ).use { result ->
                        val labels = (result.get("labels").orElse(null) as? OnnxTensor)
                            ?.longBuffer?.let(::readLongBuffer) ?: return@withLock emptyList()
                        val boxes = (result.get("boxes").orElse(null) as? OnnxTensor)
                            ?.floatBuffer?.let(::readFloatBuffer) ?: return@withLock emptyList()
                        val scores = (result.get("scores").orElse(null) as? OnnxTensor)
                            ?.floatBuffer?.let(::readFloatBuffer) ?: return@withLock emptyList()

                        val count = minOf(labels.size, scores.size, boxes.size / 4)
                        val raw = ArrayList<RawDetection>(count)
                        for (i in 0 until count) {
                            val base = i * 4
                            raw.add(
                                RawDetection(
                                    classId = labels[i],
                                    confidence = scores[i],
                                    left = boxes[base],
                                    top = boxes[base + 1],
                                    right = boxes[base + 2],
                                    bottom = boxes[base + 3],
                                ),
                            )
                        }
                        BubbleReadingOrderSorter.filterAndSort(
                            detections = raw,
                            imageWidth = image.width,
                            imageHeight = image.height,
                            confidenceThreshold = confidenceThreshold,
                            direction = direction,
                        )
                    }
                } finally {
                    imagesTensor.close()
                    sizesTensor.close()
                }
            } finally {
                if (pendingRelease.getAndSet(false)) closeResourcesLocked()
            }
        }
    }

    override fun release() {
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
        runCatching { session?.close() }
        session = null
        loadedPath = null
        loadedWithHwAccel = false
    }

    private fun ensureSession(modelPath: String, useHardwareAccelerator: Boolean): OrtSession? {
        if (session != null && loadedPath == modelPath && loadedWithHwAccel == useHardwareAccelerator) {
            return session
        }
        val file = File(modelPath)
        if (!file.exists()) return null
        closeResourcesLocked()
        val environment = env ?: OrtEnvironment.getEnvironment().also { env = it }
        val threads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 6)
        val isMac = System.getProperty("os.name").orEmpty().lowercase().contains("mac")
        val created = if (useHardwareAccelerator && isMac) {
            runCatching { createSession(environment, file.absolutePath, threads, useCoreMl = true) }
                .getOrElse { createSession(environment, file.absolutePath, threads, useCoreMl = false) }
        } else {
            createSession(environment, file.absolutePath, threads, useCoreMl = false)
        }
        session = created
        loadedPath = modelPath
        loadedWithHwAccel = useHardwareAccelerator
        return created
    }

    private fun createSession(
        environment: OrtEnvironment,
        path: String,
        threads: Int,
        useCoreMl: Boolean,
    ): OrtSession {
        val options = OrtSession.SessionOptions().apply {
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            setIntraOpNumThreads(threads)
            if (useCoreMl) {
                addCoreML()
            }
        }
        return try {
            environment.createSession(path, options)
        } finally {
            options.close()
        }
    }

    private fun rgbPixelsToChwNormalized(pixels: IntArray, width: Int, height: Int): FloatArray {
        val plane = width * height
        val out = FloatArray(plane * 3)
        val inv255 = 1f / 255f
        for (i in 0 until plane) {
            val px = pixels[i]
            out[i] = ((px shr 16) and 0xFF) * inv255
            out[plane + i] = ((px shr 8) and 0xFF) * inv255
            out[plane * 2 + i] = (px and 0xFF) * inv255
        }
        return out
    }

    companion object {
        private const val INPUT_SIZE = 640
    }
}

private class DesktopCharSpotOcrEngine : MangaOcrEngine {
    private val mutex = Mutex()
    private val pendingRelease = AtomicBoolean(false)
    private var env: OrtEnvironment? = null
    private var session: OrtSession? = null
    private var loadedModelPath: String? = null
    private var loadedVocabPath: String? = null
    private var vocab: List<String> = emptyList()

    override suspend fun recognize(
        modelPath: String,
        vocabPath: String,
        crop: PlatformImage,
    ): String = withContext(Dispatchers.Default) {
        if (crop.width <= 0 || crop.height <= 0) return@withContext ""
        mutex.withLock {
            if (pendingRelease.getAndSet(false)) closeResourcesLocked()
            try {
                val activeSession = ensureSession(modelPath, vocabPath) ?: return@withLock ""
                val activeEnv = env ?: return@withLock ""
                if (vocab.isEmpty()) return@withLock ""

                val grid = CharSpotMath.computeGrid(crop.height, crop.width)
                val resized = crop.scale(grid.resizedWidth, grid.resizedHeight)
                val smallPixels = IntArray(grid.resizedWidth * grid.resizedHeight)
                resized.getPixels(smallPixels, 0, grid.resizedWidth, 0, 0, grid.resizedWidth, grid.resizedHeight)
                if (resized !== crop) resized.recycle()

                val (padR, padG, padB) = CharSpotMath.medianBorderRgb(
                    pixels = smallPixels,
                    width = grid.resizedWidth,
                    height = grid.resizedHeight,
                )
                val padH = grid.paddedHeight
                val padW = grid.paddedWidth
                val plane = padH * padW
                val tensorData = FloatArray(plane * 3)
                tensorData.fill(padR.toFloat(), 0, plane)
                tensorData.fill(padG.toFloat(), plane, plane * 2)
                tensorData.fill(padB.toFloat(), plane * 2, plane * 3)

                for (y in 0 until grid.resizedHeight) {
                    val srcRow = y * grid.resizedWidth
                    val dstRow = y * padW
                    for (x in 0 until grid.resizedWidth) {
                        val px = smallPixels[srcRow + x]
                        val dst = dstRow + x
                        tensorData[dst] = ((px shr 16) and 0xFF).toFloat()
                        tensorData[plane + dst] = ((px shr 8) and 0xFF).toFloat()
                        tensorData[plane * 2 + dst] = (px and 0xFF).toFloat()
                    }
                }

                val inputTensor = OnnxTensor.createTensor(
                    activeEnv,
                    FloatBuffer.wrap(tensorData),
                    longArrayOf(1L, 3L, padH.toLong(), padW.toLong()),
                )
                try {
                    activeSession.run(mapOf("img" to inputTensor)).use { result ->
                        if (result.size() < 4) return@withLock ""
                        val idsTensor = result.get(2) as? OnnxTensor ?: return@withLock ""
                        val orderTensor = result.get(3) as? OnnxTensor ?: return@withLock ""
                        val ids = readLongBuffer(idsTensor.longBuffer)
                        val order = readLongBuffer(orderTensor.longBuffer)
                        CharSpotMath.decodeSequence(ids = ids, order = order, vocab = vocab)
                    }
                } finally {
                    inputTensor.close()
                }
            } finally {
                if (pendingRelease.getAndSet(false)) closeResourcesLocked()
            }
        }
    }

    override fun release() {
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
        runCatching { session?.close() }
        session = null
        loadedModelPath = null
    }

    private fun ensureSession(modelPath: String, vocabPath: String): OrtSession? {
        if (loadedVocabPath != vocabPath || vocab.isEmpty()) {
            val vocabFile = File(vocabPath)
            if (!vocabFile.exists()) return null
            vocab = runCatching {
                Json.decodeFromString<List<String>>(vocabFile.readText(Charsets.UTF_8))
            }.getOrDefault(emptyList())
            loadedVocabPath = vocabPath
        }
        if (session != null && loadedModelPath == modelPath) return session
        val modelFile = File(modelPath)
        if (!modelFile.exists()) return null
        closeResourcesLocked()
        val environment = env ?: OrtEnvironment.getEnvironment().also { env = it }
        val threads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 6)
        val options = OrtSession.SessionOptions().apply {
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            setIntraOpNumThreads(threads)
        }
        val created = try {
            environment.createSession(modelFile.absolutePath, options)
        } finally {
            options.close()
        }
        session = created
        loadedModelPath = modelPath
        return created
    }
}

private class DesktopLiteRtLmTranslationEngine(
    private val environment: PlatformEnvironment,
) : LocalLlmEngine {
    private val mutex = Mutex()
    private val pendingRelease = AtomicBoolean(false)
    private var activeEngine: Engine? = null
    private var loadedModelPath: String? = null
    private var loadedMode: HardwareAccelerationMode? = null
    @Volatile
    private var resolvedBackendLabel: String = ""

    override fun activeBackendLabel(): String = resolvedBackendLabel

    override suspend fun prewarm(
        modelPath: String,
        accelerationMode: HardwareAccelerationMode,
        threads: Int,
    ): String = withContext(Dispatchers.IO) {
        if (modelPath.lowercase().endsWith(".gguf")) {
            error("데스크톱 버전에서는 .litertlm 로컬 모델과 비전 API 번역을 지원합니다.")
        }
        mutex.withLock {
            if (pendingRelease.getAndSet(false)) closeResourcesLocked()
            try {
                ensureInitialized(modelPath, accelerationMode)
                resolvedBackendLabel
            } finally {
                if (pendingRelease.getAndSet(false)) closeResourcesLocked()
            }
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
    ): LlmTranslationOutput = withContext(Dispatchers.IO) {
        if (modelPath.lowercase().endsWith(".gguf")) {
            error("데스크톱 버전에서는 .litertlm 로컬 모델과 비전 API 번역을 지원합니다.")
        }
        mutex.withLock {
            if (pendingRelease.getAndSet(false)) closeResourcesLocked()
            try {
                val engine = ensureInitialized(modelPath, accelerationMode)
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
                    val text = suspendCancellableCoroutine { cont ->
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
                                    if (cont.isActive) cont.resume(buffer.toString())
                                }

                                override fun onError(throwable: Throwable) {
                                    if (cont.isActive) cont.resumeWithException(throwable)
                                }
                            },
                            maxOutputToken = maxTokens.coerceIn(96, 1024),
                            thinkingConfig = ThinkingConfig(enableThinking = false, thinkingTokenBudget = 0),
                        )
                        cont.invokeOnCancellation {
                            runCatching { conversation.cancelProcess() }
                        }
                    }
                    LlmTranslationOutput(text = text, activeBackendLabel = resolvedBackendLabel)
                } finally {
                    runCatching { conversation.close() }
                }
            } finally {
                if (pendingRelease.getAndSet(false)) closeResourcesLocked()
            }
        }
    }

    override fun release() {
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
        runCatching { activeEngine?.close() }
        activeEngine = null
        loadedModelPath = null
        loadedMode = null
        resolvedBackendLabel = ""
    }

    private fun ensureInitialized(
        modelPath: String,
        accelerationMode: HardwareAccelerationMode,
    ): Engine {
        val current = activeEngine
        if (current != null && loadedModelPath == modelPath && loadedMode == accelerationMode) {
            return current
        }
        val file = File(modelPath)
        if (!file.exists()) error("로컬 번역 모델이 설치되어 있지 않습니다.")
        closeResourcesLocked()

        val cacheDir = File(environment.appCacheDir, "litert_cache").apply { if (!exists()) mkdirs() }
        val gpuLabel = if (environment.isMacOs) "GPU (LiteRT-LM Metal)" else "GPU (LiteRT-LM)"
        val candidates: List<Pair<Backend, String>> = when (accelerationMode) {
            HardwareAccelerationMode.CPU -> listOf(Backend.CPU() to "CPU (LiteRT-LM)")
            HardwareAccelerationMode.GPU,
            HardwareAccelerationMode.NPU,
            HardwareAccelerationMode.AUTO,
            -> listOf(
                Backend.GPU() to gpuLabel,
                Backend.CPU() to "CPU (LiteRT-LM)",
            )
        }
        var lastError: Throwable? = null
        for ((backend, label) in candidates) {
            try {
                val engine = Engine(
                    EngineConfig(
                        modelPath = file.absolutePath,
                        backend = backend,
                        maxNumTokens = 2048,
                        cacheDir = cacheDir.absolutePath,
                    ),
                )
                engine.initialize()
                activeEngine = engine
                loadedModelPath = modelPath
                loadedMode = accelerationMode
                resolvedBackendLabel = label
                return engine
            } catch (t: Throwable) {
                lastError = t
            }
        }
        throw lastError ?: IllegalStateException("LiteRT-LM 엔진을 초기화하지 못했습니다.")
    }
}

private fun readFloatBuffer(buffer: FloatBuffer): FloatArray {
    val dup = buffer.duplicate()
    val arr = FloatArray(dup.remaining())
    dup.get(arr)
    return arr
}

private fun readLongBuffer(buffer: LongBuffer): LongArray {
    val dup = buffer.duplicate()
    val arr = LongArray(dup.remaining())
    dup.get(arr)
    return arr
}
