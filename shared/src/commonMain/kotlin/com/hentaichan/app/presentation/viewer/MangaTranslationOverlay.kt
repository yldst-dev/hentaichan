package com.hentaichan.app.presentation.viewer

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hentaichan.app.domain.translation.OverlayFontStyle
import com.hentaichan.app.domain.translation.TranslatedBubbleBlock
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun MangaTranslationOverlay(
    blocks: List<TranslatedBubbleBlock>,
    imageAspectRatio: Float,
    contentScale: ContentScale,
    modifier: Modifier = Modifier,
    fontStyle: OverlayFontStyle = OverlayFontStyle.DEFAULT_SANS,
    fontScale: Float = 1.0f,
    strokeWidthDp: Float = 0f,
    opacity: Float = 0.96f,
    ellipticalMask: Boolean = true,
) {
    if (blocks.isEmpty()) return
    val textMeasurer = rememberTextMeasurer(cacheSize = 96)
    val safeRatio = imageAspectRatio.coerceIn(0.25f, 4f)
    val safeScale = fontScale.coerceIn(0.75f, 1.45f)
    val safeOpacity = opacity.coerceIn(0.65f, 1f)
    val baseStyle = remember(fontStyle) {
        val (family, weight) = when (fontStyle) {
            OverlayFontStyle.DEFAULT_SANS -> FontFamily.SansSerif to FontWeight.SemiBold
            OverlayFontStyle.BOLD_COMIC -> FontFamily.SansSerif to FontWeight.ExtraBold
            OverlayFontStyle.SERIF -> FontFamily.Serif to FontWeight.SemiBold
            OverlayFontStyle.CLEAN_THIN -> FontFamily.SansSerif to FontWeight.Normal
        }
        TextStyle(
            fontFamily = family,
            fontWeight = weight,
            textAlign = TextAlign.Center,
        )
    }

    Spacer(
        modifier = modifier.drawWithCache {
            val canvasW = size.width
            val canvasH = size.height
            if (canvasW <= 1f || canvasH <= 1f) {
                return@drawWithCache onDrawBehind {}
            }

            val imageRect = computeDisplayedImageRect(
                canvasWidth = canvasW,
                canvasHeight = canvasH,
                imageAspectRatio = safeRatio,
                contentScale = contentScale,
            )

            val minBoxW = 44.dp.toPx()
            val minBoxH = 26.dp.toPx()
            val overlapGapPx = 2.dp.toPx()
            val freeCorner = 8.dp.toPx()
            val minCorner = 6.dp.toPx()
            val maxCorner = 24.dp.toPx()
            val strokeWidthPx = 1.dp.toPx()
            val textStrokePx = strokeWidthDp.coerceIn(0f, 3f).dp.toPx()
            val minPadX = 4.dp.toPx()
            val maxPadX = 12.dp.toPx()
            val minPadY = 3.dp.toPx()
            val maxPadY = 10.dp.toPx()

            val resolved = resolveBubbleOverlayLayouts(
                blocks = blocks,
                imageRect = imageRect,
                minBoxW = minBoxW,
                minBoxH = minBoxH,
                overlapGapPx = overlapGapPx,
            )

            val prepared = ArrayList<PreparedBubbleDraw>(resolved.size)
            for (layout in resolved) {
                val block = layout.block
                val fill = layout.fillRect
                val textBox = layout.textRect

                val corner = if (block.isFreeText) {
                    freeCorner
                } else {
                    (min(fill.width, fill.height) * 0.24f).coerceIn(minCorner, maxCorner)
                }

                val rawBg = Color(block.backgroundColorArgb)
                val bgColor = rawBg.copy(alpha = (rawBg.alpha * safeOpacity).coerceIn(0.45f, 1f))
                val textColor = Color(block.textColorArgb)
                val useOval = ellipticalMask && !block.isFreeText
                val padFactorX = if (useOval) 0.14f else 0.10f
                val padFactorY = if (useOval) 0.11f else 0.08f
                val padX = (textBox.width * padFactorX).coerceIn(minPadX, maxPadX)
                val padY = (textBox.height * padFactorY).coerceIn(minPadY, maxPadY)
                val availW = (textBox.width - padX * 2f).roundToInt().coerceAtLeast(16)
                val availH = (textBox.height - padY * 2f).roundToInt().coerceAtLeast(14)

                val layoutResult = measureBestFitText(
                    text = block.translatedText,
                    availW = availW,
                    availH = availH,
                    baseStyle = baseStyle.copy(color = textColor),
                    fontScale = safeScale,
                    measure = { text, style, maxW, maxH ->
                        textMeasurer.measure(
                            text = text,
                            style = style,
                            overflow = TextOverflow.Ellipsis,
                            constraints = Constraints(maxWidth = maxW, maxHeight = maxH),
                        )
                    },
                )
                val strokeLayoutResult = if (textStrokePx > 0.5f) {
                    val strokeColor = if (textColor.red * 0.3f + textColor.green * 0.59f + textColor.blue * 0.11f > 0.5f) {
                        Color(0xFF0E0E12)
                    } else {
                        Color(0xFFFAFAFC)
                    }
                    textMeasurer.measure(
                        text = block.translatedText,
                        style = layoutResult.layoutInput.style.copy(
                            color = strokeColor,
                            drawStyle = Stroke(width = textStrokePx * 2f, join = StrokeJoin.Round),
                        ),
                        overflow = TextOverflow.Ellipsis,
                        constraints = Constraints(maxWidth = availW, maxHeight = availH),
                    )
                } else {
                    null
                }

                val textX = textBox.left + (textBox.width - layoutResult.size.width) * 0.5f
                val textY = textBox.top + (textBox.height - layoutResult.size.height) * 0.5f
                prepared.add(
                    PreparedBubbleDraw(
                        topLeft = Offset(fill.left, fill.top),
                        boxSize = Size(fill.width, fill.height),
                        cornerRadius = CornerRadius(corner, corner),
                        useOval = useOval,
                        bgColor = bgColor,
                        strokeColor = if (block.isFreeText || layout.drawBorder) {
                            textColor.copy(alpha = 0.24f)
                        } else {
                            null
                        },
                        strokeWidth = strokeWidthPx,
                        textLayout = layoutResult,
                        strokeTextLayout = strokeLayoutResult,
                        textTopLeft = Offset(textX, textY),
                    ),
                )
            }

            onDrawBehind {
                for (item in prepared) {
                    if (item.useOval) {
                        val haloPad = 2.dp.toPx()
                        drawOval(
                            color = item.bgColor.copy(alpha = (item.bgColor.alpha * 0.45f).coerceIn(0.15f, 0.6f)),
                            topLeft = Offset(item.topLeft.x - haloPad, item.topLeft.y - haloPad),
                            size = Size(item.boxSize.width + haloPad * 2f, item.boxSize.height + haloPad * 2f),
                        )
                        drawOval(
                            color = item.bgColor,
                            topLeft = item.topLeft,
                            size = item.boxSize,
                        )
                        if (item.strokeColor != null) {
                            drawOval(
                                color = item.strokeColor,
                                topLeft = item.topLeft,
                                size = item.boxSize,
                                style = Stroke(width = item.strokeWidth),
                            )
                        }
                    } else {
                        drawRoundRect(
                            color = item.bgColor,
                            topLeft = item.topLeft,
                            size = item.boxSize,
                            cornerRadius = item.cornerRadius,
                        )
                        if (item.strokeColor != null) {
                            drawRoundRect(
                                color = item.strokeColor,
                                topLeft = item.topLeft,
                                size = item.boxSize,
                                cornerRadius = item.cornerRadius,
                                style = Stroke(width = item.strokeWidth),
                            )
                        }
                    }
                }
                for (item in prepared) {
                    item.strokeTextLayout?.let { strokeLayout ->
                        drawText(
                            textLayoutResult = strokeLayout,
                            topLeft = item.textTopLeft,
                        )
                    }
                    drawText(
                        textLayoutResult = item.textLayout,
                        topLeft = item.textTopLeft,
                    )
                }
            }
        },
    )
}

fun hitTestTranslationBubble(
    tapOffset: Offset,
    canvasWidth: Float,
    canvasHeight: Float,
    imageAspectRatio: Float,
    contentScale: ContentScale,
    blocks: List<TranslatedBubbleBlock>,
    density: Density,
): TranslatedBubbleBlock? {
    if (blocks.isEmpty() || canvasWidth <= 1f || canvasHeight <= 1f) return null
    val imageRect = computeDisplayedImageRect(
        canvasWidth = canvasWidth,
        canvasHeight = canvasHeight,
        imageAspectRatio = imageAspectRatio.coerceIn(0.25f, 4f),
        contentScale = contentScale,
    )
    val resolved = with(density) {
        resolveBubbleOverlayLayouts(
            blocks = blocks,
            imageRect = imageRect,
            minBoxW = 44.dp.toPx(),
            minBoxH = 26.dp.toPx(),
            overlapGapPx = 2.dp.toPx(),
        )
    }
    return resolved.asReversed().firstOrNull { layout ->
        tapOffset.x >= layout.fillRect.left &&
            tapOffset.x <= layout.fillRect.right &&
            tapOffset.y >= layout.fillRect.top &&
            tapOffset.y <= layout.fillRect.bottom
    }?.block
}

private data class PreparedBubbleDraw(
    val topLeft: Offset,
    val boxSize: Size,
    val cornerRadius: CornerRadius,
    val useOval: Boolean,
    val bgColor: Color,
    val strokeColor: Color?,
    val strokeWidth: Float,
    val textLayout: TextLayoutResult,
    val strokeTextLayout: TextLayoutResult?,
    val textTopLeft: Offset,
)

internal data class RectBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val area: Float get() = width * height
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
}

internal data class ResolvedBubbleLayout(
    val block: TranslatedBubbleBlock,
    val fillRect: RectBox,
    val textRect: RectBox,
    val drawBorder: Boolean,
)

internal fun resolveBubbleOverlayLayouts(
    blocks: List<TranslatedBubbleBlock>,
    imageRect: DisplayRect,
    minBoxW: Float,
    minBoxH: Float,
    overlapGapPx: Float,
): List<ResolvedBubbleLayout> {
    val active = blocks.filter { it.translatedText.isNotBlank() }
    if (active.isEmpty()) return emptyList()

    val imgLeft = imageRect.left
    val imgTop = imageRect.top
    val imgW = imageRect.width.coerceAtLeast(1f)
    val imgH = imageRect.height.coerceAtLeast(1f)
    val bounds = RectBox(imgLeft, imgTop, imgLeft + imgW, imgTop + imgH)

    val textBoxes = Array(active.size) { i ->
        val b = active[i]
        RectBox(
            left = imgLeft + b.left * imgW,
            top = imgTop + b.top * imgH,
            right = imgLeft + b.right * imgW,
            bottom = imgTop + b.bottom * imgH,
        )
    }

    val fills = Array(active.size) { i ->
        val b = active[i]
        RectBox(
            left = imgLeft + b.renderLeft * imgW,
            top = imgTop + b.renderTop * imgH,
            right = imgLeft + b.renderRight * imgW,
            bottom = imgTop + b.renderBottom * imgH,
        )
    }

    for (i in active.indices) {
        if (active[i].balloonLeft == null) continue
        var cur = fills[i]
        val ownText = textBoxes[i]
        for (j in active.indices) {
            if (i == j) continue
            val otherText = textBoxes[j]
            if (!rectsIntersect(cur, otherText)) continue
            cur = trimOuterBoxAroundOther(cur, ownText, otherText, overlapGapPx)
        }
        fills[i] = cur
    }

    for (i in active.indices) {
        fills[i] = expandAndClamp(fills[i], bounds, minBoxW, minBoxH)
    }

    val order = active.indices.sortedWith(
        compareByDescending<Int> { fills[it].area }.thenBy { active[it].id },
    )
    val orderedFills = Array(order.size) { idx -> fills[order[idx]] }
    val orderedBlocks = Array(order.size) { idx -> active[order[idx]] }
    val orderedTexts = Array(order.size) { idx -> textBoxes[order[idx]] }
    val drawBorders = BooleanArray(order.size)

    for (a in order.indices) {
        for (b in (a + 1) until order.size) {
            val back = orderedFills[a]
            val front = orderedFills[b]
            if (!rectsIntersect(back, front)) continue
            drawBorders[a] = true
            drawBorders[b] = true
            val inter = rectIntersectionArea(back, front)
            val backCover = if (back.area > 0f) inter / back.area else 0f
            if (backCover > 0.55f) {
                val (sepBack, sepFront) = separatePairBoxes(back, front, bounds, overlapGapPx)
                orderedFills[a] = sepBack
                orderedFills[b] = sepFront
            }
        }
    }

    val minReadableW = (minBoxW * 0.72f).coerceAtLeast(24f)
    val minReadableH = (minBoxH * 0.72f).coerceAtLeast(18f)
    val resolvedTextRects = Array(order.size) { idx -> orderedFills[idx] }

    for (a in order.indices) {
        var candidateText = orderedFills[a]
        var primaryOccluder: RectBox? = null
        var maxOccludedArea = 0f

        for (b in (a + 1) until order.size) {
            val front = orderedFills[b]
            val inter = rectIntersectionArea(candidateText, front)
            if (inter <= 0f) continue
            drawBorders[a] = true
            drawBorders[b] = true
            if (inter > maxOccludedArea) {
                maxOccludedArea = inter
                primaryOccluder = front
            }
            val carved = carveUncoveredRegion(
                target = candidateText,
                occluder = front,
                preferredAnchor = orderedTexts[a],
                gap = overlapGapPx,
                minW = minReadableW,
                minH = minReadableH,
            )
            if (carved != null) {
                candidateText = carved
            } else {
                val shifted = findAdjacentNonOverlappingBox(
                    box = orderedFills[a],
                    occluder = primaryOccluder ?: front,
                    frontBoxes = orderedFills.slice((a + 1) until order.size),
                    bounds = bounds,
                    gap = overlapGapPx,
                )
                if (shifted != null) {
                    orderedFills[a] = shifted
                    candidateText = shifted
                }
                break
            }
        }
        resolvedTextRects[a] = candidateText
    }

    return List(order.size) { idx ->
        ResolvedBubbleLayout(
            block = orderedBlocks[idx],
            fillRect = orderedFills[idx],
            textRect = resolvedTextRects[idx],
            drawBorder = drawBorders[idx],
        )
    }
}

private fun trimOuterBoxAroundOther(
    outer: RectBox,
    ownText: RectBox,
    otherText: RectBox,
    gap: Float,
): RectBox {
    val candidates = ArrayList<RectBox>(4)
    if (otherText.left >= ownText.right) {
        val newRight = min(outer.right, otherText.left - gap).coerceAtLeast(ownText.right)
        if (newRight < outer.right) candidates.add(outer.copy(right = newRight))
    }
    if (otherText.right <= ownText.left) {
        val newLeft = max(outer.left, otherText.right + gap).coerceAtMost(ownText.left)
        if (newLeft > outer.left) candidates.add(outer.copy(left = newLeft))
    }
    if (otherText.top >= ownText.bottom) {
        val newBottom = min(outer.bottom, otherText.top - gap).coerceAtLeast(ownText.bottom)
        if (newBottom < outer.bottom) candidates.add(outer.copy(bottom = newBottom))
    }
    if (otherText.bottom <= ownText.top) {
        val newTop = max(outer.top, otherText.bottom + gap).coerceAtMost(ownText.top)
        if (newTop > outer.top) candidates.add(outer.copy(top = newTop))
    }
    return candidates.maxByOrNull { it.area } ?: ownText
}

private fun expandAndClamp(
    box: RectBox,
    bounds: RectBox,
    minW: Float,
    minH: Float,
): RectBox {
    val w = box.width.coerceAtLeast(minW).coerceAtMost(bounds.width)
    val h = box.height.coerceAtLeast(minH).coerceAtMost(bounds.height)
    val left = (box.centerX - w * 0.5f).coerceIn(bounds.left, (bounds.right - w).coerceAtLeast(bounds.left))
    val top = (box.centerY - h * 0.5f).coerceIn(bounds.top, (bounds.bottom - h).coerceAtLeast(bounds.top))
    return RectBox(left, top, left + w, top + h)
}

private fun carveUncoveredRegion(
    target: RectBox,
    occluder: RectBox,
    preferredAnchor: RectBox,
    gap: Float,
    minW: Float,
    minH: Float,
): RectBox? {
    val occL = occluder.left - gap
    val occT = occluder.top - gap
    val occR = occluder.right + gap
    val occB = occluder.bottom + gap

    val candidates = listOf(
        RectBox(target.left, target.top, min(target.right, occL), target.bottom),
        RectBox(max(target.left, occR), target.top, target.right, target.bottom),
        RectBox(target.left, target.top, target.right, min(target.bottom, occT)),
        RectBox(target.left, max(target.top, occB), target.right, target.bottom),
    ).filter { it.width >= minW && it.height >= minH }

    if (candidates.isEmpty()) return null
    return candidates.maxByOrNull { cand ->
        val anchorOverlap = rectIntersectionArea(cand, preferredAnchor)
        cand.area + anchorOverlap * 0.5f
    }
}

private fun separatePairBoxes(
    first: RectBox,
    second: RectBox,
    bounds: RectBox,
    gap: Float,
): Pair<RectBox, RectBox> {
    val dx = first.centerX - second.centerX
    val dy = first.centerY - second.centerY
    val overlapX = min(first.right, second.right) - max(first.left, second.left)
    val overlapY = min(first.bottom, second.bottom) - max(first.top, second.top)
    if (overlapX <= 0f || overlapY <= 0f) return first to second

    val separateHorizontally = abs(dx) > abs(dy) &&
        first.width + second.width + gap <= bounds.width
    return if (separateHorizontally) {
        val push = (overlapX + gap) * 0.5f
        val leftFirst = dx < 0f
        val shiftedA = shiftBox(first, if (leftFirst) -push else push, 0f, bounds)
        val shiftedB = shiftBox(second, if (leftFirst) push else -push, 0f, bounds)
        if (!rectsIntersect(shiftedA, shiftedB)) {
            shiftedA to shiftedB
        } else {
            val mid = ((shiftedA.centerX + shiftedB.centerX) * 0.5f).coerceIn(bounds.left, bounds.right)
            if (leftFirst) {
                val aR = (mid - gap * 0.5f).coerceAtLeast(shiftedA.left + 16f)
                val bL = (mid + gap * 0.5f).coerceAtMost(shiftedB.right - 16f)
                shiftedA.copy(right = min(shiftedA.right, aR)) to shiftedB.copy(left = max(shiftedB.left, bL))
            } else {
                val bR = (mid - gap * 0.5f).coerceAtLeast(shiftedB.left + 16f)
                val aL = (mid + gap * 0.5f).coerceAtMost(shiftedA.right - 16f)
                shiftedA.copy(left = max(shiftedA.left, aL)) to shiftedB.copy(right = min(shiftedB.right, bR))
            }
        }
    } else {
        val push = (overlapY + gap) * 0.5f
        val topFirst = dy <= 0f
        val shiftedA = shiftBox(first, 0f, if (topFirst) -push else push, bounds)
        val shiftedB = shiftBox(second, 0f, if (topFirst) push else -push, bounds)
        if (!rectsIntersect(shiftedA, shiftedB)) {
            shiftedA to shiftedB
        } else {
            val mid = ((shiftedA.centerY + shiftedB.centerY) * 0.5f).coerceIn(bounds.top, bounds.bottom)
            if (topFirst) {
                val aB = (mid - gap * 0.5f).coerceAtLeast(shiftedA.top + 14f)
                val bT = (mid + gap * 0.5f).coerceAtMost(shiftedB.bottom - 14f)
                shiftedA.copy(bottom = min(shiftedA.bottom, aB)) to shiftedB.copy(top = max(shiftedB.top, bT))
            } else {
                val bB = (mid - gap * 0.5f).coerceAtLeast(shiftedB.top + 14f)
                val aT = (mid + gap * 0.5f).coerceAtMost(shiftedA.bottom - 14f)
                shiftedA.copy(top = max(shiftedA.top, aT)) to shiftedB.copy(bottom = min(shiftedB.bottom, bB))
            }
        }
    }
}

private fun findAdjacentNonOverlappingBox(
    box: RectBox,
    occluder: RectBox,
    frontBoxes: List<RectBox>,
    bounds: RectBox,
    gap: Float,
): RectBox? {
    val w = box.width.coerceAtMost(bounds.width)
    val h = box.height.coerceAtMost(bounds.height)
    val candidates = listOf(
        shiftBoxTo(occluder.left - gap - w, box.top, w, h, bounds),
        shiftBoxTo(occluder.right + gap, box.top, w, h, bounds),
        shiftBoxTo(box.left, occluder.top - gap - h, w, h, bounds),
        shiftBoxTo(box.left, occluder.bottom + gap, w, h, bounds),
    )
    return candidates
        .filter { cand -> frontBoxes.none { front -> rectsIntersect(cand, front) } }
        .minByOrNull { cand ->
            val ddx = cand.centerX - box.centerX
            val ddy = cand.centerY - box.centerY
            ddx * ddx + ddy * ddy
        }
}

private fun shiftBox(box: RectBox, dx: Float, dy: Float, bounds: RectBox): RectBox {
    return shiftBoxTo(box.left + dx, box.top + dy, box.width, box.height, bounds)
}

private fun shiftBoxTo(left: Float, top: Float, width: Float, height: Float, bounds: RectBox): RectBox {
    val clampedL = left.coerceIn(bounds.left, (bounds.right - width).coerceAtLeast(bounds.left))
    val clampedT = top.coerceIn(bounds.top, (bounds.bottom - height).coerceAtLeast(bounds.top))
    return RectBox(clampedL, clampedT, clampedL + width, clampedT + height)
}

internal fun rectsIntersect(a: RectBox, b: RectBox): Boolean {
    return a.left < b.right && a.right > b.left && a.top < b.bottom && a.bottom > b.top
}

internal fun rectIntersectionArea(a: RectBox, b: RectBox): Float {
    val w = (min(a.right, b.right) - max(a.left, b.left)).coerceAtLeast(0f)
    val h = (min(a.bottom, b.bottom) - max(a.top, b.top)).coerceAtLeast(0f)
    return w * h
}

internal data class DisplayRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
)

internal fun computeDisplayedImageRect(
    canvasWidth: Float,
    canvasHeight: Float,
    imageAspectRatio: Float,
    contentScale: ContentScale,
): DisplayRect {
    if (contentScale == ContentScale.FillWidth) {
        val h = canvasWidth / imageAspectRatio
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
    fontScale: Float = 1.0f,
    measure: (String, TextStyle, Int, Int) -> TextLayoutResult,
): TextLayoutResult {
    val minSp = (7.5f * fontScale).coerceIn(6.5f, 12f)
    val maxSp = (24f * fontScale).coerceIn(16f, 34f)
    var lo = minSp
    var hi = maxSp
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
        baseStyle.copy(fontSize = minSp.sp, lineHeight = (minSp * 1.24f).sp),
        availW,
        availH,
    )
}
