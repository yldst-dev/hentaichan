package com.hentaichan.app.platform

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.ui.graphics.ImageBitmap
import androidx.core.graphics.get
import coil3.Image
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Size
import coil3.toBitmap
import coil3.transform.Transformation
import com.hentaichan.app.domain.translation.DetectedBubble
import com.hentaichan.app.domain.translation.LocalTranslationSettings
import com.hentaichan.app.domain.translation.OverlayFontStyle
import com.hentaichan.app.domain.translation.TranslatedBubbleBlock
import com.hentaichan.app.presentation.viewer.AutoCropTransformation
import com.hentaichan.app.presentation.viewer.DisplayRect
import com.hentaichan.app.presentation.viewer.resolveBubbleOverlayLayouts
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

actual class PlatformImage(
    val bitmap: Bitmap,
) {
    actual val width: Int get() = bitmap.width
    actual val height: Int get() = bitmap.height
    actual val isRecycled: Boolean get() = bitmap.isRecycled

    actual fun getPixel(x: Int, y: Int): Int = bitmap.getPixel(x, y)

    actual fun getPixels(
        pixels: IntArray,
        offset: Int,
        stride: Int,
        x: Int,
        y: Int,
        width: Int,
        height: Int,
    ) {
        bitmap.getPixels(pixels, offset, stride, x, y, width, height)
    }

    actual fun scale(targetWidth: Int, targetHeight: Int): PlatformImage {
        val scaled = Bitmap.createScaledBitmap(bitmap, targetWidth.coerceAtLeast(1), targetHeight.coerceAtLeast(1), true)
        return PlatformImage(scaled)
    }

    actual fun crop(left: Int, top: Int, width: Int, height: Int): PlatformImage {
        val safeL = left.coerceIn(0, (bitmap.width - 1).coerceAtLeast(0))
        val safeT = top.coerceIn(0, (bitmap.height - 1).coerceAtLeast(0))
        val safeW = width.coerceIn(1, (bitmap.width - safeL).coerceAtLeast(1))
        val safeH = height.coerceIn(1, (bitmap.height - safeT).coerceAtLeast(1))
        return PlatformImage(Bitmap.createBitmap(bitmap, safeL, safeT, safeW, safeH))
    }

    actual fun toPngBytes(): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }

    actual fun toJpegBytes(quality: Int): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(10, 100), out)
        return out.toByteArray()
    }

    actual fun recycle() {
        if (!bitmap.isRecycled) bitmap.recycle()
    }
}

actual object PlatformImageFactory {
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

    actual fun decodeFile(path: String): PlatformImage? {
        return BitmapFactory.decodeFile(path)?.let(::PlatformImage)
    }

    actual fun fromCoilImage(image: Image): PlatformImage? {
        val raw = runCatching { image.toBitmap() }.getOrNull() ?: return null
        val copy = raw.copy(Bitmap.Config.ARGB_8888, false) ?: return null
        return PlatformImage(copy)
    }

    actual fun fromImageBitmap(imageBitmap: ImageBitmap): PlatformImage? = runCatching {
        val w = imageBitmap.width
        val h = imageBitmap.height
        if (w <= 0 || h <= 0) return@runCatching null
        val pixels = IntArray(w * h)
        imageBitmap.readPixels(pixels)
        PlatformImage(Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888))
    }.getOrNull()

    actual fun createAutoCropTransformation(colorTolerance: Int, maxCropRatio: Float): Transformation {
        return AndroidAutoCropTransformation(colorTolerance, maxCropRatio)
    }

    actual fun buildBubbleContactSheets(
        pageImage: PlatformImage,
        bubbles: List<DetectedBubble>,
    ): List<RenderedContactSheet> {
        val pageBitmap = pageImage.bitmap
        if (bubbles.isEmpty() || pageBitmap.width <= 0 || pageBitmap.height <= 0) return emptyList()
        val chunks = ArrayList<RenderedContactSheet>()
        for (group in bubbles.chunked(MAX_BUBBLES_PER_SHEET)) {
            buildSingleSheet(pageBitmap, group)?.let(chunks::add)
        }
        return chunks
    }

    actual fun renderTranslatedImage(
        source: PlatformImage,
        blocks: List<TranslatedBubbleBlock>,
        settings: LocalTranslationSettings,
    ): PlatformImage {
        val out = source.bitmap.copy(Bitmap.Config.ARGB_8888, true)
        if (blocks.isEmpty()) return PlatformImage(out)
        val canvas = Canvas(out)
        val w = out.width.toFloat()
        val h = out.height.toFloat()
        val densityScale = (min(w, h) / 400f).coerceIn(1f, 4f)
        val resolved = resolveBubbleOverlayLayouts(
            blocks = blocks,
            imageRect = DisplayRect(0f, 0f, w, h),
            minBoxW = 44f * densityScale,
            minBoxH = 26f * densityScale,
            overlapGapPx = 2f * densityScale,
        )

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.2f * densityScale
        }
        val typeface = when (settings.overlayFontStyle) {
            OverlayFontStyle.DEFAULT_SANS -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            OverlayFontStyle.BOLD_COMIC -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            OverlayFontStyle.SERIF -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
            OverlayFontStyle.CLEAN_THIN -> Typeface.create("sans-serif-light", Typeface.NORMAL)
        }
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { this.typeface = typeface }
        val strokePaint = if (settings.overlayStrokeWidth > 0.1f) {
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = typeface
                style = Paint.Style.STROKE
                strokeJoin = Paint.Join.ROUND
                strokeWidth = settings.overlayStrokeWidth * densityScale * 1.8f
            }
        } else {
            null
        }

        val safeOpacity = settings.overlayOpacity.coerceIn(0.65f, 1f)
        for (layout in resolved) {
            val block = layout.block
            val rect = RectF(layout.fillRect.left, layout.fillRect.top, layout.fillRect.right, layout.fillRect.bottom)
            val baseAlpha = Color.alpha(block.backgroundColorArgb)
            val finalAlpha = (baseAlpha * safeOpacity).roundToInt().coerceIn(115, 255)
            fillPaint.color = Color.argb(
                finalAlpha,
                Color.red(block.backgroundColorArgb),
                Color.green(block.backgroundColorArgb),
                Color.blue(block.backgroundColorArgb),
            )
            val useOval = settings.overlayEllipticalMask && !block.isFreeText
            if (useOval) {
                canvas.drawOval(rect, fillPaint)
            } else {
                val corner = if (block.isFreeText) 8f * densityScale else min(rect.width(), rect.height()) * 0.24f
                canvas.drawRoundRect(rect, corner, corner, fillPaint)
            }
            if (block.isFreeText || layout.drawBorder) {
                borderPaint.color = Color.argb(
                    62,
                    Color.red(block.textColorArgb),
                    Color.green(block.textColorArgb),
                    Color.blue(block.textColorArgb),
                )
                if (useOval) {
                    canvas.drawOval(rect, borderPaint)
                } else {
                    val corner = if (block.isFreeText) 8f * densityScale else min(rect.width(), rect.height()) * 0.24f
                    canvas.drawRoundRect(rect, corner, corner, borderPaint)
                }
            }
        }

        val fontScale = settings.overlayFontScale.coerceIn(0.75f, 1.45f)
        for (layout in resolved) {
            val block = layout.block
            val textBox = layout.textRect
            val padX = (textBox.width * 0.12f).coerceAtLeast(4f * densityScale)
            val padY = (textBox.height * 0.10f).coerceAtLeast(3f * densityScale)
            val availW = (textBox.width - padX * 2f).roundToInt().coerceAtLeast(16)
            val availH = (textBox.height - padY * 2f).roundToInt().coerceAtLeast(14)

            textPaint.color = block.textColorArgb
            val bestLayout = fitStaticLayout(
                text = block.translatedText,
                paint = textPaint,
                availW = availW,
                availH = availH,
                minPx = 8f * densityScale * fontScale,
                maxPx = 24f * densityScale * fontScale,
            )
            val dx = textBox.left + (textBox.width - bestLayout.width) * 0.5f
            val dy = textBox.top + (textBox.height - bestLayout.height) * 0.5f
            canvas.save()
            canvas.translate(dx, dy)
            if (strokePaint != null) {
                val luma = Color.red(block.textColorArgb) * 0.3f +
                    Color.green(block.textColorArgb) * 0.59f +
                    Color.blue(block.textColorArgb) * 0.11f
                strokePaint.color = if (luma > 128f) Color.rgb(14, 14, 18) else Color.rgb(250, 250, 252)
                strokePaint.textSize = textPaint.textSize
                val sLayout = StaticLayout.Builder.obtain(block.translatedText, 0, block.translatedText.length, strokePaint, availW)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER)
                    .setLineSpacing(0f, 1.2f)
                    .build()
                sLayout.draw(canvas)
            }
            bestLayout.draw(canvas)
            canvas.restore()
        }
        return PlatformImage(out)
    }

    private fun fitStaticLayout(
        text: String,
        paint: TextPaint,
        availW: Int,
        availH: Int,
        minPx: Float,
        maxPx: Float,
    ): StaticLayout {
        var lo = minPx
        var hi = maxPx
        var best: StaticLayout? = null
        var bestSize = minPx
        repeat(6) {
            val mid = (lo + hi) * 0.5f
            paint.textSize = mid
            val candidate = StaticLayout.Builder.obtain(text, 0, text.length, paint, availW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(0f, 1.2f)
                .build()
            if (candidate.height <= availH) {
                best = candidate
                bestSize = mid
                lo = mid
            } else {
                hi = mid
            }
        }
        paint.textSize = bestSize
        return best ?: StaticLayout.Builder.obtain(text, 0, text.length, paint, availW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.2f)
            .build()
    }

    private data class TileSpec(
        val id: Int,
        val srcRect: Rect,
        val drawW: Int,
        val drawH: Int,
        val tileW: Int,
        val tileH: Int,
    )

    private fun buildSingleSheet(
        pageBitmap: Bitmap,
        bubbles: List<DetectedBubble>,
    ): RenderedContactSheet? {
        val pageW = pageBitmap.width
        val pageH = pageBitmap.height
        val tiles = ArrayList<TileSpec>(bubbles.size)

        for (bubble in bubbles) {
            val rawL = (bubble.balloonLeft ?: bubble.left)
            val rawT = (bubble.balloonTop ?: bubble.top)
            val rawR = (bubble.balloonRight ?: bubble.right)
            val rawB = (bubble.balloonBottom ?: bubble.bottom)
            val padX = ((rawR - rawL) * 0.08f).coerceAtLeast(4f)
            val padY = ((rawB - rawT) * 0.08f).coerceAtLeast(4f)
            val l = (rawL - padX).roundToInt().coerceIn(0, (pageW - 1).coerceAtLeast(0))
            val t = (rawT - padY).roundToInt().coerceIn(0, (pageH - 1).coerceAtLeast(0))
            val r = (rawR + padX).roundToInt().coerceIn(l + 1, pageW)
            val b = (rawB + padY).roundToInt().coerceIn(t + 1, pageH)
            val sw = r - l
            val sh = b - t
            if (sw < 4 || sh < 4) continue

            val longest = max(sw, sh).toFloat()
            val scale = when {
                longest > MAX_TILE_CONTENT_SIDE -> MAX_TILE_CONTENT_SIDE / longest
                longest < 140f -> min(MAX_UPSCALE, 180f / longest)
                else -> 1f
            }
            val drawW = (sw * scale).roundToInt().coerceIn(32, MAX_TILE_CONTENT_SIDE)
            val drawH = (sh * scale).roundToInt().coerceIn(32, MAX_TILE_CONTENT_SIDE)
            val tileW = max(drawW, MIN_TILE_CONTENT_WIDTH)
            val tileH = HEADER_HEIGHT + max(drawH, MIN_TILE_CONTENT_HEIGHT)
            tiles.add(TileSpec(bubble.id, Rect(l, t, r, b), drawW, drawH, tileW, tileH))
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
        if (currentRow.isNotEmpty()) rows.add(currentRow)

        val sheetWidth = rows.maxOf { row ->
            SHEET_PADDING * 2 + row.sumOf { it.tileW } + TILE_GAP * (row.size - 1).coerceAtLeast(0)
        }.coerceIn(200, MAX_SHEET_WIDTH)
        val sheetHeight = SHEET_PADDING * 2 +
            rows.sumOf { row -> row.maxOf { it.tileH } } +
            TILE_GAP * (rows.size - 1).coerceAtLeast(0)

        val sheet = Bitmap.createBitmap(sheetWidth, sheetHeight, Bitmap.Config.ARGB_8888)
        return try {
            val canvas = Canvas(sheet)
            canvas.drawColor(Color.rgb(242, 243, 247))
            val tileBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(24, 24, 28) }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f
                color = Color.rgb(195, 198, 206)
            }
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 18f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
            }
            val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

            var y = SHEET_PADDING
            for (row in rows) {
                val rowH = row.maxOf { it.tileH }
                var x = SHEET_PADDING
                for (tile in row) {
                    val tileRect = RectF(x.toFloat(), y.toFloat(), (x + tile.tileW).toFloat(), (y + tile.tileH).toFloat())
                    canvas.drawRect(tileRect, tileBgPaint)
                    canvas.drawRect(x.toFloat(), y.toFloat(), (x + tile.tileW).toFloat(), (y + HEADER_HEIGHT).toFloat(), headerBgPaint)
                    val fm = labelPaint.fontMetrics
                    val textY = y + HEADER_HEIGHT * 0.5f - (fm.ascent + fm.descent) * 0.5f
                    canvas.drawText("#${tile.id}", x + tile.tileW * 0.5f, textY, labelPaint)

                    val contentTop = y + HEADER_HEIGHT
                    val contentH = tile.tileH - HEADER_HEIGHT
                    val dx = x + (tile.tileW - tile.drawW) / 2
                    val dy = contentTop + (contentH - tile.drawH) / 2
                    canvas.drawBitmap(pageBitmap, tile.srcRect, Rect(dx, dy, dx + tile.drawW, dy + tile.drawH), bitmapPaint)
                    canvas.drawRect(tileRect, borderPaint)
                    x += tile.tileW + TILE_GAP
                }
                y += rowH + TILE_GAP
            }
            val bytes = ByteArrayOutputStream().apply {
                sheet.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, this)
            }.toByteArray()
            RenderedContactSheet(bubbleIds = tiles.map { it.id }, jpegBytes = bytes)
        } finally {
            if (!sheet.isRecycled) sheet.recycle()
        }
    }
}

private class AndroidAutoCropTransformation(
    private val colorTolerance: Int = 18,
    private val maxCropRatio: Float = 0.15f,
) : Transformation() {
    override val cacheKey: String = "auto_crop_v2_${colorTolerance}_$maxCropRatio"

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AndroidAutoCropTransformation) return false
        return colorTolerance == other.colorTolerance && maxCropRatio == other.maxCropRatio
    }

    override fun hashCode(): Int = 31 * colorTolerance + maxCropRatio.hashCode()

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
            val inset = 2.coerceAtMost(minOf(width, height) / 4)
            val xMid = width / 2
            val yMid = height / 2
            val xMax = (width - 1 - inset).coerceAtLeast(inset)
            val yMax = (height - 1 - inset).coerceAtLeast(inset)
            val edgeSamples = intArrayOf(
                readable[inset, inset],
                readable[xMax, inset],
                readable[inset, yMax],
                readable[xMax, yMax],
                readable[xMid, inset],
                readable[xMid, yMax],
                readable[inset, yMid],
                readable[xMax, yMid],
            )
            val ref = AutoCropTransformation.detectDominantMarginColor(edgeSamples) ?: return input
            val maxH = (width * maxCropRatio).toInt()
            val maxV = (height * maxCropRatio).toInt()
            val rowBuf = IntArray(width)
            var top = 0
            while (top < maxV) {
                readable.getPixels(rowBuf, 0, width, 0, top, width, 1)
                if (!AutoCropTransformation.isUniformLine(rowBuf, width, ref, colorTolerance)) break
                top += 2
            }
            var bottom = height - 1
            while (bottom > height - 1 - maxV) {
                readable.getPixels(rowBuf, 0, width, 0, bottom, width, 1)
                if (!AutoCropTransformation.isUniformLine(rowBuf, width, ref, colorTolerance)) break
                bottom -= 2
            }
            val bandHeight = (bottom - top + 1).coerceAtLeast(1)
            val colBuf = IntArray(bandHeight)
            var left = 0
            while (left < maxH) {
                readable.getPixels(colBuf, 0, 1, left, top, 1, bandHeight)
                if (!AutoCropTransformation.isUniformLine(colBuf, bandHeight, ref, colorTolerance)) break
                left += 2
            }
            var right = width - 1
            while (right > width - 1 - maxH) {
                readable.getPixels(colBuf, 0, 1, right, top, 1, bandHeight)
                if (!AutoCropTransformation.isUniformLine(colBuf, bandHeight, ref, colorTolerance)) break
                right -= 2
            }
            val cropW = right - left + 1
            val cropH = bottom - top + 1
            val trimmed = left >= 4 || top >= 4 || (width - 1 - right) >= 4 || (height - 1 - bottom) >= 4
            if (!trimmed || cropW < 32 || cropH < 32) return input
            result = Bitmap.createBitmap(readable, left, top, cropW, cropH)
            return result
        } finally {
            if (readable !== input && result !== readable && !readable.isRecycled) readable.recycle()
        }
    }
}

actual fun ImageRequest.Builder.disableHardwareBitmaps(): ImageRequest.Builder = allowHardware(false)
