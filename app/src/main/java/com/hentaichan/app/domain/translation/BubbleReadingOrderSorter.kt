package com.hentaichan.app.domain.translation

import java.util.IdentityHashMap
import kotlin.math.max
import kotlin.math.min

enum class ReadingDirection {
    MANGA_RTL,
    COMIC_LTR,
    WEBTOON_VERTICAL,
}

object BubbleReadingOrderSorter {

    const val CLASS_BUBBLE = 0L
    const val CLASS_TEXT_BUBBLE = 1L
    const val CLASS_TEXT_FREE = 2L

    private const val FREE_TEXT_CONFIDENCE_FLOOR = 0.45f
    private const val NMS_IOU_THRESHOLD = 0.65f
    private const val NMS_CONTAINMENT_THRESHOLD = 0.88f
    private const val BALLOON_CONTAINMENT_THRESHOLD = 0.82f
    private const val MIN_BOX_PIXELS = 8f

    fun filterAndSort(
        detections: List<RawDetection>,
        imageWidth: Int,
        imageHeight: Int,
        confidenceThreshold: Float,
        direction: ReadingDirection,
    ): List<DetectedBubble> {
        if (detections.isEmpty() || imageWidth <= 0 || imageHeight <= 0) return emptyList()

        val maxW = imageWidth.toFloat()
        val maxH = imageHeight.toFloat()

        val clamped = detections.mapNotNull { det ->
            val l = det.left.coerceIn(0f, maxW)
            val t = det.top.coerceIn(0f, maxH)
            val r = det.right.coerceIn(0f, maxW)
            val b = det.bottom.coerceIn(0f, maxH)
            if (r - l < MIN_BOX_PIXELS || b - t < MIN_BOX_PIXELS) return@mapNotNull null
            det.copy(left = l, top = t, right = r, bottom = b)
        }

        val balloons = clamped.filter {
            it.classId == CLASS_BUBBLE && it.confidence >= confidenceThreshold
        }

        val textCandidates = clamped.filter { det ->
            when (det.classId) {
                CLASS_TEXT_BUBBLE -> det.confidence >= confidenceThreshold
                CLASS_TEXT_FREE -> det.confidence >= max(confidenceThreshold, FREE_TEXT_CONFIDENCE_FLOOR)
                else -> false
            }
        }

        val keptTexts = suppressOverlaps(textCandidates, balloons)
        val matchedBalloons = keptTexts.map { textDet ->
            textDet to findTightestContainingBalloon(textDet, balloons)
        }
        val balloonUsageCounts = HashMap<RawDetection, Int>()
        for ((_, container) in matchedBalloons) {
            if (container != null) {
                balloonUsageCounts[container] = (balloonUsageCounts[container] ?: 0) + 1
            }
        }
        val paired = matchedBalloons.map { (textDet, container) ->
            val exclusiveContainer = container?.takeIf { (balloonUsageCounts[it] ?: 0) == 1 }
            DetectedBubble(
                id = 0,
                left = textDet.left,
                top = textDet.top,
                right = textDet.right,
                bottom = textDet.bottom,
                confidence = textDet.confidence,
                isFreeText = textDet.classId == CLASS_TEXT_FREE && container == null,
                balloonLeft = exclusiveContainer?.left,
                balloonTop = exclusiveContainer?.top,
                balloonRight = exclusiveContainer?.right,
                balloonBottom = exclusiveContainer?.bottom,
            )
        }

        val sorted = sortReadingOrder(paired, imageWidth, imageHeight, direction)
        return sorted.mapIndexed { index, bubble -> bubble.copy(id = index + 1) }
    }

    fun sortReadingOrder(
        bubbles: List<DetectedBubble>,
        imageWidth: Int,
        imageHeight: Int,
        direction: ReadingDirection,
    ): List<DetectedBubble> {
        if (bubbles.size <= 1) return bubbles
        val safeW = imageWidth.coerceAtLeast(1).toFloat()
        val safeH = imageHeight.coerceAtLeast(1).toFloat()

        return when (direction) {
            ReadingDirection.WEBTOON_VERTICAL -> bubbles.sortedWith(
                compareBy<DetectedBubble> { (it.top / (safeH * 0.08f)).toInt() }
                    .thenBy { it.centerX },
            )
            ReadingDirection.COMIC_LTR -> bubbles.sortedWith(
                compareBy<DetectedBubble> { (it.top / (safeH * 0.18f)).toInt() }
                    .thenBy { it.centerX },
            )
            ReadingDirection.MANGA_RTL -> sortMangaRtl(bubbles, safeW, safeH)
        }
    }

    private fun sortMangaRtl(
        bubbles: List<DetectedBubble>,
        pageWidth: Float,
        pageHeight: Float,
    ): List<DetectedBubble> {
        val rowBand = (pageHeight * 0.22f).coerceAtLeast(120f)
        val columnGap = (pageWidth * 0.12f).coerceAtLeast(48f)

        val rows = mutableListOf<MutableList<DetectedBubble>>()
        for (bubble in bubbles.sortedBy { it.top }) {
            val targetRow = rows.lastOrNull { row ->
                val rowMinTop = row.minOf { it.top }
                val rowMaxBottom = row.maxOf { it.bottom }
                val verticalOverlap = min(rowMaxBottom, bubble.bottom) - max(rowMinTop, bubble.top)
                verticalOverlap > 0f || (bubble.top - rowMinTop) < rowBand * 0.55f
            }
            if (targetRow != null) {
                targetRow.add(bubble)
            } else {
                rows.add(mutableListOf(bubble))
            }
        }

        val ordered = ArrayList<DetectedBubble>(bubbles.size)
        for (row in rows) {
            val sortedRow = row.sortedWith(
                compareByDescending<DetectedBubble> { (it.centerX / columnGap).toInt() }
                    .thenBy { it.top },
            )
            ordered.addAll(sortedRow)
        }
        return ordered
    }

    private fun suppressOverlaps(
        candidates: List<RawDetection>,
        balloons: List<RawDetection>,
    ): List<RawDetection> {
        val sorted = candidates.sortedByDescending { it.confidence }
        val balloonByCand = IdentityHashMap<RawDetection, RawDetection?>(sorted.size)
        for (cand in sorted) {
            balloonByCand[cand] = findTightestContainingBalloon(cand, balloons)
        }
        val kept = mutableListOf<RawDetection>()
        for (cand in sorted) {
            val candBalloon = balloonByCand[cand]
            val duplicated = kept.any { existing ->
                val iou = intersectionOverUnion(existing, cand)
                if (iou >= NMS_IOU_THRESHOLD) return@any true
                val cont = maxContainment(existing, cand)
                if (cont < NMS_CONTAINMENT_THRESHOLD) return@any false
                val existingBalloon = balloonByCand[existing]
                val distinctBalloons = candBalloon != null &&
                    existingBalloon != null &&
                    candBalloon != existingBalloon &&
                    intersectionOverUnion(existingBalloon, candBalloon) < NMS_IOU_THRESHOLD
                !distinctBalloons
            }
            if (!duplicated) kept.add(cand)
        }
        return kept
    }

    private fun findTightestContainingBalloon(
        textBox: RawDetection,
        balloons: List<RawDetection>,
    ): RawDetection? {
        return balloons
            .filter { balloon -> containmentOfAInB(textBox, balloon) >= BALLOON_CONTAINMENT_THRESHOLD }
            .minByOrNull { area(it) }
    }

    private fun area(box: RawDetection): Float {
        return max(0f, box.right - box.left) * max(0f, box.bottom - box.top)
    }

    private fun intersectionArea(a: RawDetection, b: RawDetection): Float {
        val w = max(0f, min(a.right, b.right) - max(a.left, b.left))
        val h = max(0f, min(a.bottom, b.bottom) - max(a.top, b.top))
        return w * h
    }

    private fun intersectionOverUnion(a: RawDetection, b: RawDetection): Float {
        val inter = intersectionArea(a, b)
        if (inter <= 0f) return 0f
        val union = area(a) + area(b) - inter
        return if (union > 0f) inter / union else 0f
    }

    private fun containmentOfAInB(a: RawDetection, b: RawDetection): Float {
        val areaA = area(a)
        if (areaA <= 0f) return 0f
        return intersectionArea(a, b) / areaA
    }

    private fun maxContainment(a: RawDetection, b: RawDetection): Float {
        return max(containmentOfAInB(a, b), containmentOfAInB(b, a))
    }
}
