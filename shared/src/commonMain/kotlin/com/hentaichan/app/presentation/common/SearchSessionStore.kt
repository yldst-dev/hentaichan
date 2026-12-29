package com.hentaichan.app.presentation.common

import com.hentaichan.app.data.preferences.SettingsRepository
import com.hentaichan.app.domain.model.GalleryCategory
import com.hentaichan.app.domain.model.LanguageTagPreset
import com.hentaichan.app.domain.model.SavedExploreQuery
import com.hentaichan.app.domain.model.SavedTagChip
import com.hentaichan.app.domain.model.SearchParams
import com.hentaichan.app.domain.model.SearchSort
import com.hentaichan.app.domain.search.TagChipState
import com.hentaichan.app.domain.search.TagFilterChip
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class ExploreQueryState(
    val categories: Set<GalleryCategory> = GalleryCategory.DEFAULT_SELECTED,
    val tagChips: List<TagFilterChip> = emptyList(),
    val freeText: String = "",
    val uploader: String? = null,
    val minViews: Long? = null,
    val maxViews: Long? = null,
    val minRating: Int? = null,
    val maxRating: Int? = null,
    val minPages: Int? = null,
    val maxPages: Int? = null,
    val startDateEpochSeconds: Long? = null,
    val endDateEpochSeconds: Long? = null,
    val sort: SearchSort = SearchSort.ID_DESC,
    val revision: Long = 0L,
) {
    fun toBaseSearchParams(): SearchParams = SearchParams(
        categories = categories,
        uploader = uploader,
        minViews = minViews,
        maxViews = maxViews,
        minRating = minRating,
        maxRating = maxRating,
        minPages = minPages,
        maxPages = maxPages,
        startDateEpochSeconds = startDateEpochSeconds,
        endDateEpochSeconds = endDateEpochSeconds,
        sort = if (sort == SearchSort.ID_DESC) null else sort,
    )

    val activeLanguagePresets: Set<LanguageTagPreset>
        get() = tagChips
            .filter { it.state == TagChipState.INCLUDE }
            .mapNotNull { LanguageTagPreset.fromCanonical(it.canonical) }
            .toSet()

    val hasActiveAdvancedFilters: Boolean
        get() = categories != GalleryCategory.DEFAULT_SELECTED ||
            !uploader.isNullOrBlank() ||
            minViews != null ||
            maxViews != null ||
            minRating != null ||
            maxRating != null ||
            minPages != null ||
            maxPages != null ||
            startDateEpochSeconds != null ||
            endDateEpochSeconds != null ||
            sort != SearchSort.ID_DESC

    fun withLanguagePreset(preset: LanguageTagPreset?): ExploreQueryState {
        val nextChips = when {
            preset == null -> {
                tagChips.filterNot { chip ->
                    chip.state == TagChipState.INCLUDE &&
                        chip.canonical.lowercase() in LanguageTagPreset.allCanonicals
                }
            }
            preset.isModifier -> {
                val alreadyIncluded = tagChips.any {
                    it.canonical.equals(preset.canonical, ignoreCase = true) &&
                        it.state == TagChipState.INCLUDE
                }
                val withoutSame = tagChips.filterNot {
                    it.canonical.equals(preset.canonical, ignoreCase = true)
                }
                if (alreadyIncluded) {
                    withoutSame
                } else {
                    withoutSame + TagFilterChip(preset.canonical, TagChipState.INCLUDE, preset.label)
                }
            }
            else -> {
                val alreadyIncluded = tagChips.any {
                    it.canonical.equals(preset.canonical, ignoreCase = true) &&
                        it.state == TagChipState.INCLUDE
                }
                val withoutOtherPrimaries = tagChips.filterNot { chip ->
                    (chip.state == TagChipState.INCLUDE &&
                        chip.canonical.lowercase() in LanguageTagPreset.primaryCanonicals) ||
                        chip.canonical.equals(preset.canonical, ignoreCase = true)
                }
                if (alreadyIncluded) {
                    withoutOtherPrimaries
                } else {
                    withoutOtherPrimaries + TagFilterChip(preset.canonical, TagChipState.INCLUDE, preset.label)
                }
            }
        }
        return copy(tagChips = nextChips, revision = revision + 1L)
    }

    fun toSavedExploreQuery(): SavedExploreQuery = SavedExploreQuery(
        categoryIds = categories.map { it.id }.sorted(),
        tagChips = tagChips.map { chip ->
            SavedTagChip(
                canonical = chip.canonical,
                state = chip.state.name,
                displayLabel = chip.displayLabel,
            )
        },
        freeText = freeText,
        uploader = uploader,
        minViews = minViews,
        maxViews = maxViews,
        minRating = minRating,
        maxRating = maxRating,
        minPages = minPages,
        maxPages = maxPages,
        startDateEpochSeconds = startDateEpochSeconds,
        endDateEpochSeconds = endDateEpochSeconds,
        sortName = sort.name,
    )
}

fun SavedExploreQuery.toExploreQueryState(): ExploreQueryState {
    val restoredCategories = categoryIds
        .mapNotNull { id -> GalleryCategory.entries.firstOrNull { it.id == id } }
        .toSet()
        .ifEmpty { GalleryCategory.DEFAULT_SELECTED }
    val restoredChips = tagChips.mapNotNull { chip ->
        val cleaned = chip.canonical.trim().lowercase()
        if (cleaned.isEmpty()) {
            null
        } else {
            val state = TagChipState.entries.firstOrNull { it.name == chip.state } ?: TagChipState.INCLUDE
            val fallbackLabel = LanguageTagPreset.fromCanonical(cleaned)?.label ?: cleaned
            TagFilterChip(
                canonical = cleaned,
                state = state,
                displayLabel = chip.displayLabel.ifBlank { fallbackLabel },
            )
        }
    }.distinctBy { it.canonical }
    val restoredSort = SearchSort.entries.firstOrNull { it.name == sortName } ?: SearchSort.ID_DESC

    return ExploreQueryState(
        categories = restoredCategories,
        tagChips = restoredChips,
        freeText = freeText.trim(),
        uploader = uploader?.trim()?.takeIf { it.isNotEmpty() },
        minViews = minViews?.takeIf { it >= 0L },
        maxViews = maxViews?.takeIf { it >= 0L },
        minRating = minRating?.coerceIn(0, SearchParams.MAX_RATING),
        maxRating = maxRating?.coerceIn(0, SearchParams.MAX_RATING),
        minPages = minPages?.coerceIn(1, SearchParams.MAX_PAGES),
        maxPages = maxPages?.coerceIn(1, SearchParams.MAX_PAGES),
        startDateEpochSeconds = startDateEpochSeconds,
        endDateEpochSeconds = endDateEpochSeconds,
        sort = restoredSort,
    )
}

data class SearchReturnContext(
    val fromGalleryId: Long,
    val fromGalleryTitle: String,
    val uploader: String,
    val previousQuery: ExploreQueryState,
)

class SearchSessionStore(
    private val settingsRepository: SettingsRepository,
) {
    private val storeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val restoreMutex = Mutex()

    @Volatile
    private var hasLocalMutation = false

    private var lastPersisted: SavedExploreQuery? = null

    private val _queryState = MutableStateFlow(ExploreQueryState())
    val queryState: StateFlow<ExploreQueryState> = _queryState.asStateFlow()

    private val _returnContext = MutableStateFlow<SearchReturnContext?>(null)
    val returnContext: StateFlow<SearchReturnContext?> = _returnContext.asStateFlow()

    private val _isRestored = MutableStateFlow(false)
    val isRestored: StateFlow<Boolean> = _isRestored.asStateFlow()

    init {
        storeScope.launch {
            restoreFromPersistence()
            _queryState.collect { state ->
                val snapshot = state.toSavedExploreQuery()
                if (snapshot != lastPersisted) {
                    if (!settingsRepository.isIncognitoEnabled()) {
                        settingsRepository.saveExploreQuery(snapshot)
                        lastPersisted = snapshot
                    }
                }
            }
        }
    }

    suspend fun restoreFromPersistence() {
        if (_isRestored.value) return
        restoreMutex.withLock {
            if (_isRestored.value) return
            settingsRepository.syncBypassConfigOnStartup()
            val saved = settingsRepository.loadExploreQuery()
            if (saved != null && !hasLocalMutation) {
                val restored = saved.toExploreQueryState()
                lastPersisted = restored.toSavedExploreQuery()
                _queryState.value = restored
            } else {
                lastPersisted = saved ?: if (!hasLocalMutation) _queryState.value.toSavedExploreQuery() else null
            }
            _isRestored.value = true
        }
    }

    fun selectLanguagePreset(preset: LanguageTagPreset?) {
        hasLocalMutation = true
        _queryState.update { current -> current.withLanguagePreset(preset) }
    }

    fun searchSingleTag(canonical: String, displayLabel: String = canonical) {
        val cleaned = canonical.trim().lowercase()
        if (cleaned.isEmpty()) return
        hasLocalMutation = true
        _returnContext.value = null
        val resolvedLabel = LanguageTagPreset.fromCanonical(cleaned)?.label ?: displayLabel
        _queryState.update { current ->
            ExploreQueryState(
                tagChips = listOf(TagFilterChip(cleaned, TagChipState.INCLUDE, resolvedLabel)),
                revision = current.revision + 1L,
            )
        }
    }

    fun addOrUpdateTagChip(
        canonical: String,
        state: TagChipState,
        displayLabel: String = canonical,
    ) {
        val cleaned = canonical.trim().lowercase()
        if (cleaned.isEmpty()) return
        hasLocalMutation = true
        val resolvedLabel = LanguageTagPreset.fromCanonical(cleaned)?.label ?: displayLabel
        _queryState.update { current ->
            val filtered = current.tagChips.filterNot { it.canonical.equals(cleaned, ignoreCase = true) }
            current.copy(
                tagChips = filtered + TagFilterChip(cleaned, state, resolvedLabel),
                revision = current.revision + 1L,
            )
        }
    }

    fun toggleTagChip(canonical: String) {
        hasLocalMutation = true
        _queryState.update { current ->
            val updated = current.tagChips.map { chip ->
                if (chip.canonical.equals(canonical, ignoreCase = true)) chip.toggled() else chip
            }
            current.copy(tagChips = updated, revision = current.revision + 1L)
        }
    }

    fun removeTagChip(canonical: String) {
        hasLocalMutation = true
        _queryState.update { current ->
            current.copy(
                tagChips = current.tagChips.filterNot { it.canonical.equals(canonical, ignoreCase = true) },
                revision = current.revision + 1L,
            )
        }
    }

    fun setFreeText(text: String) {
        hasLocalMutation = true
        _queryState.update { current ->
            current.copy(freeText = text.trim(), revision = current.revision + 1L)
        }
    }

    fun searchUploader(
        uploader: String,
        fromGalleryId: Long? = null,
        fromGalleryTitle: String = "",
    ) {
        val cleaned = uploader.trim()
        if (cleaned.isEmpty()) return
        hasLocalMutation = true
        val previous = _queryState.value
        _returnContext.value = if (fromGalleryId != null && fromGalleryId > 0L) {
            SearchReturnContext(
                fromGalleryId = fromGalleryId,
                fromGalleryTitle = fromGalleryTitle.trim(),
                uploader = cleaned,
                previousQuery = previous,
            )
        } else {
            null
        }
        _queryState.update { current ->
            ExploreQueryState(
                uploader = cleaned,
                revision = current.revision + 1L,
            )
        }
    }

    fun popReturnContext(): SearchReturnContext? {
        val context = _returnContext.value ?: return null
        _returnContext.value = null
        hasLocalMutation = true
        _queryState.update { current ->
            context.previousQuery.copy(revision = current.revision + 1L)
        }
        return context
    }

    fun clearReturnContext() {
        _returnContext.value = null
    }

    fun updateFilters(transform: (ExploreQueryState) -> ExploreQueryState) {
        hasLocalMutation = true
        _queryState.update { current ->
            val updated = transform(current).copy(revision = current.revision + 1L)
            if (updated.uploader != _returnContext.value?.uploader) {
                _returnContext.value = null
            }
            updated
        }
    }

    fun resetFilters() {
        hasLocalMutation = true
        _returnContext.value = null
        _queryState.update { current ->
            current.copy(
                categories = GalleryCategory.DEFAULT_SELECTED,
                uploader = null,
                minViews = null,
                maxViews = null,
                minRating = null,
                maxRating = null,
                minPages = null,
                maxPages = null,
                startDateEpochSeconds = null,
                endDateEpochSeconds = null,
                sort = SearchSort.ID_DESC,
                revision = current.revision + 1L,
            )
        }
    }

    fun applySavedQuery(saved: SavedExploreQuery) {
        hasLocalMutation = true
        _returnContext.value = null
        val restored = saved.toExploreQueryState()
        _queryState.update { current ->
            restored.copy(revision = current.revision + 1L)
        }
    }

    fun forceRefresh() {
        _queryState.update { it.copy(revision = it.revision + 1L) }
    }

    fun clearAllSearchState() {
        hasLocalMutation = true
        _returnContext.value = null
        _queryState.update { current ->
            ExploreQueryState(revision = current.revision + 1L)
        }
    }
}
