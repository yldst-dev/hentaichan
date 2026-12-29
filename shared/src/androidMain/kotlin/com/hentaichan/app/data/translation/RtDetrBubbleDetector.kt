package com.hentaichan.app.data.translation

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.providers.NNAPIFlags
import android.graphics.Bitmap
import com.hentaichan.app.platform.PlatformImage
import com.hentaichan.app.domain.translation.BubbleDetectorEngine
import com.hentaichan.app.domain.translation.BubbleReadingOrderSorter
import com.hentaichan.app.domain.translation.DetectedBubble
import com.hentaichan.app.domain.translation.RawDetection
import com.hentaichan.app.domain.translation.ReadingDirection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.util.EnumSet
import java.util.concurrent.atomic.AtomicBoolean

class RtDetrBubbleDetector() : BubbleDetectorEngine {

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
        val bitmap = image.bitmap
        if (bitmap.width <= 0 || bitmap.height <= 0) return@withContext emptyList()
        mutex.withLock {
            if (pendingRelease.getAndSet(false)) {
                closeResourcesLocked()
            }
            try {
                val activeSession = ensureSession(modelPath, useHardwareAccelerator) ?: return@withLock emptyList()
                val activeEnv = env ?: return@withLock emptyList()

                val scaled = if (bitmap.width == INPUT_SIZE && bitmap.height == INPUT_SIZE) {
                    bitmap
                } else {
                    Bitmap.createScaledBitmap(bitmap, INPUT_SIZE, INPUT_SIZE, true)
                }
                val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
                scaled.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
                if (scaled !== bitmap) scaled.recycle()

                val chw = rgbPixelsToChwNormalized(pixels, INPUT_SIZE, INPUT_SIZE)
                val imagesTensor = OnnxTensor.createTensor(
                    activeEnv,
                    FloatBuffer.wrap(chw),
                    longArrayOf(1L, 3L, INPUT_SIZE.toLong(), INPUT_SIZE.toLong()),
                )
                val sizesTensor = OnnxTensor.createTensor(
                    activeEnv,
                    LongBuffer.wrap(longArrayOf(bitmap.width.toLong(), bitmap.height.toLong())),
                    longArrayOf(1L, 2L),
                )

                try {
                    activeSession.run(
                        mapOf(
                            "images" to imagesTensor,
                            "orig_target_sizes" to sizesTensor,
                        ),
                    ).use { result ->
                        val labels = (result.get("labels").orElse(null) as? OnnxTensor)
                            ?.longBuffer
                            ?.let(::readLongBuffer)
                            ?: return@withLock emptyList()
                        val boxes = (result.get("boxes").orElse(null) as? OnnxTensor)
                            ?.floatBuffer
                            ?.let(::readFloatBuffer)
                            ?: return@withLock emptyList()
                        val scores = (result.get("scores").orElse(null) as? OnnxTensor)
                            ?.floatBuffer
                            ?.let(::readFloatBuffer)
                            ?: return@withLock emptyList()

                        val raw = ArrayList<RawDetection>(scores.size)
                        val count = minOf(labels.size, scores.size, boxes.size / 4)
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
                            imageWidth = bitmap.width,
                            imageHeight = bitmap.height,
                            confidenceThreshold = confidenceThreshold,
                            direction = direction,
                        )
                    }
                } finally {
                    imagesTensor.close()
                    sizesTensor.close()
                }
            } finally {
                if (pendingRelease.getAndSet(false)) {
                    closeResourcesLocked()
                }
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
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)

        val created = if (useHardwareAccelerator) {
            createSessionOrNull(environment, file.absolutePath, threads, enableNnapi = true)
                ?: createSessionOrNull(environment, file.absolutePath, threads, enableNnapi = false)
        } else {
            createSessionOrNull(environment, file.absolutePath, threads, enableNnapi = false)
        } ?: return null

        session = created
        loadedPath = modelPath
        loadedWithHwAccel = useHardwareAccelerator
        return created
    }

    private fun createSessionOrNull(
        environment: OrtEnvironment,
        path: String,
        threads: Int,
        enableNnapi: Boolean,
    ): OrtSession? {
        val options = OrtSession.SessionOptions()
        return try {
            options.setIntraOpNumThreads(threads)
            options.setInterOpNumThreads(1)
            options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            if (enableNnapi) {
                options.addNnapi(EnumSet.of(NNAPIFlags.USE_FP16))
            } else {
                runCatching { options.addXnnpack(mapOf("intra_op_num_threads" to threads.toString())) }
            }
            environment.createSession(path, options)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { options.close() }
        }
    }

    private fun rgbPixelsToChwNormalized(pixels: IntArray, width: Int, height: Int): FloatArray {
        val plane = width * height
        val output = FloatArray(plane * 3)
        for (i in 0 until plane) {
            val px = pixels[i]
            output[i] = ((px shr 16) and 0xFF) / 255f
            output[plane + i] = ((px shr 8) and 0xFF) / 255f
            output[plane * 2 + i] = (px and 0xFF) / 255f
        }
        return output
    }

    private fun readFloatBuffer(buffer: FloatBuffer): FloatArray {
        val dup = buffer.duplicate()
        dup.rewind()
        val out = FloatArray(dup.remaining())
        dup.get(out)
        return out
    }

    private fun readLongBuffer(buffer: LongBuffer): LongArray {
        val dup = buffer.duplicate()
        dup.rewind()
        val out = LongArray(dup.remaining())
        dup.get(out)
        return out
    }

    private companion object {
        const val INPUT_SIZE = 640
    }
}
