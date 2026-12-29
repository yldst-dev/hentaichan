package com.hentaichan.app.presentation.viewer

import coil3.transform.Transformation
import com.hentaichan.app.platform.PlatformImageFactory
import kotlin.math.abs

fun createAutoCropTransformation(
    colorTolerance: Int = 18,
    maxCropRatio: Float = 0.15f,
): Transformation = PlatformImageFactory.createAutoCropTransformation(colorTolerance, maxCropRatio)

object AutoCropTransformation {
    fun detectDominantMarginColor(samples: IntArray): Int? {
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

    fun isUniformLine(pixels: IntArray, length: Int, reference: Int, colorTolerance: Int): Boolean {
        var i = 0
        var checked = 0
        var mismatches = 0
        while (i < length) {
            checked++
            if (!isCloseColor(pixels[i], reference, colorTolerance)) {
                mismatches++
                if (mismatches > (length / 160).coerceAtLeast(1)) return false
            }
            i += 4
        }
        return checked > 0
    }

    fun isCloseColor(a: Int, b: Int, colorTolerance: Int): Boolean {
        return abs(((a shr 16) and 0xFF) - ((b shr 16) and 0xFF)) <= colorTolerance &&
            abs(((a shr 8) and 0xFF) - ((b shr 8) and 0xFF)) <= colorTolerance &&
            abs((a and 0xFF) - (b and 0xFF)) <= colorTolerance
    }
}
