package com.hentaichan.app.presentation.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hentaichan.app.data.preferences.SettingsRepository
import com.hentaichan.app.data.repository.GalleryRepository
import com.hentaichan.app.data.repository.LibraryRepository
import com.hentaichan.app.data.repository.PendingDeletionCoordinator
import com.hentaichan.app.data.repository.PendingDeletionKind
import com.hentaichan.app.data.repository.PendingUndoBanner
import com.hentaichan.app.data.translation.LocalModelManager
import com.hentaichan.app.data.worker.OfflineStorageManager
import com.hentaichan.app.domain.model.BlacklistType
import com.hentaichan.app.domain.model.BookmarkFolder
import com.hentaichan.app.domain.model.BookmarkType
import com.hentaichan.app.domain.model.DownloadStatus
import com.hentaichan.app.domain.model.GalleryDetail
import com.hentaichan.app.domain.model.GalleryTag
import com.hentaichan.app.domain.model.OfflineGallerySummary
import com.hentaichan.app.domain.model.ServerConfig
import com.hentaichan.app.domain.search.TagChipState
import com.hentaichan.app.domain.search.TagFallbackTranslator
import com.hentaichan.app.domain.translation.GalleryLanguageGuard
import com.hentaichan.app.presentation.common.SearchSessionStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DetailUiState(
    val galleryId: Long = 0L,
    val isLoading: Boolean = true,
    val detail: GalleryDetail? = null,
    val localizedTags: Map<String, String> = emptyMap(),
    val thumbServerUrl: String = ServerConfig.DEFAULT_THUMB_SERVER_URL,
    val lastReadPage: Int? = null,
    val bookmarkFolders: List<BookmarkFolder> = emptyList(),
    val bookmarkedFolderIds: Set<Long> = emptySet(),
    val offlineSummary: OfflineGallerySummary? = null,
    val undoBanner: PendingUndoBanner? = null,
    val selectedTagForMenu: GalleryTag? = null,
    val isBookmarkSheetOpen: Boolean = false,
    val isTranslationSetupOpen: Boolean = false,
    val translationSetupErrorMessage: String? = null,
    val isIncognitoMode: Boolean = false,
    val errorMessage: String? = null,
) {
    val isBookmarked: Boolean
        get() = bookmarkedFolderIds.isNotEmpty()
}

sealed interface DetailIntent {
    data object Retry : DetailIntent
    data class OpenTagMenu(val tag: GalleryTag) : DetailIntent
    data object DismissTagMenu : DetailIntent
    data class SearchOnlyTag(val tag: GalleryTag) : DetailIntent
    data class IncludeTagInSearch(val tag: GalleryTag) : DetailIntent
    data class ExcludeTagFromSearch(val tag: GalleryTag) : DetailIntent
    data class BlockTagPermanently(val tag: GalleryTag) : DetailIntent
    data class SearchUploader(val uploader: String) : DetailIntent
    data object OpenBookmarkSheet : DetailIntent
    data object CloseBookmarkSheet : DetailIntent
    data class ToggleFolderBookmark(val folderId: Long) : DetailIntent
    data class CreateFolderAndBookmark(val name: String) : DetailIntent
    data object BookmarkArtist : DetailIntent
    data class BookmarkTargetTag(val tag: GalleryTag) : DetailIntent
    data object StartPreTranslate : DetailIntent
    data object DismissTranslationSetup : DetailIntent
    data object OnTranslationSetupReady : DetailIntent
    data object ToggleDownload : DetailIntent
    data object DeleteDownload : DetailIntent
    data object UndoPendingDeletion : DetailIntent
}

sealed interface DetailEffect {
    data object NavigateToExplore : DetailEffect
    data class ShowMessage(val message: String) : DetailEffect
}

@OptIn(ExperimentalCoroutinesApi::class)
class DetailViewModel(
    savedStateHandle: SavedStateHandle,
    private val galleryRepository: GalleryRepository,
    private val libraryRepository: LibraryRepository,
    private val settingsRepository: SettingsRepository,
    private val offlineStorageManager: OfflineStorageManager,
    private val pendingDeletionCoordinator: PendingDeletionCoordinator,
    private val searchSessionStore: SearchSessionStore,
    private val localModelManager: LocalModelManager,
) : ViewModel() {

    private val initialGalleryId: Long = savedStateHandle.get<Long>("galleryId") ?: 0L
    private val activeGalleryId = MutableStateFlow(initialGalleryId)
    private var loadJob: Job? = null

    private val _uiState = MutableStateFlow(DetailUiState(galleryId = initialGalleryId))
    val uiState: StateFlow<DetailUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<DetailEffect>()
    val effects: SharedFlow<DetailEffect> = _effects.asSharedFlow()

    init {
        observeLocalState()
        viewModelScope.launch {
            settingsRepository.privacySettings.collect { privacy ->
                _uiState.update { it.copy(isIncognitoMode = privacy.incognitoMode) }
            }
        }
        if (initialGalleryId != 0L) {
            loadDetail(initialGalleryId)
        }
    }

    fun selectGallery(targetGalleryId: Long) {
        if (targetGalleryId == 0L) return
        if (activeGalleryId.value == targetGalleryId && _uiState.value.detail?.gallery?.id == targetGalleryId) {
            return
        }
        activeGalleryId.value = targetGalleryId
        _uiState.update {
            val switchingGallery = it.detail?.gallery?.id != targetGalleryId
            it.copy(
                galleryId = targetGalleryId,
                isLoading = if (switchingGallery) true else it.isLoading,
                detail = if (switchingGallery) null else it.detail,
                localizedTags = if (switchingGallery) emptyMap() else it.localizedTags,
                errorMessage = if (switchingGallery) null else it.errorMessage,
                selectedTagForMenu = null,
                isBookmarkSheetOpen = false,
            )
        }
        loadDetail(targetGalleryId)
    }

    private fun observeLocalState() {
        viewModelScope.launch {
            activeGalleryId
                .filter { it != 0L }
                .flatMapLatest { gid ->
                    combine(
                        libraryRepository.observeReadingProgress(gid),
                        libraryRepository.observeFolders(),
                        libraryRepository.observeBookmarkFolderIds(BookmarkType.GALLERY, gid.toString()),
                        libraryRepository.observeOfflineGallery(gid),
                    ) { lastPage, folders, bookmarkedIds, offline ->
                        Tuple4(lastPage, folders, bookmarkedIds, offline)
                    }.combine(
                        combine(
                            pendingDeletionCoordinator.pendingDownloadIds,
                            pendingDeletionCoordinator.undoBanner,
                        ) { pendingDownloads, undoBanner -> pendingDownloads to undoBanner },
                    ) { local, (pendingDownloads, undoBanner) ->
                        Triple(local, gid in pendingDownloads, undoBanner)
                    }
                }
                .collect { (local, isDownloadPendingDelete, undoBanner) ->
                    val (lastPage, folders, bookmarkedIds, offline) = local
                    _uiState.update {
                        it.copy(
                            lastReadPage = lastPage,
                            bookmarkFolders = folders,
                            bookmarkedFolderIds = bookmarkedIds,
                            offlineSummary = if (isDownloadPendingDelete) null else offline,
                            undoBanner = undoBanner?.takeIf { b -> b.kind == PendingDeletionKind.DOWNLOAD },
                        )
                    }
                }
        }
    }

    private fun loadDetail(targetId: Long) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(galleryId = targetId, isLoading = true, errorMessage = null) }
            val config = galleryRepository.getServerConfig()
            runCatching {
                val detail = galleryRepository.getGalleryDetail(targetId)
                val localized = galleryRepository.localizeTags(detail.gallery.tags.map { it.canonical })
                detail to localized
            }.onSuccess { (detail, localized) ->
                if (activeGalleryId.value != targetId) return@onSuccess
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        detail = detail,
                        localizedTags = localized,
                        thumbServerUrl = config.thumbServerUrl,
                    )
                }
            }.onFailure { error ->
                if (activeGalleryId.value != targetId) return@onFailure
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = error.localizedMessage ?: "작품 정보를 불러오지 못했습니다.",
                    )
                }
            }
        }
    }

    fun onIntent(intent: DetailIntent) {
        val currentId = activeGalleryId.value
        when (intent) {
            DetailIntent.Retry -> if (currentId != 0L) loadDetail(currentId)
            is DetailIntent.OpenTagMenu -> _uiState.update { it.copy(selectedTagForMenu = intent.tag) }
            DetailIntent.DismissTagMenu -> _uiState.update { it.copy(selectedTagForMenu = null) }
            is DetailIntent.SearchOnlyTag -> {
                val display = formatTagDisplay(intent.tag)
                searchSessionStore.searchSingleTag(intent.tag.canonical, display)
                _uiState.update { it.copy(selectedTagForMenu = null) }
                viewModelScope.launch { _effects.emit(DetailEffect.NavigateToExplore) }
            }
            is DetailIntent.IncludeTagInSearch -> {
                val display = formatTagDisplay(intent.tag)
                searchSessionStore.addOrUpdateTagChip(intent.tag.canonical, TagChipState.INCLUDE, display)
                _uiState.update { it.copy(selectedTagForMenu = null) }
                viewModelScope.launch {
                    _effects.emit(DetailEffect.ShowMessage("검색에 포함됨: $display"))
                    _effects.emit(DetailEffect.NavigateToExplore)
                }
            }
            is DetailIntent.ExcludeTagFromSearch -> {
                val display = formatTagDisplay(intent.tag)
                searchSessionStore.addOrUpdateTagChip(intent.tag.canonical, TagChipState.EXCLUDE, display)
                _uiState.update { it.copy(selectedTagForMenu = null) }
                viewModelScope.launch {
                    _effects.emit(DetailEffect.ShowMessage("검색에서 제외됨: $display"))
                    _effects.emit(DetailEffect.NavigateToExplore)
                }
            }
            is DetailIntent.BlockTagPermanently -> {
                val display = formatTagDisplay(intent.tag)
                viewModelScope.launch {
                    libraryRepository.addToBlacklist(BlacklistType.TAG, intent.tag.canonical)
                    _uiState.update { it.copy(selectedTagForMenu = null) }
                    _effects.emit(DetailEffect.ShowMessage("영구 차단됨: $display"))
                }
            }
            is DetailIntent.SearchUploader -> {
                val sourceGallery = _uiState.value.detail?.gallery
                searchSessionStore.searchUploader(
                    uploader = intent.uploader,
                    fromGalleryId = sourceGallery?.id ?: currentId.takeIf { it > 0L },
                    fromGalleryTitle = sourceGallery?.title.orEmpty(),
                )
                viewModelScope.launch { _effects.emit(DetailEffect.NavigateToExplore) }
            }
            DetailIntent.OpenBookmarkSheet -> {
                viewModelScope.launch {
                    libraryRepository.ensureDefaultFolder()
                    _uiState.update { it.copy(isBookmarkSheetOpen = true) }
                }
            }
            DetailIntent.CloseBookmarkSheet -> _uiState.update { it.copy(isBookmarkSheetOpen = false) }
            is DetailIntent.ToggleFolderBookmark -> {
                val detail = _uiState.value.detail ?: return
                val thumbUrl = resolveBookmarkThumbUrl(detail)
                viewModelScope.launch {
                    libraryRepository.toggleGalleryBookmark(intent.folderId, detail.gallery, thumbUrl)
                }
            }
            is DetailIntent.CreateFolderAndBookmark -> {
                val detail = _uiState.value.detail ?: return
                val trimmed = intent.name.trim()
                if (trimmed.isEmpty()) return
                val thumbUrl = resolveBookmarkThumbUrl(detail)
                viewModelScope.launch {
                    val folderId = libraryRepository.createFolder(trimmed)
                    libraryRepository.toggleGalleryBookmark(folderId, detail.gallery, thumbUrl)
                }
            }
            DetailIntent.BookmarkArtist -> {
                val detail = _uiState.value.detail ?: return
                val artistTag = detail.gallery.tags.firstOrNull { it.namespace == "artist" } ?: return
                onIntent(DetailIntent.BookmarkTargetTag(artistTag))
            }
            is DetailIntent.BookmarkTargetTag -> {
                val tag = intent.tag
                val type = if (tag.namespace == "artist" || tag.namespace == "group") {
                    BookmarkType.ARTIST
                } else {
                    BookmarkType.TAG
                }
                viewModelScope.launch {
                    val folderId = libraryRepository.ensureDefaultFolder()
                    libraryRepository.addTargetBookmark(
                        folderId = folderId,
                        type = type,
                        targetKey = tag.canonical,
                        title = formatTagDisplay(tag),
                    )
                    _effects.emit(DetailEffect.ShowMessage("북마크 추가됨: ${formatTagDisplay(tag)}"))
                }
            }
            DetailIntent.StartPreTranslate -> {
                if (currentId > 0L) {
                    viewModelScope.launch {
                        val settings = settingsRepository.localTranslationSettings.first()
                        if (!localModelManager.isProfileReady(settings)) {
                            val reason = localModelManager.missingSetupMessage(settings)
                            _uiState.update {
                                it.copy(
                                    isTranslationSetupOpen = true,
                                    translationSetupErrorMessage = reason,
                                )
                            }
                            _effects.emit(DetailEffect.ShowMessage(reason))
                            return@launch
                        }
                        val detail = _uiState.value.detail
                        if (detail != null && GalleryLanguageGuard.isTargetLanguageGallery(detail.gallery.tags)) {
                            _effects.emit(DetailEffect.ShowMessage("이미 한국어 작품이어서 사전 번역을 취소했습니다."))
                            return@launch
                        }
                        offlineStorageManager.enqueuePreTranslate(currentId)
                        _effects.emit(DetailEffect.ShowMessage("전체 페이지 사전 번역을 백그라운드에서 시작합니다."))
                    }
                }
            }
            DetailIntent.DismissTranslationSetup -> {
                _uiState.update {
                    it.copy(
                        isTranslationSetupOpen = false,
                        translationSetupErrorMessage = null,
                    )
                }
            }
            DetailIntent.OnTranslationSetupReady -> {
                _uiState.update {
                    it.copy(
                        isTranslationSetupOpen = false,
                        translationSetupErrorMessage = null,
                    )
                }
                onIntent(DetailIntent.StartPreTranslate)
            }
            DetailIntent.ToggleDownload -> handleDownloadToggle(currentId)
            DetailIntent.DeleteDownload -> {
                if (currentId == 0L) return
                val status = _uiState.value.offlineSummary?.status
                val activeIds = if (status == DownloadStatus.DOWNLOADING || status == DownloadStatus.QUEUED) {
                    setOf(currentId)
                } else {
                    emptySet()
                }
                pendingDeletionCoordinator.scheduleDownloadDeletion(
                    galleryIds = setOf(currentId),
                    activeDownloadIds = activeIds,
                )
            }
            DetailIntent.UndoPendingDeletion -> {
                if (pendingDeletionCoordinator.undo()) {
                    viewModelScope.launch {
                        _effects.emit(DetailEffect.ShowMessage("오프라인 작품 삭제를 되돌렸습니다."))
                    }
                }
            }
        }
    }

    private fun handleDownloadToggle(targetId: Long) {
        if (targetId <= 0L) return
        val currentStatus = _uiState.value.offlineSummary?.status
        viewModelScope.launch {
            when (currentStatus) {
                DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> {
                    offlineStorageManager.pauseDownload(targetId)
                    _effects.emit(DetailEffect.ShowMessage("다운로드를 일시정지했습니다."))
                }
                DownloadStatus.COMPLETED -> {
                    _effects.emit(DetailEffect.ShowMessage("이미 오프라인 저장이 완료된 작품입니다."))
                }
                else -> {
                    offlineStorageManager.enqueueDownload(targetId, _uiState.value.detail?.gallery)
                    _effects.emit(DetailEffect.ShowMessage("오프라인 다운로드를 시작합니다."))
                }
            }
        }
    }

    private fun resolveBookmarkThumbUrl(detail: GalleryDetail): String {
        val gallery = detail.gallery
        return gallery.originalThumbUrl.takeIf { it.startsWith("file://") }
            ?: gallery.coverThumbnailUrl(_uiState.value.thumbServerUrl)
    }

    private fun formatTagDisplay(tag: GalleryTag): String {
        val ko = _uiState.value.localizedTags[tag.canonical]
        return if (!ko.isNullOrBlank()) ko else TagFallbackTranslator.cleanTagText(tag.name)
    }

    private data class Tuple4<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
