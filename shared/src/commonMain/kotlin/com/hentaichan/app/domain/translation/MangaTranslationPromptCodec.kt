package com.hentaichan.app.domain.translation

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

data class ParsedBubbleTranslation(
    val translated: String,
    val original: String = "",
)

object MangaTranslationPromptCodec {

    private val thinkBlockRegex = Regex("""<think>[\s\S]*?</think>""", RegexOption.IGNORE_CASE)
    private val unclosedThinkRegex = Regex("""<think>[\s\S]*$""", RegexOption.IGNORE_CASE)
    private val numberedLineRegex = Regex("""^\s*[\[\(]?(\d{1,3})[\]\).:\-\s]+\s*(.+?)\s*$""")
    private val partialJsonPairRegex = Regex(""""(\d{1,3})"\s*:\s*"((?:[^"\\]|\\.)*)"""")
    private val partialNestedPairRegex = Regex(""""(\d{1,3})"\s*:\s*\{[^{}]*?"t"\s*:\s*"((?:[^"\\]|\\.)*)"""")
    private val partialNestedOrigRegex = Regex(""""(\d{1,3})"\s*:\s*\{[^{}]*?"o"\s*:\s*"((?:[^"\\]|\\.)*)"""")
    private val codeFenceRegex = Regex("""^```(?:json)?\s*|\s*```$""", RegexOption.MULTILINE)
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    val systemPrompt: String =
        "Translate comic lines faithfully into concise natural colloquial Korean. If the readable speech bubbles are already written in Korean (the target language), do NOT translate and return ONLY {\"already_target_language\": true}. Otherwise return ONLY JSON {\"1\":\"...\"}."

    val visionBubbleSystemPrompt: String =
        "You are a professional manga translator. The image contains numbered speech-bubble crops labeled #1, #2, etc. Read the text inside each numbered bubble and translate it faithfully into concise, natural colloquial Korean matching tone, register, exclamations, and SFX without censoring or softening. If the readable speech bubbles are already written in Korean (the target language), do NOT translate and return ONLY {\"already_target_language\": true}. Otherwise return ONLY a JSON object mapping each bubble number string to {\"o\":\"original text\",\"t\":\"Korean translation\"}, e.g. {\"1\":{\"o\":\"...\",\"t\":\"...\"}}. Omit any bubble that contains no readable text or is already in Korean."

    fun buildSystemPrompt(
        tone: TranslationTone = TranslationTone.NATURAL,
        customPromptSuffix: String = "",
        glossary: Map<String, String> = emptyMap(),
    ): String {
        val sb = StringBuilder()
        sb.append("Translate comic lines faithfully into ")
        sb.append(tone.promptInstruction)
        sb.append(". If the readable speech bubbles are already written in Korean (the target language), do NOT translate and return ONLY {\"already_target_language\": true}. Otherwise return ONLY JSON {\"1\":\"...\"}.")
        appendGlossaryAndCustom(sb, glossary, customPromptSuffix)
        return sb.toString()
    }

    fun buildVisionSystemPrompt(
        tone: TranslationTone = TranslationTone.NATURAL,
        customPromptSuffix: String = "",
        glossary: Map<String, String> = emptyMap(),
    ): String {
        val sb = StringBuilder()
        sb.append("You are a professional manga translator. The image contains numbered speech-bubble crops labeled #1, #2, etc. ")
        sb.append("Read the text inside each numbered bubble and translate it faithfully into ")
        sb.append(tone.promptInstruction)
        sb.append(" without censoring or softening. ")
        sb.append("If the readable speech bubbles are already written in Korean (the target language), do NOT translate and return ONLY {\"already_target_language\": true}. ")
        sb.append("Otherwise return ONLY a JSON object mapping each bubble number string to {\"o\":\"original text\",\"t\":\"Korean translation\"}, e.g. {\"1\":{\"o\":\"...\",\"t\":\"...\"}}. ")
        sb.append("Omit any bubble that contains no readable text or is already in Korean.")
        appendGlossaryAndCustom(sb, glossary, customPromptSuffix)
        return sb.toString()
    }

    private fun appendGlossaryAndCustom(
        sb: StringBuilder,
        glossary: Map<String, String>,
        customPromptSuffix: String,
    ) {
        val cleanGlossary = glossary.entries
            .mapNotNull { (k, v) ->
                val ck = k.trim()
                val cv = v.trim()
                if (ck.isNotEmpty() && cv.isNotEmpty()) ck to cv else null
            }
            .take(40)
        if (cleanGlossary.isNotEmpty()) {
            sb.append("\nMandatory glossary (use exact Korean terms):\n")
            for ((src, dst) in cleanGlossary) {
                sb.append("- ").append(src).append(" -> ").append(dst).append('\n')
            }
        }
        val cleanCustom = customPromptSuffix.trim().take(400)
        if (cleanCustom.isNotEmpty()) {
            sb.append("\nAdditional style instructions: ").append(cleanCustom)
        }
    }

    fun buildVisionBubbleUserPrompt(
        bubbleIds: List<Int>,
        tagHintsKorean: List<String> = emptyList(),
        previousPageContext: List<String> = emptyList(),
    ): String {
        val sb = StringBuilder()
        val hints = tagHintsKorean.filter { it.isNotBlank() }.distinct().take(8)
        if (hints.isNotEmpty()) {
            sb.append("힌트: ").append(hints.joinToString(", ")).append('\n')
        }
        val prev = previousPageContext.filter { it.isNotBlank() }.takeLast(4)
        if (prev.isNotEmpty()) {
            sb.append("이전 대사: ").append(prev.joinToString(" / ") { it.take(60) }).append('\n')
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
        val hints = tagHintsKorean.filter { it.isNotBlank() }.distinct().take(8)
        if (hints.isNotEmpty()) {
            sb.append("힌트: ").append(hints.joinToString(", ")).append('\n')
        }
        val prev = previousPageContext.filter { it.isNotBlank() }.takeLast(4)
        if (prev.isNotEmpty()) {
            sb.append("이전: ").append(prev.joinToString(" / ") { it.take(60) }).append('\n')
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

    fun parsePartialRichResponse(
        rawStream: String,
        expectedIds: List<Int>,
    ): Map<Int, ParsedBubbleTranslation> {
        val cleaned = stripThinkingAndFences(rawStream)
        if (cleaned.isEmpty()) return emptyMap()
        val expectedSet = expectedIds.toSet()
        val origById = HashMap<Int, String>()
        for (match in partialNestedOrigRegex.findAll(cleaned)) {
            val id = match.groupValues[1].toIntOrNull() ?: continue
            if (id !in expectedSet) continue
            val rawVal = match.groupValues[2]
            val decoded = decodeJsonStringFragment(rawVal)
            if (decoded.isNotEmpty()) origById[id] = decoded
        }

        val result = LinkedHashMap<Int, ParsedBubbleTranslation>()
        for (match in partialNestedPairRegex.findAll(cleaned)) {
            val id = match.groupValues[1].toIntOrNull() ?: continue
            if (id !in expectedSet) continue
            val decoded = decodeJsonStringFragment(match.groupValues[2])
            if (decoded.isNotEmpty()) {
                result[id] = ParsedBubbleTranslation(
                    translated = decoded,
                    original = origById[id].orEmpty(),
                )
            }
        }
        for (match in partialJsonPairRegex.findAll(cleaned)) {
            val id = match.groupValues[1].toIntOrNull() ?: continue
            if (id !in expectedSet || id in result) continue
            val decoded = decodeJsonStringFragment(match.groupValues[2])
            if (decoded.isNotEmpty()) {
                result[id] = ParsedBubbleTranslation(translated = decoded)
            }
        }
        if (result.isNotEmpty()) return result
        return parseNumberedLines(cleaned, expectedSet).mapValues { (_, v) ->
            ParsedBubbleTranslation(translated = v)
        }
    }

    fun parsePartialResponse(
        rawStream: String,
        expectedIds: List<Int>,
    ): Map<Int, String> = parsePartialRichResponse(rawStream, expectedIds).mapValues { it.value.translated }

    fun parseBatchRichResponse(
        rawOutput: String,
        expectedIds: List<Int>,
    ): Map<Int, ParsedBubbleTranslation> {
        val cleaned = stripThinkingAndFences(rawOutput)
        if (cleaned.isEmpty()) return emptyMap()

        val expectedSet = expectedIds.toSet()
        val fromJson = parseRichJsonObjectMap(cleaned, expectedSet)
        if (fromJson.isNotEmpty()) return fromJson

        val fromPartial = parsePartialRichResponse(cleaned, expectedIds)
        if (fromPartial.isNotEmpty()) return fromPartial

        if (expectedIds.size == 1) {
            val single = cleaned.trim().trim('"')
            if (single.isNotEmpty()) {
                return mapOf(expectedIds.first() to ParsedBubbleTranslation(translated = single))
            }
        }
        return emptyMap()
    }

    fun parseBatchResponse(
        rawOutput: String,
        expectedIds: List<Int>,
    ): Map<Int, String> = parseBatchRichResponse(rawOutput, expectedIds).mapValues { it.value.translated }

    fun isAlreadyTargetLanguageResponse(rawOutput: String): Boolean {
        val cleaned = stripThinkingAndFences(rawOutput)
        val jsonSlice = extractFirstJsonObject(cleaned) ?: return false
        val element = runCatching { json.parseToJsonElement(jsonSlice) }.getOrNull() as? JsonObject
            ?: return false
        val flag = (element["already_target_language"] as? JsonPrimitive)?.contentOrNull
            ?: (element["already_korean"] as? JsonPrimitive)?.contentOrNull
        if (flag.equals("true", ignoreCase = true)) return true
        val reason = (element["cancel"] as? JsonPrimitive)?.contentOrNull
            ?: (element["skip_reason"] as? JsonPrimitive)?.contentOrNull
        return reason.equals("already_target_language", ignoreCase = true) ||
            reason.equals("already_korean", ignoreCase = true)
    }

    fun areParsedOriginalsTargetLanguage(parsed: Map<Int, ParsedBubbleTranslation>): Boolean {
        val originals = parsed.values.map { it.original.trim() }.filter { it.isNotEmpty() }
        if (originals.isEmpty()) return false
        var targetMatches = 0
        var totalHangul = 0
        for (orig in originals) {
            for (ch in orig) {
                val code = ch.code
                if (code in 0x3040..0x30FF || code in 0xFF66..0xFF9F) return false
                if (code in 0xAC00..0xD7A3 || code in 0x1100..0x11FF || code in 0x3130..0x318F) {
                    totalHangul++
                }
            }
            if (GalleryLanguageGuard.isPredominantlyTargetLanguageText(orig)) {
                targetMatches++
            }
        }
        return totalHangul >= 2 && targetMatches * 10 >= originals.size * 7
    }

    fun stripThinkingAndFences(raw: String): String {
        return raw
            .replace(thinkBlockRegex, "")
            .replace(unclosedThinkRegex, "")
            .replace(codeFenceRegex, "")
            .trim()
    }

    private fun decodeJsonStringFragment(rawVal: String): String {
        return runCatching {
            json.decodeFromString<String>("\"$rawVal\"")
        }.getOrDefault(rawVal).trim()
    }

    private fun parseRichJsonObjectMap(text: String, expectedIds: Set<Int>): Map<Int, ParsedBubbleTranslation> {
        val jsonSlice = extractFirstJsonObject(text) ?: return emptyMap()
        val element = runCatching { json.parseToJsonElement(jsonSlice) }.getOrNull() as? JsonObject
            ?: return emptyMap()
        val result = LinkedHashMap<Int, ParsedBubbleTranslation>()
        for ((key, value) in element) {
            val id = key.trim().trim('[', ']', '#').toIntOrNull() ?: continue
            if (id !in expectedIds) continue
            when (value) {
                is JsonPrimitive -> {
                    val translated = value.contentOrNull?.trim().orEmpty()
                    if (translated.isNotEmpty()) {
                        result[id] = ParsedBubbleTranslation(translated = translated)
                    }
                }
                is JsonObject -> {
                    val translated = (value["t"] as? JsonPrimitive)?.contentOrNull?.trim()
                        ?: (value["translated"] as? JsonPrimitive)?.contentOrNull?.trim()
                        ?: (value["ko"] as? JsonPrimitive)?.contentOrNull?.trim()
                        ?: ""
                    val original = (value["o"] as? JsonPrimitive)?.contentOrNull?.trim()
                        ?: (value["original"] as? JsonPrimitive)?.contentOrNull?.trim()
                        ?: ""
                    if (translated.isNotEmpty()) {
                        result[id] = ParsedBubbleTranslation(translated = translated, original = original)
                    }
                }
                else -> Unit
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
