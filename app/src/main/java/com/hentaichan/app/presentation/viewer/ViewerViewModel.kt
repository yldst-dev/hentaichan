package com.hentaichan.app.presentation.viewer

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
import com.hentaichan.app.domain.model.GalleryDetail
import com.hentaichan.app.domain.model.ReadMode
import com.hentaichan.app.domain.model.ReaderSettings
import com.hentaichan.app.domain.model.ServerConfig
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
import com.hentaichan.app.domain.translation.PageTranslationStatus
import com.hentaichan.app.domain.translation.TranslatedBubbleBlock
import com.hentaichan.app.domain.translation.TranslationBackendMode
import com.hentaichan.app.domain.viewer.PageSlot
import com.hentaichan.app.domain.viewer.SpreadLayoutCalculator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ViewerUiState(
    val galleryId: Long = 0L,
    val isLoading: Boolean = true,
    val detail: GalleryDetail? = null,
    val slots: List<PageSlot> = emptyList(),
    val currentPageIndex: Int = 0,
    val readMode: ReadMode = ReadMode.RTL,
    val manualReadModeOverride: ReadMode? = null,
    val readerSettings: ReaderSettings = ReaderSettings(),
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
}

@HiltViewModel
class ViewerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val galleryRepository: GalleryRepository,
    private val libraryRepository: LibraryRepository,
    private val settingsRepository: SettingsRepository,
    private val localModelManager: LocalModelManager,
    private val translationOrchestrator: MangaTranslationOrchestrator,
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
        observeTranslationState()
        loadGallery()
        viewModelScope.launch {
            translationOrchestrator.prewarmIfReady()
        }
    }

    private fun observeReaderSettings() {
        viewModelScope.launch {
            settingsRepository.readerSettings.collect { settings ->
                val prevAutoCrop = _uiState.value.readerSettings.autoCropMargins
                val autoCropChanged = prevAutoCrop != settings.autoCropMargins &&
                    _uiState.value.pageTranslations.isNotEmpty()
                volumeKeyDispatcher.isVolumeNavigationEnabled = settings.volumeKeyNavigation
                _uiState.update { state ->
                    state.copy(
                        readerSettings = settings,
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
                _uiState.update { state ->
                    state.copy(
                        modelInstallStatus = status,
                        isModelSetupSheetOpen = if (status is ModelInstallStatus.Ready) false else state.isModelSetupSheetOpen,
                        isTranslationEnabled = if (wasSetupOpen && status is ModelInstallStatus.Ready) {
                            true
                        } else {
                            state.isTranslationEnabled
                        },
                    )
                }
                if (wasSetupOpen && status is ModelInstallStatus.Ready) {
                    scheduleTranslationForCurrentPage()
                }
            }
        }
    }

    private fun loadGallery() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val settings = settingsRepository.readerSettings.first()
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
                    doublePageEnabled = settings.defaultReadMode == ReadMode.DOUBLE_PAGE,
                )
                val isOffline = detail.pages.firstOrNull()?.image?.url?.startsWith("file://") == true
                val hintCanonicals = detail.gallery.tags
                    .filter { it.namespace in HINT_NAMESPACES }
                    .map { it.canonical }
                galleryTagHintsKorean = runCatching {
                    galleryRepository.localizeTags(hintCanonicals).values.distinct().take(6)
                }.getOrDefault(emptyList())

                _uiState.update {
                    it.copy(
                        isLoading = false,
                        detail = detail,
                        slots = slots,
                        currentPageIndex = clampedPage,
                        readMode = settings.defaultReadMode,
                        readerSettings = settings,
                        isOfflineSource = isOffline,
                        thumbServerUrl = config.thumbServerUrl,
                    )
                }
                persistReadingProgress(detail, clampedPage, config.thumbServerUrl)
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
                val slots = detail?.let {
                    SpreadLayoutCalculator.buildSlots(
                        pages = it.pages,
                        doublePageEnabled = intent.mode == ReadMode.DOUBLE_PAGE,
                    )
                } ?: emptyList()
                activeEffectiveReadMode = intent.mode
                _uiState.update {
                    it.copy(
                        readMode = intent.mode,
                        manualReadModeOverride = intent.mode,
                        slots = slots,
                    )
                }
                viewModelScope.launch {
                    settingsRepository.updateReaderSettings { it.copy(defaultReadMode = intent.mode) }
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
        _uiState.update { it.copy(isTranslationEnabled = true, isPeekingOriginal = false) }
        scheduleTranslationForCurrentPage()
    }

    private fun scheduleTranslationForCurrentPage(forceRefreshCurrent: Boolean = false) {
        val state = _uiState.value
        val detail = state.detail ?: return
        if (!state.isTranslationEnabled || detail.pages.isEmpty()) return

        val currentIdx = state.currentPageIndex
        val autoCrop = state.readerSettings.autoCropMargins
        val readMode = activeEffectiveReadMode
        val prefetchEnabled = state.translationSettings.autoPrefetchNextPages

        val effectiveSlots = SpreadLayoutCalculator.buildSlots(
            pages = detail.pages,
            doublePageEnabled = readMode == ReadMode.DOUBLE_PAGE,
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
            prevStatus.result.blocks.takeLast(2).map { it.translatedText }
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
        val HINT_NAMESPACES = setOf("female", "male", "mixed", "other")
    }
}
