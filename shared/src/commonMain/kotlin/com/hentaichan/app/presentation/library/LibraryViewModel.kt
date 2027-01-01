package com.hentaichan.app.presentation.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hentaichan.app.data.importer.ExternalLibraryImporter
import com.hentaichan.app.data.preferences.SettingsRepository
import com.hentaichan.app.data.repository.GalleryRepository
import com.hentaichan.app.data.repository.LibraryRepository
import com.hentaichan.app.data.repository.PendingDeletionCoordinator
import com.hentaichan.app.data.repository.PendingUndoBanner
import com.hentaichan.app.data.translation.LocalModelManager
import com.hentaichan.app.data.translation.TranslatedImageExporter
import com.hentaichan.app.domain.translation.GalleryLanguageGuard
import kotlinx.coroutines.flow.first
import com.hentaichan.app.platform.ExternalImportWorkState
import com.hentaichan.app.platform.PlatformFileRef
import com.hentaichan.app.data.worker.OfflineStorageManager
import com.hentaichan.app.domain.importer.ExternalImportProgress
import com.hentaichan.app.domain.model.BlacklistEntry
import com.hentaichan.app.domain.model.BlacklistType
import com.hentaichan.app.domain.model.BookmarkFolder
import com.hentaichan.app.domain.model.BookmarkItem
import com.hentaichan.app.domain.model.BookmarkType
import com.hentaichan.app.domain.model.DownloadStatus
import com.hentaichan.app.domain.model.OfflineGallerySummary
import com.hentaichan.app.domain.model.ReadingHistoryItem
import com.hentaichan.app.presentation.common.SearchSessionStore
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LibraryTab(val label: String) {
    BOOKMARKS("북마크"),
    HISTORY("기록"),
    DOWNLOADS("다운로드"),
    BLACKLIST("차단"),
}

enum class LibrarySortOrder(val label: String) {
    RECENT("최신순"),
    TITLE("제목순"),
    PAGES("페이지순"),
}

data class LibraryUiState(
    val selectedTab: LibraryTab = LibraryTab.BOOKMARKS,
    val searchQuery: String = "",
    val sortOrder: LibrarySortOrder = LibrarySortOrder.RECENT,
    val folders: List<BookmarkFolder> = emptyList(),
    val selectedFolderId: Long? = null,
    val bookmarks: List<BookmarkItem> = emptyList(),
    val history: List<ReadingHistoryItem> = emptyList(),
    val downloads: List<OfflineGallerySummary> = emptyList(),
    val blacklist: List<BlacklistEntry> = emptyList(),
    val localizedTags: Map<String, String> = emptyMap(),
    val selectedIds: Set<Long> = emptySet(),
    val undoBanner: PendingUndoBanner? = null,
    val importProgress: ExternalImportProgress? = null,
    val isExportingCbz: Boolean = false,
    val isTranslationSetupOpen: Boolean = false,
    val translationSetupErrorMessage: String? = null,
    val pendingPreTranslateGalleryId: Long? = null,
) {
    val isSelectionMode: Boolean
        get() = selectedIds.isNotEmpty()

    val bookmarkCountByFolder: Map<Long, Int>
        get() = bookmarks.groupingBy { it.folderId }.eachCount()

    val lastReadPageByGallery: Map<Long, Int>
        get() = history.associate { it.galleryId to it.lastReadPage }

    val visibleBookmarks: List<BookmarkItem>
        get() {
            val base = if (selectedFolderId == null) {
                bookmarks
            } else {
                bookmarks.filter { it.folderId == selectedFolderId }
            }
            val q = searchQuery.trim().lowercase()
            val filtered = if (q.isEmpty()) {
                base
            } else {
                base.filter {
                    it.title.lowercase().contains(q) ||
                        it.targetKey.lowercase().contains(q) ||
                        (localizedTags[it.targetKey]?.lowercase()?.contains(q) == true)
                }
            }
            return when (sortOrder) {
                LibrarySortOrder.RECENT -> filtered.sortedByDescending { it.createdAtMillis }
                LibrarySortOrder.TITLE -> filtered.sortedBy { it.title.lowercase() }
                LibrarySortOrder.PAGES -> filtered.sortedByDescending { it.fileCount }
            }
        }

    val visibleHistory: List<ReadingHistoryItem>
        get() {
            val q = searchQuery.trim().lowercase()
            val filtered = if (q.isEmpty()) history else history.filter { it.title.lowercase().contains(q) }
            return when (sortOrder) {
                LibrarySortOrder.RECENT -> filtered.sortedByDescending { it.updatedAtMillis }
                LibrarySortOrder.TITLE -> filtered.sortedBy { it.title.lowercase() }
                LibrarySortOrder.PAGES -> filtered.sortedByDescending { it.fileCount }
            }
        }

    val visibleDownloads: List<OfflineGallerySummary>
        get() {
            val q = searchQuery.trim().lowercase()
            val filtered = if (q.isEmpty()) {
                downloads
            } else {
                downloads.filter {
                    it.title.lowercase().contains(q) || (it.uploader?.lowercase()?.contains(q) == true)
                }
            }
            return when (sortOrder) {
                LibrarySortOrder.RECENT -> filtered.sortedByDescending { it.updatedAtMillis }
                LibrarySortOrder.TITLE -> filtered.sortedBy { it.title.lowercase() }
                LibrarySortOrder.PAGES -> filtered.sortedByDescending { it.fileCount }
            }
        }

    val visibleBlacklist: List<BlacklistEntry>
        get() {
            val q = searchQuery.trim().lowercase()
            val filtered = if (q.isEmpty()) {
                blacklist
            } else {
                blacklist.filter {
                    it.value.lowercase().contains(q) ||
                        (localizedTags[it.value]?.lowercase()?.contains(q) == true)
                }
            }
            return when (sortOrder) {
                LibrarySortOrder.RECENT, LibrarySortOrder.PAGES -> filtered.sortedByDescending { it.createdAtMillis }
                LibrarySortOrder.TITLE -> filtered.sortedBy { it.value.lowercase() }
            }
        }

    fun visibleItemIds(): Set<Long> = when (selectedTab) {
        LibraryTab.BOOKMARKS -> visibleBookmarks.mapTo(linkedSetOf()) { it.id }
        LibraryTab.HISTORY -> visibleHistory.mapTo(linkedSetOf()) { it.galleryId }
        LibraryTab.DOWNLOADS -> visibleDownloads.mapTo(linkedSetOf()) { it.galleryId }
        LibraryTab.BLACKLIST -> visibleBlacklist.mapTo(linkedSetOf()) { it.id }
    }

    val isAllVisibleSelected: Boolean
        get() {
            val visible = visibleItemIds()
            return visible.isNotEmpty() && selectedIds.containsAll(visible)
        }

    fun toggleSelection(id: Long): LibraryUiState {
        val next = if (id in selectedIds) selectedIds - id else selectedIds + id
        return copy(selectedIds = next)
    }

    fun toggleSelectAllVisible(): LibraryUiState {
        val visible = visibleItemIds()
        val next = if (visible.isNotEmpty() && selectedIds.containsAll(visible)) {
            emptySet()
        } else {
            visible
        }
        return copy(selectedIds = next)
    }

    fun pruneSelection(): LibraryUiState {
        if (selectedIds.isEmpty()) return this
        val visible = visibleItemIds()
        val pruned = selectedIds.intersect(visible)
        return if (pruned.size == selectedIds.size) this else copy(selectedIds = pruned)
    }
}

sealed interface LibraryIntent {
    data class SelectTab(val tab: LibraryTab) : LibraryIntent
    data class SearchQueryChanged(val query: String) : LibraryIntent
    data class SelectSortOrder(val order: LibrarySortOrder) : LibraryIntent
    data class SelectFolder(val folderId: Long?) : LibraryIntent
    data class CreateFolder(val name: String) : LibraryIntent
    data class RenameFolder(val folderId: Long, val newName: String) : LibraryIntent
    data class DeleteFolder(val folderId: Long) : LibraryIntent
    data class DeleteBookmark(val id: Long) : LibraryIntent
    data class SearchBookmarkTarget(val item: BookmarkItem) : LibraryIntent
    data class DeleteHistory(val galleryId: Long) : LibraryIntent
    data object ClearAllHistory : LibraryIntent
    data class PauseDownload(val galleryId: Long) : LibraryIntent
    data class ResumeDownload(val galleryId: Long) : LibraryIntent
    data class DeleteDownload(val galleryId: Long) : LibraryIntent
    data class PreTranslateDownload(val galleryId: Long) : LibraryIntent
    data object DismissTranslationSetup : LibraryIntent
    data object OnTranslationSetupReady : LibraryIntent
    data class ExportDownloadCbz(val galleryId: Long, val targetRef: PlatformFileRef, val includeTranslations: Boolean) : LibraryIntent
    data class AddBlacklist(val type: BlacklistType, val value: String) : LibraryIntent
    data class RemoveBlacklist(val id: Long) : LibraryIntent

    data class ToggleSelection(val id: Long) : LibraryIntent
    data object ToggleSelectAll : LibraryIntent
    data object ClearSelection : LibraryIntent
    data object DeleteSelected : LibraryIntent
    data class MoveSelectedBookmarksToFolder(val targetFolderId: Long) : LibraryIntent
    data class BookmarkSelectedHistoryToFolder(val targetFolderId: Long) : LibraryIntent
    data object DownloadSelectedBookmarks : LibraryIntent
    data object PauseSelectedDownloads : LibraryIntent
    data object ResumeSelectedDownloads : LibraryIntent
    data object UndoPendingDeletion : LibraryIntent

    data class ImportExternalBookmarks(val ref: PlatformFileRef) : LibraryIntent
    data class ImportExternalFolder(val treeRef: PlatformFileRef) : LibraryIntent
    data class ImportExternalArchives(val refs: List<PlatformFileRef>) : LibraryIntent
}

sealed interface LibraryEffect {
    data object NavigateToExplore : LibraryEffect
    data class ShowMessage(val message: String) : LibraryEffect
}

class LibraryViewModel(
    private val galleryRepository: GalleryRepository,
    private val libraryRepository: LibraryRepository,
    private val settingsRepository: SettingsRepository,
    private val offlineStorageManager: OfflineStorageManager,
    private val translatedImageExporter: TranslatedImageExporter,
    private val pendingDeletionCoordinator: PendingDeletionCoordinator,
    private val searchSessionStore: SearchSessionStore,
    private val externalLibraryImporter: ExternalLibraryImporter,
    private val localModelManager: LocalModelManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<LibraryEffect>()
    val effects: SharedFlow<LibraryEffect> = _effects.asSharedFlow()

    init {
        observeBackgroundImports()
        viewModelScope.launch {
            val restoredTab = settingsRepository.loadLastLibraryTab()?.let { name ->
                LibraryTab.entries.firstOrNull { it.name == name }
            } ?: LibraryTab.BOOKMARKS
            val restoredFolderId = settingsRepository.loadLastLibraryFolderId()
            _uiState.update {
                it.copy(
                    selectedTab = restoredTab,
                    selectedFolderId = restoredFolderId,
                )
            }
            libraryRepository.ensureDefaultFolder()
            combine(
                libraryRepository.observeFolders(),
                libraryRepository.observeAllBookmarks(),
                libraryRepository.observeReadingHistory(),
                libraryRepository.observeOfflineGalleries(),
                libraryRepository.observeBlacklist(),
            ) { folders, bookmarks, history, downloads, blacklist ->
                LibraryDataBundle(folders, bookmarks, history, downloads, blacklist)
            }.combine(
                combine(
                    pendingDeletionCoordinator.pendingBookmarkIds,
                    pendingDeletionCoordinator.pendingDownloadIds,
                    pendingDeletionCoordinator.undoBanner,
                ) { pendingBookmarks, pendingDownloads, undoBanner ->
                    PendingDeletionBundle(pendingBookmarks, pendingDownloads, undoBanner)
                },
            ) { bundle, pending ->
                bundle to pending
            }.collect { (bundle, pending) ->
                val validSelectedFolder = _uiState.value.selectedFolderId?.takeIf { id ->
                    bundle.folders.any { it.id == id }
                }
                if (_uiState.value.selectedFolderId != null && validSelectedFolder == null) {
                    settingsRepository.setLastLibraryFolderId(null)
                }
                val visibleBookmarks = bundle.bookmarks.filterNot { it.id in pending.bookmarkIds }
                val visibleDownloads = bundle.downloads.filterNot { it.galleryId in pending.downloadIds }
                val tagKeys = buildList {
                    bundle.blacklist.filter { it.type == BlacklistType.TAG }.forEach { add(it.value) }
                    visibleBookmarks.filter { it.type == BookmarkType.TAG }.forEach { add(it.targetKey) }
                }
                val localized = if (tagKeys.isEmpty()) {
                    emptyMap()
                } else {
                    galleryRepository.localizeTags(tagKeys)
                }
                _uiState.update { current ->
                    current.copy(
                        folders = bundle.folders,
                        selectedFolderId = validSelectedFolder,
                        bookmarks = visibleBookmarks,
                        history = bundle.history,
                        downloads = visibleDownloads,
                        blacklist = bundle.blacklist,
                        localizedTags = localized,
                        undoBanner = pending.undoBanner,
                    ).pruneSelection()
                }
            }
        }
    }

    private fun observeBackgroundImports() {
        viewModelScope.launch {
            offlineStorageManager.externalImportState.collect { state ->
                when (state) {
                    ExternalImportWorkState.Idle -> Unit
                    is ExternalImportWorkState.Running -> {
                        _uiState.update {
                            it.copy(importProgress = ExternalImportProgress(state.stage, state.done, state.total))
                        }
                    }
                    is ExternalImportWorkState.Succeeded -> {
                        _uiState.update { it.copy(importProgress = null) }
                        if (state.importedCount > 0) {
                            _effects.emit(
                                LibraryEffect.ShowMessage(
                                    "오프라인 만화 ${state.importedCount}작품 (${state.totalPages}페이지)을 가져왔습니다.",
                                ),
                            )
                        }
                        offlineStorageManager.consumeExternalImportTerminalState()
                    }
                    is ExternalImportWorkState.Failed -> {
                        _uiState.update { it.copy(importProgress = null) }
                        _effects.emit(LibraryEffect.ShowMessage(state.message))
                        offlineStorageManager.consumeExternalImportTerminalState()
                    }
                }
            }
        }
    }

    fun onIntent(intent: LibraryIntent) {
        when (intent) {
            is LibraryIntent.SelectTab -> {
                _uiState.update { it.copy(selectedTab = intent.tab, selectedIds = emptySet()) }
                viewModelScope.launch { settingsRepository.setLastLibraryTab(intent.tab.name) }
            }
            is LibraryIntent.SearchQueryChanged -> {
                _uiState.update { it.copy(searchQuery = intent.query).pruneSelection() }
            }
            is LibraryIntent.SelectSortOrder -> {
                _uiState.update { it.copy(sortOrder = intent.order) }
            }
            is LibraryIntent.SelectFolder -> {
                _uiState.update { it.copy(selectedFolderId = intent.folderId, selectedIds = emptySet()) }
                viewModelScope.launch { settingsRepository.setLastLibraryFolderId(intent.folderId) }
            }
            is LibraryIntent.CreateFolder -> viewModelScope.launch {
                val trimmed = intent.name.trim()
                if (trimmed.isNotEmpty()) libraryRepository.createFolder(trimmed)
            }
            is LibraryIntent.RenameFolder -> viewModelScope.launch {
                val trimmed = intent.newName.trim()
                if (trimmed.isNotEmpty()) {
                    libraryRepository.renameFolder(intent.folderId, trimmed)
                    _effects.emit(LibraryEffect.ShowMessage("폴더 이름을 '${trimmed}'(으)로 변경했습니다."))
                }
            }
            is LibraryIntent.DeleteFolder -> viewModelScope.launch {
                libraryRepository.deleteFolder(intent.folderId)
                if (_uiState.value.selectedFolderId == intent.folderId) {
                    settingsRepository.setLastLibraryFolderId(null)
                    _uiState.update { it.copy(selectedFolderId = null, selectedIds = emptySet()) }
                }
                _effects.emit(LibraryEffect.ShowMessage("폴더를 삭제했습니다."))
            }
            is LibraryIntent.DeleteBookmark -> {
                pendingDeletionCoordinator.scheduleBookmarkDeletion(setOf(intent.id))
            }
            is LibraryIntent.SearchBookmarkTarget -> {
                if (intent.item.type == BookmarkType.ARTIST || intent.item.type == BookmarkType.TAG) {
                    searchSessionStore.searchSingleTag(intent.item.targetKey, intent.item.title)
                    viewModelScope.launch { _effects.emit(LibraryEffect.NavigateToExplore) }
                }
            }
            is LibraryIntent.DeleteHistory -> viewModelScope.launch {
                libraryRepository.deleteHistoryItem(intent.galleryId)
            }
            LibraryIntent.ClearAllHistory -> viewModelScope.launch {
                libraryRepository.clearReadingHistory()
                _uiState.update { it.copy(selectedIds = emptySet()) }
                _effects.emit(LibraryEffect.ShowMessage("읽기 기록을 모두 삭제했습니다."))
            }
            is LibraryIntent.PauseDownload -> viewModelScope.launch {
                offlineStorageManager.pauseDownload(intent.galleryId)
            }
            is LibraryIntent.ResumeDownload -> offlineStorageManager.enqueueDownload(intent.galleryId)
            is LibraryIntent.DeleteDownload -> {
                val activeIds = _uiState.value.downloads
                    .filter {
                        it.galleryId == intent.galleryId &&
                            (it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED)
                    }
                    .map { it.galleryId }
                    .toSet()
                pendingDeletionCoordinator.scheduleDownloadDeletion(
                    galleryIds = setOf(intent.galleryId),
                    activeDownloadIds = activeIds,
                )
            }
            is LibraryIntent.PreTranslateDownload -> {
                viewModelScope.launch {
                    val settings = settingsRepository.localTranslationSettings.first()
                    if (!localModelManager.isProfileReady(settings)) {
                        val reason = localModelManager.missingSetupMessage(settings)
                        _uiState.update {
                            it.copy(
                                isTranslationSetupOpen = true,
                                translationSetupErrorMessage = reason,
                                pendingPreTranslateGalleryId = intent.galleryId,
                            )
                        }
                        _effects.emit(LibraryEffect.ShowMessage(reason))
                        return@launch
                    }
                    val detail = runCatching {
                        galleryRepository.getGalleryDetail(intent.galleryId, preferOffline = true)
                    }.getOrNull()
                    if (detail != null && GalleryLanguageGuard.isTargetLanguageGallery(detail.gallery.tags)) {
                        _effects.emit(LibraryEffect.ShowMessage("이미 한국어 작품이어서 사전 번역을 취소했습니다."))
                        return@launch
                    }
                    offlineStorageManager.enqueuePreTranslate(intent.galleryId)
                    _effects.emit(LibraryEffect.ShowMessage("전체 페이지 사전 번역을 백그라운드에서 시작합니다."))
                }
            }
            LibraryIntent.DismissTranslationSetup -> {
                _uiState.update {
                    it.copy(
                        isTranslationSetupOpen = false,
                        translationSetupErrorMessage = null,
                        pendingPreTranslateGalleryId = null,
                    )
                }
            }
            LibraryIntent.OnTranslationSetupReady -> {
                val pendingId = _uiState.value.pendingPreTranslateGalleryId
                _uiState.update {
                    it.copy(
                        isTranslationSetupOpen = false,
                        translationSetupErrorMessage = null,
                        pendingPreTranslateGalleryId = null,
                    )
                }
                if (pendingId != null) {
                    onIntent(LibraryIntent.PreTranslateDownload(pendingId))
                }
            }
            is LibraryIntent.ExportDownloadCbz -> viewModelScope.launch {
                _uiState.update { it.copy(isExportingCbz = true) }
                translatedImageExporter.exportOfflineGalleryAsCbz(
                    galleryId = intent.galleryId,
                    targetRef = intent.targetRef,
                    includeTranslations = intent.includeTranslations,
                ).onSuccess { pages ->
                    _effects.emit(LibraryEffect.ShowMessage("CBZ 파일 내보내기 완료 (${pages}페이지)"))
                }.onFailure { err ->
                    _effects.emit(LibraryEffect.ShowMessage(err.localizedMessage ?: "CBZ 내보내기에 실패했습니다."))
                }
                _uiState.update { it.copy(isExportingCbz = false) }
            }
            is LibraryIntent.AddBlacklist -> viewModelScope.launch {
                libraryRepository.addToBlacklist(intent.type, intent.value)
            }
            is LibraryIntent.RemoveBlacklist -> viewModelScope.launch {
                libraryRepository.removeBlacklistById(intent.id)
            }
            is LibraryIntent.ToggleSelection -> {
                _uiState.update { it.toggleSelection(intent.id) }
            }
            LibraryIntent.ToggleSelectAll -> {
                _uiState.update { it.toggleSelectAllVisible() }
            }
            LibraryIntent.ClearSelection -> {
                _uiState.update { it.copy(selectedIds = emptySet()) }
            }
            LibraryIntent.DeleteSelected -> deleteSelectedItems()
            is LibraryIntent.MoveSelectedBookmarksToFolder -> moveSelectedBookmarks(intent.targetFolderId)
            is LibraryIntent.BookmarkSelectedHistoryToFolder -> bookmarkSelectedHistory(intent.targetFolderId)
            LibraryIntent.DownloadSelectedBookmarks -> downloadSelectedBookmarks()
            LibraryIntent.PauseSelectedDownloads -> pauseSelectedDownloads()
            LibraryIntent.ResumeSelectedDownloads -> resumeSelectedDownloads()
            LibraryIntent.UndoPendingDeletion -> {
                if (pendingDeletionCoordinator.undo()) {
                    viewModelScope.launch { _effects.emit(LibraryEffect.ShowMessage("삭제를 되돌렸습니다.")) }
                }
            }
            is LibraryIntent.ImportExternalBookmarks -> importExternalBookmarks(intent.ref)
            is LibraryIntent.ImportExternalFolder -> offlineStorageManager.enqueueExternalFolderImport(intent.treeRef)
            is LibraryIntent.ImportExternalArchives -> if (intent.refs.isNotEmpty()) offlineStorageManager.enqueueExternalArchivesImport(intent.refs)
        }
    }

    private fun importExternalBookmarks(ref: PlatformFileRef) {
        viewModelScope.launch {
            _uiState.update { it.copy(importProgress = ExternalImportProgress("외부 북마크 분석 중...", 0, 0)) }
            externalLibraryImporter.importBookmarksFromRef(ref)
                .onSuccess { summary ->
                    val skipNote = if (summary.skippedCount > 0) " (건너뜀 ${summary.skippedCount}건)" else ""
                    _effects.emit(
                        LibraryEffect.ShowMessage(
                            "${summary.sourceFormat}에서 북마크 ${summary.importedCount}건을 가져왔습니다.$skipNote",
                        ),
                    )
                }
                .onFailure { e ->
                    _effects.emit(LibraryEffect.ShowMessage(e.localizedMessage ?: "북마크 가져오기에 실패했습니다."))
                }
            _uiState.update { it.copy(importProgress = null) }
        }
    }

    private fun deleteSelectedItems() {
        val state = _uiState.value
        val ids = state.selectedIds
        if (ids.isEmpty()) return
        _uiState.update { it.copy(selectedIds = emptySet()) }
        when (state.selectedTab) {
            LibraryTab.BOOKMARKS -> {
                pendingDeletionCoordinator.scheduleBookmarkDeletion(ids)
            }
            LibraryTab.HISTORY -> viewModelScope.launch {
                libraryRepository.deleteHistoryItems(ids)
                _effects.emit(LibraryEffect.ShowMessage("읽기 기록 ${ids.size}건을 삭제했습니다."))
            }
            LibraryTab.DOWNLOADS -> {
                val activeIds = state.downloads
                    .filter {
                        it.galleryId in ids &&
                            (it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED)
                    }
                    .map { it.galleryId }
                    .toSet()
                pendingDeletionCoordinator.scheduleDownloadDeletion(
                    galleryIds = ids,
                    activeDownloadIds = activeIds,
                )
            }
            LibraryTab.BLACKLIST -> viewModelScope.launch {
                libraryRepository.removeBlacklistByIds(ids)
                _effects.emit(LibraryEffect.ShowMessage("차단 항목 ${ids.size}건을 해제했습니다."))
            }
        }
    }

    private fun moveSelectedBookmarks(targetFolderId: Long) {
        val state = _uiState.value
        val ids = state.selectedIds
        if (ids.isEmpty()) return
        val targetName = state.folders.firstOrNull { it.id == targetFolderId }?.name.orEmpty()
        _uiState.update { it.copy(selectedIds = emptySet()) }
        viewModelScope.launch {
            val moved = libraryRepository.moveBookmarksToFolder(ids, targetFolderId)
            val message = if (moved > 0) {
                if (targetName.isNotBlank()) {
                    "${moved}건을 '${targetName}' 폴더로 이동했습니다."
                } else {
                    "${moved}건을 이동했습니다."
                }
            } else {
                "이미 선택한 폴더에 있는 항목입니다."
            }
            _effects.emit(LibraryEffect.ShowMessage(message))
        }
    }

    private fun bookmarkSelectedHistory(targetFolderId: Long) {
        val state = _uiState.value
        val selected = state.history.filter { it.galleryId in state.selectedIds }
        if (selected.isEmpty()) return
        val targetName = state.folders.firstOrNull { it.id == targetFolderId }?.name.orEmpty()
        _uiState.update { it.copy(selectedIds = emptySet()) }
        viewModelScope.launch {
            val added = libraryRepository.addHistoryItemsToBookmarkFolder(targetFolderId, selected)
            val message = if (targetName.isNotBlank()) {
                "${added}건을 '${targetName}' 폴더에 북마크했습니다."
            } else {
                "${added}건을 북마크에 추가했습니다."
            }
            _effects.emit(LibraryEffect.ShowMessage(message))
        }
    }

    private fun downloadSelectedBookmarks() {
        val state = _uiState.value
        val galleryIds = state.visibleBookmarks
            .filter { it.id in state.selectedIds && it.type == BookmarkType.GALLERY }
            .mapNotNull { it.galleryId }
            .distinct()
        _uiState.update { it.copy(selectedIds = emptySet()) }
        if (galleryIds.isEmpty()) {
            viewModelScope.launch {
                _effects.emit(LibraryEffect.ShowMessage("다운로드할 수 있는 작품 북마크가 없습니다."))
            }
            return
        }
        galleryIds.forEach { offlineStorageManager.enqueueDownload(it) }
        viewModelScope.launch {
            _effects.emit(LibraryEffect.ShowMessage("작품 ${galleryIds.size}건의 다운로드를 시작했습니다."))
        }
    }

    private fun pauseSelectedDownloads() {
        val state = _uiState.value
        val targets = state.downloads
            .filter {
                it.galleryId in state.selectedIds &&
                    (it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED)
            }
            .map { it.galleryId }
        _uiState.update { it.copy(selectedIds = emptySet()) }
        if (targets.isEmpty()) return
        viewModelScope.launch {
            targets.forEach { offlineStorageManager.pauseDownload(it) }
            _effects.emit(LibraryEffect.ShowMessage("다운로드 ${targets.size}건을 일시정지했습니다."))
        }
    }

    private fun resumeSelectedDownloads() {
        val state = _uiState.value
        val targets = state.downloads
            .filter {
                it.galleryId in state.selectedIds &&
                    (it.status == DownloadStatus.PAUSED || it.status == DownloadStatus.FAILED)
            }
            .map { it.galleryId }
        _uiState.update { it.copy(selectedIds = emptySet()) }
        if (targets.isEmpty()) return
        targets.forEach { offlineStorageManager.enqueueDownload(it) }
        viewModelScope.launch {
            _effects.emit(LibraryEffect.ShowMessage("다운로드 ${targets.size}건을 재개했습니다."))
        }
    }

    private data class LibraryDataBundle(
        val folders: List<BookmarkFolder>,
        val bookmarks: List<BookmarkItem>,
        val history: List<ReadingHistoryItem>,
        val downloads: List<OfflineGallerySummary>,
        val blacklist: List<BlacklistEntry>,
    )

    private data class PendingDeletionBundle(
        val bookmarkIds: Set<Long>,
        val downloadIds: Set<Long>,
        val undoBanner: PendingUndoBanner?,
    )

    companion object {
    }
}
