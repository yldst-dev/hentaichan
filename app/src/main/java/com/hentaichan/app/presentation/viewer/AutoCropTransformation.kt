package com.hentaichan.app.presentation.viewer

import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.graphics.get
import coil3.size.Size
import coil3.transform.Transformation
import kotlin.math.abs

class AutoCropTransformation(
    private val colorTolerance: Int = 18,
    private val maxCropRatio: Float = 0.15f,
) : Transformation() {

    override val cacheKey: String = "auto_crop_${colorTolerance}_$maxCropRatio"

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
            val referenceColor = readable[0, 0]
            if (!isUniformMarginColor(referenceColor)) return input

            val maxHorizontalCrop = (width * maxCropRatio).toInt()
            val maxVerticalCrop = (height * maxCropRatio).toInt()

            var top = 0
            while (top < maxVerticalCrop && isUniformRow(readable, top, width, referenceColor)) {
                top += 2
            }

            var bottom = height - 1
            while (bottom > height - 1 - maxVerticalCrop && isUniformRow(readable, bottom, width, referenceColor)) {
                bottom -= 2
            }

            var left = 0
            while (left < maxHorizontalCrop && isUniformColumn(readable, left, top, bottom, referenceColor)) {
                left += 2
            }

            var right = width - 1
            while (right > width - 1 - maxHorizontalCrop && isUniformColumn(readable, right, top, bottom, referenceColor)) {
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

    private fun isUniformMarginColor(pixel: Int): Boolean {
        val r = Color.red(pixel)
        val g = Color.green(pixel)
        val b = Color.blue(pixel)
        val isNearWhite = r >= 235 && g >= 235 && b >= 235
        val isNearBlack = r <= 20 && g <= 20 && b <= 20
        return isNearWhite || isNearBlack
    }

    private fun isUniformRow(bitmap: Bitmap, y: Int, width: Int, reference: Int): Boolean {
        var x = 0
        while (x < width) {
            if (!isCloseColor(bitmap[x, y], reference)) return false
            x += 4
        }
        return true
    }

    private fun isUniformColumn(bitmap: Bitmap, x: Int, top: Int, bottom: Int, reference: Int): Boolean {
        var y = top
        while (y <= bottom) {
            if (!isCloseColor(bitmap[x, y], reference)) return false
            y += 4
        }
        return true
    }

    private fun isCloseColor(a: Int, b: Int): Boolean {
        return abs(Color.red(a) - Color.red(b)) <= colorTolerance &&
            abs(Color.green(a) - Color.green(b)) <= colorTolerance &&
            abs(Color.blue(a) - Color.blue(b)) <= colorTolerance
    }
}
