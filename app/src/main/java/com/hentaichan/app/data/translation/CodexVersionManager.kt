package com.hentaichan.app.data.translation

import com.hentaichan.app.data.preferences.SettingsRepository
import com.hentaichan.app.domain.translation.CodexAuthCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.ProxySelector
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CodexVersionManager internal constructor(
    private val loadCache: suspend () -> Pair<String, Long>,
    private val saveCache: suspend (String, Long) -> Unit,
    private val feedUrls: List<String>,
    private val nowProvider: () -> Long,
    dns: Dns,
    proxySelector: ProxySelector,
) {
    @Inject
    constructor(
        settingsRepository: SettingsRepository,
        dns: Dns,
        proxySelector: ProxySelector,
    ) : this(
        loadCache = { settingsRepository.loadCodexClientVersionCache() },
        saveCache = { ver, checkedAt -> settingsRepository.saveCodexClientVersion(ver, checkedAt) },
        feedUrls = listOf(
            CodexAuthCodec.NPM_LATEST_VERSION_URL,
            CodexAuthCodec.GITHUB_LATEST_RELEASE_URL,
        ),
        nowProvider = { System.currentTimeMillis() },
        dns = dns,
        proxySelector = proxySelector,
    )

    private val refreshMutex = Mutex()
    private val client = OkHttpClient.Builder()
        .dns(dns)
        .proxySelector(proxySelector)
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    private val _currentVersion = MutableStateFlow(CodexAuthCodec.DEFAULT_CLIENT_VERSION)
    val currentVersion: StateFlow<String> = _currentVersion.asStateFlow()

    @Volatile
    private var lastCheckedAtMillis: Long = 0L

    @Volatile
    private var hydratedFromDisk: Boolean = false

    suspend fun resolveClientVersion(forceRefresh: Boolean = false): String = withContext(Dispatchers.IO) {
        if (hydratedFromDisk && !forceRefresh && isCacheFresh(lastCheckedAtMillis, nowProvider())) {
            return@withContext _currentVersion.value
        }

        refreshMutex.withLock {
            if (!hydratedFromDisk) {
                val (cachedVer, cachedAt) = runCatching { loadCache() }
                    .getOrDefault(CodexAuthCodec.DEFAULT_CLIENT_VERSION to 0L)
                _currentVersion.value = CodexAuthCodec.maxSemver(cachedVer, _currentVersion.value)
                lastCheckedAtMillis = cachedAt
                hydratedFromDisk = true
            }

            val now = nowProvider()
            if (!forceRefresh && isCacheFresh(lastCheckedAtMillis, now)) {
                return@withLock _currentVersion.value
            }

            val fetched = fetchLatestVersionFromFeeds()
            if (fetched != null) {
                val best = CodexAuthCodec.maxSemver(fetched, _currentVersion.value)
                _currentVersion.value = best
                lastCheckedAtMillis = now
                runCatching { saveCache(best, now) }
            }
            _currentVersion.value
        }
    }

    suspend fun bumpVersionIfNewer(candidate: String) = withContext(Dispatchers.IO) {
        val normalized = CodexAuthCodec.normalizeClientVersion(candidate) ?: return@withContext
        refreshMutex.withLock {
            if (CodexAuthCodec.compareSemver(normalized, _currentVersion.value) > 0) {
                _currentVersion.value = normalized
                runCatching { saveCache(normalized, lastCheckedAtMillis) }
            }
        }
    }

    private fun isCacheFresh(checkedAtMillis: Long, nowMillis: Long): Boolean {
        return checkedAtMillis > 0L && (nowMillis - checkedAtMillis) in 0L until CHECK_INTERVAL_MILLIS
    }

    private fun fetchLatestVersionFromFeeds(): String? {
        for (url in feedUrls) {
            val version = runCatching {
                val request = Request.Builder()
                    .url(url)
                    .header("Accept", "application/json")
                    .header("User-Agent", CodexAuthCodec.buildUserAgent(_currentVersion.value))
                    .get()
                    .build()
                client.newCall(request).execute().use { res ->
                    if (!res.isSuccessful) return@use null
                    val body = res.body ?: return@use null
                    val source = body.source()
                    source.request(MAX_FEED_BYTES + 1L)
                    if (source.buffer.size > MAX_FEED_BYTES) return@use null
                    CodexAuthCodec.parseVersionFromFeedJson(source.readUtf8())
                }
            }.getOrNull()
            if (version != null) return version
        }
        return null
    }

    companion object {
        const val CHECK_INTERVAL_MILLIS: Long = 6L * 60L * 60L * 1000L
        private const val MAX_FEED_BYTES: Long = 128L * 1024L
    }
}
