package com.hentaichan.app.platform

import androidx.compose.ui.graphics.ImageBitmap
import coil3.Image
import coil3.request.ImageRequest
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
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.FontMetrics
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import org.jetbrains.skia.Image as SkiaImage

actual class PlatformImage(
    internal val bufferedImage: BufferedImage,
) {
    private var recycledFlag = false

    actual val width: Int get() = bufferedImage.width
    actual val height: Int get() = bufferedImage.height
    actual val isRecycled: Boolean get() = recycledFlag

    actual fun getPixel(x: Int, y: Int): Int = bufferedImage.getRGB(x, y)

    actual fun getPixels(
        pixels: IntArray,
        offset: Int,
        stride: Int,
        x: Int,
        y: Int,
        width: Int,
        height: Int,
    ) {
        bufferedImage.getRGB(x, y, width, height, pixels, offset, stride)
    }

    actual fun scale(targetWidth: Int, targetHeight: Int): PlatformImage {
        val w = targetWidth.coerceAtLeast(1)
        val h = targetHeight.coerceAtLeast(1)
        val out = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
        val g = out.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
            g.drawImage(bufferedImage, 0, 0, w, h, null)
        } finally {
            g.dispose()
        }
        return PlatformImage(out)
    }

    actual fun crop(left: Int, top: Int, width: Int, height: Int): PlatformImage {
        val safeL = left.coerceIn(0, (this.width - 1).coerceAtLeast(0))
        val safeT = top.coerceIn(0, (this.height - 1).coerceAtLeast(0))
        val safeW = width.coerceIn(1, (this.width - safeL).coerceAtLeast(1))
        val safeH = height.coerceIn(1, (this.height - safeT).coerceAtLeast(1))
        val out = BufferedImage(safeW, safeH, BufferedImage.TYPE_INT_ARGB)
        val g = out.createGraphics()
        try {
            g.drawImage(bufferedImage, 0, 0, safeW, safeH, safeL, safeT, safeL + safeW, safeT + safeH, null)
        } finally {
            g.dispose()
        }
        return PlatformImage(out)
    }

    actual fun toPngBytes(): ByteArray {
        val out = ByteArrayOutputStream()
        ImageIO.write(bufferedImage, "png", out)
        return out.toByteArray()
    }

    actual fun toJpegBytes(quality: Int): ByteArray {
        val rgb = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val g = rgb.createGraphics()
        try {
            g.color = Color.WHITE
            g.fillRect(0, 0, width, height)
            g.drawImage(bufferedImage, 0, 0, null)
        } finally {
            g.dispose()
        }
        val out = ByteArrayOutputStream()
        val writers = ImageIO.getImageWritersByFormatName("jpeg")
        if (writers.hasNext()) {
            val writer = writers.next()
            try {
                val param = writer.defaultWriteParam
                if (param.canWriteCompressed()) {
                    param.compressionMode = ImageWriteParam.MODE_EXPLICIT
                    param.compressionQuality = (quality.coerceIn(10, 100) / 100f)
                }
                ImageIO.createImageOutputStream(out).use { ios ->
                    writer.output = ios
                    writer.write(null, IIOImage(rgb, null, null), param)
                }
            } finally {
                writer.dispose()
            }
        } else {
            ImageIO.write(rgb, "jpg", out)
        }
        return out.toByteArray()
    }

    actual fun recycle() {
        recycledFlag = true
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

    actual fun decodeFile(path: String): PlatformImage? = runCatching {
        val file = File(path)
        if (!file.exists()) return@runCatching null
        val bytes = file.readBytes()
        val skiaImage = SkiaImage.makeFromEncoded(bytes)
        try {
            val bitmap = Bitmap()
            bitmap.allocN32Pixels(skiaImage.width, skiaImage.height, false)
            skiaImage.readPixels(bitmap)
            try {
                skiaBitmapToBufferedImage(bitmap)?.let(::PlatformImage)
            } finally {
                bitmap.close()
            }
        } finally {
            skiaImage.close()
        }
    }.getOrNull()

    actual fun fromCoilImage(image: Image): PlatformImage? = runCatching {
        val skiaBitmap = image.toBitmap()
        skiaBitmapToBufferedImage(skiaBitmap)?.let(::PlatformImage)
    }.getOrNull()

    actual fun fromImageBitmap(imageBitmap: ImageBitmap): PlatformImage? = runCatching {
        val w = imageBitmap.width
        val h = imageBitmap.height
        if (w <= 0 || h <= 0) return@runCatching null
        val pixels = IntArray(w * h)
        imageBitmap.readPixels(pixels)
        val out = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
        out.setRGB(0, 0, w, h, pixels, 0, w)
        PlatformImage(out)
    }.getOrNull()

    actual fun createAutoCropTransformation(colorTolerance: Int, maxCropRatio: Float): Transformation {
        return DesktopAutoCropTransformation(colorTolerance, maxCropRatio)
    }

    actual fun buildBubbleContactSheets(
        pageImage: PlatformImage,
        bubbles: List<DetectedBubble>,
    ): List<RenderedContactSheet> {
        if (bubbles.isEmpty() || pageImage.width <= 0 || pageImage.height <= 0) return emptyList()
        val chunks = ArrayList<RenderedContactSheet>()
        for (group in bubbles.chunked(MAX_BUBBLES_PER_SHEET)) {
            buildSingleSheet(pageImage.bufferedImage, group)?.let(chunks::add)
        }
        return chunks
    }

    actual fun renderTranslatedImage(
        source: PlatformImage,
        blocks: List<TranslatedBubbleBlock>,
        settings: LocalTranslationSettings,
    ): PlatformImage {
        val w = source.width
        val h = source.height
        val out = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
        val g = out.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            g.drawImage(source.bufferedImage, 0, 0, null)
            if (blocks.isEmpty()) return PlatformImage(out)

            val wf = w.toFloat()
            val hf = h.toFloat()
            val densityScale = (min(wf, hf) / 400f).coerceIn(1f, 4f)
            val resolved = resolveBubbleOverlayLayouts(
                blocks = blocks,
                imageRect = DisplayRect(0f, 0f, wf, hf),
                minBoxW = 44f * densityScale,
                minBoxH = 26f * densityScale,
                overlapGapPx = 2f * densityScale,
            )

            val safeOpacity = settings.overlayOpacity.coerceIn(0.65f, 1f)
            for (layout in resolved) {
                val block = layout.block
                val r = layout.fillRect
                val rw = r.width.coerceAtLeast(1f)
                val rh = r.height.coerceAtLeast(1f)
                val baseAlpha = (block.backgroundColorArgb ushr 24) and 0xFF
                val finalAlpha = (baseAlpha * safeOpacity).roundToInt().coerceIn(115, 255)
                val bg = Color(
                    (block.backgroundColorArgb shr 16) and 0xFF,
                    (block.backgroundColorArgb shr 8) and 0xFF,
                    block.backgroundColorArgb and 0xFF,
                    finalAlpha,
                )
                val useOval = settings.overlayEllipticalMask && !block.isFreeText
                val shape = if (useOval) {
                    Ellipse2D.Float(r.left, r.top, rw, rh)
                } else {
                    val corner = if (block.isFreeText) 8f * densityScale else min(rw, rh) * 0.24f
                    RoundRectangle2D.Float(r.left, r.top, rw, rh, corner * 2f, corner * 2f)
                }
                g.color = bg
                g.fill(shape)
                if (block.isFreeText || layout.drawBorder) {
                    g.color = Color(
                        (block.textColorArgb shr 16) and 0xFF,
                        (block.textColorArgb shr 8) and 0xFF,
                        block.textColorArgb and 0xFF,
                        62,
                    )
                    g.stroke = BasicStroke(1.2f * densityScale)
                    g.draw(shape)
                }
            }

            val fontScale = settings.overlayFontScale.coerceIn(0.75f, 1.45f)
            val fontFamily = when (settings.overlayFontStyle) {
                OverlayFontStyle.SERIF -> Font.SERIF
                else -> Font.SANS_SERIF
            }
            val fontStyle = when (settings.overlayFontStyle) {
                OverlayFontStyle.CLEAN_THIN -> Font.PLAIN
                else -> Font.BOLD
            }
            for (layout in resolved) {
                val block = layout.block
                val textBox = layout.textRect
                val padX = (textBox.width * 0.12f).coerceAtLeast(4f * densityScale)
                val padY = (textBox.height * 0.10f).coerceAtLeast(3f * densityScale)
                val availW = (textBox.width - padX * 2f).roundToInt().coerceAtLeast(16)
                val availH = (textBox.height - padY * 2f).roundToInt().coerceAtLeast(14)

                val minPx = 8f * densityScale * fontScale
                val maxPx = 24f * densityScale * fontScale
                val (bestFont, wrappedLines, lineHeight) = fitWrappedText(
                    g = g,
                    text = block.translatedText,
                    fontFamily = fontFamily,
                    fontStyle = fontStyle,
                    availW = availW,
                    availH = availH,
                    minPx = minPx,
                    maxPx = maxPx,
                )
                g.font = bestFont
                val fm = g.fontMetrics
                val totalH = wrappedLines.size * lineHeight
                var baselineY = textBox.top + (textBox.height - totalH) * 0.5f + fm.ascent

                val textColor = Color(
                    (block.textColorArgb shr 16) and 0xFF,
                    (block.textColorArgb shr 8) and 0xFF,
                    block.textColorArgb and 0xFF,
                    (block.textColorArgb ushr 24) and 0xFF,
                )
                val strokePx = if (settings.overlayStrokeWidth > 0.1f) {
                    (settings.overlayStrokeWidth * densityScale).roundToInt().coerceIn(1, 5)
                } else {
                    0
                }
                val luma = textColor.red * 0.3f + textColor.green * 0.59f + textColor.blue * 0.11f
                val outlineColor = if (luma > 128f) Color(14, 14, 18) else Color(250, 250, 252)

                for (line in wrappedLines) {
                    val lineW = fm.stringWidth(line)
                    val x = textBox.left + (textBox.width - lineW) * 0.5f
                    if (strokePx > 0) {
                        g.color = outlineColor
                        for (ox in -strokePx..strokePx) {
                            for (oy in -strokePx..strokePx) {
                                if (ox != 0 || oy != 0) {
                                    g.drawString(line, x + ox, baselineY + oy)
                                }
                            }
                        }
                    }
                    g.color = textColor
                    g.drawString(line, x, baselineY)
                    baselineY += lineHeight
                }
            }
        } finally {
            g.dispose()
        }
        return PlatformImage(out)
    }

    private fun fitWrappedText(
        g: Graphics2D,
        text: String,
        fontFamily: String,
        fontStyle: Int,
        availW: Int,
        availH: Int,
        minPx: Float,
        maxPx: Float,
    ): Triple<Font, List<String>, Int> {
        var lo = minPx
        var hi = maxPx
        var bestSize = minPx
        var bestLines = listOf(text)
        var bestLineH = 14
        repeat(6) {
            val mid = (lo + hi) * 0.5f
            val font = Font(fontFamily, fontStyle, mid.roundToInt().coerceAtLeast(8))
            val fm = g.getFontMetrics(font)
            val lines = wrapLines(text, fm, availW)
            val lh = (fm.height * 1.15f).roundToInt().coerceAtLeast(10)
            if (lines.size * lh <= availH) {
                bestSize = mid
                bestLines = lines
                bestLineH = lh
                lo = mid
            } else {
                hi = mid
            }
        }
        val finalFont = Font(fontFamily, fontStyle, bestSize.roundToInt().coerceAtLeast(8))
        return Triple(finalFont, bestLines, bestLineH)
    }

    private fun wrapLines(text: String, fm: FontMetrics, maxWidth: Int): List<String> {
        val result = ArrayList<String>()
        for (paragraph in text.split('\n')) {
            if (paragraph.isEmpty()) {
                result.add("")
                continue
            }
            val current = StringBuilder()
            for (ch in paragraph) {
                val candidate = current.toString() + ch
                if (current.isNotEmpty() && fm.stringWidth(candidate) > maxWidth) {
                    result.add(current.toString().trimEnd())
                    current.setLength(0)
                    if (ch != ' ') current.append(ch)
                } else {
                    current.append(ch)
                }
            }
            if (current.isNotEmpty()) result.add(current.toString())
        }
        return if (result.isEmpty()) listOf(text) else result
    }

    private data class TileSpec(
        val id: Int,
        val sx: Int,
        val sy: Int,
        val sw: Int,
        val sh: Int,
        val drawW: Int,
        val drawH: Int,
        val tileW: Int,
        val tileH: Int,
    )

    private fun buildSingleSheet(
        pageBitmap: BufferedImage,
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
            tiles.add(TileSpec(bubble.id, l, t, sw, sh, drawW, drawH, tileW, tileH))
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

        val sheet = BufferedImage(sheetWidth, sheetHeight, BufferedImage.TYPE_INT_RGB)
        val g = sheet.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            g.color = Color(242, 243, 247)
            g.fillRect(0, 0, sheetWidth, sheetHeight)
            val headerFont = Font(Font.SANS_SERIF, Font.BOLD, 16)
            g.font = headerFont
            val fm = g.fontMetrics

            var y = SHEET_PADDING
            for (row in rows) {
                val rowH = row.maxOf { it.tileH }
                var x = SHEET_PADDING
                for (tile in row) {
                    g.color = Color.WHITE
                    g.fillRect(x, y, tile.tileW, tile.tileH)
                    g.color = Color(24, 24, 28)
                    g.fillRect(x, y, tile.tileW, HEADER_HEIGHT)
                    g.color = Color.WHITE
                    val label = "#${tile.id}"
                    val lx = x + (tile.tileW - fm.stringWidth(label)) / 2
                    val ly = y + (HEADER_HEIGHT - fm.height) / 2 + fm.ascent
                    g.drawString(label, lx, ly)

                    val contentTop = y + HEADER_HEIGHT
                    val contentH = tile.tileH - HEADER_HEIGHT
                    val dx = x + (tile.tileW - tile.drawW) / 2
                    val dy = contentTop + (contentH - tile.drawH) / 2
                    g.drawImage(
                        pageBitmap,
                        dx,
                        dy,
                        dx + tile.drawW,
                        dy + tile.drawH,
                        tile.sx,
                        tile.sy,
                        tile.sx + tile.sw,
                        tile.sy + tile.sh,
                        null,
                    )
                    g.color = Color(195, 198, 206)
                    g.stroke = BasicStroke(1.5f)
                    g.drawRect(x, y, tile.tileW, tile.tileH)
                    x += tile.tileW + TILE_GAP
                }
                y += rowH + TILE_GAP
            }
        } finally {
            g.dispose()
        }
        val bytes = PlatformImage(sheet).toJpegBytes(84)
        return RenderedContactSheet(bubbleIds = tiles.map { it.id }, jpegBytes = bytes)
    }
}

private class DesktopAutoCropTransformation(
    private val colorTolerance: Int = 18,
    private val maxCropRatio: Float = 0.15f,
) : Transformation() {
    override val cacheKey: String = "desktop_auto_crop_v2_${colorTolerance}_$maxCropRatio"

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DesktopAutoCropTransformation) return false
        return colorTolerance == other.colorTolerance && maxCropRatio == other.maxCropRatio
    }

    override fun hashCode(): Int = 31 * colorTolerance + maxCropRatio.hashCode()

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val w = input.width
        val h = input.height
        if (w < 64 || h < 64) return input
        val info = ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL)
        val rawBytes = input.readPixels(info, w * 4, 0, 0) ?: return input
        val pixels = bgraBytesToArgb(rawBytes, w, h)

        val inset = 2.coerceAtMost(minOf(w, h) / 4)
        val xMid = w / 2
        val yMid = h / 2
        val xMax = (w - 1 - inset).coerceAtLeast(inset)
        val yMax = (h - 1 - inset).coerceAtLeast(inset)
        val edgeSamples = intArrayOf(
            pixels[inset * w + inset],
            pixels[inset * w + xMax],
            pixels[yMax * w + inset],
            pixels[yMax * w + xMax],
            pixels[inset * w + xMid],
            pixels[yMax * w + xMid],
            pixels[yMid * w + inset],
            pixels[yMid * w + xMax],
        )
        val refColor = AutoCropTransformation.detectDominantMarginColor(edgeSamples) ?: return input

        val maxH = (w * maxCropRatio).toInt()
        val maxV = (h * maxCropRatio).toInt()
        val rowBuf = IntArray(w)

        var top = 0
        while (top < maxV) {
            System.arraycopy(pixels, top * w, rowBuf, 0, w)
            if (!AutoCropTransformation.isUniformLine(rowBuf, w, refColor, colorTolerance)) break
            top += 2
        }
        var bottom = h - 1
        while (bottom > h - 1 - maxV) {
            System.arraycopy(pixels, bottom * w, rowBuf, 0, w)
            if (!AutoCropTransformation.isUniformLine(rowBuf, w, refColor, colorTolerance)) break
            bottom -= 2
        }
        val bandH = (bottom - top + 1).coerceAtLeast(1)
        val colBuf = IntArray(bandH)
        var left = 0
        while (left < maxH) {
            for (r in 0 until bandH) colBuf[r] = pixels[(top + r) * w + left]
            if (!AutoCropTransformation.isUniformLine(colBuf, bandH, refColor, colorTolerance)) break
            left += 2
        }
        var right = w - 1
        while (right > w - 1 - maxH) {
            for (r in 0 until bandH) colBuf[r] = pixels[(top + r) * w + right]
            if (!AutoCropTransformation.isUniformLine(colBuf, bandH, refColor, colorTolerance)) break
            right -= 2
        }

        val cropW = right - left + 1
        val cropH = bottom - top + 1
        val trimmedAny = left >= 4 || top >= 4 || (w - 1 - right) >= 4 || (h - 1 - bottom) >= 4
        if (!trimmedAny || cropW < 32 || cropH < 32) return input

        val croppedBytes = ByteArray(cropW * cropH * 4)
        for (row in 0 until cropH) {
            val srcOffset = ((top + row) * w + left) * 4
            val dstOffset = row * cropW * 4
            System.arraycopy(rawBytes, srcOffset, croppedBytes, dstOffset, cropW * 4)
        }
        val out = Bitmap()
        val outInfo = ImageInfo(cropW, cropH, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL)
        out.allocPixels(outInfo)
        out.installPixels(outInfo, croppedBytes, cropW * 4)
        return out
    }
}

private fun skiaBitmapToBufferedImage(bitmap: Bitmap): BufferedImage? {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return null
    val info = ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL)
    val bytes = bitmap.readPixels(info, w * 4, 0, 0) ?: return null
    val argb = bgraBytesToArgb(bytes, w, h)
    val img = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
    img.setRGB(0, 0, w, h, argb, 0, w)
    return img
}

private fun bgraBytesToArgb(bytes: ByteArray, w: Int, h: Int): IntArray {
    val count = w * h
    val out = IntArray(count)
    var bi = 0
    for (i in 0 until count) {
        val b = bytes[bi].toInt() and 0xFF
        val g = bytes[bi + 1].toInt() and 0xFF
        val r = bytes[bi + 2].toInt() and 0xFF
        val a = bytes[bi + 3].toInt() and 0xFF
        out[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
        bi += 4
    }
    return out
}

actual fun ImageRequest.Builder.disableHardwareBitmaps(): ImageRequest.Builder = this
