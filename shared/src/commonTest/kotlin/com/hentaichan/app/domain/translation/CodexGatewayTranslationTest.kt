package com.hentaichan.app.domain.translation

import com.hentaichan.app.data.translation.CodexGatewayTranslator
import com.hentaichan.app.data.translation.CodexVersionManager
import com.hentaichan.app.data.translation.EmbeddedCodexGatewayServer
import kotlinx.coroutines.test.runTest
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.ProxySelector
import java.net.Socket
import java.util.Base64
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class CodexGatewayTranslationTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun resolvesCodexEndpointsAndRequiresOnlyDetectorArtifact() {
        assertEquals(
            "http://192.168.0.10:8317/v1/responses",
            CodexGatewayCodec.resolveEndpointUrl("http://192.168.0.10:8317", CodexWireApi.RESPONSES),
        )
        assertEquals(
            "http://192.168.0.10:8317/v1/responses",
            CodexGatewayCodec.resolveEndpointUrl("http://192.168.0.10:8317/v1/", CodexWireApi.RESPONSES),
        )
        assertEquals(
            "https://gw.example.com/backend-api/codex/responses",
            CodexGatewayCodec.resolveEndpointUrl("https://gw.example.com/backend-api/codex", CodexWireApi.RESPONSES),
        )
        assertEquals(
            "https://gw.example.com/custom/chat/completions",
            CodexGatewayCodec.resolveEndpointUrl("https://gw.example.com/custom/chat/completions", CodexWireApi.RESPONSES),
        )
        assertEquals(
            CodexWireApi.CHAT_COMPLETIONS,
            CodexGatewayCodec.inferEffectiveWireApi("https://gw.example.com/v1/chat/completions", CodexWireApi.RESPONSES),
        )
        assertEquals(
            "http://192.168.0.10:8317/v1/models",
            CodexGatewayCodec.resolveModelsEndpointUrl("http://192.168.0.10:8317"),
        )
        assertEquals(
            "http://192.168.0.10:8317/v1/models",
            CodexGatewayCodec.resolveModelsEndpointUrl("http://192.168.0.10:8317/v1/responses"),
        )
        assertEquals(
            "https://gw.example.com/backend-api/codex/models",
            CodexGatewayCodec.resolveModelsEndpointUrl("https://gw.example.com/backend-api/codex"),
        )

        val codexList = CodexGatewayCodec.parseModelsListResponse(
            """{"models":[
                {"slug":"gpt-5.4","display_name":"GPT-5.4","visibility":"list"},
                {"slug":"internal-hidden","display_name":"Hidden","visibility":"hide"},
                {"slug":"gpt-5.4-mini","display_name":"GPT-5.4 Mini","visibility":"list"},
                {"slug":"gpt-5.4","display_name":"Duplicate","visibility":"list"}
            ]}""",
        )
        assertEquals(
            listOf(
                CodexModelOption("gpt-5.4", "GPT-5.4"),
                CodexModelOption("gpt-5.4-mini", "GPT-5.4 Mini"),
            ),
            codexList,
        )

        val openAiList = CodexGatewayCodec.parseModelsListResponse(
            """{"object":"list","data":[{"id":"gpt-5.3-codex"},{"id":"gpt-5-mini","display_name":"GPT-5 Mini"}]}""",
        )
        assertEquals(
            listOf(
                CodexModelOption("gpt-5.3-codex", "gpt-5.3-codex"),
                CodexModelOption("gpt-5-mini", "GPT-5 Mini"),
            ),
            openAiList,
        )

        val codexSettings = LocalTranslationSettings(
            backendMode = TranslationBackendMode.CODEX_GATEWAY,
            codexGatewaySource = CodexGatewaySource.EXTERNAL,
            codexGatewayUrl = "http://192.168.0.10:8317/v1",
            codexModel = "gpt-5.4-mini",
        )
        val required = LocalTranslationCatalog.requiredArtifactsFor(codexSettings)
        assertEquals(listOf(LocalTranslationCatalog.DETECTOR), required)
        assertTrue(codexSettings.hasValidCodexConfig)
        assertEquals("codex_vision:gpt-5.4-mini:c28:natural:0", codexSettings.modelSignature())

        val embeddedNotSignedIn = LocalTranslationSettings(
            backendMode = TranslationBackendMode.CODEX_GATEWAY,
            codexGatewaySource = CodexGatewaySource.EMBEDDED,
            codexOAuthSignedIn = false,
        )
        assertFalse(embeddedNotSignedIn.hasValidCodexConfig)
        assertTrue(embeddedNotSignedIn.copy(codexOAuthSignedIn = true).hasValidCodexConfig)

        val openRouterSettings = LocalTranslationSettings(
            backendMode = TranslationBackendMode.CODEX_GATEWAY,
            codexGatewaySource = CodexGatewaySource.OPENROUTER,
            openRouterApiKey = "",
            openRouterModel = "google/gemini-2.5-flash",
        )
        assertFalse(openRouterSettings.hasValidCodexConfig)
        val readyOpenRouter = openRouterSettings.copy(openRouterApiKey = "sk-or-v1-abc")
        assertTrue(readyOpenRouter.hasValidCodexConfig)
        assertEquals("google/gemini-2.5-flash", readyOpenRouter.activeVisionModel)
        assertEquals("openrouter_vision:google/gemini-2.5-flash:c28:natural:0", readyOpenRouter.modelSignature())

        val openRouterCatalog = """{"data":[
            {"id":"google/gemini-2.5-flash","name":"Google: Gemini 2.5 Flash","architecture":{"input_modalities":["text","image"],"modality":"text+image->text"}},
            {"id":"deepseek/deepseek-r1","name":"DeepSeek R1","architecture":{"input_modalities":["text"],"modality":"text->text"}},
            {"id":"anthropic/claude-3.7-sonnet","name":"Anthropic: Claude 3.7 Sonnet","architecture":{"modality":"text+image->text"}}
        ]}"""
        val visionOnly = CodexGatewayCodec.parseModelsListResponse(openRouterCatalog, requireVision = true)
        assertEquals(
            listOf(
                CodexModelOption("google/gemini-2.5-flash", "Google: Gemini 2.5 Flash"),
                CodexModelOption("anthropic/claude-3.7-sonnet", "Anthropic: Claude 3.7 Sonnet"),
            ),
            visionOnly,
        )
    }

    @Test
    fun parsesJwtClaimsAuthJsonAndPkceFlowCorrectly() {
        val pkce = CodexAuthCodec.generatePkceChallenge()
        assertTrue(pkce.codeVerifier.length >= 40)
        assertTrue(pkce.codeChallenge.length >= 40)
        val authUrl = CodexAuthCodec.buildAuthorizeUrl(pkce)
        assertTrue(authUrl.startsWith(CodexAuthCodec.AUTHORIZE_URL))
        assertTrue(authUrl.contains("client_id=${CodexAuthCodec.CLIENT_ID}"))
        assertTrue(authUrl.contains("code_challenge_method=S256"))
        assertTrue(authUrl.contains("state=${pkce.state}"))

        val callbackParams = CodexAuthCodec.parseCallbackRequestTarget(
            "GET /auth/callback?code=abc123&state=${pkce.state} HTTP/1.1",
        )
        assertEquals("abc123", callbackParams["code"])
        assertEquals(pkce.state, callbackParams["state"])

        val jwtPayload = """{"email":"reader@example.com","exp":1900000000,"https://api.openai.com/auth":{"chatgpt_account_id":"acct_999"}}"""
        val enc = Base64.getUrlEncoder().withoutPadding()
        val fakeJwt = "${enc.encodeToString("{}".toByteArray())}.${enc.encodeToString(jwtPayload.toByteArray())}.sig"
        val authJson = """{"tokens":{"access_token":"$fakeJwt","refresh_token":"rt_xyz"}}"""

        val parsed = CodexAuthCodec.parseAuthJsonFile(authJson)
        assertEquals(fakeJwt, parsed.accessToken)
        assertEquals("rt_xyz", parsed.refreshToken)
        assertEquals("acct_999", parsed.accountId)
        assertEquals("reader@example.com", parsed.email)
        assertEquals(1_900_000_000_000L, parsed.expiresAtMillis)
    }

    @Test
    fun embeddedGatewayForwardsVisionRequestRefreshesOn401AndStreamsSse() = runTest {
        val refreshCount = AtomicInteger(0)
        val versionRefreshCount = AtomicInteger(0)
        val observedMinimal = AtomicReference<String?>(null)
        val embeddedServer = EmbeddedCodexGatewayServer(
            tokenProvider = { forceRefresh ->
                if (forceRefresh) {
                    refreshCount.incrementAndGet()
                    CodexOAuthTokens(
                        accessToken = "fresh-token",
                        refreshToken = "rt-1",
                        accountId = "acct-777",
                        email = "user@example.com",
                        expiresAtMillis = System.currentTimeMillis() + 3_600_000L,
                    )
                } else {
                    CodexOAuthTokens(
                        accessToken = "stale-token",
                        refreshToken = "rt-1",
                        accountId = "acct-777",
                        email = "user@example.com",
                        expiresAtMillis = System.currentTimeMillis() + 3_600_000L,
                    )
                }
            },
            clientVersionProvider = { forceRefresh ->
                if (forceRefresh) {
                    versionRefreshCount.incrementAndGet()
                    "0.192.0"
                } else {
                    "0.180.0"
                }
            },
            onObservedMinimalVersion = { observedMinimal.set(it) },
            upstreamUrl = server.url("/backend-api/codex/responses").toString(),
            upstreamModelsBaseUrl = server.url("/backend-api/codex/models").toString(),
            preferredPort = 0,
            dns = Dns.SYSTEM,
            proxySelector = ProxySelector.getDefault(),
        )

        val localBaseUrl = embeddedServer.ensureStarted()
        try {
            val healthUrl = localBaseUrl.removeSuffix("/v1") + "/health"
            OkHttpClient().newCall(Request.Builder().url(healthUrl).build()).execute().use { res ->
                assertEquals(200, res.code)
                assertTrue(res.body?.string().orEmpty().contains("embedded-codex"))
            }

            OkHttpClient().newCall(Request.Builder().url("$localBaseUrl/models").build()).execute().use { res ->
                assertEquals(401, res.code)
            }
            OkHttpClient().newCall(
                Request.Builder()
                    .url("$localBaseUrl/models")
                    .header(EmbeddedCodexGatewayServer.SESSION_TOKEN_HEADER, "wrong-token")
                    .build(),
            ).execute().use { res ->
                assertEquals(401, res.code)
            }

            val authHeaders = mapOf(EmbeddedCodexGatewayServer.SESSION_TOKEN_HEADER to embeddedServer.sessionToken)

            server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":{"message":"expired"}}"""))
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .addHeader("Content-Type", "text/event-stream")
                    .setBody(
                        "data: {\"type\":\"response.output_text.delta\",\"delta\":\"{\\\"1\\\":\\\"내장 게이트웨이 성공\\\"}\"}\n\n" +
                            "data: [DONE]\n\n",
                    ),
            )

            val translator = CodexGatewayTranslator(
                dns = Dns.SYSTEM,
                proxySelector = ProxySelector.getDefault(),
            )
            val result = translator.translateBubbleSheet(
                gatewayUrl = localBaseUrl,
                apiKey = "",
                model = "gpt-5.4-mini",
                wireApi = CodexWireApi.RESPONSES,
                systemPrompt = MangaTranslationPromptCodec.visionBubbleSystemPrompt,
                userPrompt = MangaTranslationPromptCodec.buildVisionBubbleUserPrompt(listOf(1)),
                sheetJpegBytes = byteArrayOf(9, 8, 7, 6),
                extraHeaders = authHeaders,
            )

            assertEquals("""{"1":"내장 게이트웨이 성공"}""", result.text)
            assertEquals(1, refreshCount.get())

            val firstUpstream = server.takeRequest()
            assertEquals("Bearer stale-token", firstUpstream.getHeader("Authorization"))
            assertEquals("acct-777", firstUpstream.getHeader("ChatGPT-Account-ID"))
            assertEquals("codex_cli_rs", firstUpstream.getHeader("originator"))

            val secondUpstream = server.takeRequest()
            assertEquals("Bearer fresh-token", secondUpstream.getHeader("Authorization"))
            val bodyStr = secondUpstream.body.readUtf8()
            assertTrue(bodyStr.contains("\"input_image\""))
            assertTrue(bodyStr.contains("\"store\":false"))
            assertTrue(bodyStr.contains("\"stream\":true"))

            server.enqueue(MockResponse().setResponseCode(426).setBody("""{"error":{"message":"upgrade client"}}"""))
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .addHeader("Content-Type", "application/json")
                    .setBody(
                        """{"models":[
                            {"slug":"gpt-5.4","display_name":"GPT-5.4","visibility":"list","minimal_client_version":"0.195.0"},
                            {"slug":"secret-model","display_name":"Secret","visibility":"hide"},
                            {"slug":"gpt-5.4-mini","display_name":"GPT-5.4 Mini","visibility":"list"}
                        ]}""",
                    ),
            )
            val fetchedModels = translator.fetchAvailableModels(
                gatewayUrl = localBaseUrl,
                apiKey = "",
                extraHeaders = authHeaders,
            ).getOrThrow()
            assertEquals(
                listOf(
                    CodexModelOption("gpt-5.4", "GPT-5.4"),
                    CodexModelOption("gpt-5.4-mini", "GPT-5.4 Mini"),
                ),
                fetchedModels,
            )
            assertEquals(1, versionRefreshCount.get())
            assertEquals("0.195.0", observedMinimal.get())
            val firstModelsReq = server.takeRequest()
            assertEquals("/backend-api/codex/models?client_version=0.180.0", firstModelsReq.path)
            assertEquals("codex_cli_rs/0.180.0", firstModelsReq.getHeader("User-Agent"))
            val retryModelsReq = server.takeRequest()
            assertEquals("/backend-api/codex/models?client_version=0.192.0", retryModelsReq.path)
            assertEquals("codex_cli_rs/0.192.0", retryModelsReq.getHeader("User-Agent"))
            assertEquals("acct-777", retryModelsReq.getHeader("ChatGPT-Account-ID"))
        } finally {
            embeddedServer.stop()
        }
    }

    @Test
    fun codexVersionManagerAutoUpdatesFromNpmAndFallsBackToGithubWithTtl() = runTest {
        assertEquals("0.185.2", CodexAuthCodec.normalizeClientVersion("rust-v0.185.2-alpha.4"))
        assertEquals(
            "0.188.0",
            CodexAuthCodec.parseVersionFromFeedJson("""{"tag_name":"rust-v0.188.0"}"""),
        )
        assertEquals(
            "0.189.1",
            CodexAuthCodec.parseVersionFromFeedJson("""{"version":"0.189.1"}"""),
        )
        assertTrue(CodexAuthCodec.compareSemver("0.190.0", "0.180.9") > 0)

        var storedVersion = "0.180.0"
        var storedAt = 0L
        var fakeNow = 1_000_000L
        val manager = CodexVersionManager(
            loadCache = { storedVersion to storedAt },
            saveCache = { ver, at ->
                storedVersion = ver
                storedAt = at
            },
            feedUrls = listOf(
                server.url("/npm/latest").toString(),
                server.url("/github/latest").toString(),
            ),
            nowProvider = { fakeNow },
            dns = Dns.SYSTEM,
            proxySelector = ProxySelector.getDefault(),
        )

        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"version":"0.186.0"}"""))
        assertEquals("0.186.0", manager.resolveClientVersion())
        assertEquals("0.186.0", storedVersion)
        assertEquals(1, server.requestCount)

        fakeNow += 60_000L
        assertEquals("0.186.0", manager.resolveClientVersion())
        assertEquals(1, server.requestCount)

        fakeNow += CodexVersionManager.CHECK_INTERVAL_MILLIS + 1_000L
        server.enqueue(MockResponse().setResponseCode(500))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"tag_name":"rust-v0.191.3"}"""))
        assertEquals("0.191.3", manager.resolveClientVersion())
        assertEquals("0.191.3", manager.currentVersion.value)

        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"version":"0.170.0"}"""))
        assertEquals("0.191.3", manager.resolveClientVersion(forceRefresh = true))
    }

    @Test
    fun embeddedGatewaySurvivesClientDisconnectMidStreamWithoutCrashing() = runTest {
        val uncaught = AtomicReference<Throwable?>(null)
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, throwable ->
            uncaught.compareAndSet(null, throwable)
        }
        val embeddedServer = EmbeddedCodexGatewayServer(
            tokenProvider = {
                CodexOAuthTokens(
                    accessToken = "valid-token",
                    refreshToken = "rt-1",
                    accountId = "acct-1",
                    email = "user@example.com",
                    expiresAtMillis = System.currentTimeMillis() + 3_600_000L,
                )
            },
            clientVersionProvider = { "0.180.0" },
            onObservedMinimalVersion = {},
            upstreamUrl = server.url("/backend-api/codex/responses").toString(),
            upstreamModelsBaseUrl = server.url("/backend-api/codex/models").toString(),
            preferredPort = 0,
            dns = Dns.SYSTEM,
            proxySelector = ProxySelector.getDefault(),
        )

        val localBaseUrl = embeddedServer.ensureStarted()
        try {
            val repeatedChunk = "data: {\"type\":\"response.output_text.delta\",\"delta\":\"가나다라마바사아자차카타파하\"}\n\n"
            val largeStream = repeatedChunk.repeat(400) + "data: [DONE]\n\n"
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .addHeader("Content-Type", "text/event-stream")
                    .throttleBody(256, 20, TimeUnit.MILLISECONDS)
                    .setBody(largeStream),
            )

            val port = localBaseUrl.removePrefix("http://127.0.0.1:").removeSuffix("/v1").toInt()
            val bodyJson = """{"model":"gpt-5.4-mini","input":[],"store":false,"stream":true}"""
            Socket("127.0.0.1", port).use { sock ->
                val req = "POST /v1/responses HTTP/1.1\r\n" +
                    "Host: 127.0.0.1:$port\r\n" +
                    "${EmbeddedCodexGatewayServer.SESSION_TOKEN_HEADER}: ${embeddedServer.sessionToken}\r\n" +
                    "Content-Type: application/json\r\n" +
                    "Content-Length: ${bodyJson.toByteArray().size}\r\n" +
                    "Connection: close\r\n\r\n" +
                    bodyJson
                sock.getOutputStream().write(req.toByteArray(Charsets.UTF_8))
                sock.getOutputStream().flush()
                val buf = ByteArray(64)
                sock.getInputStream().read(buf)
            }

            Thread.sleep(200)
            assertEquals(null, uncaught.get())

            val healthUrl = localBaseUrl.removeSuffix("/v1") + "/health"
            OkHttpClient().newCall(Request.Builder().url(healthUrl).build()).execute().use { res ->
                assertEquals(200, res.code)
                assertTrue(res.body?.string().orEmpty().contains("embedded-codex"))
            }
        } finally {
            embeddedServer.stop()
            Thread.setDefaultUncaughtExceptionHandler(previousHandler)
        }
    }

    @Test
    fun buildsPayloadsAndParsesResponsesAndChatSseStreams() {
        val respPayload = CodexGatewayCodec.buildResponsesPayload(
            model = "gpt-5.4-mini",
            instructions = "Translate",
            userPrompt = "번역할 말풍선 번호: 1, 2",
            base64Jpeg = "QUJD",
        )
        assertTrue(respPayload.contains("\"input_image\""))
        assertTrue(respPayload.contains("data:image/jpeg;base64,QUJD"))
        assertTrue(respPayload.contains("\"stream\":true"))
        assertTrue(respPayload.contains("\"store\":false"))
        assertTrue(respPayload.contains("\"effort\":\"low\""))

        val chatPayload = CodexGatewayCodec.buildChatCompletionsPayload(
            model = "gpt-4o-mini",
            systemPrompt = "Translate",
            userPrompt = "번역할 말풍선 번호: 1",
            base64Jpeg = "QUJD",
        )
        assertTrue(chatPayload.contains("\"image_url\""))
        assertTrue(chatPayload.contains("\"temperature\":0.15"))
        assertFalse(CodexGatewayCodec.isReasoningModel("gpt-4o-mini"))

        val delta1 = CodexGatewayCodec.extractSseDeltaOrFinal(
            """{"type":"response.output_text.delta","delta":"{\"1\":\"안녕!\"}"}""",
        )
        assertEquals(CodexGatewayCodec.SseExtraction.Delta("""{"1":"안녕!"}"""), delta1)

        val delta2 = CodexGatewayCodec.extractSseDeltaOrFinal(
            """{"choices":[{"delta":{"content":"{\"1\":\"좋아\"}"}}]}""",
        )
        assertEquals(CodexGatewayCodec.SseExtraction.Delta("""{"1":"좋아"}"""), delta2)
    }

    @Test
    fun translatorStreamsResponsesSseAndFallsBackToChatOn404() = runTest {
        val translator = CodexGatewayTranslator(
            dns = Dns.SYSTEM,
            proxySelector = ProxySelector.getDefault(),
        )
        val baseUrl = server.url("/v1").toString()

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "text/event-stream")
                .setBody(
                    "data: {\"type\":\"response.output_text.delta\",\"delta\":\"{\\\"1\\\":\\\"안녕!\\\",\"}\n\n" +
                        "data: {\"type\":\"response.output_text.delta\",\"delta\":\"\\\"2\\\":\\\"잘가!\\\"}\"}\n\n" +
                        "data: [DONE]\n\n",
                ),
        )

        val partials = mutableListOf<String>()
        val result = translator.translateBubbleSheet(
            gatewayUrl = baseUrl,
            apiKey = "test-token",
            model = "gpt-5.4-mini",
            wireApi = CodexWireApi.RESPONSES,
            systemPrompt = MangaTranslationPromptCodec.visionBubbleSystemPrompt,
            userPrompt = MangaTranslationPromptCodec.buildVisionBubbleUserPrompt(listOf(1, 2)),
            sheetJpegBytes = byteArrayOf(1, 2, 3, 4),
            onPartialText = { partials.add(it) },
        )
        assertEquals("""{"1":"안녕!","2":"잘가!"}""", result.text)
        assertEquals(2, partials.size)
        val firstReq = server.takeRequest()
        assertEquals("/v1/responses", firstReq.path)
        assertEquals("Bearer test-token", firstReq.getHeader("Authorization"))

        server.enqueue(MockResponse().setResponseCode(404).setBody("""{"error":{"message":"not found"}}"""))
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/json")
                .setBody("""{"choices":[{"message":{"content":"{\"1\":\"대체 성공\"}"}}]}"""),
        )

        val fallback = translator.translateBubbleSheet(
            gatewayUrl = baseUrl,
            apiKey = "",
            model = "gpt-4o-mini",
            wireApi = CodexWireApi.RESPONSES,
            systemPrompt = MangaTranslationPromptCodec.visionBubbleSystemPrompt,
            userPrompt = MangaTranslationPromptCodec.buildVisionBubbleUserPrompt(listOf(1)),
            sheetJpegBytes = byteArrayOf(5, 6, 7),
        )
        assertEquals("""{"1":"대체 성공"}""", fallback.text)
        assertEquals("/v1/responses", server.takeRequest().path)
        assertEquals("/v1/chat/completions", server.takeRequest().path)

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/json")
                .setBody(
                    """{"data":[
                        {"id":"google/gemini-2.5-flash","name":"Gemini 2.5 Flash","architecture":{"input_modalities":["text","image"]}},
                        {"id":"meta-llama/text-only","name":"Text Only","architecture":{"input_modalities":["text"]}}
                    ]}""",
                ),
        )
        val openRouterModels = translator.fetchAvailableModels(
            gatewayUrl = baseUrl,
            apiKey = "sk-or-v1-test",
            requireVision = true,
        ).getOrThrow()
        assertEquals(
            listOf(CodexModelOption("google/gemini-2.5-flash", "Gemini 2.5 Flash")),
            openRouterModels,
        )
        val modelsReq = server.takeRequest()
        assertEquals("/v1/models", modelsReq.path)
        assertEquals("Bearer sk-or-v1-test", modelsReq.getHeader("Authorization"))
    }
}
