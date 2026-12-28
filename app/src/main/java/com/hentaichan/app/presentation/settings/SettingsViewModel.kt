package com.hentaichan.app.presentation.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hentaichan.app.BuildConfig
import com.hentaichan.app.data.importer.ExternalLibraryImporter
import com.hentaichan.app.data.preferences.SettingsRepository
import com.hentaichan.app.data.repository.GalleryRepository
import com.hentaichan.app.data.repository.LibraryRepository
import com.hentaichan.app.data.translation.CodexOAuthManager
import com.hentaichan.app.data.translation.CodexVersionManager
import com.hentaichan.app.data.translation.EmbeddedCodexGatewayServer
import com.hentaichan.app.data.translation.LocalModelManager
import com.hentaichan.app.data.translation.MangaTranslationOrchestrator
import com.hentaichan.app.data.update.AppUpdateChecker
import com.hentaichan.app.data.worker.OfflineStorageManager
import com.hentaichan.app.domain.model.DohProvider
import com.hentaichan.app.domain.model.MasterFilterPreset
import com.hentaichan.app.domain.model.NetworkBypassConfig
import com.hentaichan.app.domain.model.PrivacySettings
import com.hentaichan.app.domain.model.ProxyMode
import com.hentaichan.app.domain.model.ReadMode
import com.hentaichan.app.domain.model.ReaderSettings
import com.hentaichan.app.domain.translation.CodexAuthCodec
import com.hentaichan.app.domain.translation.CodexGatewaySource
import com.hentaichan.app.domain.translation.CodexLoginState
import com.hentaichan.app.domain.translation.CodexModelOption
import com.hentaichan.app.domain.translation.CodexWireApi
import com.hentaichan.app.domain.translation.DeviceAcceleratorInfo
import com.hentaichan.app.domain.translation.EmbeddedGatewayState
import com.hentaichan.app.domain.translation.HardwareAccelerationMode
import com.hentaichan.app.domain.translation.LocalModelProfile
import com.hentaichan.app.domain.translation.LocalTranslationCatalog
import com.hentaichan.app.domain.translation.LocalTranslationSettings
import com.hentaichan.app.domain.translation.ModelInstallStatus
import com.hentaichan.app.domain.translation.TranslationBackendMode
import com.hentaichan.app.domain.update.AppUpdateCheckResult
import com.hentaichan.app.domain.update.AppUpdateSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class SettingsUiState(
    val bypassConfig: NetworkBypassConfig = NetworkBypassConfig(),
    val readerSettings: ReaderSettings = ReaderSettings(),
    val privacySettings: PrivacySettings = PrivacySettings(),
    val updateSettings: AppUpdateSettings = AppUpdateSettings(),
    val hapticsEnabled: Boolean = true,
    val enabledMasterFilters: Set<MasterFilterPreset> = emptySet(),
    val currentVersionName: String = BuildConfig.VERSION_NAME,
    val currentVersionCode: Int = BuildConfig.VERSION_CODE,
    val isCheckingUpdate: Boolean = false,
    val updateStatusMessage: String? = null,
    val tagDictionaryCount: Int = 0,
    val isSyncingTags: Boolean = false,
    val translationSettings: LocalTranslationSettings = LocalTranslationSettings(),
    val deviceAcceleratorInfo: DeviceAcceleratorInfo? = null,
    val translationInstallStatus: ModelInstallStatus = ModelInstallStatus.NotInstalled(
        missingBytes = LocalTranslationCatalog.totalDownloadBytes(LocalModelProfile.QWEN3_0_6B_FAST),
    ),
    val translationCachedPages: Int = 0,
    val isImportingCustomModel: Boolean = false,
    val isTestingCodexGateway: Boolean = false,
    val codexTestMessage: String? = null,
    val embeddedGatewayState: EmbeddedGatewayState = EmbeddedGatewayState.Stopped,
    val codexLoginState: CodexLoginState = CodexLoginState.Idle,
    val codexAvailableModels: List<CodexModelOption> = emptyList(),
    val isLoadingCodexModels: Boolean = false,
    val codexModelsError: String? = null,
    val codexClientVersion: String = CodexAuthCodec.DEFAULT_CLIENT_VERSION,
)

sealed interface SettingsIntent {
    data class SelectDohProvider(val provider: DohProvider) : SettingsIntent
    data class ToggleSniFragmentation(val enabled: Boolean) : SettingsIntent
    data class SetSniFragmentSize(val bytes: Int) : SettingsIntent
    data class SelectProxyMode(val mode: ProxyMode) : SettingsIntent
    data class UpdateProxyEndpoint(val host: String, val port: Int) : SettingsIntent
    data class SetMaxConcurrentImages(val count: Int) : SettingsIntent

    data class SelectDefaultReadMode(val mode: ReadMode) : SettingsIntent
    data class ToggleVolumeKeyNav(val enabled: Boolean) : SettingsIntent
    data class ToggleInvertTapZones(val enabled: Boolean) : SettingsIntent
    data class ToggleAutoCrop(val enabled: Boolean) : SettingsIntent
    data class ToggleKeepScreenOn(val enabled: Boolean) : SettingsIntent
    data class ToggleAutoDoublePageOnUnfold(val enabled: Boolean) : SettingsIntent

    data class ToggleFlagSecure(val enabled: Boolean) : SettingsIntent
    data class ToggleIncognito(val enabled: Boolean) : SettingsIntent
    data class ToggleBiometricLock(val enabled: Boolean) : SettingsIntent
    data class SavePin(val pin: String) : SettingsIntent
    data object ClearPin : SettingsIntent

    data object SyncTagDictionary : SettingsIntent
    data class ExportBackupToUri(val uri: Uri) : SettingsIntent
    data class ImportBackupFromUri(val uri: Uri) : SettingsIntent
    data class ImportExternalBookmarksUri(val uri: Uri) : SettingsIntent
    data class ImportExternalFolderUri(val treeUri: Uri) : SettingsIntent
    data class ImportExternalArchivesUris(val uris: List<Uri>) : SettingsIntent

    data class ToggleAutoUpdateCheck(val enabled: Boolean) : SettingsIntent
    data object CheckForUpdateNow : SettingsIntent

    data class ToggleHaptics(val enabled: Boolean) : SettingsIntent
    data class ToggleMasterFilter(val preset: MasterFilterPreset) : SettingsIntent
    data class SetAllMasterFilters(val enabled: Boolean) : SettingsIntent

    data class SelectTranslationBackendMode(val mode: TranslationBackendMode) : SettingsIntent
    data class SelectCodexGatewaySource(val source: CodexGatewaySource) : SettingsIntent
    data object ToggleEmbeddedGatewayServer : SettingsIntent
    data object StartCodexOAuthLogin : SettingsIntent
    data object CancelCodexOAuthLogin : SettingsIntent
    data object SignOutCodexOAuth : SettingsIntent
    data class ImportCodexAuthJsonUri(val uri: Uri) : SettingsIntent
    data class SelectCodexModel(val model: String) : SettingsIntent
    data class SaveOpenRouterApiKey(val apiKey: String) : SettingsIntent
    data class RefreshCodexModels(
        val gatewayUrlOverride: String? = null,
        val apiKeyOverride: String? = null,
    ) : SettingsIntent
    data class SaveCodexGatewayConfig(
        val gatewayUrl: String,
        val apiKey: String,
        val model: String,
        val wireApi: CodexWireApi,
    ) : SettingsIntent
    data class TestCodexGatewayConnection(
        val gatewaySource: CodexGatewaySource,
        val gatewayUrl: String,
        val apiKey: String,
        val model: String,
        val wireApi: CodexWireApi,
    ) : SettingsIntent
    data class SelectTranslationProfile(val profile: LocalModelProfile) : SettingsIntent
    data class SelectTranslationAcceleration(val mode: HardwareAccelerationMode) : SettingsIntent
    data object StartTranslationModelDownload : SettingsIntent
    data object CancelTranslationModelDownload : SettingsIntent
    data object DeleteTranslationModels : SettingsIntent
    data class ImportCustomModelUri(val uri: Uri) : SettingsIntent
    data class ToggleTranslationPrefetch(val enabled: Boolean) : SettingsIntent
    data class SetTranslationThreads(val threads: Int) : SettingsIntent
    data class SetTranslationConfidence(val confidence: Float) : SettingsIntent
    data object ClearTranslationCache : SettingsIntent
}

sealed interface SettingsEffect {
    data class ShowMessage(val message: String) : SettingsEffect
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val galleryRepository: GalleryRepository,
    private val libraryRepository: LibraryRepository,
    private val offlineStorageManager: OfflineStorageManager,
    private val appUpdateChecker: AppUpdateChecker,
    private val localModelManager: LocalModelManager,
    private val translationOrchestrator: MangaTranslationOrchestrator,
    private val embeddedCodexGatewayServer: EmbeddedCodexGatewayServer,
    private val codexOAuthManager: CodexOAuthManager,
    private val codexVersionManager: CodexVersionManager,
    private val externalLibraryImporter: ExternalLibraryImporter,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<SettingsEffect>()
    val effects: SharedFlow<SettingsEffect> = _effects.asSharedFlow()

    private var codexModelsJob: Job? = null
    private var lastCodexModelsFetchKey: String? = null

    init {
        viewModelScope.launch {
            combine(
                settingsRepository.bypassConfig,
                settingsRepository.readerSettings,
                settingsRepository.privacySettings,
                settingsRepository.updateSettings,
                settingsRepository.hapticsEnabled,
            ) { bypass, reader, privacy, update, hapticsEnabled ->
                SettingsBundle(bypass, reader, privacy, update, hapticsEnabled)
            }.combine(
                combine(
                    galleryRepository.observeTagDictionaryCount(),
                    settingsRepository.enabledMasterFilters,
                ) { tagCount, masterFilters -> tagCount to masterFilters },
            ) { bundle, (tagCount, masterFilters) ->
                Triple(bundle, tagCount, masterFilters)
            }.collect { (bundle, tagCount, masterFilters) ->
                _uiState.update { current ->
                    current.copy(
                        bypassConfig = bundle.bypass,
                        readerSettings = bundle.reader,
                        privacySettings = bundle.privacy,
                        updateSettings = bundle.update,
                        hapticsEnabled = bundle.hapticsEnabled,
                        enabledMasterFilters = masterFilters,
                        tagDictionaryCount = tagCount,
                    )
                }
            }
        }
        viewModelScope.launch {
            combine(
                settingsRepository.localTranslationSettings,
                localModelManager.installStatus,
                translationOrchestrator.observeCachedPageCount(),
                embeddedCodexGatewayServer.state,
                codexOAuthManager.loginState,
            ) { transSettings, installStatus, cachedCount, gatewayState, loginState ->
                TranslationStateBundle(transSettings, installStatus, cachedCount, gatewayState, loginState)
            }.collect { bundle ->
                if (
                    bundle.settings.backendMode == TranslationBackendMode.CODEX_GATEWAY &&
                    bundle.settings.codexGatewaySource == CodexGatewaySource.EMBEDDED &&
                    bundle.gatewayState is EmbeddedGatewayState.Stopped
                ) {
                    runCatching { embeddedCodexGatewayServer.ensureStarted() }
                }
                _uiState.update { current ->
                    current.copy(
                        translationSettings = bundle.settings,
                        deviceAcceleratorInfo = localModelManager.deviceAcceleratorInfo,
                        translationInstallStatus = bundle.installStatus,
                        translationCachedPages = bundle.cachedCount,
                        embeddedGatewayState = bundle.gatewayState,
                        codexLoginState = bundle.loginState,
                    )
                }
                syncCodexModelsForSettings(bundle.settings)
            }
        }
        viewModelScope.launch {
            codexVersionManager.currentVersion.collect { version ->
                _uiState.update { it.copy(codexClientVersion = version) }
            }
        }
    }

    private fun syncCodexModelsForSettings(settings: LocalTranslationSettings) {
        val fetchKey = computeCodexModelsFetchKey(settings)
        if (fetchKey == null) {
            codexModelsJob?.cancel()
            lastCodexModelsFetchKey = null
            if (_uiState.value.codexAvailableModels.isNotEmpty() || _uiState.value.isLoadingCodexModels || _uiState.value.codexModelsError != null) {
                _uiState.update {
                    it.copy(
                        codexAvailableModels = emptyList(),
                        isLoadingCodexModels = false,
                        codexModelsError = null,
                    )
                }
            }
            return
        }
        if (fetchKey != lastCodexModelsFetchKey) {
            lastCodexModelsFetchKey = fetchKey
            loadCodexModels(
                gatewaySource = settings.codexGatewaySource,
                gatewayUrl = settings.codexGatewayUrl,
                apiKey = if (settings.codexGatewaySource == CodexGatewaySource.OPENROUTER) {
                    settings.openRouterApiKey
                } else {
                    settings.codexApiKey
                },
            )
        }
    }

    private fun computeCodexModelsFetchKey(settings: LocalTranslationSettings): String? {
        if (settings.backendMode != TranslationBackendMode.CODEX_GATEWAY) return null
        return when (settings.codexGatewaySource) {
            CodexGatewaySource.EMBEDDED -> if (settings.codexOAuthSignedIn) {
                "embedded:${settings.codexOAuthEmail}"
            } else {
                null
            }
            CodexGatewaySource.OPENROUTER -> {
                val key = settings.openRouterApiKey.trim()
                if (key.isNotEmpty()) "openrouter:$key" else null
            }
            CodexGatewaySource.EXTERNAL -> {
                val url = settings.codexGatewayUrl.trim()
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    "external:$url|${settings.codexApiKey.trim()}"
                } else {
                    null
                }
            }
        }
    }

    private fun loadCodexModels(
        gatewaySource: CodexGatewaySource,
        gatewayUrl: String,
        apiKey: String,
    ) {
        codexModelsJob?.cancel()
        codexModelsJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingCodexModels = true, codexModelsError = null) }
            val result = translationOrchestrator.fetchCodexModels(
                gatewaySource = gatewaySource,
                gatewayUrl = gatewayUrl,
                apiKey = apiKey,
            )
            result.onSuccess { models ->
                val latestSettings = _uiState.value.translationSettings
                val currentModel = when (gatewaySource) {
                    CodexGatewaySource.OPENROUTER -> latestSettings.openRouterModel
                    CodexGatewaySource.EMBEDDED, CodexGatewaySource.EXTERNAL -> latestSettings.codexModel
                }
                _uiState.update {
                    it.copy(
                        codexAvailableModels = models,
                        isLoadingCodexModels = false,
                        codexModelsError = null,
                    )
                }
                if (models.isNotEmpty() && models.none { it.id.equals(currentModel, ignoreCase = true) }) {
                    val firstId = models.first().id
                    settingsRepository.updateLocalTranslationSettings {
                        if (gatewaySource == CodexGatewaySource.OPENROUTER) {
                            it.copy(openRouterModel = firstId)
                        } else {
                            it.copy(codexModel = firstId)
                        }
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingCodexModels = false,
                        codexModelsError = err.localizedMessage ?: "모델 목록을 불러오지 못했습니다.",
                    )
                }
            }
        }
    }

    fun onIntent(intent: SettingsIntent) {
        when (intent) {
            is SettingsIntent.SelectDohProvider -> viewModelScope.launch {
                settingsRepository.updateBypassConfig { it.copy(dohProvider = intent.provider) }
            }
            is SettingsIntent.ToggleSniFragmentation -> viewModelScope.launch {
                settingsRepository.updateBypassConfig { it.copy(sniFragmentationEnabled = intent.enabled) }
            }
            is SettingsIntent.SetSniFragmentSize -> viewModelScope.launch {
                settingsRepository.updateBypassConfig { it.copy(sniFragmentSizeBytes = intent.bytes) }
            }
            is SettingsIntent.SelectProxyMode -> viewModelScope.launch {
                settingsRepository.updateBypassConfig { it.copy(proxyMode = intent.mode) }
            }
            is SettingsIntent.UpdateProxyEndpoint -> viewModelScope.launch {
                settingsRepository.updateBypassConfig {
                    it.copy(proxyHost = intent.host, proxyPort = intent.port)
                }
                _effects.emit(SettingsEffect.ShowMessage("프록시 설정을 저장했습니다."))
            }
            is SettingsIntent.SetMaxConcurrentImages -> viewModelScope.launch {
                settingsRepository.updateBypassConfig { it.copy(maxConcurrentImageDownloads = intent.count) }
            }
            is SettingsIntent.SelectDefaultReadMode -> viewModelScope.launch {
                settingsRepository.updateReaderSettings { it.copy(defaultReadMode = intent.mode) }
            }
            is SettingsIntent.ToggleVolumeKeyNav -> viewModelScope.launch {
                settingsRepository.updateReaderSettings { it.copy(volumeKeyNavigation = intent.enabled) }
            }
            is SettingsIntent.ToggleInvertTapZones -> viewModelScope.launch {
                settingsRepository.updateReaderSettings { it.copy(invertTapZones = intent.enabled) }
            }
            is SettingsIntent.ToggleAutoCrop -> viewModelScope.launch {
                settingsRepository.updateReaderSettings { it.copy(autoCropMargins = intent.enabled) }
            }
            is SettingsIntent.ToggleKeepScreenOn -> viewModelScope.launch {
                settingsRepository.updateReaderSettings { it.copy(keepScreenOn = intent.enabled) }
            }
            is SettingsIntent.ToggleAutoDoublePageOnUnfold -> viewModelScope.launch {
                settingsRepository.updateReaderSettings { it.copy(autoDoublePageOnUnfold = intent.enabled) }
            }
            is SettingsIntent.ToggleFlagSecure -> {
                settingsRepository.setFlagSecure(intent.enabled)
            }
            is SettingsIntent.ToggleIncognito -> {
                settingsRepository.setIncognitoMode(intent.enabled)
            }
            is SettingsIntent.ToggleBiometricLock -> {
                settingsRepository.setBiometricLock(intent.enabled)
            }
            is SettingsIntent.SavePin -> viewModelScope.launch {
                runCatching {
                    settingsRepository.setPin(intent.pin)
                }.onSuccess {
                    _effects.emit(SettingsEffect.ShowMessage("PIN 잠금을 설정했습니다."))
                }.onFailure {
                    _effects.emit(SettingsEffect.ShowMessage("PIN은 4~8자리 숫자여야 합니다."))
                }
            }
            SettingsIntent.ClearPin -> viewModelScope.launch {
                settingsRepository.clearPin()
                _effects.emit(SettingsEffect.ShowMessage("앱 잠금을 해제했습니다."))
            }
            SettingsIntent.SyncTagDictionary -> {
                viewModelScope.launch {
                    _uiState.update { it.copy(isSyncingTags = true) }
                    runCatching {
                        galleryRepository.syncTagDictionaryFromRemote()
                    }.onSuccess { count ->
                        _effects.emit(SettingsEffect.ShowMessage("태그 사전 %,d건을 갱신했습니다.".format(count)))
                    }.onFailure {
                        offlineStorageManager.enqueueTagDictionarySync()
                        _effects.emit(SettingsEffect.ShowMessage("백그라운드 태그 동기화를 예약했습니다."))
                    }
                    _uiState.update { it.copy(isSyncingTags = false) }
                }
            }
            is SettingsIntent.ExportBackupToUri -> viewModelScope.launch {
                runCatching {
                    val backupJson = libraryRepository.exportBackupJson()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(intent.uri)?.use { stream ->
                            stream.write(backupJson.toByteArray(Charsets.UTF_8))
                        } ?: error("파일을 열 수 없습니다.")
                    }
                }.onSuccess {
                    _effects.emit(SettingsEffect.ShowMessage("JSON 백업 파일을 저장했습니다."))
                }.onFailure { e ->
                    _effects.emit(SettingsEffect.ShowMessage("백업 저장 실패: ${e.localizedMessage}"))
                }
            }
            is SettingsIntent.ImportBackupFromUri -> viewModelScope.launch {
                runCatching {
                    val rawJson = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(intent.uri)?.bufferedReader()?.use { it.readText() }
                            ?: error("파일을 읽을 수 없습니다.")
                    }
                    libraryRepository.importBackupJson(rawJson).getOrThrow()
                }.onSuccess { count ->
                    _effects.emit(SettingsEffect.ShowMessage("백업에서 ${count}개 항목을 복원했습니다."))
                }.onFailure { e ->
                    _effects.emit(SettingsEffect.ShowMessage("백업 복원 실패: ${e.localizedMessage}"))
                }
            }
            is SettingsIntent.ImportExternalBookmarksUri -> viewModelScope.launch {
                externalLibraryImporter.importBookmarksFromUri(intent.uri)
                    .onSuccess { summary ->
                        _effects.emit(
                            SettingsEffect.ShowMessage(
                                "${summary.sourceFormat}에서 북마크 ${summary.importedCount}건을 가져왔습니다.",
                            ),
                        )
                    }
                    .onFailure { e ->
                        _effects.emit(SettingsEffect.ShowMessage(e.localizedMessage ?: "외부 북마크 가져오기 실패"))
                    }
            }
            is SettingsIntent.ImportExternalFolderUri -> viewModelScope.launch {
                externalLibraryImporter.importMangaFromTreeUri(intent.treeUri)
                    .onSuccess { summary ->
                        _effects.emit(
                            SettingsEffect.ShowMessage(
                                "만화 ${summary.importedCount}작품 (${summary.totalPages}페이지)을 오프라인 보관함으로 가져왔습니다.",
                            ),
                        )
                    }
                    .onFailure { e ->
                        _effects.emit(SettingsEffect.ShowMessage(e.localizedMessage ?: "만화 폴더 가져오기 실패"))
                    }
            }
            is SettingsIntent.ImportExternalArchivesUris -> viewModelScope.launch {
                externalLibraryImporter.importMangaArchives(intent.uris)
                    .onSuccess { summary ->
                        _effects.emit(
                            SettingsEffect.ShowMessage(
                                "압축 파일 ${summary.importedCount}작품 (${summary.totalPages}페이지)을 가져왔습니다.",
                            ),
                        )
                    }
                    .onFailure { e ->
                        _effects.emit(SettingsEffect.ShowMessage(e.localizedMessage ?: "압축 파일 가져오기 실패"))
                    }
            }
            is SettingsIntent.ToggleAutoUpdateCheck -> viewModelScope.launch {
                settingsRepository.setAutoUpdateCheck(intent.enabled)
            }
            SettingsIntent.CheckForUpdateNow -> viewModelScope.launch {
                _uiState.update { it.copy(isCheckingUpdate = true) }
                val result = appUpdateChecker.checkForUpdate(manual = true)
                val statusMessage = when (result) {
                    is AppUpdateCheckResult.UpdateAvailable -> "새 버전 v${result.release.versionName}이 있습니다."
                    is AppUpdateCheckResult.UpToDate -> "현재 최신 버전(v${result.currentVersion})입니다."
                    AppUpdateCheckResult.NotConfigured -> "빌드에 업데이트 저장소가 연결되어 있지 않습니다."
                    is AppUpdateCheckResult.Failed -> result.message
                }
                _uiState.update {
                    it.copy(
                        isCheckingUpdate = false,
                        updateStatusMessage = statusMessage,
                    )
                }
                _effects.emit(SettingsEffect.ShowMessage(statusMessage))
            }
            is SettingsIntent.ToggleHaptics -> viewModelScope.launch {
                settingsRepository.setHapticsEnabled(intent.enabled)
            }
            is SettingsIntent.ToggleMasterFilter -> viewModelScope.launch {
                settingsRepository.toggleMasterFilter(intent.preset)
            }
            is SettingsIntent.SetAllMasterFilters -> viewModelScope.launch {
                settingsRepository.setAllMasterFilters(intent.enabled)
            }
            is SettingsIntent.SelectTranslationBackendMode -> viewModelScope.launch {
                if (intent.mode == TranslationBackendMode.CODEX_GATEWAY) {
                    translationOrchestrator.releaseMemory()
                    if (_uiState.value.translationSettings.codexGatewaySource == CodexGatewaySource.EMBEDDED) {
                        runCatching { embeddedCodexGatewayServer.ensureStarted() }
                    }
                } else {
                    embeddedCodexGatewayServer.stop()
                }
                settingsRepository.updateLocalTranslationSettings {
                    it.copy(backendMode = intent.mode)
                }
            }
            is SettingsIntent.SelectCodexGatewaySource -> viewModelScope.launch {
                if (intent.source == CodexGatewaySource.EMBEDDED) {
                    runCatching { embeddedCodexGatewayServer.ensureStarted() }
                } else {
                    embeddedCodexGatewayServer.stop()
                }
                settingsRepository.updateLocalTranslationSettings {
                    it.copy(codexGatewaySource = intent.source)
                }
            }
            SettingsIntent.ToggleEmbeddedGatewayServer -> {
                if (_uiState.value.embeddedGatewayState is EmbeddedGatewayState.Running) {
                    embeddedCodexGatewayServer.stop()
                } else {
                    runCatching { embeddedCodexGatewayServer.ensureStarted() }
                }
            }
            SettingsIntent.StartCodexOAuthLogin -> {
                runCatching { embeddedCodexGatewayServer.ensureStarted() }
                codexOAuthManager.startBrowserLogin { result ->
                    viewModelScope.launch {
                        result.onSuccess { tokens ->
                            lastCodexModelsFetchKey = null
                            val who = tokens.email.ifBlank { "계정 연결 완료" }
                            _effects.emit(SettingsEffect.ShowMessage("OpenAI Codex 로그인 완료 ($who)"))
                        }.onFailure { err ->
                            _effects.emit(
                                SettingsEffect.ShowMessage(err.localizedMessage ?: "Codex 로그인에 실패했습니다."),
                            )
                        }
                    }
                }
            }
            SettingsIntent.CancelCodexOAuthLogin -> {
                codexOAuthManager.cancelBrowserLogin()
            }
            SettingsIntent.SignOutCodexOAuth -> viewModelScope.launch {
                codexOAuthManager.signOut()
                _effects.emit(SettingsEffect.ShowMessage("OpenAI Codex 로그아웃을 완료했습니다."))
            }
            is SettingsIntent.ImportCodexAuthJsonUri -> viewModelScope.launch {
                codexOAuthManager.importAuthJsonFromUri(intent.uri)
                    .onSuccess { tokens ->
                        runCatching { embeddedCodexGatewayServer.ensureStarted() }
                        lastCodexModelsFetchKey = null
                        val label = tokens.email.ifBlank { "auth.json 인증 적용됨" }
                        _effects.emit(SettingsEffect.ShowMessage("Codex auth.json 가져오기 완료 ($label)"))
                    }
                    .onFailure { err ->
                        _effects.emit(
                            SettingsEffect.ShowMessage(err.localizedMessage ?: "auth.json 가져오기에 실패했습니다."),
                        )
                    }
            }
            is SettingsIntent.SelectCodexModel -> viewModelScope.launch {
                val resolved = intent.model.trim().ifBlank { return@launch }
                settingsRepository.updateLocalTranslationSettings { current ->
                    if (current.codexGatewaySource == CodexGatewaySource.OPENROUTER) {
                        current.copy(openRouterModel = resolved)
                    } else {
                        current.copy(codexModel = resolved)
                    }
                }
            }
            is SettingsIntent.SaveOpenRouterApiKey -> viewModelScope.launch {
                val cleanKey = intent.apiKey.trim()
                settingsRepository.updateLocalTranslationSettings {
                    it.copy(openRouterApiKey = cleanKey)
                }
                if (cleanKey.isNotEmpty()) {
                    lastCodexModelsFetchKey = "openrouter:$cleanKey"
                    loadCodexModels(
                        gatewaySource = CodexGatewaySource.OPENROUTER,
                        gatewayUrl = CodexAuthCodec.OPENROUTER_API_BASE_URL,
                        apiKey = cleanKey,
                    )
                    _effects.emit(SettingsEffect.ShowMessage("OpenRouter API 키를 저장하고 모델 목록을 불러옵니다."))
                } else {
                    lastCodexModelsFetchKey = null
                    _uiState.update { it.copy(codexAvailableModels = emptyList(), codexModelsError = null) }
                    _effects.emit(SettingsEffect.ShowMessage("OpenRouter API 키를 비웠습니다."))
                }
            }
            is SettingsIntent.RefreshCodexModels -> {
                val current = _uiState.value.translationSettings
                val targetUrl = intent.gatewayUrlOverride?.trim()?.takeIf { it.isNotEmpty() } ?: current.codexGatewayUrl
                val fallbackKey = if (current.codexGatewaySource == CodexGatewaySource.OPENROUTER) {
                    current.openRouterApiKey
                } else {
                    current.codexApiKey
                }
                val targetKey = intent.apiKeyOverride?.trim() ?: fallbackKey
                loadCodexModels(
                    gatewaySource = current.codexGatewaySource,
                    gatewayUrl = targetUrl,
                    apiKey = targetKey,
                )
            }
            is SettingsIntent.SaveCodexGatewayConfig -> viewModelScope.launch {
                val cleanUrl = intent.gatewayUrl.trim()
                val cleanKey = intent.apiKey.trim()
                settingsRepository.updateLocalTranslationSettings {
                    it.copy(
                        codexGatewayUrl = cleanUrl,
                        codexApiKey = cleanKey,
                        codexModel = intent.model.trim().ifBlank { it.codexModel.ifBlank { LocalTranslationSettings.DEFAULT_CODEX_MODEL } },
                        codexWireApi = intent.wireApi,
                    )
                }
                lastCodexModelsFetchKey = "external:$cleanUrl|$cleanKey"
                loadCodexModels(
                    gatewaySource = CodexGatewaySource.EXTERNAL,
                    gatewayUrl = cleanUrl,
                    apiKey = cleanKey,
                )
                _effects.emit(SettingsEffect.ShowMessage("외부 게이트웨이 설정을 저장했습니다."))
            }
            is SettingsIntent.TestCodexGatewayConnection -> viewModelScope.launch {
                _uiState.update { it.copy(isTestingCodexGateway = true, codexTestMessage = null) }
                val defaultModel = if (intent.gatewaySource == CodexGatewaySource.OPENROUTER) {
                    LocalTranslationSettings.DEFAULT_OPENROUTER_MODEL
                } else {
                    LocalTranslationSettings.DEFAULT_CODEX_MODEL
                }
                val resolvedModel = intent.model.trim().ifBlank { defaultModel }
                settingsRepository.updateLocalTranslationSettings {
                    it.copy(
                        codexGatewaySource = intent.gatewaySource,
                        codexGatewayUrl = if (intent.gatewaySource == CodexGatewaySource.EXTERNAL) {
                            intent.gatewayUrl.trim()
                        } else {
                            it.codexGatewayUrl
                        },
                        codexApiKey = if (intent.gatewaySource == CodexGatewaySource.EXTERNAL) {
                            intent.apiKey.trim()
                        } else {
                            it.codexApiKey
                        },
                        openRouterApiKey = if (intent.gatewaySource == CodexGatewaySource.OPENROUTER) {
                            intent.apiKey.trim()
                        } else {
                            it.openRouterApiKey
                        },
                        codexModel = if (intent.gatewaySource == CodexGatewaySource.OPENROUTER) {
                            it.codexModel
                        } else {
                            resolvedModel
                        },
                        openRouterModel = if (intent.gatewaySource == CodexGatewaySource.OPENROUTER) {
                            resolvedModel
                        } else {
                            it.openRouterModel
                        },
                        codexWireApi = intent.wireApi,
                    )
                }
                val result = translationOrchestrator.testCodexGatewayConnection(
                    gatewaySource = intent.gatewaySource,
                    gatewayUrl = intent.gatewayUrl,
                    apiKey = intent.apiKey,
                    model = resolvedModel,
                    wireApi = intent.wireApi,
                )
                val message = result.getOrElse { it.localizedMessage ?: "게이트웨이 연결에 실패했습니다." }
                _uiState.update {
                    it.copy(
                        isTestingCodexGateway = false,
                        codexTestMessage = message,
                    )
                }
                _effects.emit(SettingsEffect.ShowMessage(message))
            }
            is SettingsIntent.SelectTranslationProfile -> viewModelScope.launch {
                settingsRepository.updateLocalTranslationSettings {
                    it.copy(selectedProfile = intent.profile)
                }
            }
            is SettingsIntent.SelectTranslationAcceleration -> viewModelScope.launch {
                translationOrchestrator.releaseMemory()
                settingsRepository.updateLocalTranslationSettings {
                    it.copy(accelerationMode = intent.mode)
                }
            }
            SettingsIntent.StartTranslationModelDownload -> {
                localModelManager.startDownload(_uiState.value.translationSettings.selectedProfile)
            }
            SettingsIntent.CancelTranslationModelDownload -> {
                localModelManager.cancelDownload()
            }
            SettingsIntent.DeleteTranslationModels -> viewModelScope.launch {
                translationOrchestrator.releaseMemory()
                localModelManager.deleteAllModels()
                _effects.emit(SettingsEffect.ShowMessage("설치된 로컬 번역 모델을 모두 삭제했습니다."))
            }
            is SettingsIntent.ImportCustomModelUri -> viewModelScope.launch {
                _uiState.update { it.copy(isImportingCustomModel = true) }
                localModelManager.importCustomModel(intent.uri)
                    .onSuccess { name ->
                        translationOrchestrator.releaseMemory()
                        _effects.emit(SettingsEffect.ShowMessage("사용자 모델 불러오기 완료: $name"))
                    }
                    .onFailure { e ->
                        _effects.emit(SettingsEffect.ShowMessage(e.localizedMessage ?: "모델 파일을 불러오지 못했습니다."))
                    }
                _uiState.update { it.copy(isImportingCustomModel = false) }
            }
            is SettingsIntent.ToggleTranslationPrefetch -> viewModelScope.launch {
                settingsRepository.updateLocalTranslationSettings {
                    it.copy(autoPrefetchNextPages = intent.enabled)
                }
            }
            is SettingsIntent.SetTranslationThreads -> viewModelScope.launch {
                settingsRepository.updateLocalTranslationSettings {
                    it.copy(threadCount = intent.threads)
                }
            }
            is SettingsIntent.SetTranslationConfidence -> viewModelScope.launch {
                settingsRepository.updateLocalTranslationSettings {
                    it.copy(confidenceThreshold = intent.confidence)
                }
            }
            SettingsIntent.ClearTranslationCache -> viewModelScope.launch {
                translationOrchestrator.clearCache()
                _effects.emit(SettingsEffect.ShowMessage("저장된 로컬 번역 캐시를 모두 비웠습니다."))
            }
        }
    }

    private data class SettingsBundle(
        val bypass: NetworkBypassConfig,
        val reader: ReaderSettings,
        val privacy: PrivacySettings,
        val update: AppUpdateSettings,
        val hapticsEnabled: Boolean,
    )

    private data class TranslationStateBundle(
        val settings: LocalTranslationSettings,
        val installStatus: ModelInstallStatus,
        val cachedCount: Int,
        val gatewayState: EmbeddedGatewayState,
        val loginState: CodexLoginState,
    )
}
