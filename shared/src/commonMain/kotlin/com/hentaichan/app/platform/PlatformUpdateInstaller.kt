package com.hentaichan.app.platform

import com.hentaichan.app.domain.update.AppUpdateRelease
import kotlinx.coroutines.flow.StateFlow
import java.io.File

sealed interface UpdateInstallState {
    data object Idle : UpdateInstallState

    data class Downloading(
        val versionName: String,
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : UpdateInstallState {
        val progressFraction: Float?
            get() = if (totalBytes > 0L) {
                (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                null
            }
    }

    data class ReadyToInstall(
        val versionName: String,
        val installerFile: File,
        val needsInstallPermission: Boolean,
    ) : UpdateInstallState

    data class Installing(
        val versionName: String,
    ) : UpdateInstallState

    data class Failed(val message: String) : UpdateInstallState
}

interface PlatformUpdateInstaller {
    val installState: StateFlow<UpdateInstallState>
    val installerLabel: String
    fun reset()
    fun isDirectInstallerUrl(url: String): Boolean
    fun canRequestPackageInstalls(): Boolean
    fun refreshInstallPermission() {}
    suspend fun downloadRelease(release: AppUpdateRelease): Result<File>
    fun launchInstaller(file: File): Boolean
    fun openInstallPermissionSettings()
}

object UpdateInstallerUtils {
    fun isDirectApkUrl(rawUrl: String): Boolean {
        val clean = rawUrl.trim().substringBefore('?').substringBefore('#')
        return com.hentaichan.app.domain.update.UpdateFeedParser.isSafeHttpsUrl(rawUrl) &&
            clean.endsWith(".apk", ignoreCase = true)
    }

    fun isDirectDmgUrl(rawUrl: String): Boolean {
        val clean = rawUrl.trim().substringBefore('?').substringBefore('#')
        return com.hentaichan.app.domain.update.UpdateFeedParser.isSafeHttpsUrl(rawUrl) &&
            clean.endsWith(".dmg", ignoreCase = true)
    }

    fun isDirectWindowsInstallerUrl(rawUrl: String): Boolean {
        val clean = rawUrl.trim().substringBefore('?').substringBefore('#')
        return com.hentaichan.app.domain.update.UpdateFeedParser.isSafeHttpsUrl(rawUrl) &&
            (clean.endsWith(".msi", ignoreCase = true) || clean.endsWith(".exe", ignoreCase = true))
    }

    fun sanitizeVersionForFilename(rawVersion: String): String {
        return rawVersion.trim().replace(Regex("[^A-Za-z0-9._-]"), "_")
    }

    fun hasValidZipHeader(file: File): Boolean {
        if (!file.exists() || file.length() < 4L) return false
        return runCatching {
            file.inputStream().use { input ->
                val header = ByteArray(4)
                val read = input.read(header)
                read == 4 &&
                    header[0] == 0x50.toByte() &&
                    header[1] == 0x4B.toByte() &&
                    header[2] == 0x03.toByte() &&
                    header[3] == 0x04.toByte()
            }
        }.getOrDefault(false)
    }

    fun hasValidMsiHeader(file: File): Boolean {
        if (!file.exists() || file.length() < 8L) return false
        return runCatching {
            file.inputStream().use { input ->
                val header = ByteArray(8)
                val read = input.read(header)
                read == 8 &&
                    header[0] == 0xD0.toByte() &&
                    header[1] == 0xCF.toByte() &&
                    header[2] == 0x11.toByte() &&
                    header[3] == 0xE0.toByte() &&
                    header[4] == 0xA1.toByte() &&
                    header[5] == 0xB1.toByte() &&
                    header[6] == 0x1A.toByte() &&
                    header[7] == 0xE1.toByte()
            }
        }.getOrDefault(false)
    }

    fun hasValidPeExeHeader(file: File): Boolean {
        if (!file.exists() || file.length() < 2L) return false
        return runCatching {
            file.inputStream().use { input ->
                val header = ByteArray(2)
                val read = input.read(header)
                read == 2 &&
                    header[0] == 0x4D.toByte() &&
                    header[1] == 0x5A.toByte()
            }
        }.getOrDefault(false)
    }
}
