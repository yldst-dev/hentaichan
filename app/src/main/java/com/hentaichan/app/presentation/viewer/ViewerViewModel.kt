package com.hentaichan.app.presentation.viewer

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hentaichan.app.data.preferences.SettingsRepository
import com.hentaichan.app.data.repository.GalleryRepository
import com.hentaichan.app.data.repository.LibraryRepository
import com.hentaichan.app.data.translation.LocalModelManager
import com.hentaichan.app.data.translation.MangaTranslationOrchestrator
import com.hentaichan.app.domain.model.GalleryDetail
import com.hentaichan.app.domain.model.ReadMode
import com.hentaichan.app.domain.model.ReaderSettings
import com.hentaichan.app.domain.model.ServerConfig
import com.hentaichan.app.domain.translation.DeviceAcceleratorInfo
import com.hentaichan.app.domain.translation.HardwareAccelerationMode
import com.hentaichan.app.domain.translation.LocalModelProfile
import com.hentaichan.app.domain.translation.LocalTranslationCatalog
import com.hentaichan.app.domain.translation.LocalTranslationSettings
import com.hentaichan.app.domain.translation.ModelInstallStatus
import com.hentaichan.app.domain.translation.PageTranslationStatus
import com.hentaichan.app.domain.translation.TranslatedBubbleBlock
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
)

sealed interface ViewerIntent {
    data object Retry : ViewerIntent
    data object ToggleControls : ViewerIntent
    data class PageChanged(val pageIndex: Int) : ViewerIntent
    data class SelectReadMode(val mode: ReadMode) : ViewerIntent
    data object ToggleAutoCrop : ViewerIntent
    data object ToggleInvertTapZones : ViewerIntent
    data object ToggleVolumeKeys : ViewerIntent
    data object ToggleTranslation : ViewerIntent
    data object RetranslateCurrentPage : ViewerIntent
    data class SetPeekingOriginal(val peeking: Boolean) : ViewerIntent
    data object DismissModelSetupSheet : ViewerIntent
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
                volumeKeyDispatcher.isVolumeNavigationEnabled = settings.volumeKeyNavigation
                _uiState.update { it.copy(readerSettings = settings) }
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
                if (changed && _uiState.value.isTranslationEnabled) {
                    scheduleTranslationForCurrentPage()
                }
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

        translationQueueJob?.cancel()
        val currentIdx = state.currentPageIndex
        val autoCrop = state.readerSettings.autoCropMargins
        val readMode = state.readMode
        val prefetchEnabled = state.translationSettings.autoPrefetchNextPages

        val targetIndices = buildList {
            add(currentIdx)
            if (readMode == ReadMode.DOUBLE_PAGE && currentIdx + 1 <= detail.pages.lastIndex) {
                add(currentIdx + 1)
            }
            if (prefetchEnabled) {
                for (offset in 1..2) {
                    val next = currentIdx + offset
                    if (next <= detail.pages.lastIndex && next !in this) {
                        add(next)
                    }
                }
            }
        }

        translationQueueJob = viewModelScope.launch {
            for ((orderIdx, pageIdx) in targetIndices.withIndex()) {
                val force = forceRefreshCurrent && orderIdx == 0
                val existing = _uiState.value.pageTranslations[pageIdx]
                if (!force && existing is PageTranslationStatus.Completed) continue

                val page = detail.pages.getOrNull(pageIdx) ?: continue
                var latestPartial: List<TranslatedBubbleBlock> = emptyList()
                updatePageStatus(pageIdx, PageTranslationStatus.Running("준비 중"))

                val prevLines = extractPreviousContext(pageIdx)
                try {
                    val result = translationOrchestrator.translatePage(
                        galleryId = detail.gallery.id,
                        page = page,
                        readMode = readMode,
                        autoCrop = autoCrop,
                        tagHintsKorean = galleryTagHintsKorean,
                        previousPageLines = prevLines,
                        forceRefresh = force,
                        onStageChanged = { stage ->
                            updatePageStatus(
                                pageIdx,
                                PageTranslationStatus.Running(stage, latestPartial),
                            )
                        },
                        onPartialBlocks = { partial ->
                            latestPartial = partial
                            val currentStage = (_uiState.value.pageTranslations[pageIdx] as? PageTranslationStatus.Running)
                                ?.stageLabel ?: "가속 번역 중"
                            updatePageStatus(
                                pageIdx,
                                PageTranslationStatus.Running(currentStage, partial),
                            )
                        },
                    )
                    updatePageStatus(pageIdx, PageTranslationStatus.Completed(result))
                } catch (cancel: CancellationException) {
                    val latest = _uiState.value.pageTranslations[pageIdx]
                    if (latest is PageTranslationStatus.Running) {
                        updatePageStatus(pageIdx, PageTranslationStatus.Idle)
                    }
                    throw cancel
                } catch (e: Exception) {
                    updatePageStatus(
                        pageIdx,
                        PageTranslationStatus.Failed(e.localizedMessage ?: "번역에 실패했습니다."),
                    )
                }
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

    override fun onCleared() {
        translationQueueJob?.cancel()
        super.onCleared()
    }

    private companion object {
        val HINT_NAMESPACES = setOf("female", "male", "mixed", "other")
    }
}
