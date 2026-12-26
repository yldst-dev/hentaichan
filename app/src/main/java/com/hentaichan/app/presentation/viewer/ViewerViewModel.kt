package com.hentaichan.app.presentation.viewer

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hentaichan.app.data.preferences.SettingsRepository
import com.hentaichan.app.data.repository.GalleryRepository
import com.hentaichan.app.data.repository.LibraryRepository
import com.hentaichan.app.domain.model.GalleryDetail
import com.hentaichan.app.domain.model.ReadMode
import com.hentaichan.app.domain.model.ReaderSettings
import com.hentaichan.app.domain.model.ServerConfig
import com.hentaichan.app.domain.viewer.PageSlot
import com.hentaichan.app.domain.viewer.SpreadLayoutCalculator
import dagger.hilt.android.lifecycle.HiltViewModel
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
    val readerSettings: ReaderSettings = ReaderSettings(),
    val showControls: Boolean = false,
    val isOfflineSource: Boolean = false,
    val thumbServerUrl: String = ServerConfig.DEFAULT_THUMB_SERVER_URL,
    val errorMessage: String? = null,
)

sealed interface ViewerIntent {
    data object Retry : ViewerIntent
    data object ToggleControls : ViewerIntent
    data class PageChanged(val pageIndex: Int) : ViewerIntent
    data class SelectReadMode(val mode: ReadMode) : ViewerIntent
    data object ToggleAutoCrop : ViewerIntent
    data object ToggleInvertTapZones : ViewerIntent
    data object ToggleVolumeKeys : ViewerIntent
}

@HiltViewModel
class ViewerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val galleryRepository: GalleryRepository,
    private val libraryRepository: LibraryRepository,
    private val settingsRepository: SettingsRepository,
    val volumeKeyDispatcher: VolumeKeyDispatcher,
) : ViewModel() {

    private val galleryId: Long = savedStateHandle.get<Long>("galleryId") ?: 0L
    private val initialPageArg: Int = savedStateHandle.get<Int>("startPage") ?: 0

    private val _uiState = MutableStateFlow(
        ViewerUiState(
            galleryId = galleryId,
            currentPageIndex = initialPageArg.coerceAtLeast(0),
        ),
    )
    val uiState: StateFlow<ViewerUiState> = _uiState.asStateFlow()

    init {
        observeReaderSettings()
        loadGallery()
    }

    private fun observeReaderSettings() {
        viewModelScope.launch {
            settingsRepository.readerSettings.collect { settings ->
                volumeKeyDispatcher.isVolumeNavigationEnabled = settings.volumeKeyNavigation
                _uiState.update { it.copy(readerSettings = settings) }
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
                    _uiState.update { it.copy(currentPageIndex = clamped) }
                    persistReadingProgress(detail, clamped, _uiState.value.thumbServerUrl)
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
                _uiState.update { it.copy(readMode = intent.mode, slots = slots) }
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
}
