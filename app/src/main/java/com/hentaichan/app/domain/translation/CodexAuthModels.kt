package com.hentaichan.app.domain.translation

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

enum class CodexGatewaySource(val shortLabel: String) {
    EMBEDDED("Codex 내장"),
    OPENROUTER("OpenRouter"),
    EXTERNAL("외부 URL"),
}

data class CodexOAuthTokens(
    val accessToken: String = "",
    val refreshToken: String = "",
    val accountId: String = "",
    val email: String = "",
    val expiresAtMillis: Long = 0L,
) {
    val isSignedIn: Boolean
        get() = accessToken.isNotBlank() || refreshToken.isNotBlank()

    fun isExpiringSoon(nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (accessToken.isBlank()) return true
        if (expiresAtMillis <= 0L) return false
        return (expiresAtMillis - nowMillis) < EXPIRY_MARGIN_MILLIS
    }

    companion object {
        private const val EXPIRY_MARGIN_MILLIS = 5L * 60L * 1000L
    }
}

sealed interface CodexLoginState {
    data object Idle : CodexLoginState
    data object WaitingForBrowser : CodexLoginState
    data object ExchangingToken : CodexLoginState
    data class Error(val message: String) : CodexLoginState
}

sealed interface EmbeddedGatewayState {
    data object Stopped : EmbeddedGatewayState
    data class Running(val baseUrl: String, val port: Int) : EmbeddedGatewayState
    data class Failed(val message: String) : EmbeddedGatewayState
}

data class CodexPkceChallenge(
    val codeVerifier: String,
    val codeChallenge: String,
    val state: String,
)

data class CodexJwtAccountInfo(
    val accountId: String = "",
    val email: String = "",
    val expiresAtMillis: Long = 0L,
)

data class CodexModelOption(
    val id: String,
    val displayName: String = id,
)

object CodexAuthCodec {

    const val CLIENT_ID = "app_EMoamEEZ73f0CkXaXp7hrann"
    const val AUTHORIZE_URL = "https://auth.openai.com/oauth/authorize"
    const val TOKEN_URL = "https://auth.openai.com/oauth/token"
    const val CALLBACK_PORT = 1455
    const val REDIRECT_URI = "http://localhost:1455/auth/callback"
    const val UPSTREAM_CODEX_RESPONSES_URL = "https://chatgpt.com/backend-api/codex/responses"
    const val UPSTREAM_CODEX_MODELS_BASE_URL = "https://chatgpt.com/backend-api/codex/models"
    const val OPENROUTER_API_BASE_URL = "https://openrouter.ai/api/v1"
    const val DEFAULT_CLIENT_VERSION = "0.180.0"
    const val NPM_LATEST_VERSION_URL = "https://registry.npmjs.org/@openai/codex/latest"
    const val GITHUB_LATEST_RELEASE_URL = "https://api.github.com/repos/openai/codex/releases/latest"
    const val ORIGINATOR_HEADER = "codex_cli_rs"

    private const val SCOPE = "openid profile email offline_access"
    private val semverRegex = Regex("""(\d+)\.(\d+)\.(\d+)""")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val urlEncoder = Base64.getUrlEncoder().withoutPadding()
    private val urlDecoder = Base64.getUrlDecoder()

    fun generatePkceChallenge(): CodexPkceChallenge {
        val random = SecureRandom()
        val verifierBytes = ByteArray(32).also { random.nextBytes(it) }
        val stateBytes = ByteArray(24).also { random.nextBytes(it) }
        val codeVerifier = urlEncoder.encodeToString(verifierBytes)
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(codeVerifier.toByteArray(Charsets.US_ASCII))
        val codeChallenge = urlEncoder.encodeToString(digest)
        val state = urlEncoder.encodeToString(stateBytes)
        return CodexPkceChallenge(
            codeVerifier = codeVerifier,
            codeChallenge = codeChallenge,
            state = state,
        )
    }

    fun buildAuthorizeUrl(pkce: CodexPkceChallenge): String {
        val params = listOf(
            "response_type" to "code",
            "client_id" to CLIENT_ID,
            "redirect_uri" to REDIRECT_URI,
            "scope" to SCOPE,
            "code_challenge" to pkce.codeChallenge,
            "code_challenge_method" to "S256",
            "state" to pkce.state,
            "id_token_add_organizations" to "true",
            "codex_cli_simplified_flow" to "true",
            "originator" to ORIGINATOR_HEADER,
        )
        val query = params.joinToString("&") { (k, v) ->
            "${encodeUrl(k)}=${encodeUrl(v)}"
        }
        return "$AUTHORIZE_URL?$query"
    }

    fun parseCallbackRequestTarget(requestLine: String): Map<String, String> {
        val parts = requestLine.trim().split(' ')
        if (parts.size < 2) return emptyMap()
        val target = parts[1]
        val query = target.substringAfter('?', "")
        if (query.isEmpty()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        for (pair in query.split('&')) {
            if (pair.isEmpty()) continue
            val idx = pair.indexOf('=')
            if (idx <= 0) continue
            val key = decodeUrl(pair.substring(0, idx))
            val value = decodeUrl(pair.substring(idx + 1))
            result[key] = value
        }
        return result
    }

    fun extractJwtAccountInfo(jwt: String): CodexJwtAccountInfo {
        val segments = jwt.trim().split('.')
        if (segments.size < 2) return CodexJwtAccountInfo()
        val payloadJson = runCatching {
            val padded = segments[1].let { s ->
                val rem = s.length % 4
                if (rem == 0) s else s + "=".repeat(4 - rem)
            }
            String(urlDecoder.decode(padded), Charsets.UTF_8)
        }.getOrNull() ?: return CodexJwtAccountInfo()

        val root = runCatching { json.parseToJsonElement(payloadJson) }.getOrNull() as? JsonObject
            ?: return CodexJwtAccountInfo()
        val authClaim = root["https://api.openai.com/auth"] as? JsonObject
        val profileClaim = root["https://api.openai.com/profile"] as? JsonObject

        val accountId = (authClaim?.get("chatgpt_account_id") as? JsonPrimitive)?.contentOrNull.orEmpty()
        val email = (root["email"] as? JsonPrimitive)?.contentOrNull
            ?: (profileClaim?.get("email") as? JsonPrimitive)?.contentOrNull
            ?: ""
        val expSec = (root["exp"] as? JsonPrimitive)?.longOrNull ?: 0L
        return CodexJwtAccountInfo(
            accountId = accountId.trim(),
            email = email.trim(),
            expiresAtMillis = if (expSec > 0L) expSec * 1000L else 0L,
        )
    }

    fun parseTokenResponse(
        rawJson: String,
        fallbackRefreshToken: String = "",
        fallbackAccountId: String = "",
        fallbackEmail: String = "",
        nowMillis: Long = System.currentTimeMillis(),
    ): CodexOAuthTokens {
        val root = json.parseToJsonElement(rawJson) as? JsonObject
            ?: error("OAuth 토큰 응답 형식이 올바르지 않습니다.")
        val accessToken = (root["access_token"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        if (accessToken.isEmpty()) {
            val errDesc = (root["error_description"] as? JsonPrimitive)?.contentOrNull
                ?: (root["error"] as? JsonPrimitive)?.contentOrNull
                ?: "access_token이 비어 있습니다."
            error(errDesc)
        }
        val refreshToken = (root["refresh_token"] as? JsonPrimitive)?.contentOrNull?.trim()
            ?.takeIf { it.isNotEmpty() } ?: fallbackRefreshToken
        val idToken = (root["id_token"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        val expiresInSec = (root["expires_in"] as? JsonPrimitive)?.longOrNull ?: 0L

        val accessInfo = extractJwtAccountInfo(accessToken)
        val idInfo = if (idToken.isNotEmpty()) extractJwtAccountInfo(idToken) else CodexJwtAccountInfo()
        val resolvedExpiry = when {
            expiresInSec > 0L -> nowMillis + expiresInSec * 1000L
            accessInfo.expiresAtMillis > 0L -> accessInfo.expiresAtMillis
            else -> nowMillis + 3600L * 1000L
        }
        return CodexOAuthTokens(
            accessToken = accessToken,
            refreshToken = refreshToken,
            accountId = accessInfo.accountId.ifBlank { idInfo.accountId }.ifBlank { fallbackAccountId },
            email = idInfo.email.ifBlank { accessInfo.email }.ifBlank { fallbackEmail },
            expiresAtMillis = resolvedExpiry,
        )
    }

    fun parseAuthJsonFile(rawJson: String): CodexOAuthTokens {
        val root = json.parseToJsonElement(rawJson) as? JsonObject
            ?: error("올바른 Codex auth.json 형식이 아닙니다.")
        val tokensObj = (root["tokens"] as? JsonObject) ?: root
        val accessToken = (tokensObj["access_token"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        val refreshToken = (tokensObj["refresh_token"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        val idToken = (tokensObj["id_token"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        val explicitAccountId = (tokensObj["account_id"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

        if (accessToken.isEmpty() && refreshToken.isEmpty()) {
            error("auth.json에서 access_token 또는 refresh_token을 찾지 못했습니다.")
        }

        val accessInfo = if (accessToken.isNotEmpty()) extractJwtAccountInfo(accessToken) else CodexJwtAccountInfo()
        val idInfo = if (idToken.isNotEmpty()) extractJwtAccountInfo(idToken) else CodexJwtAccountInfo()

        return CodexOAuthTokens(
            accessToken = accessToken,
            refreshToken = refreshToken,
            accountId = explicitAccountId.ifBlank { accessInfo.accountId }.ifBlank { idInfo.accountId },
            email = idInfo.email.ifBlank { accessInfo.email },
            expiresAtMillis = accessInfo.expiresAtMillis,
        )
    }

    fun normalizeResponsesBodyForCodexUpstream(rawJson: String): String {
        val root = json.parseToJsonElement(rawJson) as? JsonObject ?: return rawJson
        val normalized = buildJsonObject {
            for ((k, v) in root) {
                if (k == "store" || k == "stream" || k == "temperature" || k == "max_output_tokens") {
                    continue
                }
                put(k, v)
            }
            if (!root.containsKey("instructions")) {
                put("instructions", "You are a helpful assistant.")
            }
            put("store", false)
            put("stream", true)
        }
        return normalized.toString()
    }

    fun convertChatCompletionsToCodexResponses(rawChatJson: String): String {
        val root = json.parseToJsonElement(rawChatJson) as? JsonObject
            ?: error("Chat Completions 요청 형식이 올바르지 않습니다.")
        val model = (root["model"] as? JsonPrimitive)?.contentOrNull?.trim()
            ?.takeIf { it.isNotEmpty() } ?: LocalTranslationSettings.DEFAULT_CODEX_MODEL
        val messages = root["messages"] as? JsonArray ?: JsonArray(emptyList())

        val systemParts = mutableListOf<String>()
        val inputItems = mutableListOf<JsonObject>()

        for (el in messages) {
            val msg = el as? JsonObject ?: continue
            val role = (msg["role"] as? JsonPrimitive)?.contentOrNull?.lowercase().orEmpty()
            val contentEl = msg["content"]

            if (role == "system" || role == "developer") {
                val text = extractPlainTextContent(contentEl)
                if (text.isNotBlank()) systemParts.add(text)
                continue
            }

            val mappedRole = if (role == "assistant") "assistant" else "user"
            val item = buildJsonObject {
                put("role", mappedRole)
                putJsonArray("content") {
                    when (contentEl) {
                        is JsonPrimitive -> {
                            val text = contentEl.contentOrNull.orEmpty()
                            if (text.isNotEmpty()) {
                                addJsonObject {
                                    put("type", if (mappedRole == "assistant") "output_text" else "input_text")
                                    put("text", text)
                                }
                            }
                        }
                        is JsonArray -> {
                            for (partEl in contentEl) {
                                val part = partEl as? JsonObject ?: continue
                                val type = (part["type"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                                when (type) {
                                    "text", "input_text" -> {
                                        val text = (part["text"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                                        if (text.isNotEmpty()) {
                                            addJsonObject {
                                                put("type", "input_text")
                                                put("text", text)
                                            }
                                        }
                                    }
                                    "image_url", "input_image" -> {
                                        val urlVal = part["image_url"]
                                        val resolvedUrl = when (urlVal) {
                                            is JsonPrimitive -> urlVal.contentOrNull.orEmpty()
                                            is JsonObject -> (urlVal["url"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                                            else -> ""
                                        }
                                        if (resolvedUrl.isNotEmpty()) {
                                            addJsonObject {
                                                put("type", "input_image")
                                                put("image_url", resolvedUrl)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        else -> Unit
                    }
                }
            }
            inputItems.add(item)
        }

        val instructions = systemParts.joinToString("\n").ifBlank { "You are a helpful assistant." }
        return buildJsonObject {
            put("model", model)
            put("instructions", instructions)
            putJsonArray("input") {
                inputItems.forEach { add(it) }
            }
            put("store", false)
            put("stream", true)
        }.toString()
    }

    private fun extractPlainTextContent(contentEl: kotlinx.serialization.json.JsonElement?): String {
        return when (contentEl) {
            is JsonPrimitive -> contentEl.contentOrNull.orEmpty()
            is JsonArray -> contentEl.mapNotNull { part ->
                ((part as? JsonObject)?.get("text") as? JsonPrimitive)?.contentOrNull
            }.joinToString("\n")
            else -> ""
        }
    }

    fun normalizeClientVersion(raw: String): String? {
        val match = semverRegex.find(raw.trim()) ?: return null
        val major = match.groupValues[1].toIntOrNull() ?: return null
        val minor = match.groupValues[2].toIntOrNull() ?: return null
        val patch = match.groupValues[3].toIntOrNull() ?: return null
        return "$major.$minor.$patch"
    }

    fun compareSemver(a: String, b: String): Int {
        val pa = normalizeClientVersion(a)?.split('.')?.mapNotNull { it.toIntOrNull() } ?: listOf(0, 0, 0)
        val pb = normalizeClientVersion(b)?.split('.')?.mapNotNull { it.toIntOrNull() } ?: listOf(0, 0, 0)
        for (i in 0..2) {
            val diff = pa.getOrElse(i) { 0 }.compareTo(pb.getOrElse(i) { 0 })
            if (diff != 0) return diff
        }
        return 0
    }

    fun maxSemver(a: String?, b: String?): String {
        val na = a?.let(::normalizeClientVersion)
        val nb = b?.let(::normalizeClientVersion)
        return when {
            na == null && nb == null -> DEFAULT_CLIENT_VERSION
            na == null -> nb!!
            nb == null -> na
            compareSemver(na, nb) >= 0 -> na
            else -> nb
        }
    }

    fun parseVersionFromFeedJson(rawJson: String): String? {
        val root = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() as? JsonObject
            ?: return null
        val candidate = (root["version"] as? JsonPrimitive)?.contentOrNull
            ?: (root["tag_name"] as? JsonPrimitive)?.contentOrNull
            ?: (root["name"] as? JsonPrimitive)?.contentOrNull
            ?: return null
        return normalizeClientVersion(candidate)
    }

    fun extractHighestMinimalClientVersion(rawModelsJson: String): String? {
        val root = runCatching { json.parseToJsonElement(rawModelsJson) }.getOrNull() as? JsonObject
            ?: return null
        val entries = (root["models"] as? JsonArray) ?: (root["data"] as? JsonArray) ?: return null
        var highest: String? = null
        for (el in entries) {
            val obj = el as? JsonObject ?: continue
            val minVer = (obj["minimal_client_version"] as? JsonPrimitive)?.contentOrNull
                ?.let(::normalizeClientVersion) ?: continue
            if (highest == null || compareSemver(minVer, highest) > 0) {
                highest = minVer
            }
        }
        return highest
    }

    fun buildModelsUrl(
        baseUrl: String = UPSTREAM_CODEX_MODELS_BASE_URL,
        clientVersion: String = DEFAULT_CLIENT_VERSION,
    ): String {
        val cleanBase = baseUrl.trim()
        if (cleanBase.contains("client_version=", ignoreCase = true)) return cleanBase
        val normalized = normalizeClientVersion(clientVersion) ?: DEFAULT_CLIENT_VERSION
        val separator = if ('?' in cleanBase) '&' else '?'
        return "$cleanBase${separator}client_version=${encodeUrl(normalized)}"
    }

    fun buildUserAgent(clientVersion: String = DEFAULT_CLIENT_VERSION): String {
        val normalized = normalizeClientVersion(clientVersion) ?: DEFAULT_CLIENT_VERSION
        return "$ORIGINATOR_HEADER/$normalized"
    }

    private fun encodeUrl(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun decodeUrl(value: String): String = runCatching {
        URLDecoder.decode(value, "UTF-8")
    }.getOrDefault(value)
}
