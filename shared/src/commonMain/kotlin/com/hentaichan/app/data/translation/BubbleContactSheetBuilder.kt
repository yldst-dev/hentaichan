package com.hentaichan.app.data.translation

import com.hentaichan.app.domain.translation.DetectedBubble
import com.hentaichan.app.platform.PlatformImage
import com.hentaichan.app.platform.PlatformImageFactory

data class BubbleContactSheetChunk(
    val bubbleIds: List<Int>,
    val jpegBytes: ByteArray,
)

object BubbleContactSheetBuilder {
    fun buildChunks(
        pageImage: PlatformImage,
        bubbles: List<DetectedBubble>,
    ): List<BubbleContactSheetChunk> {
        return PlatformImageFactory.buildBubbleContactSheets(pageImage, bubbles)
            .map { BubbleContactSheetChunk(bubbleIds = it.bubbleIds, jpegBytes = it.jpegBytes) }
    }
}
