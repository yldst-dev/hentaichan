package com.hentaichan.app.domain.translation

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class CharSpotGrid(
    val scale: Double,
    val gridHeight: Int,
    val gridWidth: Int,
    val resizedHeight: Int,
    val resizedWidth: Int,
    val paddedHeight: Int,
    val paddedWidth: Int,
)

object CharSpotMath {

    const val CELL_SIZE = 16
    const val DEFAULT_BUDGET = 256
    const val DEFAULT_N_CLS = 6818

    private val punctuationCombos: List<String> = buildList {
        val marks = listOf("!", "?")
        for (a in marks) {
            for (b in marks) {
                add(a + b)
            }
        }
        for (a in marks) {
            for (b in marks) {
                for (c in marks) {
                    add(a + b + c)
                }
            }
        }
    }

    private val json = Json { ignoreUnknownKeys = true }

    fun computeGrid(
        height: Int,
        width: Int,
        budget: Int = DEFAULT_BUDGET,
    ): CharSpotGrid {
        val safeH = height.coerceAtLeast(1)
        val safeW = width.coerceAtLeast(1)
        var lo = 1e-4
        var hi = 1000.0
        repeat(60) {
            val mid = (lo + hi) * 0.5
            val cells = ceil(safeH * mid / 14.0) * ceil(safeW * mid / 14.0)
            if (cells <= budget.toDouble()) {
                lo = mid
            } else {
                hi = mid
            }
        }
        val scale = lo * CELL_SIZE / 14.0
        val gh = ceil(safeH * lo / 14.0).toInt().coerceAtLeast(1)
        val gw = ceil(safeW * lo / 14.0).toInt().coerceAtLeast(1)
        val paddedH = gh * CELL_SIZE
        val paddedW = gw * CELL_SIZE
        val resizedH = (safeH * scale).roundToInt().coerceIn(1, paddedH)
        val resizedW = (safeW * scale).roundToInt().coerceIn(1, paddedW)
        return CharSpotGrid(
            scale = scale,
            gridHeight = gh,
            gridWidth = gw,
            resizedHeight = resizedH,
            resizedWidth = resizedW,
            paddedHeight = paddedH,
            paddedWidth = paddedW,
        )
    }

    fun parseVocabJson(rawJson: String, nCls: Int = DEFAULT_N_CLS): List<String> {
        val root = json.parseToJsonElement(rawJson) as JsonObject
        val charsArray = root["characters"] as? JsonArray ?: error("Missing characters array in vocab.json")
        val baseChars = charsArray.map { (it as? JsonPrimitive)?.contentOrNull.orEmpty() }
        val paddingCount = (nCls - baseChars.size).coerceAtLeast(0)
        return buildList(nCls + punctuationCombos.size) {
            addAll(baseChars)
            repeat(paddingCount) { add("") }
            addAll(punctuationCombos)
        }
    }

    fun decodeSequence(
        ids: LongArray,
        order: LongArray,
        vocab: List<String>,
    ): String {
        if (order.isEmpty() || ids.isEmpty() || vocab.isEmpty()) return ""
        val sb = StringBuilder(order.size)
        for (rawPos in order) {
            val pos = rawPos.toInt()
            if (pos !in ids.indices) continue
            val tokenId = ids[pos].toInt()
            if (tokenId in vocab.indices) {
                sb.append(vocab[tokenId])
            }
        }
        return sb.toString().trim()
    }

    fun medianBorderRgb(pixels: IntArray, width: Int, height: Int): Triple<Int, Int, Int> {
        if (pixels.isEmpty() || width <= 0 || height <= 0) return Triple(255, 255, 255)
        val total = width * 2 + height * 2
        val reds = IntArray(total)
        val greens = IntArray(total)
        val blues = IntArray(total)
        var idx = 0
        for (x in 0 until width) {
            val topPx = pixels[x]
            reds[idx] = (topPx shr 16) and 0xFF
            greens[idx] = (topPx shr 8) and 0xFF
            blues[idx] = topPx and 0xFF
            idx++
            val botPx = pixels[(height - 1) * width + x]
            reds[idx] = (botPx shr 16) and 0xFF
            greens[idx] = (botPx shr 8) and 0xFF
            blues[idx] = botPx and 0xFF
            idx++
        }
        for (y in 0 until height) {
            val leftPx = pixels[y * width]
            reds[idx] = (leftPx shr 16) and 0xFF
            greens[idx] = (leftPx shr 8) and 0xFF
            blues[idx] = leftPx and 0xFF
            idx++
            val rightPx = pixels[y * width + (width - 1)]
            reds[idx] = (rightPx shr 16) and 0xFF
            greens[idx] = (rightPx shr 8) and 0xFF
            blues[idx] = rightPx and 0xFF
            idx++
        }
        reds.sort()
        greens.sort()
        blues.sort()
        val mid = total / 2
        return Triple(reds[mid], greens[mid], blues[mid])
    }

    fun isTranslatableSourceText(text: String): Boolean {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return false
        if (GalleryLanguageGuard.isPredominantlyTargetLanguageText(cleaned)) return false
        var hasForeignScript = false
        var hasLatinWord = false
        var latinStreak = 0
        for (ch in cleaned) {
            val code = ch.code
            val isHiragana = code in 0x3040..0x309F
            val isKatakana = code in 0x30A0..0x30FF || code in 0xFF66..0xFF9F
            val isCjk = code in 0x4E00..0x9FFF || code in 0x3400..0x4DBF
            if (isHiragana || isKatakana || isCjk) {
                hasForeignScript = true
                break
            }
            if ((ch in 'A'..'Z') || (ch in 'a'..'z')) {
                latinStreak += 1
                if (latinStreak >= 2) hasLatinWord = true
            } else {
                latinStreak = 0
            }
        }
        return hasForeignScript || hasLatinWord
    }

    fun clampCropRect(
        bitmapWidth: Int,
        bitmapHeight: Int,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        padPixels: Int = 4,
    ): IntArray? {
        if (bitmapWidth <= 0 || bitmapHeight <= 0) return null
        val x0 = max(0, min(left, right) - padPixels)
        val y0 = max(0, min(top, bottom) - padPixels)
        val x1 = min(bitmapWidth, max(left, right) + padPixels)
        val y1 = min(bitmapHeight, max(top, bottom) + padPixels)
        val w = x1 - x0
        val h = y1 - y0
        if (w < 4 || h < 4) return null
        return intArrayOf(x0, y0, w, h)
    }
}
