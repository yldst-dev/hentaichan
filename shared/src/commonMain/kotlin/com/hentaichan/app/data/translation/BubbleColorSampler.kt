package com.hentaichan.app.data.translation

import com.hentaichan.app.domain.translation.DetectedBubble
import com.hentaichan.app.platform.PlatformImage
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

data class BubbleColorPalette(
    val backgroundColorArgb: Int,
    val textColorArgb: Int,
)

object BubbleColorSampler {

    private const val DARK_TEXT = 0xFF121216.toInt()
    private const val LIGHT_TEXT = 0xFFF7F7FA.toInt()
    private const val MIN_CONTRAST_RATIO = 4.5

    fun sample(image: PlatformImage, bubble: DetectedBubble): BubbleColorPalette {
        val maxX = (image.width - 1).coerceAtLeast(0)
        val maxY = (image.height - 1).coerceAtLeast(0)
        if (maxX == 0 || maxY == 0) {
            return BubbleColorPalette(0xFFFFFFFF.toInt(), DARK_TEXT)
        }

        val left = (bubble.balloonLeft ?: bubble.left).roundToInt().coerceIn(0, maxX)
        val top = (bubble.balloonTop ?: bubble.top).roundToInt().coerceIn(0, maxY)
        val right = (bubble.balloonRight ?: bubble.right).roundToInt().coerceIn(left, maxX)
        val bottom = (bubble.balloonBottom ?: bubble.bottom).roundToInt().coerceIn(top, maxY)

        val insetX = ((right - left) * 0.12f).roundToInt()
        val insetY = ((bottom - top) * 0.12f).roundToInt()
        val sampleL = (left + insetX).coerceIn(0, maxX)
        val sampleR = (right - insetX).coerceIn(sampleL, maxX)
        val sampleT = (top + insetY).coerceIn(0, maxY)
        val sampleB = (bottom - insetY).coerceIn(sampleT, maxY)

        val rowLen = (sampleR - sampleL + 1).coerceAtLeast(1)
        val colLen = (sampleB - sampleT + 1).coerceAtLeast(1)
        val topRow = IntArray(rowLen)
        val bottomRow = IntArray(rowLen)
        val leftCol = IntArray(colLen)
        val rightCol = IntArray(colLen)

        image.getPixels(topRow, 0, rowLen, sampleL, sampleT, rowLen, 1)
        image.getPixels(bottomRow, 0, rowLen, sampleL, sampleB, rowLen, 1)
        image.getPixels(leftCol, 0, 1, sampleL, sampleT, 1, colLen)
        image.getPixels(rightCol, 0, 1, sampleR, sampleT, 1, colLen)

        val samplesR = IntArray(32)
        val samplesG = IntArray(32)
        val samplesB = IntArray(32)
        var count = 0

        fun collectPixel(px: Int) {
            if (count >= samplesR.size) return
            samplesR[count] = (px shr 16) and 0xFF
            samplesG[count] = (px shr 8) and 0xFF
            samplesB[count] = px and 0xFF
            count++
        }

        val steps = 7
        for (i in 0..steps) {
            val frac = i / steps.toFloat()
            val rx = ((rowLen - 1) * frac).roundToInt().coerceIn(0, rowLen - 1)
            val cy = ((colLen - 1) * frac).roundToInt().coerceIn(0, colLen - 1)
            collectPixel(topRow[rx])
            collectPixel(bottomRow[rx])
            collectPixel(leftCol[cy])
            collectPixel(rightCol[cy])
        }

        if (count == 0) {
            return BubbleColorPalette(0xFFFFFFFF.toInt(), DARK_TEXT)
        }

        val sortedR = samplesR.copyOf(count).apply { sort() }
        val sortedG = samplesG.copyOf(count).apply { sort() }
        val sortedB = samplesB.copyOf(count).apply { sort() }
        val mid = count / 2
        val r = sortedR[mid]
        val g = sortedG[mid]
        val b = sortedB[mid]
        val luminance = (0.299f * r + 0.587f * g + 0.114f * b)

        if (bubble.isFreeText) {
            return if (luminance < 135f) {
                BubbleColorPalette(
                    backgroundColorArgb = 0xD6121216.toInt(),
                    textColorArgb = LIGHT_TEXT,
                )
            } else {
                BubbleColorPalette(
                    backgroundColorArgb = 0xEBF8F8FA.toInt(),
                    textColorArgb = DARK_TEXT,
                )
            }
        }

        var bg = when {
            luminance >= 225f -> rgb(252, 252, 253)
            luminance <= 35f -> rgb(18, 18, 22)
            else -> rgb(r, g, b)
        }
        val contrastDark = contrastRatio(bg, DARK_TEXT)
        val contrastLight = contrastRatio(bg, LIGHT_TEXT)
        val fg = if (contrastDark >= contrastLight) DARK_TEXT else LIGHT_TEXT
        val bestContrast = max(contrastDark, contrastLight)
        if (bestContrast < MIN_CONTRAST_RATIO) {
            bg = if (fg == DARK_TEXT) {
                blendChannel(r, g, b, target = 248, factor = 0.55f)
            } else {
                blendChannel(r, g, b, target = 20, factor = 0.55f)
            }
        }
        return BubbleColorPalette(backgroundColorArgb = bg, textColorArgb = fg)
    }

    private fun rgb(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)

    private fun blendChannel(r: Int, g: Int, b: Int, target: Int, factor: Float): Int {
        val nr = (r + (target - r) * factor).roundToInt().coerceIn(0, 255)
        val ng = (g + (target - g) * factor).roundToInt().coerceIn(0, 255)
        val nb = (b + (target - b) * factor).roundToInt().coerceIn(0, 255)
        return rgb(nr, ng, nb)
    }

    internal fun contrastRatio(argb1: Int, argb2: Int): Double {
        val l1 = relativeLuminance(argb1)
        val l2 = relativeLuminance(argb2)
        val bright = max(l1, l2)
        val dark = min(l1, l2)
        return (bright + 0.05) / (dark + 0.05)
    }

    private fun relativeLuminance(argb: Int): Double {
        val r = linearize(((argb shr 16) and 0xFF) / 255.0)
        val g = linearize(((argb shr 8) and 0xFF) / 255.0)
        val b = linearize((argb and 0xFF) / 255.0)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private fun linearize(channel: Double): Double {
        return if (channel <= 0.03928) channel / 12.92 else ((channel + 0.055) / 1.055).pow(2.4)
    }
}
