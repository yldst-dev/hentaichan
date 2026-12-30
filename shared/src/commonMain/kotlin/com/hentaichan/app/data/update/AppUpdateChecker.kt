package com.hentaichan.app.data.update

import com.hentaichan.app.data.preferences.SettingsRepository
import com.hentaichan.app.domain.update.AppUpdateCheckResult
import com.hentaichan.app.domain.update.AppUpdateRelease
import com.hentaichan.app.domain.update.AppVersionComparator
import com.hentaichan.app.domain.update.UpdateFeedParser
import com.hentaichan.app.platform.PlatformEnvironment
import com.hentaichan.app.platform.PlatformUpdateInstaller
import com.hentaichan.app.platform.UpdateInstallState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

sealed interface StartupUpdateState {
    data object Checking : StartupUpdateState
    data class Prompting(val update: AppUpdateCheckResult.UpdateAvailable) : StartupUpdateState
    data object Ready : StartupUpdateState
}

class AppUpdateChecker(
    private val okHttpClient: OkHttpClient,
    private val settingsRepository: SettingsRepository,
    private val platformEnvironment: PlatformEnvironment,
    val updateInstaller: PlatformUpdateInstaller,
) {
    private val _availableUpdate = MutableStateFlow<AppUpdateCheckResult.UpdateAvailable?>(null)
    val availableUpdate: StateFlow<AppUpdateCheckResult.UpdateAvailable?> = _availableUpdate.asStateFlow()

    private val _startupState = MutableStateFlow<StartupUpdateState>(StartupUpdateState.Checking)
    val startupState: StateFlow<StartupUpdateState> = _startupState.asStateFlow()

    val installState: StateFlow<UpdateInstallState> = updateInstaller.installState

    private val startupCheckStarted = AtomicBoolean(false)

    suspend fun runStartupCheck(
        timeoutMillis: Long = STARTUP_CHECK_TIMEOUT_MS,
    ): AppUpdateCheckResult? {
        if (!startupCheckStarted.compareAndSet(false, true)) {
            return null
        }
        val settings = settingsRepository.updateSettings.first()
        if (!settings.autoCheckEnabled) {
            _startupState.value = StartupUpdateState.Ready
            return AppUpdateCheckResult.UpToDate(
                currentVersion = AppVersionComparator.normalize(platformEnvironment.appVersionName),
                latestVersion = AppVersionComparator.normalize(platformEnvironment.appVersionName),
            )
        }

        _startupState.value = StartupUpdateState.Checking
        val result = withTimeoutOrNull(timeoutMillis) {
            checkForUpdate(manual = false, ignoreInterval = true)
        }
        val pending = _availableUpdate.value
        _startupState.value = if (pending != null) {
            StartupUpdateState.Prompting(pending)
        } else {
            StartupUpdateState.Ready
        }
        return result
    }

    suspend fun checkForUpdate(
        manual: Boolean,
        ignoreInterval: Boolean = false,
        currentVersionName: String = platformEnvironment.appVersionName,
        currentVersionCode: Int = platformEnvironment.appVersionCode,
        nowMillis: Long = System.currentTimeMillis(),
    ): AppUpdateCheckResult {
        val effectiveFeedUrl = platformEnvironment.updateFeedUrl.trim()
            .ifEmpty { DEFAULT_UPDATE_FEED_URL }
        val settings = settingsRepository.updateSettings.first()
        if (!manual) {
            if (!settings.autoCheckEnabled) {
                return AppUpdateCheckResult.UpToDate(currentVersionName, currentVersionName)
            }
            if (!ignoreInterval && settings.lastCheckedAtMillis > 0L && nowMillis - settings.lastCheckedAtMillis < AUTO_CHECK_INTERVAL_MILLIS) {
                return AppUpdateCheckResult.UpToDate(currentVersionName, currentVersionName)
            }
        }
        if (!UpdateFeedParser.isSafeHttpsUrl(effectiveFeedUrl)) {
            return AppUpdateCheckResult.Failed("업데이트 확인 주소는 https:// 형식이어야 합니다.")
        }

        val preferredExts = when {
            platformEnvironment.isMacOs -> listOf(".dmg")
            platformEnvironment.isWindows -> listOf(".msi", ".exe")
            else -> listOf(".apk")
        }
        val preferredArch = if (platformEnvironment.isDesktop) {
            val arch = System.getProperty("os.arch").orEmpty().lowercase()
            when {
                arch.contains("aarch64") || arch.contains("arm64") -> "arm64"
                arch.contains("64") -> "x64"
                else -> null
            }
        } else {
            null
        }
        val result = fetchAndCompare(
            okHttpClient = okHttpClient,
            feedUrl = effectiveFeedUrl,
            currentVersionName = currentVersionName,
            currentVersionCode = currentVersionCode,
            enforceHttpsFeed = true,
            preferredAssetExtensions = preferredExts,
            preferredArchToken = preferredArch,
        )

        if (result !is AppUpdateCheckResult.Failed) {
            settingsRepository.recordUpdateCheckedAt(nowMillis)
        }

        if (result is AppUpdateCheckResult.UpdateAvailable) {
            val isSkipped = !manual &&
                settings.skippedVersion.isNotBlank() &&
                AppVersionComparator.normalize(result.release.versionName)
                    .equals(AppVersionComparator.normalize(settings.skippedVersion), ignoreCase = true)
            if (!isSkipped) {
                updateInstaller.reset()
                _availableUpdate.value = result
            }
        }

        return result
    }

    suspend fun downloadAndInstall(release: AppUpdateRelease) {
        val result = updateInstaller.downloadRelease(release)
        val file = result.getOrNull() ?: return
        if (updateInstaller.canRequestPackageInstalls()) {
            updateInstaller.launchInstaller(file)
        }
    }

    fun launchDownloadedInstaller(file: File): Boolean = updateInstaller.launchInstaller(file)

    fun openInstallPermissionSettings() = updateInstaller.openInstallPermissionSettings()

    fun refreshInstallPermission() = updateInstaller.refreshInstallPermission()

    fun dismissPrompt() {
        updateInstaller.reset()
        _availableUpdate.value = null
        _startupState.value = StartupUpdateState.Ready
    }

    suspend fun skipVersion(versionName: String) {
        settingsRepository.setSkippedUpdateVersion(AppVersionComparator.normalize(versionName))
        updateInstaller.reset()
        _availableUpdate.value = null
        _startupState.value = StartupUpdateState.Ready
    }

    companion object {
        const val DEFAULT_UPDATE_FEED_URL: String = "https://api.github.com/repos/yldst-dev/hentaichan/releases/latest"
        const val STARTUP_CHECK_TIMEOUT_MS: Long = 4_500L
        const val AUTO_CHECK_INTERVAL_MILLIS: Long = 12L * 60L * 60L * 1000L
        private const val MAX_RESPONSE_BYTES: Long = 256L * 1024L

        internal suspend fun fetchAndCompare(
            okHttpClient: OkHttpClient,
            feedUrl: String,
            currentVersionName: String,
            currentVersionCode: Int,
            enforceHttpsFeed: Boolean = true,
            preferredAssetExtension: String = ".apk",
        ): AppUpdateCheckResult = fetchAndCompare(
            okHttpClient = okHttpClient,
            feedUrl = feedUrl,
            currentVersionName = currentVersionName,
            currentVersionCode = currentVersionCode,
            enforceHttpsFeed = enforceHttpsFeed,
            preferredAssetExtensions = listOf(preferredAssetExtension),
            preferredArchToken = null,
        )

        internal suspend fun fetchAndCompare(
            okHttpClient: OkHttpClient,
            feedUrl: String,
            currentVersionName: String,
            currentVersionCode: Int,
            enforceHttpsFeed: Boolean = true,
            preferredAssetExtensions: List<String>,
            preferredArchToken: String? = null,
        ): AppUpdateCheckResult = withContext(Dispatchers.IO) {
            if (enforceHttpsFeed && !UpdateFeedParser.isSafeHttpsUrl(feedUrl)) {
                return@withContext AppUpdateCheckResult.Failed("업데이트 확인 주소는 https:// 형식이어야 합니다.")
            }

            runCatching {
                val request = Request.Builder()
                    .url(feedUrl)
                    .header("Accept", "application/vnd.github+json, application/json")
                    .header("User-Agent", "HentaiChan/${AppVersionComparator.normalize(currentVersionName)}")
                    .get()
                    .build()

                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext AppUpdateCheckResult.Failed(
                            "업데이트 서버 응답 오류 (HTTP ${response.code})",
                        )
                    }
                    val body = response.body ?: return@withContext AppUpdateCheckResult.Failed(
                        "업데이트 응답 본문이 비어 있습니다.",
                    )
                    val contentLength = body.contentLength()
                    if (contentLength > MAX_RESPONSE_BYTES) {
                        return@withContext AppUpdateCheckResult.Failed("업데이트 응답 크기가 허용 한도를 초과했습니다.")
                    }
                    val source = body.source()
                    source.request(MAX_RESPONSE_BYTES + 1L)
                    if (source.buffer.size > MAX_RESPONSE_BYTES) {
                        return@withContext AppUpdateCheckResult.Failed("업데이트 응답 크기가 허용 한도를 초과했습니다.")
                    }
                    val rawJson = source.readUtf8()
                    val release = UpdateFeedParser.parseRelease(
                        rawJson = rawJson,
                        preferredAssetExtensions = preferredAssetExtensions,
                        preferredArchToken = preferredArchToken,
                    ).getOrElse { error ->
                        return@withContext AppUpdateCheckResult.Failed(
                            error.localizedMessage ?: "업데이트 정보 파싱에 실패했습니다.",
                        )
                    }
                    val hasUpdate = AppVersionComparator.isNewer(
                        currentVersionName = currentVersionName,
                        currentVersionCode = currentVersionCode,
                        remoteVersionName = release.versionName,
                        remoteVersionCode = release.versionCode,
                    )
                    if (hasUpdate) {
                        AppUpdateCheckResult.UpdateAvailable(
                            currentVersion = AppVersionComparator.normalize(currentVersionName),
                            release = release,
                        )
                    } else {
                        AppUpdateCheckResult.UpToDate(
                            currentVersion = AppVersionComparator.normalize(currentVersionName),
                            latestVersion = release.versionName,
                        )
                    }
                }
            }.getOrElse { error ->
                AppUpdateCheckResult.Failed(error.localizedMessage ?: "업데이트 확인 중 오류가 발생했습니다.")
            }
        }
    }
}
