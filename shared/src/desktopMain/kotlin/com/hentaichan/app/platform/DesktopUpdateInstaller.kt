package com.hentaichan.app.platform

import com.hentaichan.app.domain.update.AppUpdateRelease
import com.hentaichan.app.domain.update.UpdateFeedParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

class DesktopUpdateInstaller(
    private val environment: PlatformEnvironment,
    private val okHttpClient: OkHttpClient,
) : PlatformUpdateInstaller {

    private val _installState = MutableStateFlow<UpdateInstallState>(UpdateInstallState.Idle)
    override val installState: StateFlow<UpdateInstallState> = _installState.asStateFlow()

    override val installerLabel: String = "DMG 설치 이미지"

    override fun reset() {
        _installState.value = UpdateInstallState.Idle
    }

    override fun isDirectInstallerUrl(url: String): Boolean {
        val clean = url.substringBefore('?').substringBefore('#')
        return UpdateFeedParser.isSafeHttpsUrl(url) && clean.endsWith(".dmg", ignoreCase = true)
    }

    override fun canRequestPackageInstalls(): Boolean = true

    override suspend fun downloadRelease(release: AppUpdateRelease): Result<File> = withContext(Dispatchers.IO) {
        if (!isDirectInstallerUrl(release.downloadUrl)) {
            val error = IllegalArgumentException("릴리스에 macOS DMG 설치 파일이 첨부되어 있지 않습니다.")
            _installState.value = UpdateInstallState.Failed(error.message ?: "DMG 파일이 없습니다.")
            return@withContext Result.failure(error)
        }

        _installState.value = UpdateInstallState.Downloading(
            versionName = release.versionName,
            downloadedBytes = 0L,
            totalBytes = -1L,
        )

        var tempFileRef: File? = null
        runCatching {
            val updatesDir = File(environment.appCacheDir, "updates").apply { if (!exists()) mkdirs() }
            val safeVersion = release.versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val targetFile = File(updatesDir, "HentaiChan-v$safeVersion.dmg")
            val tempFile = File(updatesDir, "HentaiChan-v$safeVersion.dmg.part")
            tempFileRef = tempFile

            val request = Request.Builder().url(release.downloadUrl).get().build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("다운로드 실패 (HTTP ${response.code})")
                val body = response.body ?: error("다운로드 응답이 비어 있습니다.")
                val totalBytes = body.contentLength()
                var downloaded = 0L
                var lastEmit = 0L
                val buffer = ByteArray(32 * 1024)
                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            downloaded += read
                            if (downloaded > MAX_DMG_BYTES) error("설치 파일 크기가 허용 한도를 초과했습니다.")
                            output.write(buffer, 0, read)
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 120L || (totalBytes > 0L && downloaded >= totalBytes)) {
                                _installState.value = UpdateInstallState.Downloading(
                                    versionName = release.versionName,
                                    downloadedBytes = downloaded,
                                    totalBytes = totalBytes,
                                )
                                lastEmit = now
                            }
                        }
                        output.flush()
                    }
                }
            }

            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
            _installState.value = UpdateInstallState.ReadyToInstall(
                versionName = release.versionName,
                installerFile = targetFile,
                needsInstallPermission = false,
            )
            targetFile
        }.onFailure { err ->
            tempFileRef?.delete()
            _installState.value = UpdateInstallState.Failed(err.localizedMessage ?: "다운로드에 실패했습니다.")
        }
    }

    override fun launchInstaller(file: File): Boolean = runCatching {
        if (!file.exists()) return@runCatching false
        if (environment.isMacOs) {
            ProcessBuilder("/usr/bin/open", file.absolutePath).start()
            true
        } else {
            false
        }
    }.getOrDefault(false)

    override fun openInstallPermissionSettings() = Unit

    companion object {
        private const val MAX_DMG_BYTES: Long = 512L * 1024L * 1024L
    }
}
