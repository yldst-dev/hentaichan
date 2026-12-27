package com.hentaichan.app.domain.translation

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

object MangaTranslationPromptCodec {

    private val thinkBlockRegex = Regex("""<think>[\s\S]*?</think>""", RegexOption.IGNORE_CASE)
    private val unclosedThinkRegex = Regex("""<think>[\s\S]*$""", RegexOption.IGNORE_CASE)
    private val numberedLineRegex = Regex("""^\s*[\[\(]?(\d{1,3})[\]\).:\-\s]+\s*(.+?)\s*$""")
    private val codeFenceRegex = Regex("""^```(?:json)?\s*|\s*```$""", RegexOption.MULTILINE)
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    val systemPrompt: String = buildString {
        append("You are a professional manga dialogue translator translating Japanese, English, or Chinese comic lines into natural colloquial Korean. ")
        append("Preserve character tone, emotion, intimacy, and sound effects faithfully without censoring or adding commentary. ")
        append("Keep each line concise so it fits inside a speech bubble. ")
        append("Return ONLY a valid JSON object mapping each integer bubble ID string to its Korean translation, with no markdown or extra explanation.")
    }

    fun buildUserPrompt(
        bubbles: List<Pair<Int, String>>,
        tagHintsKorean: List<String> = emptyList(),
        previousPageContext: List<String> = emptyList(),
        disableThinking: Boolean = true,
    ): String {
        val sb = StringBuilder()
        val hints = tagHintsKorean.filter { it.isNotBlank() }.distinct().take(10)
        if (hints.isNotEmpty()) {
            sb.append("작품 분위기·관계 힌트: ")
            sb.append(hints.joinToString(", "))
            sb.append('\n')
        }
        val prev = previousPageContext.filter { it.isNotBlank() }.takeLast(4)
        if (prev.isNotEmpty()) {
            sb.append("직전 페이지 대사 문맥:\n")
            prev.forEach { line ->
                sb.append("- ").append(line.take(80)).append('\n')
            }
        }
        sb.append("아래 번호별 만화 대사를 자연스러운 한국어 구어체로 번역해 JSON 객체로만 출력하세요.\n")
        for ((id, text) in bubbles) {
            val sanitized = text.replace('\n', ' ').trim()
            sb.append("[").append(id).append("] ").append(sanitized).append('\n')
        }
        sb.append("출력 형식 예시: {\"1\":\"번역문\"}")
        if (disableThinking) {
            sb.append("\n/no_think")
        }
        return sb.toString()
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

        val fromLines = parseNumberedLines(cleaned, expectedSet)
        if (fromLines.isNotEmpty()) return fromLines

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
