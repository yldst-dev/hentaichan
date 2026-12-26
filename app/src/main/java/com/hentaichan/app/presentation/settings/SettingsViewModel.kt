package com.hentaichan.app.presentation.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hentaichan.app.BuildConfig
import com.hentaichan.app.data.preferences.SettingsRepository
import com.hentaichan.app.data.repository.GalleryRepository
import com.hentaichan.app.data.repository.LibraryRepository
import com.hentaichan.app.data.update.AppUpdateChecker
import com.hentaichan.app.data.worker.OfflineStorageManager
import com.hentaichan.app.domain.model.DohProvider
import com.hentaichan.app.domain.model.MasterFilterPreset
import com.hentaichan.app.domain.model.NetworkBypassConfig
import com.hentaichan.app.domain.model.PrivacySettings
import com.hentaichan.app.domain.model.ProxyMode
import com.hentaichan.app.domain.model.ReadMode
import com.hentaichan.app.domain.model.ReaderSettings
import com.hentaichan.app.domain.update.AppUpdateCheckResult
import com.hentaichan.app.domain.update.AppUpdateSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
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

    data class ToggleAutoUpdateCheck(val enabled: Boolean) : SettingsIntent
    data object CheckForUpdateNow : SettingsIntent

    data class ToggleHaptics(val enabled: Boolean) : SettingsIntent
    data class ToggleMasterFilter(val preset: MasterFilterPreset) : SettingsIntent
    data class SetAllMasterFilters(val enabled: Boolean) : SettingsIntent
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
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<SettingsEffect>()
    val effects: SharedFlow<SettingsEffect> = _effects.asSharedFlow()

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
                val current = _uiState.value
                current.copy(
                    bypassConfig = bundle.bypass,
                    readerSettings = bundle.reader,
                    privacySettings = bundle.privacy,
                    updateSettings = bundle.update,
                    hapticsEnabled = bundle.hapticsEnabled,
                    enabledMasterFilters = masterFilters,
                    tagDictionaryCount = tagCount,
                )
            }.collect { state ->
                _uiState.value = state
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
            is SettingsIntent.ToggleFlagSecure -> viewModelScope.launch {
                settingsRepository.setFlagSecure(intent.enabled)
            }
            is SettingsIntent.ToggleIncognito -> viewModelScope.launch {
                settingsRepository.setIncognitoMode(intent.enabled)
            }
            is SettingsIntent.ToggleBiometricLock -> viewModelScope.launch {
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
                offlineStorageManager.enqueueTagDictionarySync()
                viewModelScope.launch {
                    _uiState.update { it.copy(isSyncingTags = true) }
                    runCatching {
                        galleryRepository.syncTagDictionaryFromRemote()
                    }.onSuccess { count ->
                        _effects.emit(SettingsEffect.ShowMessage("태그 사전 %,d건을 갱신했습니다.".format(count)))
                    }.onFailure {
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
        }
    }

    private data class SettingsBundle(
        val bypass: NetworkBypassConfig,
        val reader: ReaderSettings,
        val privacy: PrivacySettings,
        val update: AppUpdateSettings,
        val hapticsEnabled: Boolean,
    )
}
