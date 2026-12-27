package com.hentaichan.app.data.translation

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.hentaichan.app.data.preferences.SettingsRepository
import com.hentaichan.app.domain.translation.LocalModelProfile
import com.hentaichan.app.domain.translation.LocalTranslationCatalog
import com.hentaichan.app.domain.translation.ModelInstallStatus
import com.hentaichan.app.domain.translation.TranslationModelArtifact
import dagger.hilt.android.qualifiers.ApplicationContext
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
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.ProxySelector
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

@Singleton
class LocalModelManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    dns: Dns,
    proxySelector: ProxySelector,
) {
    private val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeDownloadJob: Job? = null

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
            missingBytes = LocalTranslationCatalog.totalDownloadBytes(LocalModelProfile.QWEN3_1_7B),
        ),
    )
    val installStatus: StateFlow<ModelInstallStatus> = _installStatus.asStateFlow()

    init {
        downloadScope.launch {
            settingsRepository.localTranslationSettings.collect { settings ->
                if (activeDownloadJob?.isActive != true) {
                    refreshStatusFor(settings.selectedProfile, settings.customModelDisplayName)
                }
            }
        }
    }

    fun modelsDir(): File {
        val dir = File(context.filesDir, "translation_models")
        if (!dir.exists()) dir.mkdirs()
        val nomedia = File(dir, ".nomedia")
        if (!nomedia.exists()) runCatching { nomedia.createNewFile() }
        return dir
    }

    fun detectorModelFile(): File = File(modelsDir(), LocalTranslationCatalog.DETECTOR.fileName)

    fun ocrModelFile(): File = File(modelsDir(), LocalTranslationCatalog.OCR_MODEL.fileName)

    fun ocrVocabFile(): File = File(modelsDir(), LocalTranslationCatalog.OCR_VOCAB.fileName)

    fun llmModelFile(profile: LocalModelProfile): File = File(modelsDir(), profile.fileName)

    fun isProfileReady(profile: LocalModelProfile): Boolean {
        val visionReady = LocalTranslationCatalog.coreVisionArtifacts().all(::isArtifactInstalled)
        if (!visionReady) return false
        return if (profile == LocalModelProfile.CUSTOM_GGUF) {
            val file = llmModelFile(profile)
            file.exists() && file.length() > 1_048_576L
        } else {
            val llm = LocalTranslationCatalog.llmArtifactFor(profile) ?: return false
            isArtifactInstalled(llm)
        }
    }

    suspend fun refreshStatus() {
        val settings = settingsRepository.localTranslationSettings.first()
        if (activeDownloadJob?.isActive != true) {
            refreshStatusFor(settings.selectedProfile, settings.customModelDisplayName)
        }
    }

    fun startDownload(profile: LocalModelProfile) {
        if (activeDownloadJob?.isActive == true) return
        activeDownloadJob = downloadScope.launch {
            val required = LocalTranslationCatalog.requiredArtifactsFor(profile)
            val missing = required.filterNot(::isArtifactInstalled)
            if (missing.isEmpty()) {
                val settings = settingsRepository.localTranslationSettings.first()
                refreshStatusFor(profile, settings.customModelDisplayName)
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
                val settings = settingsRepository.localTranslationSettings.first()
                refreshStatusFor(profile, settings.customModelDisplayName)
            } catch (cancel: CancellationException) {
                val settings = settingsRepository.localTranslationSettings.first()
                refreshStatusFor(profile, settings.customModelDisplayName)
                throw cancel
            } catch (e: Exception) {
                _installStatus.value = ModelInstallStatus.Error(
                    message = e.localizedMessage ?: "모델 다운로드에 실패했습니다.",
                )
            }
        }
    }

    fun cancelDownload() {
        activeDownloadJob?.cancel()
        activeDownloadJob = null
    }

    suspend fun importCustomGguf(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = resolveDisplayName(uri) ?: "custom-translator.gguf"
            val target = llmModelFile(LocalModelProfile.CUSTOM_GGUF)
            val part = File(modelsDir(), "${target.name}.import")
            if (part.exists()) part.delete()

            context.contentResolver.openInputStream(uri)?.use { input ->
                val header = ByteArray(4)
                val readHeader = input.read(header)
                if (readHeader < 4 || !isGgufHeader(header)) {
                    error("유효한 GGUF 모델 파일이 아닙니다.")
                }
                FileOutputStream(part).use { output ->
                    output.write(header)
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            } ?: error("선택한 파일을 열 수 없습니다.")

            if (target.exists()) target.delete()
            if (!part.renameTo(target)) {
                part.copyTo(target, overwrite = true)
                part.delete()
            }

            settingsRepository.updateLocalTranslationSettings {
                it.copy(
                    selectedProfile = LocalModelProfile.CUSTOM_GGUF,
                    customModelDisplayName = displayName,
                )
            }
            refreshStatusFor(LocalModelProfile.CUSTOM_GGUF, displayName)
            displayName
        }
    }

    suspend fun deleteAllModels() = withContext(Dispatchers.IO) {
        cancelDownload()
        modelsDir().listFiles()?.forEach { file ->
            if (file.name != ".nomedia") file.delete()
        }
        val settings = settingsRepository.localTranslationSettings.first()
        if (settings.customModelDisplayName.isNotEmpty()) {
            settingsRepository.updateLocalTranslationSettings { it.copy(customModelDisplayName = "") }
        }
        refreshStatusFor(settings.selectedProfile, "")
    }

    fun totalInstalledBytes(): Long {
        return modelsDir().listFiles()
            ?.filter { it.isFile && it.name != ".nomedia" && !it.name.endsWith(".part") }
            ?.sumOf { it.length() }
            ?: 0L
    }

    private fun refreshStatusFor(profile: LocalModelProfile, customName: String) {
        val visionMissing = LocalTranslationCatalog.coreVisionArtifacts()
            .filterNot(::isArtifactInstalled)
            .sumOf { it.expectedBytes }
        val llmMissing = when (profile) {
            LocalModelProfile.CUSTOM_GGUF -> 0L
            else -> {
                val llm = LocalTranslationCatalog.llmArtifactFor(profile)
                if (llm != null && !isArtifactInstalled(llm)) llm.expectedBytes else 0L
            }
        }
        val missingCustom = profile == LocalModelProfile.CUSTOM_GGUF &&
            (!llmModelFile(profile).exists() || llmModelFile(profile).length() <= 1_048_576L)

        _installStatus.value = if (visionMissing == 0L && llmMissing == 0L && !missingCustom) {
            ModelInstallStatus.Ready(
                installedBytes = totalInstalledBytes(),
                profile = profile,
                customModelName = customName,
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
        val existingBytes = if (part.exists() && part.length() < artifact.expectedBytes) part.length() else 0L

        val requestBuilder = Request.Builder()
            .url(artifact.downloadUrl)
            .header("User-Agent", "HentaiChan-Android")
        if (existingBytes > 0L) {
            requestBuilder.header("Range", "bytes=$existingBytes-")
        }

        val call = downloadClient.newCall(requestBuilder.build())
        val response = call.execute()
        response.use { res ->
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

        if (artifact.sha256.isNotBlank()) {
            val actualHash = sha256Hex(part)
            if (!actualHash.equals(artifact.sha256, ignoreCase = true)) {
                part.delete()
                error("${artifact.label} 무결성 검증(SHA-256)에 실패했습니다.")
            }
        }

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

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    companion object {
        fun isGgufHeader(bytes: ByteArray): Boolean {
            return bytes.size >= 4 &&
                bytes[0] == 0x47.toByte() &&
                bytes[1] == 0x47.toByte() &&
                bytes[2] == 0x55.toByte() &&
                bytes[3] == 0x46.toByte()
        }
    }
}
