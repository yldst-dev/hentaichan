package com.hentaichan.app.data.translation

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import com.hentaichan.app.MainActivity
import com.hentaichan.app.data.preferences.SettingsRepository
import com.hentaichan.app.domain.translation.CodexAuthCodec
import com.hentaichan.app.domain.translation.CodexLoginState
import com.hentaichan.app.domain.translation.CodexOAuthTokens
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ProxySelector
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CodexOAuthManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    dns: Dns,
    proxySelector: ProxySelector,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshMutex = Mutex()
    private val callbackLock = Any()

    @Volatile
    private var callbackServer: ServerSocket? = null
    private var loginJob: Job? = null

    private val authClient = OkHttpClient.Builder()
        .dns(dns)
        .proxySelector(proxySelector)
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val _loginState = MutableStateFlow<CodexLoginState>(CodexLoginState.Idle)
    val loginState: StateFlow<CodexLoginState> = _loginState.asStateFlow()

    fun startBrowserLogin(onFinished: (Result<CodexOAuthTokens>) -> Unit = {}) {
        cancelBrowserLogin()
        val pkce = CodexAuthCodec.generatePkceChallenge()
        val authorizeUrl = CodexAuthCodec.buildAuthorizeUrl(pkce)

        loginJob = scope.launch {
            var server: ServerSocket? = null
            try {
                server = ServerSocket().apply {
                    reuseAddress = true
                    bind(
                        InetSocketAddress(
                            InetAddress.getByName("127.0.0.1"),
                            CodexAuthCodec.CALLBACK_PORT,
                        ),
                    )
                    soTimeout = LOGIN_TIMEOUT_MILLIS
                }
                synchronized(callbackLock) {
                    callbackServer = server
                }

                _loginState.value = CodexLoginState.WaitingForBrowser
                withContext(Dispatchers.Main) {
                    val browserIntent = Intent(Intent.ACTION_VIEW, authorizeUrl.toUri()).apply {
                        addCategory(Intent.CATEGORY_BROWSABLE)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(browserIntent)
                }

                val authCode = awaitCallbackCode(server, pkce.state)
                _loginState.value = CodexLoginState.ExchangingToken
                val tokens = exchangeAuthorizationCode(authCode, pkce.codeVerifier)
                settingsRepository.saveCodexOAuthTokens(tokens)
                _loginState.value = CodexLoginState.Idle
                bringAppToForeground()
                onFinished(Result.success(tokens))
            } catch (cancel: CancellationException) {
                _loginState.value = CodexLoginState.Idle
                throw cancel
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "OpenAI Codex 로그인에 실패했습니다."
                _loginState.value = CodexLoginState.Error(msg)
                onFinished(Result.failure(e))
            } finally {
                synchronized(callbackLock) {
                    if (callbackServer === server) {
                        callbackServer = null
                    }
                }
                runCatching { server?.close() }
            }
        }
    }

    fun cancelBrowserLogin() {
        loginJob?.cancel()
        loginJob = null
        synchronized(callbackLock) {
            runCatching { callbackServer?.close() }
            callbackServer = null
        }
        if (_loginState.value is CodexLoginState.WaitingForBrowser || _loginState.value is CodexLoginState.ExchangingToken) {
            _loginState.value = CodexLoginState.Idle
        }
    }

    suspend fun importAuthJsonFromUri(uri: Uri): Result<CodexOAuthTokens> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_AUTH_JSON_BYTES) {
                        error("auth.json 파일 크기가 너무 큽니다.")
                    }
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            } ?: error("선택한 auth.json 파일을 열 수 없습니다.")

            val parsed = CodexAuthCodec.parseAuthJsonFile(bytes.toString(Charsets.UTF_8))
            settingsRepository.saveCodexOAuthTokens(parsed)
            _loginState.value = CodexLoginState.Idle
            parsed
        }
    }

    suspend fun signOut() {
        cancelBrowserLogin()
        settingsRepository.clearCodexOAuthTokens()
        _loginState.value = CodexLoginState.Idle
    }

    suspend fun ensureValidTokens(forceRefresh: Boolean = false): CodexOAuthTokens = withContext(Dispatchers.IO) {
        val current = settingsRepository.loadCodexOAuthTokens()
        if (!current.isSignedIn) {
            error("내장 Codex 게이트웨이를 사용하려면 OpenAI Codex 로그인이 필요합니다.")
        }
        if (!forceRefresh && !current.isExpiringSoon()) {
            return@withContext current
        }

        refreshMutex.withLock {
            val latest = settingsRepository.loadCodexOAuthTokens()
            if (!latest.isSignedIn) {
                error("내장 Codex 게이트웨이를 사용하려면 OpenAI Codex 로그인이 필요합니다.")
            }
            if (!forceRefresh && !latest.isExpiringSoon()) {
                return@withLock latest
            }
            if (latest.refreshToken.isBlank()) {
                if (latest.accessToken.isNotBlank() && !forceRefresh) {
                    return@withLock latest
                }
                error("Codex 인증 토큰이 만료되었습니다. 다시 로그인해 주세요.")
            }
            val refreshed = refreshAccessToken(latest)
            settingsRepository.saveCodexOAuthTokens(refreshed)
            refreshed
        }
    }

    private fun awaitCallbackCode(server: ServerSocket, expectedState: String): String {
        while (true) {
            val socket = server.accept()
            val resolvedCode = try {
                socket.use { client ->
                    client.soTimeout = 10_000
                    val reader = BufferedReader(InputStreamReader(client.getInputStream(), Charsets.UTF_8))
                    val requestLine = reader.readLine().orEmpty()
                    while (true) {
                        val headerLine = reader.readLine()
                        if (headerLine.isNullOrEmpty()) break
                    }

                    if (!requestLine.contains("/auth/callback")) {
                        runCatching {
                            writeSimpleHttpResponse(client, 404, "text/plain; charset=utf-8", "Not Found")
                        }
                        null
                    } else {
                        val params = CodexAuthCodec.parseCallbackRequestTarget(requestLine)
                        val errorParam = params["error"]
                        if (!errorParam.isNullOrBlank()) {
                            val desc = params["error_description"].orEmpty().ifBlank { errorParam }
                            runCatching {
                                writeSimpleHttpResponse(
                                    client,
                                    400,
                                    "text/html; charset=utf-8",
                                    buildCallbackHtml("로그인 실패", desc),
                                )
                            }
                            error("OpenAI 로그인 거부: $desc")
                        }

                        val receivedState = params["state"].orEmpty()
                        val code = params["code"].orEmpty()
                        if (receivedState != expectedState || code.isBlank()) {
                            runCatching {
                                writeSimpleHttpResponse(
                                    client,
                                    400,
                                    "text/html; charset=utf-8",
                                    buildCallbackHtml("인증 검증 실패", "잘못된 OAuth 상태 값입니다. 앱에서 다시 시도해 주세요."),
                                )
                            }
                            error("OAuth 상태(state) 검증에 실패했습니다.")
                        }

                        runCatching {
                            writeSimpleHttpResponse(
                                client,
                                200,
                                "text/html; charset=utf-8",
                                buildCallbackHtml(
                                    "Codex 로그인 완료",
                                    "인증이 완료되었습니다. 이 창을 닫고 HentaiChan 앱으로 돌아가세요.",
                                ),
                            )
                        }
                        code
                    }
                }
            } catch (_: IOException) {
                null
            }
            if (resolvedCode != null) return resolvedCode
        }
    }

    private fun exchangeAuthorizationCode(code: String, codeVerifier: String): CodexOAuthTokens {
        val body = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("client_id", CodexAuthCodec.CLIENT_ID)
            .add("code", code)
            .add("redirect_uri", CodexAuthCodec.REDIRECT_URI)
            .add("code_verifier", codeVerifier)
            .build()
        val request = Request.Builder()
            .url(CodexAuthCodec.TOKEN_URL)
            .header("Accept", "application/json")
            .post(body)
            .build()

        authClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                error("Codex 토큰 발급 실패 (HTTP ${response.code})")
            }
            return CodexAuthCodec.parseTokenResponse(raw)
        }
    }

    private fun refreshAccessToken(current: CodexOAuthTokens): CodexOAuthTokens {
        val body = FormBody.Builder()
            .add("grant_type", "refresh_token")
            .add("client_id", CodexAuthCodec.CLIENT_ID)
            .add("refresh_token", current.refreshToken)
            .build()
        val request = Request.Builder()
            .url(CodexAuthCodec.TOKEN_URL)
            .header("Accept", "application/json")
            .post(body)
            .build()

        authClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                error("Codex 토큰 갱신 실패 (HTTP ${response.code}). 다시 로그인해 주세요.")
            }
            return CodexAuthCodec.parseTokenResponse(
                rawJson = raw,
                fallbackRefreshToken = current.refreshToken,
                fallbackAccountId = current.accountId,
                fallbackEmail = current.email,
            )
        }
    }

    private fun bringAppToForeground() {
        runCatching {
            val intent = Intent(context, MainActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP,
                )
            }
            context.startActivity(intent)
        }
    }

    private fun writeSimpleHttpResponse(
        socket: Socket,
        statusCode: Int,
        contentType: String,
        body: String,
    ) {
        val bodyBytes = body.toByteArray(Charsets.UTF_8)
        val statusText = when (statusCode) {
            200 -> "OK"
            400 -> "Bad Request"
            else -> "Not Found"
        }
        val headers = "HTTP/1.1 $statusCode $statusText\r\n" +
            "Content-Type: $contentType\r\n" +
            "Content-Length: ${bodyBytes.size}\r\n" +
            "Connection: close\r\n\r\n"
        val out = socket.getOutputStream()
        out.write(headers.toByteArray(Charsets.US_ASCII))
        out.write(bodyBytes)
        out.flush()
    }

    private fun buildCallbackHtml(title: String, message: String): String {
        return """
            <!doctype html>
            <html lang="ko">
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1" />
              <title>$title</title>
              <style>
                body { font-family: sans-serif; background: #121318; color: #f2f4f8; display: flex; align-items: center; justify-content: center; min-height: 100vh; margin: 0; padding: 24px; }
                .card { background: #1d2028; border-radius: 24px; padding: 28px; max-width: 400px; text-align: center; }
                h1 { font-size: 20px; margin: 0 0 12px; }
                p { font-size: 14px; line-height: 1.5; color: #b8c0d0; margin: 0; }
              </style>
            </head>
            <body>
              <div class="card">
                <h1>$title</h1>
                <p>$message</p>
              </div>
            </body>
            </html>
        """.trimIndent()
    }

    private companion object {
        const val LOGIN_TIMEOUT_MILLIS = 5 * 60 * 1000
        const val MAX_AUTH_JSON_BYTES = 1024 * 1024
    }
}
