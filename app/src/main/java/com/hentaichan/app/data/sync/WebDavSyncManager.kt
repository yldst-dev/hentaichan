package com.hentaichan.app.data.sync

import com.hentaichan.app.data.preferences.SettingsRepository
import com.hentaichan.app.data.remote.network.PlainOkHttpClient
import com.hentaichan.app.data.repository.LibraryRepository
import com.hentaichan.app.domain.backup.BackupPayload
import com.hentaichan.app.domain.backup.BackupSerializer
import com.hentaichan.app.domain.model.WebDavConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject
import javax.inject.Singleton

data class WebDavSyncResult(
    val mergedBookmarks: Int,
    val mergedHistory: Int,
    val createdRemote: Boolean,
    val syncedAtMillis: Long,
)

@Singleton
class WebDavSyncManager @Inject constructor(
    @PlainOkHttpClient private val okHttpClient: OkHttpClient,
    private val settingsRepository: SettingsRepository,
    private val libraryRepository: LibraryRepository,
) {
    suspend fun testConnection(config: WebDavConfig): Result<String> = withContext(Dispatchers.IO) {
        val baseUrl = normalizeBaseUrl(config.serverUrl)
            ?: return@withContext Result.failure(IllegalArgumentException("올바른 http:// 또는 https:// WebDAV 주소를 입력하세요."))
        val authHeader = buildAuthHeader(config)
        runCatching {
            val request = Request.Builder()
                .url(baseUrl)
                .method("OPTIONS", null)
                .apply { if (authHeader != null) header("Authorization", authHeader) }
                .build()
            okHttpClient.newCall(request).execute().use { response ->
                when (response.code) {
                    in 200..299, 207 -> "WebDAV 서버 연결 성공 (HTTP ${response.code})"
                    401, 403 -> error("인증 실패 (HTTP ${response.code}). 아이디와 비밀번호를 확인하세요.")
                    405 -> {
                        val fileUrl = buildRemoteFileUrl(config)
                            ?: error("원격 파일 경로를 만들 수 없습니다.")
                        val fallbackReq = Request.Builder()
                            .url(fileUrl)
                            .get()
                            .apply { if (authHeader != null) header("Authorization", authHeader) }
                            .build()
                        okHttpClient.newCall(fallbackReq).execute().use { res2 ->
                            if (res2.code in 200..299 || res2.code == 404) {
                                "WebDAV 서버 연결 성공 (HTTP ${res2.code})"
                            } else {
                                error("서버 응답 오류 (HTTP ${res2.code})")
                            }
                        }
                    }
                    else -> error("서버 응답 오류 (HTTP ${response.code})")
                }
            }
        }
    }

    suspend fun syncNow(configOverride: WebDavConfig? = null): Result<WebDavSyncResult> = withContext(Dispatchers.IO) {
        val config = configOverride ?: settingsRepository.webDavConfig.first()
        val localPayload = libraryRepository.buildBackupPayload()
        val syncResult = executeSync(
            okHttpClient = okHttpClient,
            config = config,
            localPayload = localPayload,
            onMergedPayloadReady = { merged -> libraryRepository.applyBackupPayload(merged) },
        )
        syncResult.onSuccess { res ->
            settingsRepository.updateWebDavConfig { it.copy(lastSyncedAtMillis = res.syncedAtMillis) }
        }
        syncResult
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun normalizeBaseUrl(rawUrl: String): String? {
            val trimmed = rawUrl.trim()
            if (!trimmed.startsWith("https://", ignoreCase = true) &&
                !trimmed.startsWith("http://", ignoreCase = true)
            ) {
                return null
            }
            return trimmed.trimEnd('/')
        }

        fun buildRemoteFileUrl(config: WebDavConfig): String? {
            val base = normalizeBaseUrl(config.serverUrl) ?: return null
            val safeFile = config.remoteFileName.trim()
                .replace('\\', '/')
                .substringAfterLast('/')
                .ifBlank { "hentaichan-sync.json" }
            return "$base/$safeFile"
        }

        private fun buildAuthHeader(config: WebDavConfig): String? {
            if (config.username.isBlank() && config.password.isBlank()) return null
            return Credentials.basic(config.username.trim(), config.password, Charsets.UTF_8)
        }

        internal suspend fun executeSync(
            okHttpClient: OkHttpClient,
            config: WebDavConfig,
            localPayload: BackupPayload,
            onMergedPayloadReady: suspend (BackupPayload) -> Unit,
        ): Result<WebDavSyncResult> = runCatching {
            val fileUrl = buildRemoteFileUrl(config)
                ?: throw IllegalArgumentException("WebDAV 서버 주소가 올바르지 않습니다.")
            val authHeader = buildAuthHeader(config)

            var remotePayload: BackupPayload? = null
            var createdRemote = false
            val getReq = Request.Builder()
                .url(fileUrl)
                .get()
                .apply { if (authHeader != null) header("Authorization", authHeader) }
                .build()

            okHttpClient.newCall(getReq).execute().use { response ->
                when (response.code) {
                    in 200..299 -> {
                        val raw = response.body?.string().orEmpty()
                        if (raw.isNotBlank()) {
                            remotePayload = BackupSerializer.decodeAndValidate(raw).getOrThrow()
                        }
                    }
                    404 -> createdRemote = true
                    401, 403 -> error("WebDAV 인증에 실패했습니다 (HTTP ${response.code}).")
                    else -> error("원격 동기화 파일 읽기 실패 (HTTP ${response.code}).")
                }
            }

            val existingRemote = remotePayload
            val merged = if (existingRemote != null) {
                localPayload.mergeWith(existingRemote)
            } else {
                localPayload
            }

            if (existingRemote != null) {
                onMergedPayloadReady(merged)
            }

            val encoded = BackupSerializer.encode(merged)
            val putReq = Request.Builder()
                .url(fileUrl)
                .put(encoded.toRequestBody(JSON_MEDIA_TYPE))
                .apply { if (authHeader != null) header("Authorization", authHeader) }
                .build()

            okHttpClient.newCall(putReq).execute().use { response ->
                if (!response.isSuccessful && response.code != 201 && response.code != 204) {
                    error("원격 동기화 파일 업로드 실패 (HTTP ${response.code}).")
                }
            }

            WebDavSyncResult(
                mergedBookmarks = merged.bookmarks.size,
                mergedHistory = merged.readingHistory.size,
                createdRemote = createdRemote,
                syncedAtMillis = System.currentTimeMillis(),
            )
        }
    }
}
