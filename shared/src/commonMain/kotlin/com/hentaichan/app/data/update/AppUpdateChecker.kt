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
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

class AppUpdateChecker(
    private val okHttpClient: OkHttpClient,
    private val settingsRepository: SettingsRepository,
    private val platformEnvironment: PlatformEnvironment,
    val updateInstaller: PlatformUpdateInstaller,
) {
    private val _availableUpdate = MutableStateFlow<AppUpdateCheckResult.UpdateAvailable?>(null)
    val availableUpdate: StateFlow<AppUpdateCheckResult.UpdateAvailable?> = _availableUpdate.asStateFlow()

    val installState: StateFlow<UpdateInstallState> = updateInstaller.installState

    suspend fun checkForUpdate(
        manual: Boolean,
        currentVersionName: String = platformEnvironment.appVersionName,
        currentVersionCode: Int = platformEnvironment.appVersionCode,
        nowMillis: Long = System.currentTimeMillis(),
    ): AppUpdateCheckResult {
        val effectiveFeedUrl = platformEnvironment.updateFeedUrl.trim()
        if (effectiveFeedUrl.isEmpty()) {
            return AppUpdateCheckResult.NotConfigured
        }
        val settings = settingsRepository.updateSettings.first()
        if (!manual) {
            if (!settings.autoCheckEnabled) {
                return AppUpdateCheckResult.UpToDate(currentVersionName, currentVersionName)
            }
            if (settings.lastCheckedAtMillis > 0L && nowMillis - settings.lastCheckedAtMillis < AUTO_CHECK_INTERVAL_MILLIS) {
                return AppUpdateCheckResult.UpToDate(currentVersionName, currentVersionName)
            }
        }
        if (!UpdateFeedParser.isSafeHttpsUrl(effectiveFeedUrl)) {
            return AppUpdateCheckResult.Failed("업데이트 확인 주소는 https:// 형식이어야 합니다.")
        }

        val preferredExt = if (platformEnvironment.isMacOs) ".dmg" else ".apk"
        val result = fetchAndCompare(
            okHttpClient = okHttpClient,
            feedUrl = effectiveFeedUrl,
            currentVersionName = currentVersionName,
            currentVersionCode = currentVersionCode,
            enforceHttpsFeed = true,
            preferredAssetExtension = preferredExt,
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

    fun dismissPrompt() {
        updateInstaller.reset()
        _availableUpdate.value = null
    }

    suspend fun skipVersion(versionName: String) {
        settingsRepository.setSkippedUpdateVersion(AppVersionComparator.normalize(versionName))
        updateInstaller.reset()
        _availableUpdate.value = null
    }

    companion object {
        const val AUTO_CHECK_INTERVAL_MILLIS: Long = 12L * 60L * 60L * 1000L
        private const val MAX_RESPONSE_BYTES: Long = 256L * 1024L

        internal suspend fun fetchAndCompare(
            okHttpClient: OkHttpClient,
            feedUrl: String,
            currentVersionName: String,
            currentVersionCode: Int,
            enforceHttpsFeed: Boolean = true,
            preferredAssetExtension: String = ".apk",
        ): AppUpdateCheckResult = withContext(Dispatchers.IO) {
            if (enforceHttpsFeed && !UpdateFeedParser.isSafeHttpsUrl(feedUrl)) {
                return@withContext AppUpdateCheckResult.Failed("업데이트 확인 주소는 https:// 형식이어야 합니다.")
            }

            runCatching {
                val request = Request.Builder()
                    .url(feedUrl)
                    .header("Accept", "application/vnd.github+json, application/json")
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
                        preferredAssetExtension = preferredAssetExtension,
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
