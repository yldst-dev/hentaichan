package com.hentaichan.app.presentation.viewer

import android.graphics.Bitmap
import android.graphics.Color
import coil3.size.Size
import coil3.transform.Transformation
import kotlin.math.abs

class AutoCropTransformation(
    private val colorTolerance: Int = 18,
    private val maxCropRatio: Float = 0.15f,
) : Transformation() {

    override val cacheKey: String = "auto_crop_v2_${colorTolerance}_$maxCropRatio"

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AutoCropTransformation) return false
        return colorTolerance == other.colorTolerance && maxCropRatio == other.maxCropRatio
    }

    override fun hashCode(): Int {
        return 31 * colorTolerance + maxCropRatio.hashCode()
    }

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val width = input.width
        val height = input.height
        if (width < 64 || height < 64) return input

        val readable = if (input.config == Bitmap.Config.HARDWARE) {
            input.copy(Bitmap.Config.ARGB_8888, false) ?: return input
        } else {
            input
        }

        var result: Bitmap? = null
        try {
            val edgeSamples = sampleBorderPixels(readable, width, height)
            val referenceColor = detectDominantMarginColor(edgeSamples) ?: return input

            val maxHorizontalCrop = (width * maxCropRatio).toInt()
            val maxVerticalCrop = (height * maxCropRatio).toInt()
            val rowBuf = IntArray(width)

            var top = 0
            while (top < maxVerticalCrop) {
                readable.getPixels(rowBuf, 0, width, 0, top, width, 1)
                if (!isUniformLine(rowBuf, width, referenceColor)) break
                top += 2
            }

            var bottom = height - 1
            while (bottom > height - 1 - maxVerticalCrop) {
                readable.getPixels(rowBuf, 0, width, 0, bottom, width, 1)
                if (!isUniformLine(rowBuf, width, referenceColor)) break
                bottom -= 2
            }

            val bandHeight = (bottom - top + 1).coerceAtLeast(1)
            val colBuf = IntArray(bandHeight)

            var left = 0
            while (left < maxHorizontalCrop) {
                readable.getPixels(colBuf, 0, 1, left, top, 1, bandHeight)
                if (!isUniformLine(colBuf, bandHeight, referenceColor)) break
                left += 2
            }

            var right = width - 1
            while (right > width - 1 - maxHorizontalCrop) {
                readable.getPixels(colBuf, 0, 1, right, top, 1, bandHeight)
                if (!isUniformLine(colBuf, bandHeight, referenceColor)) break
                right -= 2
            }

            val croppedWidth = right - left + 1
            val croppedHeight = bottom - top + 1
            val trimmedAny = left >= 4 || top >= 4 || (width - 1 - right) >= 4 || (height - 1 - bottom) >= 4

            if (!trimmedAny || croppedWidth < 32 || croppedHeight < 32) {
                return input
            }

            result = Bitmap.createBitmap(readable, left, top, croppedWidth, croppedHeight)
            return result
        } finally {
            if (readable !== input && result !== readable && !readable.isRecycled) {
                readable.recycle()
            }
        }
    }

    private fun sampleBorderPixels(bitmap: Bitmap, width: Int, height: Int): IntArray {
        val inset = 2.coerceAtMost(minOf(width, height) / 4)
        val xMid = width / 2
        val yMid = height / 2
        val xMax = (width - 1 - inset).coerceAtLeast(inset)
        val yMax = (height - 1 - inset).coerceAtLeast(inset)
        return intArrayOf(
            bitmap.getPixel(inset, inset),
            bitmap.getPixel(xMax, inset),
            bitmap.getPixel(inset, yMax),
            bitmap.getPixel(xMax, yMax),
            bitmap.getPixel(xMid, inset),
            bitmap.getPixel(xMid, yMax),
            bitmap.getPixel(inset, yMid),
            bitmap.getPixel(xMax, yMid),
        )
    }

    private fun isUniformLine(pixels: IntArray, length: Int, reference: Int): Boolean {
        var i = 0
        var checked = 0
        var mismatches = 0
        while (i < length) {
            checked++
            if (!isCloseColor(pixels[i], reference)) {
                mismatches++
                if (mismatches > (length / 160).coerceAtLeast(1)) return false
            }
            i += 4
        }
        return checked > 0
    }

    private fun isCloseColor(a: Int, b: Int): Boolean {
        return abs(Color.red(a) - Color.red(b)) <= colorTolerance &&
            abs(Color.green(a) - Color.green(b)) <= colorTolerance &&
            abs(Color.blue(a) - Color.blue(b)) <= colorTolerance
    }

    companion object {
        internal fun detectDominantMarginColor(samples: IntArray): Int? {
            if (samples.isEmpty()) return null
            var whiteCount = 0
            var blackCount = 0
            var whiteSample = 0
            var blackSample = 0
            for (px in samples) {
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF
                when {
                    r >= 232 && g >= 232 && b >= 232 -> {
                        whiteCount++
                        whiteSample = px
                    }
                    r <= 24 && g <= 24 && b <= 24 -> {
                        blackCount++
                        blackSample = px
                    }
                }
            }
            val majority = (samples.size + 1) / 2
            return when {
                whiteCount >= majority -> whiteSample
                blackCount >= majority -> blackSample
                else -> null
            }
        }
    }
}
