package com.hentaichan.app.data.translation

import android.graphics.Bitmap
import android.graphics.Color
import com.hentaichan.app.domain.translation.DetectedBubble
import kotlin.math.roundToInt

data class BubbleColorPalette(
    val backgroundColorArgb: Int,
    val textColorArgb: Int,
)

object BubbleColorSampler {

    fun sample(bitmap: Bitmap, bubble: DetectedBubble): BubbleColorPalette {
        val maxX = (bitmap.width - 1).coerceAtLeast(0)
        val maxY = (bitmap.height - 1).coerceAtLeast(0)
        if (maxX == 0 || maxY == 0) {
            return BubbleColorPalette(0xFFFFFFFF.toInt(), 0xFF141414.toInt())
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

        val samplesR = IntArray(32)
        val samplesG = IntArray(32)
        val samplesB = IntArray(32)
        var count = 0

        fun collect(x: Int, y: Int) {
            if (count >= samplesR.size) return
            val px = bitmap.getPixel(x.coerceIn(0, maxX), y.coerceIn(0, maxY))
            samplesR[count] = Color.red(px)
            samplesG[count] = Color.green(px)
            samplesB[count] = Color.blue(px)
            count++
        }

        val steps = 7
        for (i in 0..steps) {
            val frac = i / steps.toFloat()
            val x = (sampleL + (sampleR - sampleL) * frac).roundToInt()
            val y = (sampleT + (sampleB - sampleT) * frac).roundToInt()
            collect(x, sampleT)
            collect(x, sampleB)
            collect(sampleL, y)
            collect(sampleR, y)
        }

        if (count == 0) {
            return BubbleColorPalette(0xFFFFFFFF.toInt(), 0xFF141414.toInt())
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
                    backgroundColorArgb = 0xCC121216.toInt(),
                    textColorArgb = 0xFFF8F8FA.toInt(),
                )
            } else {
                BubbleColorPalette(
                    backgroundColorArgb = 0xE6FAFAFC.toInt(),
                    textColorArgb = 0xFF141418.toInt(),
                )
            }
        }

        val bg = when {
            luminance >= 225f -> Color.rgb(252, 252, 253)
            luminance <= 35f -> Color.rgb(18, 18, 22)
            else -> Color.rgb(r, g, b)
        }
        val fg = if (luminance >= 140f) 0xFF121216.toInt() else 0xFFF7F7FA.toInt()
        return BubbleColorPalette(backgroundColorArgb = bg, textColorArgb = fg)
    }
}
