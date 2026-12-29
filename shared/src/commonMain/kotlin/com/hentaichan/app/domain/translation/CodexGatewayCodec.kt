package com.hentaichan.app.domain.translation

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

object CodexGatewayCodec {

    private val reasoningModelRegex = Regex("""(?:^|[/-])(gpt-5|codex|o[1-9])""", RegexOption.IGNORE_CASE)
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun resolveEndpointUrl(rawBaseUrl: String, wireApi: CodexWireApi): String {
        val trimmed = rawBaseUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) return ""
        val lower = trimmed.lowercase()
        if (lower.endsWith("/responses") || lower.endsWith("/chat/completions")) {
            return trimmed
        }
        val suffix = when (wireApi) {
            CodexWireApi.RESPONSES -> "responses"
            CodexWireApi.CHAT_COMPLETIONS -> "chat/completions"
        }
        val hasVersionOrApiSegment = lower.endsWith("/v1") ||
            lower.endsWith("/v1beta") ||
            lower.endsWith("/codex") ||
            lower.contains("/backend-api/codex")
        return if (hasVersionOrApiSegment) {
            "$trimmed/$suffix"
        } else {
            "$trimmed/v1/$suffix"
        }
    }

    fun resolveModelsEndpointUrl(rawBaseUrl: String): String {
        val trimmed = rawBaseUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) return ""
        val lower = trimmed.lowercase()
        if (lower.endsWith("/models")) return trimmed
        val base = when {
            lower.endsWith("/chat/completions") -> trimmed.dropLast("/chat/completions".length)
            lower.endsWith("/responses") -> trimmed.dropLast("/responses".length)
            else -> trimmed
        }.trimEnd('/')
        val baseLower = base.lowercase()
        val hasVersionOrApiSegment = baseLower.endsWith("/v1") ||
            baseLower.endsWith("/v1beta") ||
            baseLower.endsWith("/codex") ||
            baseLower.contains("/backend-api/codex")
        return if (hasVersionOrApiSegment) {
            "$base/models"
        } else {
            "$base/v1/models"
        }
    }

    fun parseModelsListResponse(
        rawJson: String,
        requireVision: Boolean = false,
    ): List<CodexModelOption> {
        val root = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() as? JsonObject
            ?: return emptyList()
        val codexModels = root["models"] as? JsonArray
        val openAiData = root["data"] as? JsonArray
        val entries = codexModels ?: openAiData ?: return emptyList()

        val seen = LinkedHashSet<String>()
        val result = mutableListOf<CodexModelOption>()
        for (el in entries) {
            val obj = el as? JsonObject ?: continue
            val visibility = (obj["visibility"] as? JsonPrimitive)?.contentOrNull?.trim()?.lowercase().orEmpty()
            if (visibility == "hide" || visibility == "hidden") continue
            if (requireVision && !supportsImageInput(obj)) continue
            val id = (obj["slug"] as? JsonPrimitive)?.contentOrNull?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: (obj["id"] as? JsonPrimitive)?.contentOrNull?.trim()
                    ?.takeIf { it.isNotEmpty() }
                ?: continue
            if (!seen.add(id)) continue
            val displayName = (obj["display_name"] as? JsonPrimitive)?.contentOrNull?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: (obj["name"] as? JsonPrimitive)?.contentOrNull?.trim()
                    ?.takeIf { it.isNotEmpty() }
                ?: id
            result.add(CodexModelOption(id = id, displayName = displayName))
        }
        return result
    }

    private fun supportsImageInput(obj: JsonObject): Boolean {
        val arch = obj["architecture"] as? JsonObject
        val inputModalities = (arch?.get("input_modalities") as? JsonArray)
            ?: (obj["input_modalities"] as? JsonArray)
        if (inputModalities != null && inputModalities.isNotEmpty()) {
            return inputModalities.any { item ->
                (item as? JsonPrimitive)?.contentOrNull?.equals("image", ignoreCase = true) == true
            }
        }
        val modality = (arch?.get("modality") as? JsonPrimitive)?.contentOrNull
        if (!modality.isNullOrBlank()) {
            return modality.contains("image", ignoreCase = true)
        }
        return true
    }

    fun inferEffectiveWireApi(rawBaseUrl: String, configured: CodexWireApi): CodexWireApi {
        val lower = rawBaseUrl.trim().trimEnd('/').lowercase()
        return when {
            lower.endsWith("/chat/completions") -> CodexWireApi.CHAT_COMPLETIONS
            lower.endsWith("/responses") -> CodexWireApi.RESPONSES
            else -> configured
        }
    }

    fun isReasoningModel(model: String): Boolean {
        return reasoningModelRegex.containsMatchIn(model.trim())
    }

    fun buildResponsesPayload(
        model: String,
        instructions: String,
        userPrompt: String,
        base64Jpeg: String? = null,
        includeReasoningEffort: Boolean = isReasoningModel(model),
        stream: Boolean = true,
    ): String {
        val obj = buildJsonObject {
            put("model", model.trim())
            if (instructions.isNotBlank()) {
                put("instructions", instructions)
            }
            putJsonArray("input") {
                addJsonObject {
                    put("role", "user")
                    putJsonArray("content") {
                        addJsonObject {
                            put("type", "input_text")
                            put("text", userPrompt)
                        }
                        if (!base64Jpeg.isNullOrBlank()) {
                            addJsonObject {
                                put("type", "input_image")
                                put("image_url", "data:image/jpeg;base64,$base64Jpeg")
                                put("detail", "high")
                            }
                        }
                    }
                }
            }
            if (includeReasoningEffort) {
                putJsonObject("reasoning") {
                    put("effort", "low")
                }
            }
            put("store", false)
            put("stream", stream)
        }
        return obj.toString()
    }

    fun buildChatCompletionsPayload(
        model: String,
        systemPrompt: String,
        userPrompt: String,
        base64Jpeg: String? = null,
        stream: Boolean = true,
        enablePromptCache: Boolean = false,
    ): String {
        val obj = buildJsonObject {
            put("model", model.trim())
            putJsonArray("messages") {
                if (systemPrompt.isNotBlank()) {
                    addJsonObject {
                        put("role", "system")
                        if (enablePromptCache) {
                            putJsonArray("content") {
                                addJsonObject {
                                    put("type", "text")
                                    put("text", systemPrompt)
                                    putJsonObject("cache_control") {
                                        put("type", "ephemeral")
                                    }
                                }
                            }
                        } else {
                            put("content", systemPrompt)
                        }
                    }
                }
                addJsonObject {
                    put("role", "user")
                    if (base64Jpeg.isNullOrBlank()) {
                        put("content", userPrompt)
                    } else {
                        putJsonArray("content") {
                            addJsonObject {
                                put("type", "text")
                                put("text", userPrompt)
                            }
                            addJsonObject {
                                put("type", "image_url")
                                putJsonObject("image_url") {
                                    put("url", "data:image/jpeg;base64,$base64Jpeg")
                                    put("detail", "high")
                                }
                            }
                        }
                    }
                }
            }
            if (!isReasoningModel(model)) {
                put("temperature", 0.15)
            }
            put("stream", stream)
        }
        return obj.toString()
    }

    fun extractSseDeltaOrFinal(dataPayload: String): SseExtraction {
        val trimmed = dataPayload.trim()
        if (trimmed.isEmpty() || trimmed == "[DONE]") return SseExtraction.Empty
        val root = runCatching { json.parseToJsonElement(trimmed) }.getOrNull() as? JsonObject
            ?: return SseExtraction.Empty

        extractErrorMessage(root)?.let { return SseExtraction.Error(it) }

        val eventType = (root["type"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        if (eventType == "response.output_text.delta") {
            val delta = (root["delta"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            if (delta.isNotEmpty()) return SseExtraction.Delta(delta)
        }
        if (eventType == "response.output_text.done") {
            val doneText = (root["text"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            if (doneText.isNotEmpty()) return SseExtraction.Final(doneText)
        }
        if (eventType == "response.completed") {
            val responseObj = root["response"] as? JsonObject
            val finalText = responseObj?.let(::extractResponsesObjectText).orEmpty()
            if (finalText.isNotEmpty()) return SseExtraction.Final(finalText)
        }
        if (eventType == "response.failed" || eventType == "error") {
            val respErr = (root["response"] as? JsonObject)?.let(::extractErrorMessage)
            val msg = respErr ?: (root["message"] as? JsonPrimitive)?.contentOrNull ?: "게이트웨이 응답 오류"
            return SseExtraction.Error(msg)
        }

        val choices = root["choices"] as? JsonArray
        if (choices != null && choices.isNotEmpty()) {
            val first = choices[0] as? JsonObject
            val deltaObj = first?.get("delta") as? JsonObject
            val deltaText = (deltaObj?.get("content") as? JsonPrimitive)?.contentOrNull.orEmpty()
            if (deltaText.isNotEmpty()) return SseExtraction.Delta(deltaText)

            val msgObj = first?.get("message") as? JsonObject
            val fullText = (msgObj?.get("content") as? JsonPrimitive)?.contentOrNull.orEmpty()
            if (fullText.isNotEmpty()) return SseExtraction.Final(fullText)
        }

        return SseExtraction.Empty
    }

    fun extractTextFromJsonBody(rawBody: String): String {
        val root = runCatching { json.parseToJsonElement(rawBody) }.getOrNull() as? JsonObject
            ?: return ""
        extractErrorMessage(root)?.let { error(it) }

        val fromResponses = extractResponsesObjectText(root)
        if (fromResponses.isNotEmpty()) return fromResponses

        val choices = root["choices"] as? JsonArray
        val first = choices?.firstOrNull() as? JsonObject
        val msg = first?.get("message") as? JsonObject
        val contentEl = msg?.get("content")
        return when (contentEl) {
            is JsonPrimitive -> contentEl.contentOrNull.orEmpty()
            is JsonArray -> contentEl.mapNotNull { item ->
                ((item as? JsonObject)?.get("text") as? JsonPrimitive)?.contentOrNull
            }.joinToString("")
            else -> ""
        }
    }

    fun extractErrorMessageFromBody(rawBody: String): String? {
        val root = runCatching { json.parseToJsonElement(rawBody) }.getOrNull() as? JsonObject
            ?: return null
        return extractErrorMessage(root)
    }

    private fun extractResponsesObjectText(obj: JsonObject): String {
        val direct = (obj["output_text"] as? JsonPrimitive)?.contentOrNull
        if (!direct.isNullOrBlank()) return direct

        val outputArr = obj["output"] as? JsonArray ?: return ""
        val sb = StringBuilder()
        for (item in outputArr) {
            val itemObj = item as? JsonObject ?: continue
            val contentArr = itemObj["content"] as? JsonArray ?: continue
            for (part in contentArr) {
                val partObj = part as? JsonObject ?: continue
                val text = (partObj["text"] as? JsonPrimitive)?.contentOrNull
                    ?: (partObj["output_text"] as? JsonPrimitive)?.contentOrNull
                if (!text.isNullOrEmpty()) {
                    sb.append(text)
                }
            }
        }
        return sb.toString()
    }

    private fun extractErrorMessage(root: JsonObject): String? {
        val err = root["error"] ?: return null
        return when (err) {
            is JsonPrimitive -> err.contentOrNull?.takeIf { it.isNotBlank() }
            is JsonObject -> (err["message"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: (err["detail"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            else -> null
        }
    }

    sealed interface SseExtraction {
        data object Empty : SseExtraction
        data class Delta(val text: String) : SseExtraction
        data class Final(val text: String) : SseExtraction
        data class Error(val message: String) : SseExtraction
    }
}
