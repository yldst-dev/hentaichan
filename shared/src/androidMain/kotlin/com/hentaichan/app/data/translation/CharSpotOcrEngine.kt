package com.hentaichan.app.data.translation

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.graphics.Bitmap
import com.hentaichan.app.platform.PlatformImage
import com.hentaichan.app.domain.translation.CharSpotMath
import com.hentaichan.app.domain.translation.MangaOcrEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.util.concurrent.atomic.AtomicBoolean

class CharSpotOcrEngine() : MangaOcrEngine {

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
        val cropBitmap = crop.bitmap
        if (cropBitmap.width <= 0 || cropBitmap.height <= 0) return@withContext ""
        mutex.withLock {
            if (pendingRelease.getAndSet(false)) {
                closeResourcesLocked()
            }
            try {
                val activeSession = ensureSession(modelPath, vocabPath) ?: return@withLock ""
                val activeEnv = env ?: return@withLock ""
                if (vocab.isEmpty()) return@withLock ""

                val grid = CharSpotMath.computeGrid(cropBitmap.height, cropBitmap.width)
                val resized = Bitmap.createScaledBitmap(cropBitmap, grid.resizedWidth, grid.resizedHeight, true)
                val smallPixels = IntArray(grid.resizedWidth * grid.resizedHeight)
                resized.getPixels(smallPixels, 0, grid.resizedWidth, 0, 0, grid.resizedWidth, grid.resizedHeight)
                if (resized !== cropBitmap) resized.recycle()

                val (padR, padG, padB) = CharSpotMath.medianBorderRgb(
                    pixels = smallPixels,
                    width = grid.resizedWidth,
                    height = grid.resizedHeight,
                )

                val padH = grid.paddedHeight
                val padW = grid.paddedWidth
                val plane = padH * padW
                val tensorData = FloatArray(plane * 3)
                val rFill = padR.toFloat()
                val gFill = padG.toFloat()
                val bFill = padB.toFloat()
                tensorData.fill(rFill, 0, plane)
                tensorData.fill(gFill, plane, plane * 2)
                tensorData.fill(bFill, plane * 2, plane * 3)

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
        loadedModelPath = null
        loadedVocabPath = null
        vocab = emptyList()
    }

    private fun ensureSession(modelPath: String, vocabPath: String): OrtSession? {
        if (session != null && loadedModelPath == modelPath && loadedVocabPath == vocabPath) {
            return session
        }
        val modelFile = File(modelPath)
        val vocabFile = File(vocabPath)
        if (!modelFile.exists() || !vocabFile.exists()) return null

        closeResourcesLocked()
        val parsedVocab = CharSpotMath.parseVocabJson(vocabFile.readText(Charsets.UTF_8))
        val environment = env ?: OrtEnvironment.getEnvironment().also { env = it }
        val options = OrtSession.SessionOptions().apply {
            val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
            setIntraOpNumThreads(threads)
            setInterOpNumThreads(1)
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            runCatching { addXnnpack(mapOf("intra_op_num_threads" to threads.toString())) }
        }
        val created = environment.createSession(modelFile.absolutePath, options)
        options.close()
        session = created
        loadedModelPath = modelPath
        loadedVocabPath = vocabPath
        vocab = parsedVocab
        return created
    }

    private fun readLongBuffer(buffer: LongBuffer): LongArray {
        val dup = buffer.duplicate()
        dup.rewind()
        val out = LongArray(dup.remaining())
        dup.get(out)
        return out
    }
}
