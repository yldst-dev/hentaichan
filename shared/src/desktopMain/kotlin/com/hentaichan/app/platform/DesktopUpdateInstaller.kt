package com.hentaichan.app.platform

import com.hentaichan.app.domain.update.AppUpdateRelease
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.awt.Desktop
import java.io.File
import java.io.FileOutputStream

internal object DesktopSelfUpdateHelper {
    const val MAC_BUNDLE_ID: String = "com.hentaichan.desktop"

    fun resolveRunningMacAppBundle(appPath: String?): File? {
        val raw = appPath?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        var current: File? = File(raw).absoluteFile
        while (current != null) {
            if (current.name.endsWith(".app", ignoreCase = true) && current.isDirectory) {
                val plist = File(current, "Contents/Info.plist")
                if (!plist.isFile) return null
                val normalizedPath = current.absolutePath
                if (normalizedPath.startsWith("/Volumes/")) return null
                val parent = current.parentFile ?: return null
                return if (parent.canWrite()) current else null
            }
            current = current.parentFile
        }
        return null
    }

    fun resolveRunningWindowsExe(appPath: String?): File? {
        val raw = appPath?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val file = File(raw)
        val lower = file.name.lowercase()
        if (lower == "java.exe" || lower == "javaw.exe") return null
        return if (file.isFile && lower.endsWith(".exe")) file else null
    }

    fun hasValidDmgPayload(file: File): Boolean {
        if (!file.exists() || file.length() < 4096L) return false
        return runCatching {
            file.inputStream().use { input ->
                val head = ByteArray(16)
                val read = input.read(head)
                if (read <= 0) return@use false
                val prefix = String(head, 0, read, Charsets.UTF_8).trimStart()
                !prefix.startsWith("<") && !prefix.startsWith("{")
            }
        }.getOrDefault(false)
    }
}

class DesktopUpdateInstaller(
    private val environment: PlatformEnvironment,
    private val okHttpClient: OkHttpClient,
    private val onRequestAppExit: () -> Unit = {},
) : PlatformUpdateInstaller {

    private val _installState = MutableStateFlow<UpdateInstallState>(UpdateInstallState.Idle)
    override val installState: StateFlow<UpdateInstallState> = _installState.asStateFlow()

    override val installerLabel: String = when {
        environment.isMacOs -> "macOS 업데이트 파일"
        environment.isWindows -> "Windows 설치 파일"
        else -> "데스크톱 설치 파일"
    }

    override fun reset() {
        _installState.value = UpdateInstallState.Idle
    }

    override fun isDirectInstallerUrl(url: String): Boolean = when {
        environment.isMacOs -> UpdateInstallerUtils.isDirectDmgUrl(url)
        environment.isWindows -> UpdateInstallerUtils.isDirectWindowsInstallerUrl(url)
        else -> false
    }

    override fun canRequestPackageInstalls(): Boolean = true

    override suspend fun downloadRelease(release: AppUpdateRelease): Result<File> = withContext(Dispatchers.IO) {
        if (!isDirectInstallerUrl(release.downloadUrl)) {
            val message = when {
                environment.isMacOs -> "릴리스에 macOS DMG 설치 파일이 첨부되어 있지 않습니다."
                environment.isWindows -> "릴리스에 Windows 설치 파일(.msi/.exe)이 첨부되어 있지 않습니다."
                else -> "릴리스에 설치 파일이 첨부되어 있지 않습니다."
            }
            val error = IllegalArgumentException(message)
            _installState.value = UpdateInstallState.Failed(message)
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
            val safeVersion = UpdateInstallerUtils.sanitizeVersionForFilename(release.versionName)
            val ext = resolveExtension(release.downloadUrl)
            val targetFile = File(updatesDir, "HentaiChan-v$safeVersion$ext")
            val tempFile = File(updatesDir, "HentaiChan-v$safeVersion$ext.part")
            tempFileRef = tempFile
            updatesDir.listFiles()?.forEach { existing ->
                if (existing.name != targetFile.name && existing.name != tempFile.name) {
                    existing.delete()
                }
            }

            val request = Request.Builder()
                .url(release.downloadUrl)
                .header("User-Agent", "HentaiChan/${environment.appVersionName}")
                .get()
                .build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("다운로드 실패 (HTTP ${response.code})")
                val body = response.body ?: error("다운로드 응답이 비어 있습니다.")
                val totalBytes = body.contentLength()
                if (totalBytes > MAX_INSTALLER_BYTES) error("설치 파일 크기가 허용 한도를 초과했습니다.")
                var downloaded = 0L
                var lastEmit = 0L
                val buffer = ByteArray(32 * 1024)
                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            downloaded += read
                            if (downloaded > MAX_INSTALLER_BYTES) error("설치 파일 크기가 허용 한도를 초과했습니다.")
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

            validateDownloadedFile(tempFile, ext)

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
        val currentVersion = (_installState.value as? UpdateInstallState.ReadyToInstall)?.versionName.orEmpty()
        when {
            environment.isMacOs -> launchMacSelfUpdateOrOpenDmg(file, currentVersion)
            environment.isWindows -> launchWindowsSelfUpdateOrOpen(file, currentVersion)
            else -> false
        }
    }.getOrDefault(false)

    override fun openInstallPermissionSettings() = Unit

    private fun validateDownloadedFile(file: File, ext: String) {
        when (ext) {
            ".msi" -> require(UpdateInstallerUtils.hasValidMsiHeader(file)) { "올바른 MSI 설치 파일 형식이 아닙니다." }
            ".exe" -> require(UpdateInstallerUtils.hasValidPeExeHeader(file)) { "올바른 EXE 설치 파일 형식이 아닙니다." }
            ".dmg" -> require(DesktopSelfUpdateHelper.hasValidDmgPayload(file)) { "올바른 DMG 이미지 파일이 아닙니다." }
        }
    }

    private fun launchMacSelfUpdateOrOpenDmg(dmgFile: File, versionName: String): Boolean {
        val jpackagePath = System.getProperty("jpackage.app-path")
        val codePath = runCatching {
            DesktopUpdateInstaller::class.java.protectionDomain?.codeSource?.location?.toURI()?.let(::File)?.absolutePath
        }.getOrNull()
        val runningApp = DesktopSelfUpdateHelper.resolveRunningMacAppBundle(jpackagePath)
            ?: DesktopSelfUpdateHelper.resolveRunningMacAppBundle(codePath)

        if (runningApp != null) {
            val pid = ProcessHandle.current().pid().toString()
            val started = runCatching {
                ProcessBuilder(
                    "/bin/sh",
                    "-c",
                    MAC_SELF_UPDATE_SCRIPT,
                    "--",
                    pid,
                    dmgFile.absolutePath,
                    runningApp.absolutePath,
                    DesktopSelfUpdateHelper.MAC_BUNDLE_ID,
                ).start()
                true
            }.getOrDefault(false)
            if (started) {
                _installState.value = UpdateInstallState.Installing(versionName)
                onRequestAppExit()
                return true
            }
        }

        ProcessBuilder("/usr/bin/open", dmgFile.absolutePath).start()
        return true
    }

    private fun launchWindowsSelfUpdateOrOpen(installerFile: File, versionName: String): Boolean {
        val runningExe = DesktopSelfUpdateHelper.resolveRunningWindowsExe(System.getProperty("jpackage.app-path"))
            ?: DesktopSelfUpdateHelper.resolveRunningWindowsExe(
                runCatching { ProcessHandle.current().info().command().orElse(null) }.getOrNull(),
            )
        val installerPath = runCatching { installerFile.canonicalPath }.getOrDefault(installerFile.absolutePath)
        val pid = ProcessHandle.current().pid().toString()

        if (installerFile.name.endsWith(".exe", ignoreCase = true)) {
            val args = mutableListOf(installerPath, "--update", "--wait-pid", pid, "--relaunch")
            runningExe?.parentFile?.absolutePath?.takeIf { it.isNotBlank() }?.let { dir ->
                args.add("--dir")
                args.add(dir)
            }
            val started = runCatching {
                ProcessBuilder(args).start()
                true
            }.getOrDefault(false)
            if (started) {
                _installState.value = UpdateInstallState.Installing(versionName)
                onRequestAppExit()
                return true
            }
        }

        if (installerFile.name.endsWith(".msi", ignoreCase = true) && !installerPath.contains('"')) {
            val started = runCatching {
                val pb = ProcessBuilder(
                    "powershell.exe",
                    "-NoProfile",
                    "-NonInteractive",
                    "-WindowStyle",
                    "Hidden",
                    "-Command",
                    WINDOWS_MSI_SELF_UPDATE_SCRIPT,
                )
                pb.environment()["HC_PID"] = pid
                pb.environment()["HC_INSTALLER"] = installerPath
                pb.environment()["HC_RELAUNCH_EXE"] = runningExe?.absolutePath.orEmpty()
                pb.start()
                true
            }.getOrDefault(false)
            if (started) {
                _installState.value = UpdateInstallState.Installing(versionName)
                onRequestAppExit()
                return true
            }
            val msiStarted = runCatching {
                ProcessBuilder("msiexec", "/i", installerPath).start()
                true
            }.getOrDefault(false)
            if (msiStarted) {
                _installState.value = UpdateInstallState.Installing(versionName)
                onRequestAppExit()
                return true
            }
        }

        val opened = runCatching {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                Desktop.getDesktop().open(installerFile)
                true
            } else {
                false
            }
        }.getOrDefault(false)
        if (opened && runningExe != null) {
            _installState.value = UpdateInstallState.Installing(versionName)
            onRequestAppExit()
        }
        return opened
    }

    private fun resolveExtension(rawUrl: String): String {
        val clean = rawUrl.trim().substringBefore('?').substringBefore('#').lowercase()
        return when {
            clean.endsWith(".dmg") -> ".dmg"
            clean.endsWith(".msi") -> ".msi"
            clean.endsWith(".exe") -> ".exe"
            environment.isWindows -> ".msi"
            else -> ".dmg"
        }
    }

    companion object {
        private const val MAX_INSTALLER_BYTES: Long = 512L * 1024L * 1024L

        private val MAC_SELF_UPDATE_SCRIPT = listOf(
            "PID=\"\$1\"",
            "DMG=\"\$2\"",
            "TARGET=\"\$3\"",
            "EXPECTED_ID=\"\$4\"",
            "MOUNT=\$(/usr/bin/mktemp -d /tmp/hentaichan_upd.XXXXXX) || exit 1",
            "cleanup() {",
            "  /usr/bin/hdiutil detach \"\$MOUNT\" -quiet 2>/dev/null || /usr/bin/hdiutil detach \"\$MOUNT\" -force -quiet 2>/dev/null || true",
            "  /bin/rmdir \"\$MOUNT\" 2>/dev/null || true",
            "}",
            "trap cleanup EXIT",
            "/usr/bin/hdiutil attach -nobrowse -readonly -mountpoint \"\$MOUNT\" \"\$DMG\" >/dev/null 2>&1 || { /usr/bin/open \"\$DMG\"; exit 1; }",
            "SRC_APP=\"\"",
            "for cand in \"\$MOUNT\"/*.app; do",
            "  if [ -d \"\$cand\" ]; then SRC_APP=\"\$cand\"; break; fi",
            "done",
            "if [ -z \"\$SRC_APP\" ] || [ ! -f \"\$SRC_APP/Contents/Info.plist\" ]; then /usr/bin/open \"\$DMG\"; exit 1; fi",
            "ACTUAL_ID=\$(/usr/libexec/PlistBuddy -c \"Print :CFBundleIdentifier\" \"\$SRC_APP/Contents/Info.plist\" 2>/dev/null)",
            "if [ \"\$ACTUAL_ID\" != \"\$EXPECTED_ID\" ]; then exit 1; fi",
            "i=0",
            "while /bin/kill -0 \"\$PID\" 2>/dev/null && [ \"\$i\" -lt 40 ]; do",
            "  /bin/sleep 0.5",
            "  i=\$((i + 1))",
            "done",
            "STAGE=\"\${TARGET}.new.\$\$\"",
            "BACKUP=\"\${TARGET}.bak.\$\$\"",
            "/bin/rm -rf \"\$STAGE\" \"\$BACKUP\"",
            "/usr/bin/ditto \"\$SRC_APP\" \"\$STAGE\" || { /bin/rm -rf \"\$STAGE\"; /usr/bin/open \"\$DMG\"; exit 1; }",
            "/bin/mv \"\$TARGET\" \"\$BACKUP\" || { /bin/rm -rf \"\$STAGE\"; /usr/bin/open \"\$DMG\"; exit 1; }",
            "if /bin/mv \"\$STAGE\" \"\$TARGET\"; then",
            "  /bin/rm -rf \"\$BACKUP\"",
            "  /usr/bin/xattr -dr com.apple.quarantine \"\$TARGET\" 2>/dev/null || true",
            "  /usr/bin/open -n \"\$TARGET\"",
            "else",
            "  /bin/mv \"\$BACKUP\" \"\$TARGET\" 2>/dev/null || true",
            "  /bin/rm -rf \"\$STAGE\"",
            "  /usr/bin/open \"\$DMG\"",
            "  exit 1",
            "fi",
        ).joinToString("\n")

        private val WINDOWS_MSI_SELF_UPDATE_SCRIPT = listOf(
            "\$p = [int]\$env:HC_PID",
            "if (\$p -gt 0) { Wait-Process -Id \$p -Timeout 20 -ErrorAction SilentlyContinue }",
            "\$msiArgs = '/i \"' + \$env:HC_INSTALLER + '\" /qb'",
            "\$proc = Start-Process -FilePath 'msiexec.exe' -ArgumentList \$msiArgs -PassThru -Wait",
            "if (\$proc.ExitCode -eq 0 -and \$env:HC_RELAUNCH_EXE -and (Test-Path \$env:HC_RELAUNCH_EXE)) {",
            "  Start-Process -FilePath \$env:HC_RELAUNCH_EXE",
            "}",
        ).joinToString("; ")
    }
}
