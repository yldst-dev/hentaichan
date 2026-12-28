package com.hentaichan.app.data.translation

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import com.hentaichan.app.domain.translation.DetectedBubble
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class BubbleContactSheetChunk(
    val bubbleIds: List<Int>,
    val jpegBytes: ByteArray,
)

object BubbleContactSheetBuilder {

    private const val MAX_BUBBLES_PER_SHEET = 12
    private const val MAX_SHEET_WIDTH = 1024
    private const val SHEET_PADDING = 14
    private const val TILE_GAP = 14
    private const val HEADER_HEIGHT = 28
    private const val MIN_TILE_CONTENT_WIDTH = 96
    private const val MIN_TILE_CONTENT_HEIGHT = 72
    private const val MAX_TILE_CONTENT_SIDE = 360
    private const val MAX_UPSCALE = 2.4f
    private const val JPEG_QUALITY = 84

    fun buildChunks(
        pageBitmap: Bitmap,
        bubbles: List<DetectedBubble>,
    ): List<BubbleContactSheetChunk> {
        if (bubbles.isEmpty() || pageBitmap.width <= 0 || pageBitmap.height <= 0) return emptyList()
        val chunks = ArrayList<BubbleContactSheetChunk>()
        for (group in bubbles.chunked(MAX_BUBBLES_PER_SHEET)) {
            val built = buildSingleSheet(pageBitmap, group)
            if (built != null) {
                chunks.add(built)
            }
        }
        return chunks
    }

    private fun buildSingleSheet(
        pageBitmap: Bitmap,
        bubbles: List<DetectedBubble>,
    ): BubbleContactSheetChunk? {
        val tiles = ArrayList<TileSpec>(bubbles.size)
        val pageW = pageBitmap.width
        val pageH = pageBitmap.height

        for (bubble in bubbles) {
            val cropRect = computeSafeBubbleCropRect(bubble, pageW, pageH) ?: continue
            val srcW = cropRect.width()
            val srcH = cropRect.height()
            val scale = computeTileScale(srcW, srcH)
            val drawW = (srcW * scale).roundToInt().coerceIn(32, MAX_TILE_CONTENT_SIDE)
            val drawH = (srcH * scale).roundToInt().coerceIn(32, MAX_TILE_CONTENT_SIDE)
            val tileW = max(drawW, MIN_TILE_CONTENT_WIDTH)
            val tileH = HEADER_HEIGHT + max(drawH, MIN_TILE_CONTENT_HEIGHT)
            tiles.add(
                TileSpec(
                    id = bubble.id,
                    srcRect = cropRect,
                    drawW = drawW,
                    drawH = drawH,
                    tileW = tileW,
                    tileH = tileH,
                ),
            )
        }
        if (tiles.isEmpty()) return null

        val rows = ArrayList<MutableList<TileSpec>>()
        var currentRow = mutableListOf<TileSpec>()
        var currentRowWidth = SHEET_PADDING * 2
        for (tile in tiles) {
            val needed = if (currentRow.isEmpty()) tile.tileW else TILE_GAP + tile.tileW
            if (currentRow.isNotEmpty() && currentRowWidth + needed > MAX_SHEET_WIDTH) {
                rows.add(currentRow)
                currentRow = mutableListOf(tile)
                currentRowWidth = SHEET_PADDING * 2 + tile.tileW
            } else {
                currentRow.add(tile)
                currentRowWidth += needed
            }
        }
        if (currentRow.isNotEmpty()) {
            rows.add(currentRow)
        }

        val sheetWidth = rows.maxOf { row ->
            SHEET_PADDING * 2 + row.sumOf { it.tileW } + TILE_GAP * (row.size - 1).coerceAtLeast(0)
        }.coerceIn(200, MAX_SHEET_WIDTH)
        val sheetHeight = SHEET_PADDING * 2 +
            rows.sumOf { row -> row.maxOf { it.tileH } } +
            TILE_GAP * (rows.size - 1).coerceAtLeast(0)

        val sheetBitmap = Bitmap.createBitmap(sheetWidth, sheetHeight, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(sheetBitmap)
            canvas.drawColor(Color.rgb(242, 243, 246))

            val tileBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.FILL
            }
            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(24, 26, 32)
                style = Paint.Style.FILL
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(160, 165, 175)
                style = Paint.Style.STROKE
                strokeWidth = 1.5f
            }
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 18f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)

            var y = SHEET_PADDING
            for (row in rows) {
                val rowHeight = row.maxOf { it.tileH }
                var x = SHEET_PADDING
                for (tile in row) {
                    val tileRect = RectF(
                        x.toFloat(),
                        y.toFloat(),
                        (x + tile.tileW).toFloat(),
                        (y + tile.tileH).toFloat(),
                    )
                    canvas.drawRect(tileRect, tileBgPaint)
                    canvas.drawRect(
                        tileRect.left,
                        tileRect.top,
                        tileRect.right,
                        tileRect.top + HEADER_HEIGHT,
                        headerPaint,
                    )

                    val label = "#${tile.id}"
                    val baseline = tileRect.top + HEADER_HEIGHT * 0.5f -
                        (textPaint.descent() + textPaint.ascent()) * 0.5f
                    canvas.drawText(label, tileRect.centerX(), baseline, textPaint)

                    val contentAreaH = tile.tileH - HEADER_HEIGHT
                    val dstLeft = x + (tile.tileW - tile.drawW) / 2
                    val dstTop = y + HEADER_HEIGHT + (contentAreaH - tile.drawH) / 2
                    val dstRect = Rect(dstLeft, dstTop, dstLeft + tile.drawW, dstTop + tile.drawH)
                    canvas.drawBitmap(pageBitmap, tile.srcRect, dstRect, bitmapPaint)
                    canvas.drawRect(tileRect, borderPaint)

                    x += tile.tileW + TILE_GAP
                }
                y += rowHeight + TILE_GAP
            }

            val out = ByteArrayOutputStream()
            sheetBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            return BubbleContactSheetChunk(
                bubbleIds = tiles.map { it.id },
                jpegBytes = out.toByteArray(),
            )
        } finally {
            if (!sheetBitmap.isRecycled) {
                sheetBitmap.recycle()
            }
        }
    }

    private fun computeSafeBubbleCropRect(
        bubble: DetectedBubble,
        pageWidth: Int,
        pageHeight: Int,
    ): Rect? {
        val pad = if (bubble.isFreeText) 4 else 6
        val minBoundL = bubble.balloonLeft?.roundToInt()?.coerceIn(0, pageWidth - 1) ?: 0
        val minBoundT = bubble.balloonTop?.roundToInt()?.coerceIn(0, pageHeight - 1) ?: 0
        val maxBoundR = bubble.balloonRight?.roundToInt()?.coerceIn(minBoundL + 1, pageWidth) ?: pageWidth
        val maxBoundB = bubble.balloonBottom?.roundToInt()?.coerceIn(minBoundT + 1, pageHeight) ?: pageHeight

        val l = (bubble.left.roundToInt() - pad).coerceIn(minBoundL, pageWidth - 1)
        val t = (bubble.top.roundToInt() - pad).coerceIn(minBoundT, pageHeight - 1)
        val r = (bubble.right.roundToInt() + pad).coerceIn(l + 1, maxBoundR)
        val b = (bubble.bottom.roundToInt() + pad).coerceIn(t + 1, maxBoundB)
        if (r - l < 4 || b - t < 4) return null
        return Rect(l, t, r, b)
    }

    private fun computeTileScale(srcW: Int, srcH: Int): Float {
        val longest = max(srcW, srcH).toFloat().coerceAtLeast(1f)
        val shortest = min(srcW, srcH).toFloat().coerceAtLeast(1f)
        if (longest > MAX_TILE_CONTENT_SIDE) {
            return MAX_TILE_CONTENT_SIDE / longest
        }
        if (shortest < MIN_TILE_CONTENT_WIDTH) {
            val desired = MIN_TILE_CONTENT_WIDTH / shortest
            val maxByLong = MAX_TILE_CONTENT_SIDE / longest
            return min(desired, min(MAX_UPSCALE, maxByLong)).coerceAtLeast(1f)
        }
        return 1f
    }

    private data class TileSpec(
        val id: Int,
        val srcRect: Rect,
        val drawW: Int,
        val drawH: Int,
        val tileW: Int,
        val tileH: Int,
    )
}
