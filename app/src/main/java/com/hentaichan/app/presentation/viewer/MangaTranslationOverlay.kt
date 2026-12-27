package com.hentaichan.app.presentation.viewer

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hentaichan.app.domain.translation.TranslatedBubbleBlock
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun MangaTranslationOverlay(
    blocks: List<TranslatedBubbleBlock>,
    imageAspectRatio: Float,
    contentScale: ContentScale,
    modifier: Modifier = Modifier,
) {
    if (blocks.isEmpty()) return
    val textMeasurer = rememberTextMeasurer()
    val safeRatio = imageAspectRatio.coerceIn(0.25f, 4f)
    val baseStyle = remember {
        TextStyle(
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
    }

    Canvas(modifier = modifier) {
        val canvasW = size.width
        val canvasH = size.height
        if (canvasW <= 1f || canvasH <= 1f) return@Canvas

        val (imgLeft, imgTop, imgW, imgH) = computeDisplayedImageRect(
            canvasWidth = canvasW,
            canvasHeight = canvasH,
            imageAspectRatio = safeRatio,
            contentScale = contentScale,
        )

        for (block in blocks) {
            if (block.translatedText.isBlank()) continue
            val rawLeft = imgLeft + block.renderLeft * imgW
            val rawTop = imgTop + block.renderTop * imgH
            val rawRight = imgLeft + block.renderRight * imgW
            val rawBottom = imgTop + block.renderBottom * imgH

            val minBoxW = 44.dp.toPx()
            val minBoxH = 26.dp.toPx()
            val centerX = (rawLeft + rawRight) * 0.5f
            val centerY = (rawTop + rawBottom) * 0.5f
            val boxW = (rawRight - rawLeft).coerceAtLeast(minBoxW).coerceAtMost(imgW)
            val boxH = (rawBottom - rawTop).coerceAtLeast(minBoxH).coerceAtMost(imgH)
            val left = (centerX - boxW * 0.5f).coerceIn(imgLeft, (imgLeft + imgW - boxW).coerceAtLeast(imgLeft))
            val top = (centerY - boxH * 0.5f).coerceIn(imgTop, (imgTop + imgH - boxH).coerceAtLeast(imgTop))

            val corner = if (block.isFreeText) {
                8.dp.toPx()
            } else {
                (min(boxW, boxH) * 0.24f).coerceIn(6.dp.toPx(), 24.dp.toPx())
            }

            val bgColor = Color(block.backgroundColorArgb)
            val textColor = Color(block.textColorArgb)

            drawRoundRect(
                color = bgColor,
                topLeft = Offset(left, top),
                size = Size(boxW, boxH),
                cornerRadius = CornerRadius(corner, corner),
            )

            if (block.isFreeText) {
                drawRoundRect(
                    color = textColor.copy(alpha = 0.22f),
                    topLeft = Offset(left, top),
                    size = Size(boxW, boxH),
                    cornerRadius = CornerRadius(corner, corner),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }

            val padX = (boxW * 0.10f).coerceIn(4.dp.toPx(), 12.dp.toPx())
            val padY = (boxH * 0.08f).coerceIn(3.dp.toPx(), 10.dp.toPx())
            val availW = (boxW - padX * 2f).roundToInt().coerceAtLeast(16)
            val availH = (boxH - padY * 2f).roundToInt().coerceAtLeast(14)

            val layoutResult = measureBestFitText(
                text = block.translatedText,
                availW = availW,
                availH = availH,
                baseStyle = baseStyle.copy(color = textColor),
                measure = { text, style, maxW, maxH ->
                    textMeasurer.measure(
                        text = text,
                        style = style,
                        overflow = TextOverflow.Ellipsis,
                        constraints = Constraints(maxWidth = maxW, maxHeight = maxH),
                    )
                },
            )

            val textX = left + (boxW - layoutResult.size.width) * 0.5f
            val textY = top + (boxH - layoutResult.size.height) * 0.5f
            drawText(
                textLayoutResult = layoutResult,
                topLeft = Offset(textX, textY),
            )
        }
    }
}

private data class DisplayRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
)

private fun computeDisplayedImageRect(
    canvasWidth: Float,
    canvasHeight: Float,
    imageAspectRatio: Float,
    contentScale: ContentScale,
): DisplayRect {
    if (contentScale == ContentScale.FillWidth) {
        val h = (canvasWidth / imageAspectRatio).coerceAtMost(canvasHeight)
        return DisplayRect(
            left = 0f,
            top = (canvasHeight - h) * 0.5f,
            width = canvasWidth,
            height = h,
        )
    }
    val containerRatio = canvasWidth / canvasHeight
    return if (imageAspectRatio > containerRatio) {
        val w = canvasWidth
        val h = w / imageAspectRatio
        DisplayRect(left = 0f, top = (canvasHeight - h) * 0.5f, width = w, height = h)
    } else {
        val h = canvasHeight
        val w = h * imageAspectRatio
        DisplayRect(left = (canvasWidth - w) * 0.5f, top = 0f, width = w, height = h)
    }
}

private inline fun measureBestFitText(
    text: String,
    availW: Int,
    availH: Int,
    baseStyle: TextStyle,
    measure: (String, TextStyle, Int, Int) -> TextLayoutResult,
): TextLayoutResult {
    var lo = 7.5f
    var hi = 24f
    var best: TextLayoutResult? = null

    repeat(6) {
        val mid = (lo + hi) * 0.5f
        val style = baseStyle.copy(
            fontSize = mid.sp,
            lineHeight = (mid * 1.24f).sp,
        )
        val result = measure(text, style, availW, availH)
        val fits = !result.hasVisualOverflow &&
            result.size.width <= availW &&
            result.size.height <= availH
        if (fits) {
            best = result
            lo = mid
        } else {
            hi = mid
        }
    }

    return best ?: measure(
        text,
        baseStyle.copy(fontSize = 7.5f.sp, lineHeight = 9.5f.sp),
        availW,
        availH,
    )
}
