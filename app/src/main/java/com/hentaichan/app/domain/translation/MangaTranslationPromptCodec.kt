package com.hentaichan.app.domain.translation

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

object MangaTranslationPromptCodec {

    private val thinkBlockRegex = Regex("""<think>[\s\S]*?</think>""", RegexOption.IGNORE_CASE)
    private val unclosedThinkRegex = Regex("""<think>[\s\S]*$""", RegexOption.IGNORE_CASE)
    private val numberedLineRegex = Regex("""^\s*[\[\(]?(\d{1,3})[\]\).:\-\s]+\s*(.+?)\s*$""")
    private val partialJsonPairRegex = Regex(""""(\d{1,3})"\s*:\s*"((?:[^"\\]|\\.)*)"""")
    private val codeFenceRegex = Regex("""^```(?:json)?\s*|\s*```$""", RegexOption.MULTILINE)
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    val systemPrompt: String =
        "Translate comic lines faithfully into concise natural colloquial Korean. Return ONLY JSON {\"1\":\"...\"}."

    val visionBubbleSystemPrompt: String =
        "You are a professional manga translator. The image contains numbered speech-bubble crops labeled #1, #2, etc. Read the text inside each numbered bubble and translate it faithfully into concise, natural colloquial Korean matching tone, register, exclamations, and SFX without censoring or softening. Return ONLY a JSON object mapping each bubble number string to its Korean translation, e.g. {\"1\":\"...\",\"2\":\"...\"}. Omit any bubble that contains no readable text."

    fun buildVisionBubbleUserPrompt(
        bubbleIds: List<Int>,
        tagHintsKorean: List<String> = emptyList(),
        previousPageContext: List<String> = emptyList(),
    ): String {
        val sb = StringBuilder()
        val hints = tagHintsKorean.filter { it.isNotBlank() }.distinct().take(6)
        if (hints.isNotEmpty()) {
            sb.append("힌트: ").append(hints.joinToString(", ")).append('\n')
        }
        val prev = previousPageContext.filter { it.isNotBlank() }.takeLast(2)
        if (prev.isNotEmpty()) {
            sb.append("이전 대사: ").append(prev.joinToString(" / ") { it.take(40) }).append('\n')
        }
        sb.append("번역할 말풍선 번호: ").append(bubbleIds.joinToString(", "))
        return sb.toString()
    }

    fun buildUserPrompt(
        bubbles: List<Pair<Int, String>>,
        tagHintsKorean: List<String> = emptyList(),
        previousPageContext: List<String> = emptyList(),
        disableThinking: Boolean = true,
    ): String {
        val sb = StringBuilder()
        val hints = tagHintsKorean.filter { it.isNotBlank() }.distinct().take(6)
        if (hints.isNotEmpty()) {
            sb.append("힌트: ").append(hints.joinToString(", ")).append('\n')
        }
        val prev = previousPageContext.filter { it.isNotBlank() }.takeLast(2)
        if (prev.isNotEmpty()) {
            sb.append("이전: ").append(prev.joinToString(" / ") { it.take(40) }).append('\n')
        }
        for ((id, text) in bubbles) {
            val sanitized = text.replace('\n', ' ').trim()
            sb.append(id).append(": ").append(sanitized).append('\n')
        }
        if (disableThinking) {
            sb.append("/no_think")
        }
        return sb.toString().trimEnd()
    }

    fun parsePartialResponse(
        rawStream: String,
        expectedIds: List<Int>,
    ): Map<Int, String> {
        val cleaned = stripThinkingAndFences(rawStream)
        if (cleaned.isEmpty()) return emptyMap()
        val expectedSet = expectedIds.toSet()
        val result = LinkedHashMap<Int, String>()
        for (match in partialJsonPairRegex.findAll(cleaned)) {
            val id = match.groupValues[1].toIntOrNull() ?: continue
            if (id !in expectedSet) continue
            val rawVal = match.groupValues[2]
            val decoded = runCatching {
                json.decodeFromString<String>("\"$rawVal\"")
            }.getOrDefault(rawVal).trim()
            if (decoded.isNotEmpty()) {
                result[id] = decoded
            }
        }
        if (result.isNotEmpty()) return result
        return parseNumberedLines(cleaned, expectedSet)
    }

    fun parseBatchResponse(
        rawOutput: String,
        expectedIds: List<Int>,
    ): Map<Int, String> {
        val cleaned = stripThinkingAndFences(rawOutput)
        if (cleaned.isEmpty()) return emptyMap()

        val expectedSet = expectedIds.toSet()
        val fromJson = parseJsonObjectMap(cleaned, expectedSet)
        if (fromJson.isNotEmpty()) return fromJson

        val fromPartial = parsePartialResponse(cleaned, expectedIds)
        if (fromPartial.isNotEmpty()) return fromPartial

        if (expectedIds.size == 1) {
            val single = cleaned.trim().trim('"')
            if (single.isNotEmpty()) {
                return mapOf(expectedIds.first() to single)
            }
        }
        return emptyMap()
    }

    fun stripThinkingAndFences(raw: String): String {
        return raw
            .replace(thinkBlockRegex, "")
            .replace(unclosedThinkRegex, "")
            .replace(codeFenceRegex, "")
            .trim()
    }

    private fun parseJsonObjectMap(text: String, expectedIds: Set<Int>): Map<Int, String> {
        val jsonSlice = extractFirstJsonObject(text) ?: return emptyMap()
        val element = runCatching { json.parseToJsonElement(jsonSlice) }.getOrNull() as? JsonObject
            ?: return emptyMap()
        val result = LinkedHashMap<Int, String>()
        for ((key, value) in element) {
            val id = key.trim().trim('[', ']', '#').toIntOrNull() ?: continue
            if (id !in expectedIds) continue
            val translated = (value as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (translated.isNotEmpty()) {
                result[id] = translated
            }
        }
        return result
    }

    private fun parseNumberedLines(text: String, expectedIds: Set<Int>): Map<Int, String> {
        val result = LinkedHashMap<Int, String>()
        for (line in text.lineSequence()) {
            val match = numberedLineRegex.matchEntire(line) ?: continue
            val id = match.groupValues[1].toIntOrNull() ?: continue
            if (id !in expectedIds) continue
            val translated = match.groupValues[2].trim().trim('"').trimEnd(',')
            if (translated.isNotEmpty()) {
                result[id] = translated
            }
        }
        return result
    }

    internal fun extractFirstJsonObject(text: String): String? {
        val start = text.indexOf('{')
        if (start < 0) return null
        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until text.length) {
            val ch = text[i]
            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == '"') {
                    inString = false
                }
            } else {
                when (ch) {
                    '"' -> inString = true
                    '{' -> depth += 1
                    '}' -> {
                        depth -= 1
                        if (depth == 0) {
                            return text.substring(start, i + 1)
                        }
                    }
                }
            }
        }
        return null
    }
}
