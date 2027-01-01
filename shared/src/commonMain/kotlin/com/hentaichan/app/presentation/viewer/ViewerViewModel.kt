package com.hentaichan.app.presentation.viewer

import java.io.File
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hentaichan.app.data.preferences.SettingsRepository
import com.hentaichan.app.data.repository.GalleryRepository
import com.hentaichan.app.data.repository.LibraryRepository
import com.hentaichan.app.data.translation.CodexOAuthManager
import com.hentaichan.app.data.translation.EmbeddedCodexGatewayServer
import com.hentaichan.app.data.translation.LocalModelManager
import com.hentaichan.app.data.translation.MangaTranslationOrchestrator
import com.hentaichan.app.data.translation.TranslatedImageExporter
import com.hentaichan.app.domain.model.GalleryDetail
import com.hentaichan.app.domain.model.ImageScaleMode
import com.hentaichan.app.domain.model.ReadMode
import com.hentaichan.app.domain.model.ReaderColorFilter
import com.hentaichan.app.domain.model.ReaderOrientationLock
import com.hentaichan.app.domain.model.ReaderSettings
import com.hentaichan.app.domain.model.ServerConfig
import com.hentaichan.app.domain.model.ViewerBackground
import com.hentaichan.app.domain.translation.AlreadyInTargetLanguageException
import com.hentaichan.app.domain.translation.CodexAuthCodec
import com.hentaichan.app.domain.translation.CodexGatewaySource
import com.hentaichan.app.domain.translation.CodexLoginState
import com.hentaichan.app.domain.translation.CodexModelOption
import com.hentaichan.app.domain.translation.CodexWireApi
import com.hentaichan.app.domain.translation.DeviceAcceleratorInfo
import com.hentaichan.app.domain.translation.EmbeddedGatewayState
import com.hentaichan.app.domain.translation.GalleryLanguageGuard
import com.hentaichan.app.domain.translation.HardwareAccelerationMode
import com.hentaichan.app.domain.translation.LocalModelProfile
import com.hentaichan.app.domain.translation.LocalTranslationCatalog
import com.hentaichan.app.domain.translation.LocalTranslationSettings
import com.hentaichan.app.domain.translation.ModelInstallStatus
import com.hentaichan.app.domain.translation.PageTranslationStatus
import com.hentaichan.app.domain.translation.TranslatedBubbleBlock
import com.hentaichan.app.domain.translation.TranslationBackendMode
import com.hentaichan.app.domain.viewer.PageSlot
import com.hentaichan.app.domain.viewer.SpreadLayoutCalculator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ViewerUiState(
    val galleryId: Long = 0L,
    val isLoading: Boolean = true,
    val detail: GalleryDetail? = null,
    val slots: List<PageSlot> = emptyList(),
    val currentPageIndex: Int = 0,
    val readMode: ReadMode = ReadMode.RTL,
    val manualReadModeOverride: ReadMode? = null,
    val readerSettings: ReaderSettings = ReaderSettings(),
    val isIncognitoMode: Boolean = false,
    val showControls: Boolean = false,
    val isOfflineSource: Boolean = false,
    val thumbServerUrl: String = ServerConfig.DEFAULT_THUMB_SERVER_URL,
    val errorMessage: String? = null,
    val isTranslationEnabled: Boolean = false,
    val isPeekingOriginal: Boolean = false,
    val translationSettings: LocalTranslationSettings = LocalTranslationSettings(),
    val deviceAcceleratorInfo: DeviceAcceleratorInfo? = null,
    val modelInstallStatus: ModelInstallStatus = ModelInstallStatus.NotInstalled(
        missingBytes = LocalTranslationCatalog.totalDownloadBytes(LocalModelProfile.QWEN3_0_6B_FAST),
    ),
    val pageTranslations: Map<Int, PageTranslationStatus> = emptyMap(),
    val isModelSetupSheetOpen: Boolean = false,
    val embeddedGatewayState: EmbeddedGatewayState = EmbeddedGatewayState.Stopped,
    val codexLoginState: CodexLoginState = CodexLoginState.Idle,
    val codexAvailableModels: List<CodexModelOption> = emptyList(),
    val isLoadingCodexModels: Boolean = false,
    val codexModelsError: String? = null,
    val bookmarkedPages: Set<Int> = emptySet(),
    val galleryGlossary: Map<String, String> = emptyMap(),
    val editingBubble: Pair<Int, TranslatedBubbleBlock>? = null,
    val isRetranslatingSingleBubble: Boolean = false,
    val isGlossaryDialogOpen: Boolean = false,
    val isDisplaySheetOpen: Boolean = false,
    val isAutoScrolling: Boolean = false,
    val showEndOfGalleryDialog: Boolean = false,
    val toastMessage: String? = null,
)

sealed interface ViewerIntent {
    data object Retry : ViewerIntent
    data object ToggleControls : ViewerIntent
    data class PageChanged(val pageIndex: Int) : ViewerIntent
    data class SelectReadMode(val mode: ReadMode) : ViewerIntent
    data class SyncEffectiveReadMode(val mode: ReadMode) : ViewerIntent
    data object ToggleAutoCrop : ViewerIntent
    data object ToggleInvertTapZones : ViewerIntent
    data object ToggleVolumeKeys : ViewerIntent
    data object ToggleTranslation : ViewerIntent
    data object RetranslateCurrentPage : ViewerIntent
    data class SetPeekingOriginal(val peeking: Boolean) : ViewerIntent
    data object DismissModelSetupSheet : ViewerIntent
    data class SelectTranslationBackendMode(val mode: TranslationBackendMode) : ViewerIntent
    data class SelectCodexGatewaySource(val source: CodexGatewaySource) : ViewerIntent
    data object StartCodexOAuthLogin : ViewerIntent
    data object CancelCodexOAuthLogin : ViewerIntent
    data class SelectCodexModel(val model: String) : ViewerIntent
    data class SaveOpenRouterApiKey(val apiKey: String) : ViewerIntent
    data class RefreshCodexModels(
        val gatewayUrlOverride: String? = null,
        val apiKeyOverride: String? = null,
    ) : ViewerIntent
    data class SaveCodexGatewayConfig(
        val gatewayUrl: String,
        val apiKey: String,
        val model: String,
        val wireApi: CodexWireApi,
    ) : ViewerIntent
    data class SelectTranslationProfile(val profile: LocalModelProfile) : ViewerIntent
    data class SelectAccelerationMode(val mode: HardwareAccelerationMode) : ViewerIntent
    data object StartModelDownload : ViewerIntent
    data object CancelModelDownload : ViewerIntent
    data object TogglePageBookmark : ViewerIntent
    data class OpenBubbleEditor(val pageIndex: Int, val block: TranslatedBubbleBlock) : ViewerIntent
    data object DismissBubbleEditor : ViewerIntent
    data class SaveEditedBubble(val pageIndex: Int, val bubbleId: Int, val newText: String) : ViewerIntent
    data class RetranslateSingleBubble(val pageIndex: Int, val block: TranslatedBubbleBlock, val hint: String) : ViewerIntent
    data object OpenGlossaryDialog : ViewerIntent
    data object DismissGlossaryDialog : ViewerIntent
    data class SaveGlossary(val entries: Map<String, String>) : ViewerIntent
    data object ToggleDisplaySheet : ViewerIntent
    data class SelectViewerBackground(val background: ViewerBackground) : ViewerIntent
    data class SelectColorFilter(val filter: ReaderColorFilter) : ViewerIntent
    data class SetCustomBrightness(val brightness: Float) : ViewerIntent
    data class SelectImageScaleMode(val scaleMode: ImageScaleMode) : ViewerIntent
    data object ToggleDoublePageLtr : ViewerIntent
    data object ToggleDoublePageShiftOffset : ViewerIntent
    data class SelectOrientationLock(val lock: ReaderOrientationLock) : ViewerIntent
    data object ToggleAutoScroll : ViewerIntent
    data class SetAutoScrollSpeed(val speed: Int) : ViewerIntent
    data class SaveCurrentPage(val includeTranslation: Boolean) : ViewerIntent
    data class ShareCurrentPage(val includeTranslation: Boolean, val onFileReady: (File) -> Unit) : ViewerIntent
    data class ShowToast(val message: String) : ViewerIntent
    data object ShowEndOfGalleryPrompt : ViewerIntent
    data object DismissEndOfGalleryPrompt : ViewerIntent
    data object ConsumeToast : ViewerIntent
}

class ViewerViewModel(
    savedStateHandle: SavedStateHandle,
    private val galleryRepository: GalleryRepository,
    private val libraryRepository: LibraryRepository,
    private val settingsRepository: SettingsRepository,
    private val localModelManager: LocalModelManager,
    private val translationOrchestrator: MangaTranslationOrchestrator,
    private val translatedImageExporter: TranslatedImageExporter,
    private val embeddedCodexGatewayServer: EmbeddedCodexGatewayServer,
    private val codexOAuthManager: CodexOAuthManager,
    val volumeKeyDispatcher: VolumeKeyDispatcher,
) : ViewModel() {

    private val galleryId: Long = savedStateHandle.get<Long>("galleryId") ?: 0L
    private val initialPageArg: Int = savedStateHandle.get<Int>("startPage") ?: 0

    private val _uiState = MutableStateFlow(
        ViewerUiState(
            galleryId = galleryId,
            currentPageIndex = initialPageArg.coerceAtLeast(0),
            deviceAcceleratorInfo = localModelManager.deviceAcceleratorInfo,
        ),
    )
    val uiState: StateFlow<ViewerUiState> = _uiState.asStateFlow()

    private var galleryTagHintsKorean: List<String> = emptyList()
    private var translationQueueJob: Job? = null
    private var codexModelsJob: Job? = null
    private var lastCodexModelsFetchKey: String? = null
    private var activeTranslatingPageIdx: Int? = null
    private var desiredTranslationTargets: List<Int> = emptyList()
    private var activeEffectiveReadMode: ReadMode = ReadMode.RTL

    init {
        observeReaderSettings()
        observePrivacyAndLibraryData()
        observeTranslationState()
        loadGallery()
        viewModelScope.launch {
            translationOrchestrator.prewarmIfReady()
        }
    }

    private fun observePrivacyAndLibraryData() {
        viewModelScope.launch {
            settingsRepository.privacySettings.collect { privacy ->
                _uiState.update { it.copy(isIncognitoMode = privacy.incognitoMode) }
            }
        }
        viewModelScope.launch {
            libraryRepository.observePageBookmarks(galleryId).collect { pages ->
                _uiState.update { it.copy(bookmarkedPages = pages) }
            }
        }
        viewModelScope.launch {
            libraryRepository.observeGalleryGlossary(galleryId).collect { glossary ->
                _uiState.update { it.copy(galleryGlossary = glossary) }
            }
        }
    }

    private fun observeReaderSettings() {
        viewModelScope.launch {
            settingsRepository.readerSettings.collect { settings ->
                val prev = _uiState.value.readerSettings
                val autoCropChanged = prev.autoCropMargins != settings.autoCropMargins &&
                    _uiState.value.pageTranslations.isNotEmpty()
                val shiftChanged = prev.doublePageShiftOffset != settings.doublePageShiftOffset
                volumeKeyDispatcher.isVolumeNavigationEnabled = settings.volumeKeyNavigation
                volumeKeyDispatcher.invertVolumeKeys = settings.invertVolumeKeys
                _uiState.update { state ->
                    val updatedSlots = if (shiftChanged && state.detail != null) {
                        SpreadLayoutCalculator.buildSlots(
                            pages = state.detail.pages,
                            doublePageEnabled = state.readMode == ReadMode.DOUBLE_PAGE,
                            shiftCoverOffset = settings.doublePageShiftOffset,
                        )
                    } else {
                        state.slots
                    }
                    state.copy(
                        readerSettings = settings,
                        slots = updatedSlots,
                        pageTranslations = if (autoCropChanged) emptyMap() else state.pageTranslations,
                    )
                }
                if (autoCropChanged && _uiState.value.isTranslationEnabled) {
                    scheduleTranslationForCurrentPage()
                }
            }
        }
    }

    private fun observeTranslationState() {
        viewModelScope.launch {
            settingsRepository.localTranslationSettings.collect { settings ->
                val socFamily = localModelManager.deviceAcceleratorInfo.socFamily
                val prevSignature = _uiState.value.translationSettings.modelSignature(socFamily)
                val changed = prevSignature != settings.modelSignature(socFamily)
                _uiState.update { state ->
                    state.copy(
                        translationSettings = settings,
                        pageTranslations = if (changed) emptyMap() else state.pageTranslations,
                    )
                }
                syncCodexModelsForSettings(settings)
                if (changed && _uiState.value.isTranslationEnabled) {
                    scheduleTranslationForCurrentPage()
                }
            }
        }
        viewModelScope.launch {
            embeddedCodexGatewayServer.state.collect { gwState ->
                _uiState.update { it.copy(embeddedGatewayState = gwState) }
            }
        }
        viewModelScope.launch {
            codexOAuthManager.loginState.collect { loginState ->
                _uiState.update { it.copy(codexLoginState = loginState) }
            }
        }
        viewModelScope.launch {
            localModelManager.installStatus.collect { status ->
                val wasSetupOpen = _uiState.value.isModelSetupSheetOpen
                val isTargetLang = GalleryLanguageGuard.isTargetLanguageGallery(
                    _uiState.value.detail?.gallery?.tags.orEmpty(),
                )
                val shouldEnable = wasSetupOpen && status is ModelInstallStatus.Ready && !isTargetLang
                _uiState.update { state ->
                    state.copy(
                        modelInstallStatus = status,
                        isModelSetupSheetOpen = if (status is ModelInstallStatus.Ready) false else state.isModelSetupSheetOpen,
                        isTranslationEnabled = if (shouldEnable) true else state.isTranslationEnabled,
                        toastMessage = if (wasSetupOpen && status is ModelInstallStatus.Ready && isTargetLang) {
                            "이미 한국어 작품이어서 번역을 취소했습니다."
                        } else {
                            state.toastMessage
                        },
                    )
                }
                if (shouldEnable) {
                    scheduleTranslationForCurrentPage()
                }
            }
        }
    }

    private fun loadGallery() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val settings = settingsRepository.readerSettings.first()
            val translationSettings = settingsRepository.localTranslationSettings.first()
            val perGalleryMode = settingsRepository.getPerGalleryReadMode(galleryId)
            val resolvedReadMode = perGalleryMode ?: settings.defaultReadMode
            val config = galleryRepository.getServerConfig()
            val savedPage = if (initialPageArg > 0) {
                initialPageArg
            } else {
                libraryRepository.getLastReadPage(galleryId) ?: 0
            }

            runCatching {
                galleryRepository.getGalleryDetail(galleryId, preferOffline = true)
            }.onSuccess { detail ->
                val clampedPage = savedPage.coerceIn(0, (detail.pages.size - 1).coerceAtLeast(0))
                val slots = SpreadLayoutCalculator.buildSlots(
                    pages = detail.pages,
                    doublePageEnabled = resolvedReadMode == ReadMode.DOUBLE_PAGE,
                    shiftCoverOffset = settings.doublePageShiftOffset,
                )
                val isOffline = detail.pages.firstOrNull()?.image?.url?.startsWith("file://") == true
                val hintCanonicals = detail.gallery.tags
                    .filter { it.namespace in HINT_NAMESPACES }
                    .map { it.canonical }
                galleryTagHintsKorean = runCatching {
                    galleryRepository.localizeTags(hintCanonicals).values.distinct().take(8)
                }.getOrDefault(emptyList())

                val isKoreanGallery = detail.gallery.tags.any {
                    it.namespace == "language" && it.name.equals("korean", ignoreCase = true)
                }
                val shouldAutoTranslate = translationSettings.autoTranslateNonKorean &&
                    !isKoreanGallery &&
                    localModelManager.isProfileReady(translationSettings)

                activeEffectiveReadMode = resolvedReadMode
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        detail = detail,
                        slots = slots,
                        currentPageIndex = clampedPage,
                        readMode = resolvedReadMode,
                        manualReadModeOverride = perGalleryMode,
                        readerSettings = settings,
                        isOfflineSource = isOffline,
                        thumbServerUrl = config.thumbServerUrl,
                        isTranslationEnabled = it.isTranslationEnabled || shouldAutoTranslate,
                    )
                }
                persistReadingProgress(detail, clampedPage, config.thumbServerUrl)
                if (_uiState.value.isTranslationEnabled) {
                    scheduleTranslationForCurrentPage()
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = error.localizedMessage ?: "페이지를 불러오지 못했습니다.",
                    )
                }
            }
        }
    }

    fun onIntent(intent: ViewerIntent) {
        when (intent) {
            ViewerIntent.Retry -> loadGallery()
            ViewerIntent.ToggleControls -> _uiState.update { it.copy(showControls = !it.showControls) }
            is ViewerIntent.PageChanged -> {
                val detail = _uiState.value.detail ?: return
                val clamped = intent.pageIndex.coerceIn(0, (detail.pages.size - 1).coerceAtLeast(0))
                if (clamped != _uiState.value.currentPageIndex) {
                    _uiState.update { it.copy(currentPageIndex = clamped, isPeekingOriginal = false) }
                    persistReadingProgress(detail, clamped, _uiState.value.thumbServerUrl)
                    if (_uiState.value.isTranslationEnabled) {
                        scheduleTranslationForCurrentPage()
                    }
                }
            }
            is ViewerIntent.SelectReadMode -> {
                val detail = _uiState.value.detail
                val shiftOffset = _uiState.value.readerSettings.doublePageShiftOffset
                val slots = detail?.let {
                    SpreadLayoutCalculator.buildSlots(
                        pages = it.pages,
                        doublePageEnabled = intent.mode == ReadMode.DOUBLE_PAGE,
                        shiftCoverOffset = shiftOffset,
                    )
                } ?: emptyList()
                activeEffectiveReadMode = intent.mode
                _uiState.update {
                    it.copy(
                        readMode = intent.mode,
                        manualReadModeOverride = intent.mode,
                        slots = slots,
                        isAutoScrolling = if (intent.mode == ReadMode.VERTICAL) it.isAutoScrolling else false,
                    )
                }
                viewModelScope.launch {
                    settingsRepository.setPerGalleryReadMode(galleryId, intent.mode)
                }
                if (_uiState.value.isTranslationEnabled) {
                    scheduleTranslationForCurrentPage()
                }
            }
            is ViewerIntent.SyncEffectiveReadMode -> {
                if (activeEffectiveReadMode != intent.mode) {
                    activeEffectiveReadMode = intent.mode
                    if (_uiState.value.isTranslationEnabled) {
                        scheduleTranslationForCurrentPage()
                    }
                }
            }
            ViewerIntent.ToggleAutoCrop -> {
                viewModelScope.launch {
                    settingsRepository.updateReaderSettings { it.copy(autoCropMargins = !it.autoCropMargins) }
                }
            }
            ViewerIntent.ToggleInvertTapZones -> {
                viewModelScope.launch {
                    settingsRepository.updateReaderSettings { it.copy(invertTapZones = !it.invertTapZones) }
                }
            }
            ViewerIntent.ToggleVolumeKeys -> {
                viewModelScope.launch {
                    settingsRepository.updateReaderSettings { it.copy(volumeKeyNavigation = !it.volumeKeyNavigation) }
                }
            }
            ViewerIntent.ToggleTranslation -> handleToggleTranslation()
            ViewerIntent.RetranslateCurrentPage -> {
                if (_uiState.value.isTranslationEnabled) {
                    scheduleTranslationForCurrentPage(forceRefreshCurrent = true)
                }
            }
            is ViewerIntent.SetPeekingOriginal -> {
                _uiState.update { it.copy(isPeekingOriginal = intent.peeking) }
            }
            ViewerIntent.DismissModelSetupSheet -> {
                _uiState.update { it.copy(isModelSetupSheetOpen = false) }
            }
            is ViewerIntent.SelectTranslationBackendMode -> {
                viewModelScope.launch {
                    if (intent.mode == TranslationBackendMode.CODEX_GATEWAY) {
                        translationOrchestrator.releaseMemory()
                        if (_uiState.value.translationSettings.codexGatewaySource == CodexGatewaySource.EMBEDDED) {
                            runCatching { embeddedCodexGatewayServer.ensureStarted() }
                        }
                    } else {
                        translationOrchestrator.stopEmbeddedGateway()
                    }
                    settingsRepository.updateLocalTranslationSettings {
                        it.copy(backendMode = intent.mode)
                    }
                }
            }
            is ViewerIntent.SelectCodexGatewaySource -> {
                viewModelScope.launch {
                    if (intent.source == CodexGatewaySource.EMBEDDED) {
                        runCatching { embeddedCodexGatewayServer.ensureStarted() }
                    } else {
                        embeddedCodexGatewayServer.stop()
                    }
                    settingsRepository.updateLocalTranslationSettings {
                        it.copy(codexGatewaySource = intent.source)
                    }
                }
            }
            ViewerIntent.StartCodexOAuthLogin -> {
                runCatching { embeddedCodexGatewayServer.ensureStarted() }
                codexOAuthManager.startBrowserLogin()
            }
            ViewerIntent.CancelCodexOAuthLogin -> {
                codexOAuthManager.cancelBrowserLogin()
            }
            is ViewerIntent.SelectCodexModel -> {
                viewModelScope.launch {
                    val resolved = intent.model.trim().ifBlank { return@launch }
                    settingsRepository.updateLocalTranslationSettings { current ->
                        if (current.codexGatewaySource == CodexGatewaySource.OPENROUTER) {
                            current.copy(openRouterModel = resolved)
                        } else {
                            current.copy(codexModel = resolved)
                        }
                    }
                }
            }
            is ViewerIntent.SaveOpenRouterApiKey -> {
                viewModelScope.launch {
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
                    } else {
                        lastCodexModelsFetchKey = null
                        _uiState.update { it.copy(codexAvailableModels = emptyList(), codexModelsError = null) }
                    }
                }
            }
            is ViewerIntent.RefreshCodexModels -> {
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
            is ViewerIntent.SaveCodexGatewayConfig -> {
                viewModelScope.launch {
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
                }
            }
            is ViewerIntent.SelectTranslationProfile -> {
                viewModelScope.launch {
                    settingsRepository.updateLocalTranslationSettings {
                        it.copy(selectedProfile = intent.profile)
                    }
                }
            }
            is ViewerIntent.SelectAccelerationMode -> {
                viewModelScope.launch {
                    settingsRepository.updateLocalTranslationSettings {
                        it.copy(accelerationMode = intent.mode)
                    }
                }
            }
            ViewerIntent.StartModelDownload -> {
                localModelManager.startDownload(_uiState.value.translationSettings.selectedProfile)
            }
            ViewerIntent.CancelModelDownload -> {
                localModelManager.cancelDownload()
            }
            ViewerIntent.TogglePageBookmark -> {
                viewModelScope.launch {
                    val pageIdx = _uiState.value.currentPageIndex
                    val added = libraryRepository.togglePageBookmark(galleryId, pageIdx)
                    _uiState.update {
                        it.copy(toastMessage = if (added) "${pageIdx + 1}페이지를 북마크했습니다." else "${pageIdx + 1}페이지 북마크를 해제했습니다.")
                    }
                }
            }
            is ViewerIntent.OpenBubbleEditor -> {
                _uiState.update { it.copy(editingBubble = intent.pageIndex to intent.block) }
            }
            ViewerIntent.DismissBubbleEditor -> {
                _uiState.update { it.copy(editingBubble = null, isRetranslatingSingleBubble = false) }
            }
            is ViewerIntent.SaveEditedBubble -> {
                viewModelScope.launch {
                    val autoCrop = _uiState.value.readerSettings.autoCropMargins
                    val updated = translationOrchestrator.updateCachedBubbleText(
                        galleryId = galleryId,
                        pageIndex = intent.pageIndex,
                        autoCrop = autoCrop,
                        bubbleId = intent.bubbleId,
                        newTranslatedText = intent.newText,
                    )
                    if (updated != null) {
                        updatePageStatus(intent.pageIndex, PageTranslationStatus.Completed(updated))
                    } else {
                        val existing = (_uiState.value.pageTranslations[intent.pageIndex] as? PageTranslationStatus.Completed)?.result
                        if (existing != null) {
                            val trimmed = intent.newText.trim()
                            val blocks = if (trimmed.isEmpty()) {
                                existing.blocks.filterNot { it.id == intent.bubbleId }
                            } else {
                                existing.blocks.map { if (it.id == intent.bubbleId) it.copy(translatedText = trimmed) else it }
                            }
                            updatePageStatus(intent.pageIndex, PageTranslationStatus.Completed(existing.copy(blocks = blocks)))
                        }
                    }
                    _uiState.update { it.copy(editingBubble = null, toastMessage = "번역 문구를 수정했습니다.") }
                }
            }
            is ViewerIntent.RetranslateSingleBubble -> {
                viewModelScope.launch {
                    val detail = _uiState.value.detail ?: return@launch
                    val page = detail.pages.getOrNull(intent.pageIndex) ?: return@launch
                    val currentRes = (_uiState.value.pageTranslations[intent.pageIndex] as? PageTranslationStatus.Completed)?.result
                        ?: return@launch
                    _uiState.update { it.copy(isRetranslatingSingleBubble = true) }
                    val res = translationOrchestrator.retranslateSingleBubble(
                        galleryId = galleryId,
                        page = page,
                        autoCrop = _uiState.value.readerSettings.autoCropMargins,
                        currentResult = currentRes,
                        bubble = intent.block,
                        tagHintsKorean = galleryTagHintsKorean,
                        customHint = intent.hint,
                    )
                    res.onSuccess { updated ->
                        updatePageStatus(intent.pageIndex, PageTranslationStatus.Completed(updated))
                        _uiState.update {
                            it.copy(
                                isRetranslatingSingleBubble = false,
                                editingBubble = null,
                                toastMessage = "말풍선을 다시 번역했습니다.",
                            )
                        }
                    }.onFailure { err ->
                        _uiState.update {
                            it.copy(
                                isRetranslatingSingleBubble = false,
                                toastMessage = err.localizedMessage ?: "재번역에 실패했습니다.",
                            )
                        }
                    }
                }
            }
            ViewerIntent.OpenGlossaryDialog -> _uiState.update { it.copy(isGlossaryDialogOpen = true) }
            ViewerIntent.DismissGlossaryDialog -> _uiState.update { it.copy(isGlossaryDialogOpen = false) }
            is ViewerIntent.SaveGlossary -> {
                viewModelScope.launch {
                    libraryRepository.saveGalleryGlossary(galleryId, intent.entries)
                    _uiState.update {
                        it.copy(
                            isGlossaryDialogOpen = false,
                            toastMessage = "작품 용어집(${intent.entries.size}개)을 저장했습니다.",
                        )
                    }
                }
            }
            ViewerIntent.ToggleDisplaySheet -> _uiState.update { it.copy(isDisplaySheetOpen = !it.isDisplaySheetOpen) }
            is ViewerIntent.SelectViewerBackground -> {
                viewModelScope.launch {
                    settingsRepository.updateReaderSettings { it.copy(viewerBackground = intent.background) }
                }
            }
            is ViewerIntent.SelectColorFilter -> {
                viewModelScope.launch {
                    settingsRepository.updateReaderSettings { it.copy(colorFilter = intent.filter) }
                }
            }
            is ViewerIntent.SetCustomBrightness -> {
                viewModelScope.launch {
                    settingsRepository.updateReaderSettings { it.copy(customBrightness = intent.brightness) }
                }
            }
            is ViewerIntent.SelectImageScaleMode -> {
                viewModelScope.launch {
                    settingsRepository.updateReaderSettings { it.copy(imageScaleMode = intent.scaleMode) }
                }
            }
            ViewerIntent.ToggleDoublePageLtr -> {
                viewModelScope.launch {
                    settingsRepository.updateReaderSettings { it.copy(doublePageLtr = !it.doublePageLtr) }
                }
            }
            ViewerIntent.ToggleDoublePageShiftOffset -> {
                viewModelScope.launch {
                    settingsRepository.updateReaderSettings { it.copy(doublePageShiftOffset = !it.doublePageShiftOffset) }
                }
            }
            is ViewerIntent.SelectOrientationLock -> {
                viewModelScope.launch {
                    settingsRepository.updateReaderSettings { it.copy(orientationLock = intent.lock) }
                }
            }
            ViewerIntent.ToggleAutoScroll -> {
                _uiState.update { it.copy(isAutoScrolling = !it.isAutoScrolling) }
            }
            is ViewerIntent.SetAutoScrollSpeed -> {
                viewModelScope.launch {
                    settingsRepository.updateReaderSettings { it.copy(autoScrollSpeed = intent.speed) }
                }
            }
            is ViewerIntent.SaveCurrentPage -> {
                viewModelScope.launch {
                    val detail = _uiState.value.detail ?: return@launch
                    val idx = _uiState.value.currentPageIndex
                    val page = detail.pages.getOrNull(idx) ?: return@launch
                    val blocks = (_uiState.value.pageTranslations[idx] as? PageTranslationStatus.Completed)
                        ?.result?.blocks.orEmpty()
                    val result = translatedImageExporter.savePageToPictures(
                        page = page,
                        blocks = blocks,
                        renderOverlay = intent.includeTranslation && blocks.isNotEmpty(),
                        fileNamePrefix = "g${detail.gallery.id}",
                    )
                    result.onSuccess { name ->
                        _uiState.update { it.copy(toastMessage = "갤러리에 저장했습니다: $name") }
                    }.onFailure { err ->
                        _uiState.update { it.copy(toastMessage = err.localizedMessage ?: "저장에 실패했습니다.") }
                    }
                }
            }
            is ViewerIntent.ShareCurrentPage -> {
                viewModelScope.launch {
                    val detail = _uiState.value.detail ?: return@launch
                    val idx = _uiState.value.currentPageIndex
                    val page = detail.pages.getOrNull(idx) ?: return@launch
                    val blocks = (_uiState.value.pageTranslations[idx] as? PageTranslationStatus.Completed)
                        ?.result?.blocks.orEmpty()
                    val result = translatedImageExporter.createShareableImageFile(
                        page = page,
                        blocks = blocks,
                        renderOverlay = intent.includeTranslation && blocks.isNotEmpty(),
                        fileNamePrefix = "g${detail.gallery.id}",
                    )
                    result.onSuccess { uri ->
                        intent.onFileReady(uri)
                    }.onFailure { err ->
                        _uiState.update { it.copy(toastMessage = err.localizedMessage ?: "공유 준비에 실패했습니다.") }
                    }
                }
            }
            is ViewerIntent.ShowToast -> {
                _uiState.update { it.copy(toastMessage = intent.message) }
            }
            ViewerIntent.ShowEndOfGalleryPrompt -> {
                _uiState.update { it.copy(showEndOfGalleryDialog = true, isAutoScrolling = false) }
            }
            ViewerIntent.DismissEndOfGalleryPrompt -> {
                _uiState.update { it.copy(showEndOfGalleryDialog = false) }
            }
            ViewerIntent.ConsumeToast -> {
                _uiState.update { it.copy(toastMessage = null) }
            }
        }
    }

    private fun handleToggleTranslation() {
        val state = _uiState.value
        if (state.isTranslationEnabled) {
            translationQueueJob?.cancel()
            activeTranslatingPageIdx = null
            desiredTranslationTargets = emptyList()
            _uiState.update { it.copy(isTranslationEnabled = false, isPeekingOriginal = false) }
            return
        }
        if (!localModelManager.isProfileReady(state.translationSettings)) {
            _uiState.update { it.copy(isModelSetupSheetOpen = true) }
            return
        }
        if (GalleryLanguageGuard.isTargetLanguageGallery(state.detail?.gallery?.tags.orEmpty())) {
            _uiState.update {
                it.copy(
                    isTranslationEnabled = false,
                    isPeekingOriginal = false,
                    toastMessage = "이미 한국어 작품이어서 번역을 취소했습니다.",
                )
            }
            return
        }
        _uiState.update { it.copy(isTranslationEnabled = true, isPeekingOriginal = false) }
        scheduleTranslationForCurrentPage()
    }

    private fun scheduleTranslationForCurrentPage(forceRefreshCurrent: Boolean = false) {
        val state = _uiState.value
        val detail = state.detail ?: return
        if (!state.isTranslationEnabled || detail.pages.isEmpty()) return

        val currentIdx = state.currentPageIndex
        val readMode = activeEffectiveReadMode
        val prefetchEnabled = state.translationSettings.autoPrefetchNextPages

        val effectiveSlots = SpreadLayoutCalculator.buildSlots(
            pages = detail.pages,
            doublePageEnabled = readMode == ReadMode.DOUBLE_PAGE,
            shiftCoverOffset = state.readerSettings.doublePageShiftOffset,
        )
        val currentSlot = effectiveSlots.getOrNull(
            SpreadLayoutCalculator.slotIndexForPage(effectiveSlots, currentIdx),
        )
        val visibleIndices = currentSlot?.pageIndices?.ifEmpty { listOf(currentIdx) } ?: listOf(currentIdx)
        val lastVisibleIdx = visibleIndices.maxOrNull() ?: currentIdx

        val targetIndices = buildList {
            addAll(visibleIndices)
            if (prefetchEnabled) {
                for (offset in 1..2) {
                    val next = lastVisibleIdx + offset
                    if (next <= detail.pages.lastIndex && next !in this) {
                        add(next)
                    }
                }
            }
        }
        desiredTranslationTargets = targetIndices

        val activeIdx = activeTranslatingPageIdx
        val allVisibleCompleted = visibleIndices.all { idx ->
            _uiState.value.pageTranslations[idx] is PageTranslationStatus.Completed
        }
        if (
            !forceRefreshCurrent &&
            translationQueueJob?.isActive == true &&
            activeIdx != null &&
            (activeIdx in visibleIndices || (allVisibleCompleted && activeIdx in targetIndices))
        ) {
            return
        }

        translationQueueJob?.cancel()
        val forcePages = if (forceRefreshCurrent) visibleIndices.toSet() else emptySet()

        translationQueueJob = viewModelScope.launch {
            val forcedRemaining = forcePages.toMutableSet()
            try {
                while (true) {
                    val nextPageIdx = desiredTranslationTargets.firstOrNull { idx ->
                        idx in forcedRemaining ||
                            _uiState.value.pageTranslations[idx] !is PageTranslationStatus.Completed
                    } ?: break

                    val force = forcedRemaining.remove(nextPageIdx)
                    val page = detail.pages.getOrNull(nextPageIdx) ?: break
                    val latestAutoCrop = _uiState.value.readerSettings.autoCropMargins
                    val latestReadMode = activeEffectiveReadMode
                    var latestPartial: List<TranslatedBubbleBlock> = emptyList()
                    activeTranslatingPageIdx = nextPageIdx
                    updatePageStatus(nextPageIdx, PageTranslationStatus.Running("준비 중"))

                    val prevLines = extractPreviousContext(nextPageIdx)
                    try {
                        val result = translationOrchestrator.translatePage(
                            galleryId = detail.gallery.id,
                            page = page,
                            readMode = latestReadMode,
                            autoCrop = latestAutoCrop,
                            tagHintsKorean = galleryTagHintsKorean,
                            previousPageLines = prevLines,
                            forceRefresh = force,
                            galleryTags = detail.gallery.tags,
                            onStageChanged = { stage ->
                                updatePageStatus(
                                    nextPageIdx,
                                    PageTranslationStatus.Running(stage, latestPartial),
                                )
                            },
                            onPartialBlocks = { partial ->
                                latestPartial = partial
                                val currentStage = (_uiState.value.pageTranslations[nextPageIdx] as? PageTranslationStatus.Running)
                                    ?.stageLabel ?: "가속 번역 중"
                                updatePageStatus(
                                    nextPageIdx,
                                    PageTranslationStatus.Running(currentStage, partial),
                                )
                            },
                        )
                        updatePageStatus(nextPageIdx, PageTranslationStatus.Completed(result))
                    } catch (cancel: CancellationException) {
                        val latest = _uiState.value.pageTranslations[nextPageIdx]
                        if (latest is PageTranslationStatus.Running) {
                            updatePageStatus(nextPageIdx, PageTranslationStatus.Idle)
                        }
                        throw cancel
                    } catch (targetLang: AlreadyInTargetLanguageException) {
                        updatePageStatus(nextPageIdx, PageTranslationStatus.Idle)
                        desiredTranslationTargets = emptyList()
                        _uiState.update {
                            it.copy(
                                isTranslationEnabled = false,
                                isPeekingOriginal = false,
                                toastMessage = targetLang.message ?: "이미 한국어 작품이어서 번역을 취소했습니다.",
                            )
                        }
                        break
                    } catch (e: Exception) {
                        updatePageStatus(
                            nextPageIdx,
                            PageTranslationStatus.Failed(e.localizedMessage ?: "번역에 실패했습니다."),
                        )
                        break
                    } finally {
                        if (activeTranslatingPageIdx == nextPageIdx) {
                            activeTranslatingPageIdx = null
                        }
                    }
                }
            } finally {
                activeTranslatingPageIdx = null
            }
        }
    }

    private fun extractPreviousContext(pageIdx: Int): List<String> {
        if (pageIdx <= 0) return emptyList()
        val prevStatus = _uiState.value.pageTranslations[pageIdx - 1]
        return if (prevStatus is PageTranslationStatus.Completed) {
            prevStatus.result.blocks.takeLast(4).map { it.translatedText.take(60) }
        } else {
            emptyList()
        }
    }

    private fun updatePageStatus(pageIdx: Int, status: PageTranslationStatus) {
        _uiState.update { current ->
            val nextMap = LinkedHashMap(current.pageTranslations)
            if (status == PageTranslationStatus.Idle) {
                nextMap.remove(pageIdx)
            } else {
                nextMap[pageIdx] = status
            }
            current.copy(pageTranslations = nextMap)
        }
    }

    private fun persistReadingProgress(
        detail: GalleryDetail,
        pageIndex: Int,
        thumbServerUrl: String,
    ) {
        viewModelScope.launch {
            val gallery = detail.gallery
            val thumbUrl = gallery.originalThumbUrl.takeIf { it.startsWith("file://") }
                ?: gallery.coverThumbnailUrl(thumbServerUrl)
            libraryRepository.recordReadingProgress(
                galleryId = gallery.id,
                title = gallery.title,
                thumbUrl = thumbUrl,
                category = gallery.category,
                fileCount = detail.pages.size.takeIf { it > 0 } ?: gallery.fileCount,
                pageIndex = pageIndex,
            )
        }
    }

    private fun syncCodexModelsForSettings(settings: LocalTranslationSettings) {
        val fetchKey = if (settings.backendMode != TranslationBackendMode.CODEX_GATEWAY) {
            null
        } else {
            when (settings.codexGatewaySource) {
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
                val latest = _uiState.value.translationSettings
                val currentModel = when (gatewaySource) {
                    CodexGatewaySource.OPENROUTER -> latest.openRouterModel
                    CodexGatewaySource.EMBEDDED, CodexGatewaySource.EXTERNAL -> latest.codexModel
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

    override fun onCleared() {
        translationQueueJob?.cancel()
        codexModelsJob?.cancel()
    }

    private companion object {
        val HINT_NAMESPACES = setOf("female", "male", "mixed", "other", "parody", "character", "artist")
    }
}
