package com.hentaichan.app.data.translation

import com.hentaichan.app.platform.PlatformEnvironment
import com.hentaichan.app.platform.PlatformFileRef
import com.hentaichan.app.platform.PlatformFileSystem
import com.hentaichan.app.data.preferences.SettingsRepository
import com.hentaichan.app.domain.translation.DeviceAcceleratorDetector
import com.hentaichan.app.domain.translation.DeviceAcceleratorInfo
import com.hentaichan.app.domain.translation.LocalModelProfile
import com.hentaichan.app.domain.translation.LocalTranslationCatalog
import com.hentaichan.app.domain.translation.LocalTranslationSettings
import com.hentaichan.app.domain.translation.ModelInstallStatus
import com.hentaichan.app.domain.translation.TranslationBackendMode
import com.hentaichan.app.domain.translation.TranslationModelArtifact
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.ProxySelector
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.coroutineContext

class LocalModelManager(
    private val environment: PlatformEnvironment,
    private val fileSystem: PlatformFileSystem,
    private val settingsRepository: SettingsRepository,
    dns: Dns,
    proxySelector: ProxySelector,
) {
    private val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeCall = AtomicReference<Call?>(null)
    @Volatile
    private var activeDownloadJob: Job? = null

    val deviceAcceleratorInfo: DeviceAcceleratorInfo = environment.detectAcceleratorInfo()

    private val downloadClient = OkHttpClient.Builder()
        .dns(dns)
        .proxySelector(proxySelector)
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    private val _installStatus = MutableStateFlow<ModelInstallStatus>(
        ModelInstallStatus.NotInstalled(
            missingBytes = LocalTranslationCatalog.totalDownloadBytes(
                LocalModelProfile.QWEN3_0_6B_FAST,
                deviceAcceleratorInfo.socFamily,
            ),
        ),
    )
    val installStatus: StateFlow<ModelInstallStatus> = _installStatus.asStateFlow()

    init {
        downloadScope.launch {
            settingsRepository.localTranslationSettings.collect { settings ->
                if (activeDownloadJob?.isActive != true) {
                    refreshStatusFor(settings)
                }
            }
        }
    }

    fun modelsDir(): File {
        val dir = File(environment.appFilesDir, "translation_models")
        if (!dir.exists()) dir.mkdirs()
        val nomedia = File(dir, ".nomedia")
        if (!nomedia.exists()) runCatching { nomedia.createNewFile() }
        return dir
    }

    fun detectorModelFile(): File = File(modelsDir(), LocalTranslationCatalog.DETECTOR.fileName)

    fun ocrModelFile(): File = File(modelsDir(), LocalTranslationCatalog.OCR_MODEL.fileName)

    fun ocrVocabFile(): File = File(modelsDir(), LocalTranslationCatalog.OCR_VOCAB.fileName)

    fun llmModelFile(settings: LocalTranslationSettings): File {
        val fileName = when (settings.selectedProfile) {
            LocalModelProfile.CUSTOM_LOCAL -> settings.customModelFileName.ifBlank {
                if (File(modelsDir(), CUSTOM_GGUF_NAME).exists()) CUSTOM_GGUF_NAME else CUSTOM_LITERT_NAME
            }
            LocalModelProfile.NPU_NATIVE ->
                LocalTranslationCatalog.llmArtifactFor(
                    LocalModelProfile.NPU_NATIVE,
                    deviceAcceleratorInfo.socFamily,
                )?.fileName ?: LocalModelProfile.QWEN3_0_6B_FAST.fileName
            else -> settings.selectedProfile.fileName
        }
        return File(modelsDir(), fileName)
    }

    fun missingSetupMessage(settings: LocalTranslationSettings): String {
        return if (settings.backendMode == TranslationBackendMode.CODEX_GATEWAY) {
            when (settings.codexGatewaySource) {
                com.hentaichan.app.domain.translation.CodexGatewaySource.EMBEDDED ->
                    "말풍선 탐지 모델(11MB) 설치와 OpenAI Codex 로그인이 필요합니다."
                com.hentaichan.app.domain.translation.CodexGatewaySource.OPENROUTER ->
                    "말풍선 탐지 모델(11MB) 설치와 OpenRouter API 키 입력이 필요합니다."
                com.hentaichan.app.domain.translation.CodexGatewaySource.EXTERNAL ->
                    "말풍선 탐지 모델(11MB) 설치와 외부 게이트웨이 설정이 필요합니다."
            }
        } else {
            if (settings.selectedProfile == LocalModelProfile.CUSTOM_LOCAL) {
                "직접 지정한 로컬 번역 모델 파일이 설정되지 않았습니다."
            } else {
                "번역 모델이 설정되지 않았습니다. 로컬 모델을 설치하거나 비전 API를 설정해 주세요."
            }
        }
    }

    fun isProfileReady(settings: LocalTranslationSettings): Boolean {
        if (settings.backendMode == TranslationBackendMode.CODEX_GATEWAY) {
            return isArtifactInstalled(LocalTranslationCatalog.DETECTOR) && settings.hasValidCodexConfig
        }
        val visionReady = LocalTranslationCatalog.coreVisionArtifacts().all(::isArtifactInstalled)
        if (!visionReady) return false
        return if (settings.selectedProfile == LocalModelProfile.CUSTOM_LOCAL) {
            val file = llmModelFile(settings)
            file.exists() && file.length() > 1_048_576L
        } else {
            val llm = LocalTranslationCatalog.llmArtifactFor(
                settings.selectedProfile,
                deviceAcceleratorInfo.socFamily,
            ) ?: return false
            isArtifactInstalled(llm)
        }
    }

    suspend fun refreshStatus() {
        val settings = settingsRepository.localTranslationSettings.first()
        if (activeDownloadJob?.isActive != true) {
            refreshStatusFor(settings)
        }
    }

    fun startDownload(profile: LocalModelProfile) {
        if (activeDownloadJob?.isActive == true) return
        activeDownloadJob = downloadScope.launch {
            val currentSettings = settingsRepository.localTranslationSettings.first()
            val required = if (currentSettings.backendMode == TranslationBackendMode.CODEX_GATEWAY) {
                listOf(LocalTranslationCatalog.DETECTOR)
            } else {
                LocalTranslationCatalog.requiredArtifactsFor(
                    profile = profile,
                    socFamily = deviceAcceleratorInfo.socFamily,
                )
            }
            val missing = required.filterNot(::isArtifactInstalled)
            if (missing.isEmpty()) {
                refreshStatusFor(settingsRepository.localTranslationSettings.first())
                return@launch
            }

            val totalBytes = missing.sumOf { it.expectedBytes }
            var completedBeforeCurrent = 0L

            try {
                for (artifact in missing) {
                    coroutineContext.ensureActive()
                    downloadArtifactWithVerification(
                        artifact = artifact,
                        onBytesRead = { currentBytes ->
                            _installStatus.value = ModelInstallStatus.Downloading(
                                currentLabel = artifact.label,
                                downloadedBytes = completedBeforeCurrent + currentBytes,
                                totalBytes = totalBytes,
                            )
                        },
                    )
                    completedBeforeCurrent += artifact.expectedBytes
                }
                refreshStatusFor(settingsRepository.localTranslationSettings.first())
            } catch (cancel: CancellationException) {
                refreshStatusFor(settingsRepository.localTranslationSettings.first())
                throw cancel
            } catch (e: Exception) {
                if (activeDownloadJob?.isCancelled == true) {
                    refreshStatusFor(settingsRepository.localTranslationSettings.first())
                } else {
                    _installStatus.value = ModelInstallStatus.Error(
                        message = e.localizedMessage ?: "모델 다운로드에 실패했습니다.",
                    )
                }
            } finally {
                activeCall.getAndSet(null)?.cancel()
            }
        }
    }

    fun cancelDownload() {
        activeDownloadJob?.cancel()
        activeCall.getAndSet(null)?.cancel()
    }

    suspend fun importCustomModel(ref: PlatformFileRef): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = fileSystem.displayName(ref) ?: "custom-model.litertlm"
            val lowerName = displayName.lowercase()
            val tempFile = File(modelsDir(), "custom-import.tmp")
            if (tempFile.exists()) tempFile.delete()

            val header = ByteArray(8)
            var headerLen = 0
            fileSystem.openInputStream(ref)?.use { input ->
                headerLen = input.read(header)
                if (headerLen < 4) error("파일 크기가 너무 작습니다.")
                FileOutputStream(tempFile).use { output ->
                    output.write(header, 0, headerLen)
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            } ?: error("선택한 파일을 열 수 없습니다.")

            val isGguf = isGgufHeader(header)
            val isLiteRt = isLiteRtModelName(lowerName) || isZipHeader(header)
            if (!isGguf && !isLiteRt) {
                tempFile.delete()
                error("지원 형식(.litertlm, .task, .gguf)의 모델 파일이 아닙니다.")
            }

            val targetFileName = when {
                isGguf -> CUSTOM_GGUF_NAME
                lowerName.endsWith(".task") -> CUSTOM_TASK_NAME
                else -> CUSTOM_LITERT_NAME
            }
            val target = File(modelsDir(), targetFileName)
            listOf(CUSTOM_GGUF_NAME, CUSTOM_LITERT_NAME, CUSTOM_TASK_NAME).forEach { oldName ->
                if (oldName != targetFileName) File(modelsDir(), oldName).delete()
            }
            if (target.exists()) target.delete()
            if (!tempFile.renameTo(target)) {
                tempFile.copyTo(target, overwrite = true)
                tempFile.delete()
            }

            settingsRepository.updateLocalTranslationSettings {
                it.copy(
                    selectedProfile = LocalModelProfile.CUSTOM_LOCAL,
                    customModelDisplayName = displayName,
                    customModelFileName = targetFileName,
                )
            }
            refreshStatusFor(settingsRepository.localTranslationSettings.first())
            displayName
        }
    }

    suspend fun deleteAllModels() = withContext(Dispatchers.IO) {
        cancelDownload()
        modelsDir().listFiles()?.forEach { file ->
            if (file.name != ".nomedia") file.delete()
        }
        File(environment.appCacheDir, "litert_cache").deleteRecursively()
        val settings = settingsRepository.localTranslationSettings.first()
        if (settings.customModelDisplayName.isNotEmpty() || settings.customModelFileName.isNotEmpty()) {
            settingsRepository.updateLocalTranslationSettings {
                it.copy(customModelDisplayName = "", customModelFileName = "")
            }
        }
        refreshStatusFor(settingsRepository.localTranslationSettings.first())
    }

    fun totalInstalledBytes(): Long {
        return modelsDir().listFiles()
            ?.filter { it.isFile && it.name != ".nomedia" && !it.name.endsWith(".part") }
            ?.sumOf { it.length() }
            ?: 0L
    }

    private fun refreshStatusFor(settings: LocalTranslationSettings) {
        if (settings.backendMode == TranslationBackendMode.CODEX_GATEWAY) {
            val detectorMissing = if (isArtifactInstalled(LocalTranslationCatalog.DETECTOR)) {
                0L
            } else {
                LocalTranslationCatalog.DETECTOR.expectedBytes
            }
            val missingGateway = !settings.hasValidCodexConfig
            _installStatus.value = if (detectorMissing == 0L && !missingGateway) {
                ModelInstallStatus.Ready(
                    installedBytes = totalInstalledBytes(),
                    profile = settings.selectedProfile,
                    customModelName = settings.codexModel,
                    activeBackendHint = "Codex 비전 · ${settings.codexModel}",
                )
            } else {
                ModelInstallStatus.NotInstalled(
                    missingBytes = detectorMissing,
                    missingGatewayConfig = missingGateway,
                )
            }
            return
        }

        val profile = settings.selectedProfile
        val visionMissing = LocalTranslationCatalog.coreVisionArtifacts()
            .filterNot(::isArtifactInstalled)
            .sumOf { it.expectedBytes }
        val llmMissing = when (profile) {
            LocalModelProfile.CUSTOM_LOCAL -> 0L
            else -> {
                val llm = LocalTranslationCatalog.llmArtifactFor(profile, deviceAcceleratorInfo.socFamily)
                if (llm != null && !isArtifactInstalled(llm)) llm.expectedBytes else 0L
            }
        }
        val missingCustom = profile == LocalModelProfile.CUSTOM_LOCAL &&
            (!llmModelFile(settings).exists() || llmModelFile(settings).length() <= 1_048_576L)

        _installStatus.value = if (visionMissing == 0L && llmMissing == 0L && !missingCustom) {
            ModelInstallStatus.Ready(
                installedBytes = totalInstalledBytes(),
                profile = profile,
                customModelName = settings.customModelDisplayName,
                activeBackendHint = deviceAcceleratorInfo.recommendedLabel,
            )
        } else {
            ModelInstallStatus.NotInstalled(
                missingBytes = visionMissing + llmMissing,
                missingCustomModel = missingCustom,
            )
        }
    }

    private fun isArtifactInstalled(artifact: TranslationModelArtifact): Boolean {
        val file = File(modelsDir(), artifact.fileName)
        return file.exists() && file.length() == artifact.expectedBytes
    }

    private suspend fun downloadArtifactWithVerification(
        artifact: TranslationModelArtifact,
        onBytesRead: (Long) -> Unit,
    ) {
        val target = File(modelsDir(), artifact.fileName)
        val part = File(modelsDir(), "${artifact.fileName}.part")

        if (part.exists() && part.length() == artifact.expectedBytes) {
            val hashMatches = artifact.sha256.isBlank() ||
                sha256Hex(part).equals(artifact.sha256, ignoreCase = true)
            if (hashMatches) {
                onBytesRead(artifact.expectedBytes)
                promotePartFile(part, target)
                return
            }
            part.delete()
        }

        if (part.exists() && part.length() > artifact.expectedBytes) {
            part.delete()
        }

        val existingBytes = if (part.exists() && part.length() in 1L until artifact.expectedBytes) {
            part.length()
        } else {
            0L
        }

        val resumedOk = executeArtifactDownload(
            artifact = artifact,
            part = part,
            existingBytes = existingBytes,
            onBytesRead = onBytesRead,
        )
        if (!resumedOk && existingBytes > 0L) {
            part.delete()
            executeArtifactDownload(
                artifact = artifact,
                part = part,
                existingBytes = 0L,
                onBytesRead = onBytesRead,
            )
        }

        if (artifact.sha256.isNotBlank()) {
            val actualHash = sha256Hex(part)
            if (!actualHash.equals(artifact.sha256, ignoreCase = true)) {
                part.delete()
                error("${artifact.label} 무결성 검증(SHA-256)에 실패했습니다.")
            }
        }

        promotePartFile(part, target)
    }

    private suspend fun executeArtifactDownload(
        artifact: TranslationModelArtifact,
        part: File,
        existingBytes: Long,
        onBytesRead: (Long) -> Unit,
    ): Boolean {
        val requestBuilder = Request.Builder()
            .url(artifact.downloadUrl)
            .header("User-Agent", "HentaiChan-Android")
        if (existingBytes > 0L) {
            requestBuilder.header("Range", "bytes=$existingBytes-")
        }

        val call = downloadClient.newCall(requestBuilder.build())
        activeCall.set(call)
        try {
            val response = call.execute()
            response.use { res ->
                if (res.code == 416 && existingBytes > 0L) {
                    return false
                }
                if (!res.isSuccessful && res.code != 206) {
                    error("${artifact.label} 다운로드 실패 (HTTP ${res.code})")
                }
                val body = res.body ?: error("${artifact.label} 응답 본문이 비어 있습니다.")
                val append = res.code == 206 && existingBytes > 0L
                var downloaded = if (append) existingBytes else 0L
                if (!append && part.exists()) part.delete()

                FileOutputStream(part, append).use { output ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(64 * 1024)
                        var lastEmit = 0L
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 120L || downloaded >= artifact.expectedBytes) {
                                onBytesRead(downloaded)
                                lastEmit = now
                            }
                        }
                    }
                    output.flush()
                }
            }
            return true
        } finally {
            activeCall.compareAndSet(call, null)
        }
    }

    private fun promotePartFile(part: File, target: File) {
        if (target.exists()) target.delete()
        if (!part.renameTo(target)) {
            part.copyTo(target, overwrite = true)
            part.delete()
        }
    }

    private fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(128 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val CUSTOM_LITERT_NAME = "custom-translator.litertlm"
        const val CUSTOM_TASK_NAME = "custom-translator.task"
        const val CUSTOM_GGUF_NAME = "custom-translator.gguf"

        fun isGgufHeader(bytes: ByteArray): Boolean {
            return bytes.size >= 4 &&
                bytes[0] == 0x47.toByte() &&
                bytes[1] == 0x47.toByte() &&
                bytes[2] == 0x55.toByte() &&
                bytes[3] == 0x46.toByte()
        }

        fun isZipHeader(bytes: ByteArray): Boolean {
            return bytes.size >= 4 &&
                bytes[0] == 0x50.toByte() &&
                bytes[1] == 0x4B.toByte() &&
                bytes[2] == 0x03.toByte() &&
                bytes[3] == 0x04.toByte()
        }

        fun isLiteRtModelName(fileName: String): Boolean {
            val lower = fileName.lowercase()
            return lower.endsWith(".litertlm") || lower.endsWith(".task")
        }
    }
}
