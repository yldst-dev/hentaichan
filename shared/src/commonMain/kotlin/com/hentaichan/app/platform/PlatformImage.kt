package com.hentaichan.app.platform

import androidx.compose.ui.graphics.ImageBitmap
import coil3.Image
import coil3.transform.Transformation
import com.hentaichan.app.domain.translation.DetectedBubble
import com.hentaichan.app.domain.translation.LocalTranslationSettings
import com.hentaichan.app.domain.translation.TranslatedBubbleBlock

expect class PlatformImage {
    val width: Int
    val height: Int
    val isRecycled: Boolean
    fun getPixel(x: Int, y: Int): Int
    fun getPixels(pixels: IntArray, offset: Int, stride: Int, x: Int, y: Int, width: Int, height: Int)
    fun scale(targetWidth: Int, targetHeight: Int): PlatformImage
    fun crop(left: Int, top: Int, width: Int, height: Int): PlatformImage
    fun toPngBytes(): ByteArray
    fun toJpegBytes(quality: Int): ByteArray
    fun recycle()
}

data class RenderedContactSheet(
    val bubbleIds: List<Int>,
    val jpegBytes: ByteArray,
)

expect object PlatformImageFactory {
    fun decodeFile(path: String): PlatformImage?
    fun fromCoilImage(image: Image): PlatformImage?
    fun fromImageBitmap(imageBitmap: ImageBitmap): PlatformImage?
    fun createAutoCropTransformation(colorTolerance: Int = 18, maxCropRatio: Float = 0.15f): Transformation
    fun buildBubbleContactSheets(
        pageImage: PlatformImage,
        bubbles: List<DetectedBubble>,
    ): List<RenderedContactSheet>
    fun renderTranslatedImage(
        source: PlatformImage,
        blocks: List<TranslatedBubbleBlock>,
        settings: LocalTranslationSettings,
    ): PlatformImage
}

expect fun coil3.request.ImageRequest.Builder.disableHardwareBitmaps(): coil3.request.ImageRequest.Builder
