package com.hentaichan.app.presentation.viewer

import com.hentaichan.app.domain.model.ServerConfig
import com.hentaichan.app.platform.PlatformImage
import kotlin.math.abs

data class ViewportCropRect(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
)

object ViewerShareHelper {
    private const val MIN_CROPPED_SIDE_PX = 64
    private const val SAMPLE_STRIDE = 4

    fun galleryUrl(galleryId: Long): String? {
        if (galleryId <= 0L) return null
        return "${ServerConfig.BASE_URL}/r/$galleryId"
    }

    fun galleryPageUrl(galleryId: Long, pageIndexZeroBased: Int): String? {
        val base = galleryUrl(galleryId) ?: return null
        val pageOneBased = pageIndexZeroBased.coerceAtLeast(0) + 1
        return "$base#$pageOneBased"
    }

    fun trimLetterboxBounds(
        pixels: IntArray,
        width: Int,
        height: Int,
        bgColorArgb: Int,
        tolerance: Int = 2,
    ): ViewportCropRect {
        if (width < MIN_CROPPED_SIDE_PX || height < MIN_CROPPED_SIDE_PX || pixels.size < width * height) {
            return ViewportCropRect(0, 0, width.coerceAtLeast(0), height.coerceAtLeast(0))
        }
        val bgR = (bgColorArgb shr 16) and 0xFF
        val bgG = (bgColorArgb shr 8) and 0xFF
        val bgB = bgColorArgb and 0xFF

        fun matchesBg(argb: Int): Boolean {
            val r = (argb shr 16) and 0xFF
            val g = (argb shr 8) and 0xFF
            val b = argb and 0xFF
            return abs(r - bgR) <= tolerance && abs(g - bgG) <= tolerance && abs(b - bgB) <= tolerance
        }

        fun isBgRow(y: Int): Boolean {
            val rowOffset = y * width
            var x = 0
            while (x < width) {
                if (!matchesBg(pixels[rowOffset + x])) return false
                x += SAMPLE_STRIDE
            }
            return matchesBg(pixels[rowOffset + width - 1])
        }

        fun isBgCol(x: Int, top: Int, bottom: Int): Boolean {
            var y = top
            while (y <= bottom) {
                if (!matchesBg(pixels[y * width + x])) return false
                y += SAMPLE_STRIDE
            }
            return matchesBg(pixels[bottom * width + x])
        }

        var top = 0
        while (top < height - MIN_CROPPED_SIDE_PX && isBgRow(top)) top++

        var bottom = height - 1
        while (bottom - top + 1 > MIN_CROPPED_SIDE_PX && isBgRow(bottom)) bottom--

        var left = 0
        while (left < width - MIN_CROPPED_SIDE_PX && isBgCol(left, top, bottom)) left++

        var right = width - 1
        while (right - left + 1 > MIN_CROPPED_SIDE_PX && isBgCol(right, top, bottom)) right--

        val cropW = right - left + 1
        val cropH = bottom - top + 1
        if (cropW < MIN_CROPPED_SIDE_PX || cropH < MIN_CROPPED_SIDE_PX) {
            return ViewportCropRect(0, 0, width, height)
        }
        return ViewportCropRect(left, top, cropW, cropH)
    }

    fun trimViewerLetterbox(image: PlatformImage, bgColorArgb: Int): PlatformImage {
        val w = image.width
        val h = image.height
        if (w < MIN_CROPPED_SIDE_PX || h < MIN_CROPPED_SIDE_PX) return image
        val pixels = IntArray(w * h)
        image.getPixels(pixels, 0, w, 0, 0, w, h)
        val rect = trimLetterboxBounds(pixels, w, h, bgColorArgb)
        if (rect.left == 0 && rect.top == 0 && rect.width == w && rect.height == h) {
            return image
        }
        return image.crop(rect.left, rect.top, rect.width, rect.height)
    }
}
