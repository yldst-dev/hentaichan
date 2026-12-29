package com.hentaichan.app.presentation.explore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.hentaichan.app.data.preferences.SettingsRepository
import com.hentaichan.app.data.repository.GalleryRepository
import com.hentaichan.app.data.repository.LibraryRepository
import com.hentaichan.app.domain.model.AppThemeMode
import com.hentaichan.app.domain.model.BlacklistType
import com.hentaichan.app.domain.model.BookmarkType
import com.hentaichan.app.domain.model.DownloadStatus
import com.hentaichan.app.domain.model.ExploreViewMode
import com.hentaichan.app.domain.model.Gallery
import com.hentaichan.app.domain.model.GalleryCategory
import com.hentaichan.app.domain.model.LanguageTagPreset
import com.hentaichan.app.domain.model.MasterFilterPreset
import com.hentaichan.app.domain.model.SavedSearchPreset
import com.hentaichan.app.domain.model.SearchSort
import com.hentaichan.app.domain.model.ServerConfig
import com.hentaichan.app.domain.model.TagSuggestion
import com.hentaichan.app.domain.search.SearchQueryBuilder
import com.hentaichan.app.domain.search.TagChipState
import com.hentaichan.app.presentation.common.ExploreQueryState
import com.hentaichan.app.presentation.common.SearchReturnContext
import com.hentaichan.app.presentation.common.SearchSessionStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExploreUiState(
    val queryState: ExploreQueryState = ExploreQueryState(),
    val returnContext: SearchReturnContext? = null,
    val enabledMasterFilters: Set<MasterFilterPreset> = emptySet(),
    val searchInput: String = "",
    val suggestions: List<TagSuggestion> = emptyList(),
    val isSuggestionsVisible: Boolean = false,
    val isFilterSheetVisible: Boolean = false,
    val totalSearchCount: Long? = null,
    val isCountLoading: Boolean = false,
    val thumbServerUrl: String = ServerConfig.DEFAULT_THUMB_SERVER_URL,
    val overflowExcludeCount: Int = 0,
    val recentSearches: List<String> = emptyList(),
    val savedPresets: List<SavedSearchPreset> = emptyList(),
    val localizedTagLabels: Map<String, String> = emptyMap(),
    val bookmarkedGalleryIds: Set<Long> = emptySet(),
    val offlineGalleryIds: Set<Long> = emptySet(),
    val readGalleryIds: Set<Long> = emptySet(),
    val isIncognitoMode: Boolean = false,
    val exploreViewMode: ExploreViewMode = ExploreViewMode.GRID,
    val exploreThumbScale: Float = 0.5f,
    val appThemeMode: AppThemeMode = AppThemeMode.SYSTEM,
)

sealed interface ExploreIntent {
    data class SearchInputChanged(val text: String) : ExploreIntent
    data object SubmitSearchInput : ExploreIntent
    data class SelectSuggestion(val suggestion: TagSuggestion, val state: TagChipState) : ExploreIntent
    data class ToggleTagChip(val canonical: String) : ExploreIntent
    data class RemoveTagChip(val canonical: String) : ExploreIntent
    data class SelectLanguagePreset(val preset: LanguageTagPreset?) : ExploreIntent
    data class ToggleMasterFilter(val preset: MasterFilterPreset) : ExploreIntent
    data class SetAllMasterFilters(val enabled: Boolean) : ExploreIntent
    data object ReturnToSourceGallery : ExploreIntent
    data object DismissSuggestions : ExploreIntent
    data object OpenFilterSheet : ExploreIntent
    data object CloseFilterSheet : ExploreIntent
    data class ApplyFilters(
        val categories: Set<GalleryCategory>,
        val sort: SearchSort,
        val uploader: String?,
        val minViews: Long?,
        val maxViews: Long?,
        val minRating: Int?,
        val maxRating: Int?,
        val minPages: Int?,
        val maxPages: Int?,
        val startDateEpochSeconds: Long? = null,
        val endDateEpochSeconds: Long? = null,
    ) : ExploreIntent
    data object ResetFilters : ExploreIntent
    data class ApplyRecentSearch(val query: String) : ExploreIntent
    data class RemoveRecentSearch(val query: String) : ExploreIntent
    data object ClearRecentSearches : ExploreIntent
    data class SaveSearchPreset(val name: String) : ExploreIntent
    data class ApplySearchPreset(val preset: SavedSearchPreset) : ExploreIntent
    data class DeleteSearchPreset(val id: String) : ExploreIntent
    data class SelectViewMode(val mode: ExploreViewMode) : ExploreIntent
    data class SetThumbScale(val scale: Float) : ExploreIntent
    data class ToggleDarkLightTheme(val currentlyDark: Boolean) : ExploreIntent
    data object Refresh : ExploreIntent
}

sealed interface ExploreEffect {
    data class ShowMessage(val message: String) : ExploreEffect
    data class NavigateBackToGallery(val galleryId: Long) : ExploreEffect
    data class OpenGalleryById(val galleryId: Long) : ExploreEffect
}

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class ExploreViewModel(
    private val galleryRepository: GalleryRepository,
    private val libraryRepository: LibraryRepository,
    private val settingsRepository: SettingsRepository,
    private val searchSessionStore: SearchSessionStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExploreUiState())
    val uiState: StateFlow<ExploreUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<ExploreEffect>()
    val effects: SharedFlow<ExploreEffect> = _effects.asSharedFlow()

    private val autocompleteQuery = MutableStateFlow("")

    val galleriesFlow: Flow<PagingData<Gallery>> = combine(
        searchSessionStore.isRestored,
        searchSessionStore.queryState,
        libraryRepository.observeBlacklist(),
        settingsRepository.enabledMasterFilters,
    ) { restored, queryState, blacklist, masterFilters ->
        if (!restored) {
            null
        } else {
            val blockedTags = blacklist
                .filter { it.type == BlacklistType.TAG }
                .map { it.value }
                .toSet() + MasterFilterPreset.collectBlockedTags(masterFilters)
            val blockedUploaders = blacklist
                .filter { it.type == BlacklistType.UPLOADER }
                .map { it.value }
                .toSet()
            Triple(queryState, blockedTags, blockedUploaders)
        }
    }.filterNotNull().flatMapLatest { (queryState, blockedTags, blockedUploaders) ->
        val plan = SearchQueryBuilder.build(
            tagChips = queryState.tagChips,
            freeText = queryState.freeText,
            globalBlockedTags = blockedTags,
            globalBlockedUploaders = blockedUploaders,
        )
        _uiState.update {
            it.copy(
                queryState = queryState,
                overflowExcludeCount = plan.overflowedExcludeTags.size,
            )
        }
        galleryRepository.searchPager(
            baseParams = queryState.toBaseSearchParams(),
            tagChips = queryState.tagChips,
            freeText = queryState.freeText,
            globalBlockedTags = blockedTags,
            globalBlockedUploaders = blockedUploaders,
        )
    }.cachedIn(viewModelScope)

    init {
        viewModelScope.launch {
            searchSessionStore.queryState.collect { queryState ->
                _uiState.update { it.copy(queryState = queryState) }
                val canonicals = queryState.tagChips.map { it.canonical }
                val localized = if (canonicals.isEmpty()) {
                    emptyMap()
                } else {
                    galleryRepository.localizeTags(canonicals)
                }
                _uiState.update { it.copy(localizedTagLabels = localized) }
            }
        }
        viewModelScope.launch {
            searchSessionStore.returnContext.collect { returnCtx ->
                _uiState.update { it.copy(returnContext = returnCtx) }
            }
        }
        viewModelScope.launch {
            settingsRepository.enabledMasterFilters.collect { presets ->
                _uiState.update { it.copy(enabledMasterFilters = presets) }
            }
        }
        viewModelScope.launch {
            settingsRepository.savedSearchPresets.collect { presets ->
                _uiState.update { it.copy(savedPresets = presets) }
            }
        }
        viewModelScope.launch {
            settingsRepository.privacySettings.collect { privacy ->
                _uiState.update { it.copy(isIncognitoMode = privacy.incognitoMode) }
            }
        }
        viewModelScope.launch {
            settingsRepository.readerSettings.collect { reader ->
                _uiState.update {
                    it.copy(
                        exploreViewMode = reader.exploreViewMode,
                        exploreThumbScale = reader.exploreThumbScale,
                        appThemeMode = reader.appThemeMode,
                    )
                }
            }
        }
        viewModelScope.launch {
            combine(
                libraryRepository.observeAllBookmarks(),
                libraryRepository.observeOfflineGalleries(),
                libraryRepository.observeReadingHistory(),
            ) { bookmarks, offline, history ->
                Triple(
                    bookmarks.filter { it.type == BookmarkType.GALLERY }.mapNotNull { it.galleryId }.toSet(),
                    offline.filter { it.status == DownloadStatus.COMPLETED }.map { it.galleryId }.toSet(),
                    history.map { it.galleryId }.toSet(),
                )
            }.collect { (bookmarkedIds, offlineIds, readIds) ->
                _uiState.update {
                    it.copy(
                        bookmarkedGalleryIds = bookmarkedIds,
                        offlineGalleryIds = offlineIds,
                        readGalleryIds = readIds,
                    )
                }
            }
        }
        viewModelScope.launch {
            val config = galleryRepository.getServerConfig()
            _uiState.update { it.copy(thumbServerUrl = config.thumbServerUrl) }
        }
        viewModelScope.launch {
            libraryRepository.observeSearchHistory().collect { history ->
                _uiState.update { it.copy(recentSearches = history) }
            }
        }
        viewModelScope.launch {
            autocompleteQuery
                .debounce(500L)
                .distinctUntilChanged()
                .collect { query ->
                    if (query.isBlank()) {
                        _uiState.update { it.copy(suggestions = emptyList()) }
                    } else {
                        val suggestions = galleryRepository.autocompleteTags(query)
                        _uiState.update { it.copy(suggestions = suggestions) }
                    }
                }
        }
    }

    fun onIntent(intent: ExploreIntent) {
        when (intent) {
            is ExploreIntent.SearchInputChanged -> {
                _uiState.update {
                    it.copy(
                        searchInput = intent.text,
                        isSuggestionsVisible = intent.text.isNotBlank(),
                    )
                }
                autocompleteQuery.value = intent.text
            }
            ExploreIntent.SubmitSearchInput -> submitRawInput()
            is ExploreIntent.SelectSuggestion -> {
                searchSessionStore.addOrUpdateTagChip(
                    canonical = intent.suggestion.canonical,
                    state = intent.state,
                    displayLabel = intent.suggestion.displayLabel,
                )
                _uiState.update {
                    it.copy(searchInput = "", suggestions = emptyList(), isSuggestionsVisible = false)
                }
                autocompleteQuery.value = ""
                viewModelScope.launch {
                    libraryRepository.recordSearchQuery(intent.suggestion.canonical)
                }
            }
            is ExploreIntent.ToggleTagChip -> searchSessionStore.toggleTagChip(intent.canonical)
            is ExploreIntent.RemoveTagChip -> searchSessionStore.removeTagChip(intent.canonical)
            is ExploreIntent.SelectLanguagePreset -> searchSessionStore.selectLanguagePreset(intent.preset)
            is ExploreIntent.ToggleMasterFilter -> viewModelScope.launch {
                settingsRepository.toggleMasterFilter(intent.preset)
            }
            is ExploreIntent.SetAllMasterFilters -> viewModelScope.launch {
                settingsRepository.setAllMasterFilters(intent.enabled)
            }
            ExploreIntent.ReturnToSourceGallery -> {
                val context = searchSessionStore.popReturnContext() ?: return
                viewModelScope.launch {
                    _effects.emit(ExploreEffect.NavigateBackToGallery(context.fromGalleryId))
                }
            }
            ExploreIntent.DismissSuggestions -> _uiState.update { it.copy(isSuggestionsVisible = false) }
            ExploreIntent.OpenFilterSheet -> {
                _uiState.update { it.copy(isFilterSheetVisible = true) }
                loadTotalCount()
            }
            ExploreIntent.CloseFilterSheet -> _uiState.update { it.copy(isFilterSheetVisible = false) }
            is ExploreIntent.ApplyFilters -> {
                searchSessionStore.updateFilters { current ->
                    current.copy(
                        categories = intent.categories.ifEmpty { GalleryCategory.DEFAULT_SELECTED },
                        sort = intent.sort,
                        uploader = intent.uploader?.trim()?.takeIf { it.isNotEmpty() },
                        minViews = intent.minViews,
                        maxViews = intent.maxViews,
                        minRating = intent.minRating,
                        maxRating = intent.maxRating,
                        minPages = intent.minPages,
                        maxPages = intent.maxPages,
                        startDateEpochSeconds = intent.startDateEpochSeconds,
                        endDateEpochSeconds = intent.endDateEpochSeconds,
                    )
                }
                _uiState.update { it.copy(isFilterSheetVisible = false) }
            }
            ExploreIntent.ResetFilters -> {
                searchSessionStore.resetFilters()
                _uiState.update { it.copy(isFilterSheetVisible = false, totalSearchCount = null) }
            }
            is ExploreIntent.ApplyRecentSearch -> {
                _uiState.update { it.copy(searchInput = intent.query, isSuggestionsVisible = false) }
                submitRawInput()
            }
            is ExploreIntent.RemoveRecentSearch -> viewModelScope.launch {
                libraryRepository.deleteSearchHistoryQuery(intent.query)
            }
            ExploreIntent.ClearRecentSearches -> viewModelScope.launch {
                libraryRepository.clearSearchHistory()
            }
            is ExploreIntent.SaveSearchPreset -> viewModelScope.launch {
                val saved = searchSessionStore.queryState.value.toSavedExploreQuery()
                val preset = settingsRepository.saveSearchPreset(intent.name, saved)
                _effects.emit(ExploreEffect.ShowMessage("검색 프리셋 '${preset.name}'을 저장했습니다."))
            }
            is ExploreIntent.ApplySearchPreset -> {
                searchSessionStore.applySavedQuery(intent.preset.query)
                _uiState.update { it.copy(isSuggestionsVisible = false) }
            }
            is ExploreIntent.DeleteSearchPreset -> viewModelScope.launch {
                settingsRepository.deleteSearchPreset(intent.id)
            }
            is ExploreIntent.SelectViewMode -> viewModelScope.launch {
                settingsRepository.updateReaderSettings { it.copy(exploreViewMode = intent.mode) }
            }
            is ExploreIntent.SetThumbScale -> {
                val clamped = intent.scale.coerceIn(0f, 1f)
                _uiState.update { it.copy(exploreThumbScale = clamped) }
                viewModelScope.launch {
                    settingsRepository.updateReaderSettings { it.copy(exploreThumbScale = clamped) }
                }
            }
            is ExploreIntent.ToggleDarkLightTheme -> viewModelScope.launch {
                val target = if (intent.currentlyDark) AppThemeMode.LIGHT else AppThemeMode.DARK
                settingsRepository.updateReaderSettings { it.copy(appThemeMode = target) }
            }
            ExploreIntent.Refresh -> searchSessionStore.forceRefresh()
        }
    }

    private fun submitRawInput() {
        val raw = _uiState.value.searchInput.trim()
        if (raw.isEmpty()) {
            searchSessionStore.setFreeText("")
            _uiState.update { it.copy(isSuggestionsVisible = false) }
            return
        }
        val directId = parseDirectGalleryId(raw)
        if (directId != null) {
            _uiState.update {
                it.copy(searchInput = "", suggestions = emptyList(), isSuggestionsVisible = false)
            }
            autocompleteQuery.value = ""
            viewModelScope.launch {
                _effects.emit(ExploreEffect.OpenGalleryById(directId))
            }
            return
        }
        val tokens = raw.split(Regex("\\s+")).filter { it.isNotBlank() }
        val freeWords = mutableListOf<String>()
        for (token in tokens) {
            val isExcluded = token.startsWith("-")
            val body = token.removePrefix("-").removePrefix("+")
            if (':' in body && !body.startsWith(':') && !body.endsWith(':')) {
                searchSessionStore.addOrUpdateTagChip(
                    canonical = body,
                    state = if (isExcluded) TagChipState.EXCLUDE else TagChipState.INCLUDE,
                    displayLabel = body,
                )
            } else {
                freeWords.add(token)
            }
        }
        if (freeWords.isNotEmpty()) {
            searchSessionStore.setFreeText(freeWords.joinToString(" "))
        }
        _uiState.update {
            it.copy(searchInput = "", suggestions = emptyList(), isSuggestionsVisible = false)
        }
        autocompleteQuery.value = ""
        viewModelScope.launch {
            libraryRepository.recordSearchQuery(raw)
        }
    }

    private fun loadTotalCount() {
        viewModelScope.launch {
            _uiState.update { it.copy(isCountLoading = true) }
            val queryState = searchSessionStore.queryState.value
            val blacklist = libraryRepository.observeBlacklist().first()
            val masterFilters = settingsRepository.enabledMasterFilters.first()
            val blockedTags = blacklist
                .filter { it.type == BlacklistType.TAG }
                .map { it.value }
                .toSet() + MasterFilterPreset.collectBlockedTags(masterFilters)
            val blockedUploaders = blacklist
                .filter { it.type == BlacklistType.UPLOADER }
                .map { it.value }
                .toSet()
            val plan = SearchQueryBuilder.build(
                tagChips = queryState.tagChips,
                freeText = queryState.freeText,
                globalBlockedTags = blockedTags,
                globalBlockedUploaders = blockedUploaders,
            )
            val count = runCatching {
                galleryRepository.searchCount(queryState.toBaseSearchParams(), plan)
            }.getOrNull()
            _uiState.update { it.copy(totalSearchCount = count, isCountLoading = false) }
        }
    }

    companion object {
        private val DIRECT_HASH_ID_REGEX = Regex("""^#(\d{4,10})$""")
        private val DIRECT_NUMERIC_REGEX = Regex("""^(\d{5,10})$""")
        private val DIRECT_URL_ID_REGEX = Regex("""/(?:articles|reader|galleries|g|r)/(\d{4,10})""")

        internal fun parseDirectGalleryId(input: String): Long? {
            val trimmed = input.trim()
            DIRECT_HASH_ID_REGEX.matchEntire(trimmed)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let { return it }
            DIRECT_NUMERIC_REGEX.matchEntire(trimmed)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let { return it }
            if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
                return DIRECT_URL_ID_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.toLongOrNull()
            }
            return null
        }
    }
}
