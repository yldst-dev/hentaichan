package com.hentaichan.app.data.translation

import com.hentaichan.app.domain.translation.CodexAuthCodec
import com.hentaichan.app.domain.translation.CodexGatewayCodec
import com.hentaichan.app.domain.translation.CodexOAuthTokens
import com.hentaichan.app.domain.translation.EmbeddedGatewayState
import com.hentaichan.app.domain.translation.LocalTranslationSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.addJsonObject
import okhttp3.Call
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ProxySelector
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EmbeddedCodexGatewayServer internal constructor(
    private val tokenProvider: suspend (forceRefresh: Boolean) -> CodexOAuthTokens,
    private val clientVersionProvider: suspend (forceRefresh: Boolean) -> String,
    private val onObservedMinimalVersion: suspend (String) -> Unit,
    private val upstreamUrl: String,
    private val upstreamModelsBaseUrl: String,
    private val preferredPort: Int,
    dns: Dns,
    proxySelector: ProxySelector,
) {
    @Inject
    constructor(
        codexOAuthManager: CodexOAuthManager,
        codexVersionManager: CodexVersionManager,
        dns: Dns,
        proxySelector: ProxySelector,
    ) : this(
        tokenProvider = { force -> codexOAuthManager.ensureValidTokens(forceRefresh = force) },
        clientVersionProvider = { force -> codexVersionManager.resolveClientVersion(forceRefresh = force) },
        onObservedMinimalVersion = { candidate -> codexVersionManager.bumpVersionIfNewer(candidate) },
        upstreamUrl = CodexAuthCodec.UPSTREAM_CODEX_RESPONSES_URL,
        upstreamModelsBaseUrl = CodexAuthCodec.UPSTREAM_CODEX_MODELS_BASE_URL,
        preferredPort = DEFAULT_PORT,
        dns = dns,
        proxySelector = proxySelector,
    )

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, _ -> },
    )
    private val lifecycleLock = Any()
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    private val upstreamClient = OkHttpClient.Builder()
        .dns(dns)
        .proxySelector(proxySelector)
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    private val _state = MutableStateFlow<EmbeddedGatewayState>(EmbeddedGatewayState.Stopped)
    val state: StateFlow<EmbeddedGatewayState> = _state.asStateFlow()

    @Volatile
    private var activeSessionToken: String = ""

    val sessionToken: String
        get() = activeSessionToken

    fun ensureStarted(): String {
        synchronized(lifecycleLock) {
            val active = serverSocket
            if (active != null && !active.isClosed) {
                val url = "http://127.0.0.1:${active.localPort}/v1"
                _state.value = EmbeddedGatewayState.Running(baseUrl = url, port = active.localPort)
                return url
            }

            activeSessionToken = generateSessionToken()
            val bound = bindLoopbackSocket()
            serverSocket = bound
            val baseUrl = "http://127.0.0.1:${bound.localPort}/v1"
            _state.value = EmbeddedGatewayState.Running(baseUrl = baseUrl, port = bound.localPort)

            scope.launch {
                runCatching { clientVersionProvider(false) }
            }

            acceptJob = scope.launch {
                while (!bound.isClosed) {
                    val client = try {
                        bound.accept()
                    } catch (_: Exception) {
                        break
                    }
                    scope.launch {
                        handleClient(client)
                    }
                }
            }
            return baseUrl
        }
    }

    fun stop() {
        synchronized(lifecycleLock) {
            acceptJob?.cancel()
            acceptJob = null
            runCatching { serverSocket?.close() }
            serverSocket = null
            activeSessionToken = ""
            _state.value = EmbeddedGatewayState.Stopped
        }
    }

    private fun bindLoopbackSocket(): ServerSocket {
        val loopback = InetAddress.getByName("127.0.0.1")
        return runCatching {
            ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(loopback, preferredPort))
            }
        }.getOrElse {
            ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(loopback, 0))
            }
        }
    }

    private suspend fun handleClient(socket: Socket) {
        try {
            socket.use { client ->
                client.soTimeout = 90_000
                val input = BufferedInputStream(client.getInputStream())
                val output = client.getOutputStream()

                val request = readHttpRequest(input) ?: return
                val path = request.path.substringBefore('?')

                when {
                    request.method == "GET" && (path == "/health" || path == "/") -> {
                        writeJsonResponse(output, 200, """{"status":"ok","gateway":"embedded-codex"}""")
                    }
                    !isAuthorizedClient(request.headers) -> {
                        writeErrorJson(output, 401, "로컬 게이트웨이 세션 인증에 실패했습니다.")
                    }
                    request.method == "GET" && (path == "/v1/models" || path == "/models") -> {
                        forwardModelsRequest(output)
                    }
                    request.method == "POST" && (path == "/v1/responses" || path == "/responses") -> {
                        forwardResponsesRequest(request.bodyText, output, adaptToChatSse = false)
                    }
                    request.method == "POST" && (path == "/v1/chat/completions" || path == "/chat/completions") -> {
                        val converted = runCatching {
                            CodexAuthCodec.convertChatCompletionsToCodexResponses(request.bodyText)
                        }.getOrElse { err ->
                            writeErrorJson(output, 400, err.localizedMessage ?: "잘못된 요청 본문입니다.")
                            return
                        }
                        forwardResponsesRequest(converted, output, adaptToChatSse = true)
                    }
                    else -> {
                        writeErrorJson(output, 404, "지원하지 않는 게이트웨이 경로입니다: $path")
                    }
                }
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: IOException) {
        } catch (_: Throwable) {
        }
    }

    private suspend fun forwardModelsRequest(output: OutputStream) {
        var activeTokens = runCatching { tokenProvider(false) }.getOrElse { err ->
            writeErrorJson(output, 401, err.localizedMessage ?: "OpenAI Codex 로그인이 필요합니다.")
            return
        }
        var clientVersion = runCatching { clientVersionProvider(false) }
            .getOrDefault(CodexAuthCodec.DEFAULT_CLIENT_VERSION)

        var upstreamResponse = runCatching {
            val url = CodexAuthCodec.buildModelsUrl(upstreamModelsBaseUrl, clientVersion)
            executeUpstreamGet(url, activeTokens, clientVersion)
        }.getOrElse { err ->
            writeErrorJson(output, 502, err.localizedMessage ?: "상위 Codex 모델 목록 연결 실패")
            return
        }

        if (upstreamResponse.code == 401 && activeTokens.refreshToken.isNotBlank()) {
            upstreamResponse.close()
            activeTokens = runCatching { tokenProvider(true) }.getOrElse { err ->
                writeErrorJson(output, 401, err.localizedMessage ?: "Codex 토큰 갱신 실패")
                return
            }
            upstreamResponse = runCatching {
                val url = CodexAuthCodec.buildModelsUrl(upstreamModelsBaseUrl, clientVersion)
                executeUpstreamGet(url, activeTokens, clientVersion)
            }.getOrElse { err ->
                writeErrorJson(output, 502, err.localizedMessage ?: "상위 Codex 모델 목록 재연결 실패")
                return
            }
        }

        if (upstreamResponse.code == 400 || upstreamResponse.code == 426) {
            val refreshedVersion = runCatching { clientVersionProvider(true) }.getOrDefault(clientVersion)
            if (CodexAuthCodec.compareSemver(refreshedVersion, clientVersion) > 0) {
                upstreamResponse.close()
                clientVersion = refreshedVersion
                upstreamResponse = runCatching {
                    val url = CodexAuthCodec.buildModelsUrl(upstreamModelsBaseUrl, clientVersion)
                    executeUpstreamGet(url, activeTokens, clientVersion)
                }.getOrElse { err ->
                    writeErrorJson(output, 502, err.localizedMessage ?: "상위 Codex 모델 목록 재연결 실패")
                    return
                }
            }
        }

        upstreamResponse.use { res ->
            val rawBody = runCatching { res.body?.string().orEmpty() }.getOrDefault("")
            if (!res.isSuccessful) {
                val fallbackMsg = rawBody.ifBlank { """{"error":{"message":"Codex 모델 목록 오류 (HTTP ${res.code})"}}""" }
                writeRawResponse(
                    output = output,
                    statusCode = res.code,
                    contentType = res.header("Content-Type") ?: "application/json; charset=utf-8",
                    bodyBytes = fallbackMsg.toByteArray(Charsets.UTF_8),
                )
                return
            }

            CodexAuthCodec.extractHighestMinimalClientVersion(rawBody)?.let { observedMin ->
                runCatching { onObservedMinimalVersion(observedMin) }
            }

            val parsed = CodexGatewayCodec.parseModelsListResponse(rawBody)
            val modelsJson = buildJsonObject {
                put("object", "list")
                putJsonArray("data") {
                    if (parsed.isNotEmpty()) {
                        parsed.forEach { option ->
                            addJsonObject {
                                put("id", option.id)
                                put("display_name", option.displayName)
                                put("object", "model")
                                put("owned_by", "openai-codex")
                            }
                        }
                    } else {
                        LocalTranslationSettings.CODEX_MODEL_PRESETS.forEach { id ->
                            addJsonObject {
                                put("id", id)
                                put("display_name", id)
                                put("object", "model")
                                put("owned_by", "openai-codex")
                            }
                        }
                    }
                }
            }.toString()
            writeJsonResponse(output, 200, modelsJson)
        }
    }

    private suspend fun forwardResponsesRequest(
        rawResponsesBody: String,
        output: OutputStream,
        adaptToChatSse: Boolean,
    ) {
        val normalizedBody = runCatching {
            CodexAuthCodec.normalizeResponsesBodyForCodexUpstream(rawResponsesBody)
        }.getOrElse { err ->
            writeErrorJson(output, 400, err.localizedMessage ?: "요청 JSON 파싱 오류")
            return
        }

        val initialTokens = runCatching { tokenProvider(false) }.getOrElse { err ->
            writeErrorJson(output, 401, err.localizedMessage ?: "OpenAI Codex 로그인이 필요합니다.")
            return
        }
        val clientVersion = runCatching { clientVersionProvider(false) }
            .getOrDefault(CodexAuthCodec.DEFAULT_CLIENT_VERSION)

        var activeCall = newUpstreamPostCall(normalizedBody, initialTokens, clientVersion)
        var upstreamResponse = runCatching {
            activeCall.execute()
        }.getOrElse { err ->
            writeErrorJson(output, 502, err.localizedMessage ?: "상위 Codex 서버 연결 실패")
            return
        }

        if (upstreamResponse.code == 401 && initialTokens.refreshToken.isNotBlank()) {
            upstreamResponse.close()
            val refreshed = runCatching { tokenProvider(true) }.getOrElse { err ->
                writeErrorJson(output, 401, err.localizedMessage ?: "Codex 토큰 갱신 실패")
                return
            }
            activeCall = newUpstreamPostCall(normalizedBody, refreshed, clientVersion)
            upstreamResponse = runCatching {
                activeCall.execute()
            }.getOrElse { err ->
                writeErrorJson(output, 502, err.localizedMessage ?: "상위 Codex 서버 재연결 실패")
                return
            }
        }

        try {
            upstreamResponse.use { res ->
                if (!res.isSuccessful) {
                    val errBody = runCatching { res.body?.string().orEmpty() }.getOrDefault("")
                    val fallbackMsg = errBody.ifBlank { """{"error":{"message":"Codex 상위 오류 (HTTP ${res.code})"}}""" }
                    writeRawResponse(
                        output = output,
                        statusCode = res.code,
                        contentType = res.header("Content-Type") ?: "application/json; charset=utf-8",
                        bodyBytes = fallbackMsg.toByteArray(Charsets.UTF_8),
                    )
                    return
                }

                val body = res.body ?: run {
                    writeErrorJson(output, 502, "상위 응답 본문이 비어 있습니다.")
                    return
                }
                val contentType = res.header("Content-Type") ?: "text/event-stream; charset=utf-8"

                if (!adaptToChatSse) {
                    writeChunkedHeaders(output, 200, contentType)
                    val source = body.byteStream()
                    val buffer = ByteArray(4096)
                    while (true) {
                        val read = source.read(buffer)
                        if (read <= 0) break
                        writeChunk(output, buffer, read)
                    }
                    finishChunked(output)
                    return
                }

                writeChunkedHeaders(output, 200, "text/event-stream; charset=utf-8")
                val source = body.source()
                var emittedAny = false
                while (true) {
                    val line = source.readUtf8Line() ?: break
                    if (!line.startsWith("data:")) continue
                    val data = line.removePrefix("data:").trim()
                    if (data.isEmpty() || data == "[DONE]") continue
                    when (val extracted = CodexGatewayCodec.extractSseDeltaOrFinal(data)) {
                        is CodexGatewayCodec.SseExtraction.Delta -> {
                            emittedAny = true
                            val sseLine = buildChatDeltaSseLine(extracted.text)
                            val bytes = sseLine.toByteArray(Charsets.UTF_8)
                            writeChunk(output, bytes, bytes.size)
                        }
                        is CodexGatewayCodec.SseExtraction.Final -> {
                            if (!emittedAny && extracted.text.isNotEmpty()) {
                                emittedAny = true
                                val sseLine = buildChatDeltaSseLine(extracted.text)
                                val bytes = sseLine.toByteArray(Charsets.UTF_8)
                                writeChunk(output, bytes, bytes.size)
                            }
                        }
                        is CodexGatewayCodec.SseExtraction.Error -> {
                            val errChunk = "data: ${buildJsonObject { put("error", buildJsonObject { put("message", extracted.message) }) }}\n\n"
                            val bytes = errChunk.toByteArray(Charsets.UTF_8)
                            writeChunk(output, bytes, bytes.size)
                        }
                        CodexGatewayCodec.SseExtraction.Empty -> Unit
                    }
                }
                val doneBytes = "data: [DONE]\n\n".toByteArray(Charsets.UTF_8)
                writeChunk(output, doneBytes, doneBytes.size)
                finishChunked(output)
            }
        } catch (io: IOException) {
            activeCall.cancel()
            throw io
        }
    }

    private fun executeUpstreamGet(url: String, tokens: CodexOAuthTokens, clientVersion: String): Response {
        val builder = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${tokens.accessToken}")
            .header("OpenAI-Beta", "responses=experimental")
            .header("originator", CodexAuthCodec.ORIGINATOR_HEADER)
            .header("User-Agent", CodexAuthCodec.buildUserAgent(clientVersion))
            .header("Accept", "application/json")
            .get()

        if (tokens.accountId.isNotBlank()) {
            builder.header("ChatGPT-Account-ID", tokens.accountId)
        }
        return upstreamClient.newCall(builder.build()).execute()
    }

    private fun newUpstreamPostCall(bodyJson: String, tokens: CodexOAuthTokens, clientVersion: String): Call {
        val builder = Request.Builder()
            .url(upstreamUrl)
            .header("Authorization", "Bearer ${tokens.accessToken}")
            .header("OpenAI-Beta", "responses=experimental")
            .header("originator", CodexAuthCodec.ORIGINATOR_HEADER)
            .header("User-Agent", CodexAuthCodec.buildUserAgent(clientVersion))
            .header("Accept", "text/event-stream")
            .header("Content-Type", "application/json")
            .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))

        if (tokens.accountId.isNotBlank()) {
            builder.header("ChatGPT-Account-ID", tokens.accountId)
        }
        return upstreamClient.newCall(builder.build())
    }

    private fun buildChatDeltaSseLine(deltaText: String): String {
        val obj = buildJsonObject {
            putJsonArray("choices") {
                addJsonObject {
                    put("index", 0)
                    put(
                        "delta",
                        buildJsonObject {
                            put("content", deltaText)
                        },
                    )
                }
            }
        }
        return "data: $obj\n\n"
    }

    private fun readHttpRequest(input: BufferedInputStream): LocalHttpRequest? {
        val requestLine = readAsciiLine(input) ?: return null
        val parts = requestLine.trim().split(' ')
        if (parts.size < 2) return null
        val method = parts[0].uppercase()
        val path = parts[1]

        var contentLength = 0
        val headers = HashMap<String, String>()
        while (true) {
            val line = readAsciiLine(input) ?: break
            if (line.isEmpty()) break
            val colon = line.indexOf(':')
            if (colon > 0) {
                val name = line.substring(0, colon).trim().lowercase()
                val value = line.substring(colon + 1).trim()
                headers[name] = value
                if (name == "content-length") {
                    contentLength = value.toIntOrNull()?.coerceIn(0, MAX_REQUEST_BODY_BYTES) ?: 0
                }
            }
        }

        val bodyBytes = if (contentLength > 0) {
            val buf = ByteArray(contentLength)
            var offset = 0
            while (offset < contentLength) {
                val read = input.read(buf, offset, contentLength - offset)
                if (read <= 0) break
                offset += read
            }
            if (offset == contentLength) buf else buf.copyOf(offset)
        } else {
            ByteArray(0)
        }

        return LocalHttpRequest(
            method = method,
            path = path,
            headers = headers,
            bodyText = bodyBytes.toString(Charsets.UTF_8),
        )
    }

    private fun isAuthorizedClient(headers: Map<String, String>): Boolean {
        val expected = activeSessionToken
        if (expected.isEmpty()) return false
        val provided = headers[SESSION_TOKEN_HEADER.lowercase()]?.trim().orEmpty()
        if (provided.isEmpty()) return false
        return MessageDigest.isEqual(
            expected.toByteArray(Charsets.US_ASCII),
            provided.toByteArray(Charsets.US_ASCII),
        )
    }

    private fun generateSessionToken(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private fun readAsciiLine(input: BufferedInputStream): String? {
        val out = ByteArrayOutputStream(128)
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (out.size() == 0) null else out.toString("UTF-8")
            }
            if (b == '\n'.code) {
                val bytes = out.toByteArray()
                val len = if (bytes.isNotEmpty() && bytes.last() == '\r'.code.toByte()) bytes.size - 1 else bytes.size
                return String(bytes, 0, len, Charsets.UTF_8)
            }
            if (out.size() < 16 * 1024) {
                out.write(b)
            }
        }
    }

    private fun writeJsonResponse(output: OutputStream, statusCode: Int, jsonBody: String) {
        writeRawResponse(output, statusCode, "application/json; charset=utf-8", jsonBody.toByteArray(Charsets.UTF_8))
    }

    private fun writeErrorJson(output: OutputStream, statusCode: Int, message: String) {
        val payload = buildJsonObject {
            put(
                "error",
                buildJsonObject {
                    put("message", message)
                },
            )
        }.toString()
        writeJsonResponse(output, statusCode, payload)
    }

    private fun writeRawResponse(
        output: OutputStream,
        statusCode: Int,
        contentType: String,
        bodyBytes: ByteArray,
    ) {
        val headers = "HTTP/1.1 $statusCode ${statusReason(statusCode)}\r\n" +
            "Content-Type: $contentType\r\n" +
            "Content-Length: ${bodyBytes.size}\r\n" +
            "Connection: close\r\n\r\n"
        output.write(headers.toByteArray(Charsets.US_ASCII))
        output.write(bodyBytes)
        output.flush()
    }

    private fun writeChunkedHeaders(output: OutputStream, statusCode: Int, contentType: String) {
        val headers = "HTTP/1.1 $statusCode ${statusReason(statusCode)}\r\n" +
            "Content-Type: $contentType\r\n" +
            "Transfer-Encoding: chunked\r\n" +
            "Cache-Control: no-cache\r\n" +
            "Connection: close\r\n\r\n"
        output.write(headers.toByteArray(Charsets.US_ASCII))
        output.flush()
    }

    private fun writeChunk(output: OutputStream, data: ByteArray, length: Int) {
        if (length <= 0) return
        val prefix = "${Integer.toHexString(length)}\r\n".toByteArray(Charsets.US_ASCII)
        output.write(prefix)
        output.write(data, 0, length)
        output.write(CRLF)
        output.flush()
    }

    private fun finishChunked(output: OutputStream) {
        output.write(CHUNK_END)
        output.flush()
    }

    private fun statusReason(code: Int): String = when (code) {
        200 -> "OK"
        400 -> "Bad Request"
        401 -> "Unauthorized"
        403 -> "Forbidden"
        404 -> "Not Found"
        429 -> "Too Many Requests"
        502 -> "Bad Gateway"
        else -> "Error"
    }

    private data class LocalHttpRequest(
        val method: String,
        val path: String,
        val headers: Map<String, String>,
        val bodyText: String,
    )

    companion object {
        const val DEFAULT_PORT = 18317
        const val SESSION_TOKEN_HEADER = "X-Gateway-Token"
        private const val MAX_REQUEST_BODY_BYTES = 12 * 1024 * 1024
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val CRLF = "\r\n".toByteArray(Charsets.US_ASCII)
        private val CHUNK_END = "0\r\n\r\n".toByteArray(Charsets.US_ASCII)
    }
}
