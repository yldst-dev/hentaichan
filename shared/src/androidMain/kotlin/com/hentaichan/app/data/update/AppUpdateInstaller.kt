package com.hentaichan.app.data.update

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.hentaichan.app.domain.update.AppUpdateRelease
import com.hentaichan.app.domain.update.UpdateFeedParser
import com.hentaichan.app.platform.AndroidPlatformEnvironment
import com.hentaichan.app.platform.PlatformUpdateInstaller
import com.hentaichan.app.platform.UpdateInstallState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream


class AppUpdateInstaller(
    private val environment: AndroidPlatformEnvironment,
    private val okHttpClient: OkHttpClient,
) : PlatformUpdateInstaller {
    private val context: Context get() = environment.appContext
    override val installerLabel: String = "릴리스 APK"
    override fun isDirectInstallerUrl(url: String): Boolean = isDirectApkUrl(url)
    override suspend fun downloadRelease(release: AppUpdateRelease): Result<File> = downloadReleaseApk(release)
    override fun launchInstaller(file: File): Boolean = launchApkInstaller(environment.currentActivity() ?: context, file)
    override fun openInstallPermissionSettings() = openInstallPermissionSettings(environment.currentActivity() ?: context)
    private val _installState = MutableStateFlow<UpdateInstallState>(UpdateInstallState.Idle)
    override val installState: StateFlow<UpdateInstallState> = _installState.asStateFlow()

    override fun reset() {
        _installState.value = UpdateInstallState.Idle
    }

    suspend fun downloadReleaseApk(release: AppUpdateRelease): Result<File> = withContext(Dispatchers.IO) {
        if (!UpdateFeedParser.isSafeHttpsUrl(release.downloadUrl)) {
            val error = IllegalArgumentException("안전한 HTTPS 다운로드 주소가 아닙니다.")
            _installState.value = UpdateInstallState.Failed(error.message ?: "잘못된 주소입니다.")
            return@withContext Result.failure(error)
        }
        if (!isDirectApkUrl(release.downloadUrl)) {
            val error = IllegalArgumentException("릴리스에 APK 설치 파일이 첨부되어 있지 않습니다.")
            _installState.value = UpdateInstallState.Failed(error.message ?: "APK 파일이 없습니다.")
            return@withContext Result.failure(error)
        }

        _installState.value = UpdateInstallState.Downloading(
            versionName = release.versionName,
            downloadedBytes = 0L,
            totalBytes = -1L,
        )

        var tempFileRef: File? = null
        runCatching {
            val updatesDir = File(context.cacheDir, UPDATES_DIR_NAME).apply {
                if (!exists()) mkdirs()
            }
            val safeVersion = sanitizeVersionForFilename(release.versionName)
            val targetFile = File(updatesDir, "hentaichan-v$safeVersion.apk")
            val tempFile = File(updatesDir, "hentaichan-v$safeVersion.apk.part")
            tempFileRef = tempFile
            updatesDir.listFiles()?.forEach { file ->
                if (file.name != targetFile.name && file.name != tempFile.name) {
                    file.delete()
                }
            }

            val request = Request.Builder()
                .url(release.downloadUrl)
                .get()
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("APK 다운로드 실패 (HTTP ${response.code})")
                }
                val body = response.body ?: error("다운로드 응답이 비어 있습니다.")
                val totalBytes = body.contentLength()
                if (totalBytes > MAX_APK_BYTES) {
                    error("설치 파일 크기가 허용 한도를 초과했습니다.")
                }

                var downloaded = 0L
                var lastEmit = 0L
                val buffer = ByteArray(16 * 1024)
                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            downloaded += read
                            if (downloaded > MAX_APK_BYTES) {
                                error("설치 파일 크기가 허용 한도를 초과했습니다.")
                            }
                            output.write(buffer, 0, read)
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= PROGRESS_EMIT_INTERVAL_MS || (totalBytes > 0L && downloaded >= totalBytes)) {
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

            require(hasValidZipHeader(tempFile)) { "올바른 APK 파일 형식이 아닙니다." }
            require(verifyMatchingPackageName(tempFile)) {
                "패키지 식별자가 일치하지 않아 설치를 중단했습니다."
            }

            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            val needsPermission = !canRequestPackageInstalls()
            _installState.value = UpdateInstallState.ReadyToInstall(
                versionName = release.versionName,
                installerFile = targetFile,
                needsInstallPermission = needsPermission,
            )
            targetFile
        }.onFailure { error ->
            tempFileRef?.delete()
            _installState.value = UpdateInstallState.Failed(
                error.localizedMessage ?: "업데이트 파일 다운로드에 실패했습니다.",
            )
        }
    }

    override fun canRequestPackageInstalls(): Boolean {
        return context.packageManager.canRequestPackageInstalls()
    }

    override fun refreshInstallPermission() {
        val current = _installState.value as? UpdateInstallState.ReadyToInstall ?: return
        val needsPermission = !canRequestPackageInstalls()
        if (current.needsInstallPermission != needsPermission) {
            _installState.value = current.copy(needsInstallPermission = needsPermission)
        }
    }

    fun openInstallPermissionSettings(activityContext: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            "package:${context.packageName}".toUri(),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { activityContext.startActivity(intent) }
    }

    fun launchApkInstaller(activityContext: Context, apkFile: File): Boolean {
        if (!apkFile.exists()) {
            _installState.value = UpdateInstallState.Failed("다운로드된 설치 파일을 찾을 수 없습니다.")
            return false
        }
        if (!canRequestPackageInstalls()) {
            val current = _installState.value
            val version = (current as? UpdateInstallState.ReadyToInstall)?.versionName.orEmpty()
            _installState.value = UpdateInstallState.ReadyToInstall(
                versionName = version,
                installerFile = apkFile,
                needsInstallPermission = true,
            )
            openInstallPermissionSettings(activityContext)
            return false
        }
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, APK_MIME_TYPE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            activityContext.startActivity(installIntent)
            true
        }.onFailure { error ->
            _installState.value = UpdateInstallState.Failed(
                error.localizedMessage ?: "설치 화면을 열지 못했습니다.",
            )
        }.getOrDefault(false)
    }

    private fun verifyMatchingPackageName(apkFile: File): Boolean {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageArchiveInfo(
                apkFile.absolutePath,
                android.content.pm.PackageManager.PackageInfoFlags.of(0),
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, 0)
        }
        return info?.packageName == context.packageName
    }

    companion object {
        private const val UPDATES_DIR_NAME = "updates"
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
        private const val MAX_APK_BYTES = 200L * 1024L * 1024L
        private const val PROGRESS_EMIT_INTERVAL_MS = 100L

        fun isDirectApkUrl(url: String): Boolean {
            val path = url.substringBefore('?').substringBefore('#')
            return path.endsWith(".apk", ignoreCase = true)
        }

        fun sanitizeVersionForFilename(version: String): String {
            return version.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "latest" }
        }

        fun hasValidZipHeader(file: File): Boolean {
            if (!file.exists() || file.length() < 4L) return false
            val header = ByteArray(4)
            file.inputStream().use { stream ->
                if (stream.read(header) < 4) return false
            }
            return header[0] == 0x50.toByte() &&
                header[1] == 0x4B.toByte() &&
                header[2] == 0x03.toByte() &&
                header[3] == 0x04.toByte()
        }
    }
}
