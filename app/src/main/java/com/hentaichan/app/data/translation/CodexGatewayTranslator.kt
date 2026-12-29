package com.hentaichan.app.data.translation

import com.hentaichan.app.domain.translation.CodexGatewayCodec
import com.hentaichan.app.domain.translation.CodexModelOption
import com.hentaichan.app.domain.translation.CodexWireApi
import com.hentaichan.app.domain.translation.LlmTranslationOutput
import com.hentaichan.app.domain.translation.VisionBubbleTranslator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.net.ProxySelector
import java.util.Base64
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Singleton
class CodexGatewayTranslator @Inject constructor(
    dns: Dns,
    proxySelector: ProxySelector,
) : VisionBubbleTranslator {

    private val client = OkHttpClient.Builder()
        .dns(dns)
        .proxySelector(proxySelector)
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    override suspend fun translateBubbleSheet(
        gatewayUrl: String,
        apiKey: String,
        model: String,
        wireApi: CodexWireApi,
        systemPrompt: String,
        userPrompt: String,
        sheetJpegBytes: ByteArray,
        extraHeaders: Map<String, String>,
        onPartialText: (String) -> Unit,
    ): LlmTranslationOutput = withContext(Dispatchers.IO) {
        val base64Jpeg = Base64.getEncoder().encodeToString(sheetJpegBytes)
        executeWithFallback(
            gatewayUrl = gatewayUrl,
            apiKey = apiKey,
            model = model,
            wireApi = wireApi,
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            base64Jpeg = base64Jpeg,
            extraHeaders = extraHeaders,
            onPartialText = onPartialText,
        )
    }

    override suspend fun testConnection(
        gatewayUrl: String,
        apiKey: String,
        model: String,
        wireApi: CodexWireApi,
        extraHeaders: Map<String, String>,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val start = System.currentTimeMillis()
            val out = executeWithFallback(
                gatewayUrl = gatewayUrl,
                apiKey = apiKey,
                model = model,
                wireApi = wireApi,
                systemPrompt = "Reply with OK only.",
                userPrompt = "OK",
                base64Jpeg = null,
                extraHeaders = extraHeaders,
                onPartialText = {},
            )
            val elapsed = System.currentTimeMillis() - start
            "연결 성공 (${elapsed}ms · ${out.activeBackendLabel})"
        }
    }

    override suspend fun fetchAvailableModels(
        gatewayUrl: String,
        apiKey: String,
        requireVision: Boolean,
        extraHeaders: Map<String, String>,
    ): Result<List<CodexModelOption>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = gatewayUrl.trim()
            if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
                error("게이트웨이 주소는 http:// 또는 https://로 시작해야 합니다.")
            }
            val endpoint = CodexGatewayCodec.resolveModelsEndpointUrl(cleanUrl)
            val requestBuilder = Request.Builder()
                .url(endpoint)
                .header("Accept", "application/json")
                .get()
            if (isOpenRouterUrl(cleanUrl)) {
                requestBuilder
                    .header("HTTP-Referer", OPENROUTER_REFERER)
                    .header("X-Title", OPENROUTER_TITLE)
            }
            for ((k, v) in extraHeaders) {
                if (k.isNotBlank() && v.isNotBlank()) requestBuilder.header(k, v)
            }
            val trimmedKey = apiKey.trim()
            if (trimmedKey.isNotEmpty()) {
                requestBuilder.header("Authorization", "Bearer $trimmedKey")
            }
            val call = client.newCall(requestBuilder.build())
            awaitResponse(call).use { res ->
                val rawBody = runCatching { res.body?.string().orEmpty() }.getOrDefault("")
                if (!res.isSuccessful) {
                    val parsedErr = CodexGatewayCodec.extractErrorMessageFromBody(rawBody)
                    error(parsedErr ?: "모델 목록 조회 실패 (HTTP ${res.code})")
                }
                val models = CodexGatewayCodec.parseModelsListResponse(rawBody, requireVision = requireVision)
                if (models.isEmpty()) {
                    error("사용 가능한 비전 모델 목록이 비어 있습니다.")
                }
                models
            }
        }
    }

    private suspend fun executeWithFallback(
        gatewayUrl: String,
        apiKey: String,
        model: String,
        wireApi: CodexWireApi,
        systemPrompt: String,
        userPrompt: String,
        base64Jpeg: String?,
        extraHeaders: Map<String, String>,
        onPartialText: (String) -> Unit,
    ): LlmTranslationOutput {
        val cleanUrl = gatewayUrl.trim()
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            error("Codex 게이트웨이 주소는 http:// 또는 https://로 시작해야 합니다.")
        }
        val cleanModel = model.trim()
        if (cleanModel.isEmpty()) {
            error("Codex 모델 이름을 입력해 주세요.")
        }

        val effectiveApi = CodexGatewayCodec.inferEffectiveWireApi(cleanUrl, wireApi)
        val explicitEndpoint = cleanUrl.trimEnd('/').lowercase().let {
            it.endsWith("/responses") || it.endsWith("/chat/completions")
        }

        try {
            return executeSingle(
                gatewayUrl = cleanUrl,
                apiKey = apiKey,
                model = cleanModel,
                wireApi = effectiveApi,
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                base64Jpeg = base64Jpeg,
                includeReasoningEffort = CodexGatewayCodec.isReasoningModel(cleanModel),
                extraHeaders = extraHeaders,
                onPartialText = onPartialText,
            )
        } catch (e: GatewayHttpException) {
            if (effectiveApi == CodexWireApi.RESPONSES && e.code == 400 && e.body.contains("reasoning", ignoreCase = true)) {
                return executeSingle(
                    gatewayUrl = cleanUrl,
                    apiKey = apiKey,
                    model = cleanModel,
                    wireApi = CodexWireApi.RESPONSES,
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    base64Jpeg = base64Jpeg,
                    includeReasoningEffort = false,
                    extraHeaders = extraHeaders,
                    onPartialText = onPartialText,
                )
            }
            if (!explicitEndpoint && effectiveApi == CodexWireApi.RESPONSES && (e.code == 404 || e.code == 405)) {
                return executeSingle(
                    gatewayUrl = cleanUrl,
                    apiKey = apiKey,
                    model = cleanModel,
                    wireApi = CodexWireApi.CHAT_COMPLETIONS,
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    base64Jpeg = base64Jpeg,
                    includeReasoningEffort = false,
                    extraHeaders = extraHeaders,
                    onPartialText = onPartialText,
                )
            }
            val parsedError = CodexGatewayCodec.extractErrorMessageFromBody(e.body)
            error(parsedError ?: "Codex 게이트웨이 오류 (HTTP ${e.code})")
        }
    }

    private suspend fun executeSingle(
        gatewayUrl: String,
        apiKey: String,
        model: String,
        wireApi: CodexWireApi,
        systemPrompt: String,
        userPrompt: String,
        base64Jpeg: String?,
        includeReasoningEffort: Boolean,
        extraHeaders: Map<String, String>,
        onPartialText: (String) -> Unit,
    ): LlmTranslationOutput {
        val endpoint = CodexGatewayCodec.resolveEndpointUrl(gatewayUrl, wireApi)
        val openRouter = isOpenRouterUrl(gatewayUrl)
        val payloadJson = when (wireApi) {
            CodexWireApi.RESPONSES -> CodexGatewayCodec.buildResponsesPayload(
                model = model,
                instructions = systemPrompt,
                userPrompt = userPrompt,
                base64Jpeg = base64Jpeg,
                includeReasoningEffort = includeReasoningEffort,
                stream = true,
            )
            CodexWireApi.CHAT_COMPLETIONS -> CodexGatewayCodec.buildChatCompletionsPayload(
                model = model,
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                base64Jpeg = base64Jpeg,
                stream = true,
                enablePromptCache = openRouter && systemPrompt.length >= 256,
            )
        }

        val requestBuilder = Request.Builder()
            .url(endpoint)
            .header("Accept", "text/event-stream, application/json")
            .header("Content-Type", "application/json")
            .post(payloadJson.toRequestBody(JSON_MEDIA_TYPE))

        if (openRouter) {
            requestBuilder
                .header("HTTP-Referer", OPENROUTER_REFERER)
                .header("X-Title", OPENROUTER_TITLE)
        }
        for ((k, v) in extraHeaders) {
            if (k.isNotBlank() && v.isNotBlank()) requestBuilder.header(k, v)
        }

        val trimmedKey = apiKey.trim()
        if (trimmedKey.isNotEmpty()) {
            requestBuilder.header("Authorization", "Bearer $trimmedKey")
        }

        val call = client.newCall(requestBuilder.build())
        val response = awaitResponse(call)
        val cancelHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
            if (cause != null) {
                call.cancel()
            }
        }
        try {
            response.use { res ->
                if (!res.isSuccessful) {
                    val errBody = runCatching { res.body?.string().orEmpty() }.getOrDefault("")
                    throw GatewayHttpException(res.code, errBody)
                }

                val body = res.body ?: error("게이트웨이 응답 본문이 비어 있습니다.")
                val contentType = res.header("Content-Type").orEmpty().lowercase()
                val providerPrefix = if (isOpenRouterUrl(gatewayUrl)) "OpenRouter" else "Codex"
                val label = "$providerPrefix (${model.substringAfterLast('/')})"

                if ("text/event-stream" in contentType) {
                    val accumulated = StringBuilder()
                    var finalFallback = ""
                    val source = body.source()
                    while (true) {
                        coroutineContext.ensureActive()
                        val line = try {
                            source.readUtf8Line()
                        } catch (io: IOException) {
                            coroutineContext.ensureActive()
                            if (call.isCanceled()) {
                                throw CancellationException("Gateway stream cancelled", io)
                            }
                            throw io
                        } ?: break
                        if (!line.startsWith("data:")) continue
                        val data = line.removePrefix("data:").trim()
                        if (data.isEmpty() || data == "[DONE]") continue
                        when (val extracted = CodexGatewayCodec.extractSseDeltaOrFinal(data)) {
                            is CodexGatewayCodec.SseExtraction.Delta -> {
                                accumulated.append(extracted.text)
                                onPartialText(accumulated.toString())
                            }
                            is CodexGatewayCodec.SseExtraction.Final -> {
                                finalFallback = extracted.text
                                if (accumulated.isEmpty()) {
                                    onPartialText(finalFallback)
                                }
                            }
                            is CodexGatewayCodec.SseExtraction.Error -> error(extracted.message)
                            CodexGatewayCodec.SseExtraction.Empty -> Unit
                        }
                    }
                    val resultText = accumulated.toString().ifBlank { finalFallback }
                    return LlmTranslationOutput(text = resultText, activeBackendLabel = label)
                }

                val rawBody = body.string()
                val text = if (rawBody.lineSequence().any { it.startsWith("data:") }) {
                    parseBufferedSse(rawBody, onPartialText)
                } else {
                    CodexGatewayCodec.extractTextFromJsonBody(rawBody)
                }
                return LlmTranslationOutput(text = text, activeBackendLabel = label)
            }
        } finally {
            cancelHandle?.dispose()
        }
    }

    private fun parseBufferedSse(
        rawBody: String,
        onPartialText: (String) -> Unit,
    ): String {
        val accumulated = StringBuilder()
        var finalFallback = ""
        for (line in rawBody.lineSequence()) {
            if (!line.startsWith("data:")) continue
            val data = line.removePrefix("data:").trim()
            if (data.isEmpty() || data == "[DONE]") continue
            when (val extracted = CodexGatewayCodec.extractSseDeltaOrFinal(data)) {
                is CodexGatewayCodec.SseExtraction.Delta -> accumulated.append(extracted.text)
                is CodexGatewayCodec.SseExtraction.Final -> finalFallback = extracted.text
                is CodexGatewayCodec.SseExtraction.Error -> error(extracted.message)
                CodexGatewayCodec.SseExtraction.Empty -> Unit
            }
        }
        val text = accumulated.toString().ifBlank { finalFallback }
        if (text.isNotEmpty()) onPartialText(text)
        return text
    }

    private suspend fun awaitResponse(call: Call): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation {
            call.cancel()
        }
        call.enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) {
                        if (call.isCanceled()) {
                            cont.resumeWithException(CancellationException("Gateway request cancelled", e))
                        } else {
                            cont.resumeWithException(e)
                        }
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    if (cont.isActive) {
                        cont.resume(response)
                    } else {
                        response.close()
                    }
                }
            },
        )
    }

    private fun isOpenRouterUrl(url: String): Boolean = url.contains("openrouter.ai", ignoreCase = true)

    private class GatewayHttpException(val code: Int, val body: String) : RuntimeException("HTTP $code")

    private companion object {
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        const val OPENROUTER_REFERER = "https://github.com/hentaichan-app"
        const val OPENROUTER_TITLE = "HentaiChan"
    }
}
