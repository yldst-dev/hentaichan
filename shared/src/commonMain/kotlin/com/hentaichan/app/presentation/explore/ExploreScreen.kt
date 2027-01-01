package com.hentaichan.app.presentation.explore

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.FocusRequester
import coil3.compose.LocalPlatformContext
import com.hentaichan.app.platform.AppShortcutEvent
import com.hentaichan.app.platform.LocalShortcutDispatcher
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PhotoSizeSelectLarge
import androidx.compose.material.icons.rounded.PhotoSizeSelectSmall
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberRangeSliderState
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import kotlin.math.roundToInt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import coil3.size.Size
import com.hentaichan.app.di.LocalAppContainer
import com.hentaichan.app.di.appViewModel
import com.hentaichan.app.domain.model.AppThemeMode
import com.hentaichan.app.domain.model.ExploreViewMode
import com.hentaichan.app.domain.model.Gallery
import com.hentaichan.app.domain.model.GalleryCategory
import com.hentaichan.app.domain.model.LanguageTagPreset
import com.hentaichan.app.domain.model.MasterFilterPreset
import com.hentaichan.app.domain.model.SearchSort
import com.hentaichan.app.domain.search.TagChipState
import com.hentaichan.app.domain.search.TagFilterChip
import com.hentaichan.app.presentation.common.ExploreQueryState
import com.hentaichan.app.presentation.common.ExpressiveConnectedToggleGroup
import com.hentaichan.app.presentation.common.ExpressiveEmptyState
import com.hentaichan.app.presentation.common.ExpressiveSearchBar
import com.hentaichan.app.presentation.common.LocalAppHaptics
import com.hentaichan.app.presentation.common.SearchReturnContext
import com.hentaichan.app.presentation.common.ShadowlessDefaults
import com.hentaichan.app.presentation.common.ShadowlessSnackbar
import com.hentaichan.app.presentation.common.desktopDragScroll
import com.hentaichan.app.presentation.common.koreanLabel
import com.hentaichan.app.presentation.common.languageDisplayLabel
import com.hentaichan.app.presentation.theme.ExpressiveShapeTokens
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun ExploreScreen(
    windowWidthSizeClass: WindowWidthSizeClass,
    onGalleryClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onReturnToGallery: (Long) -> Unit = onGalleryClick,
    isSplitPaneActive: Boolean = false,
    isPrivacyModeActive: Boolean = false,
    onTogglePrivacyMode: () -> Unit = {},
    onTriggerPrivacyShield: () -> Unit = {},
    viewModel: ExploreViewModel = appViewModel { c, _ -> c.createExploreViewModel() },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val galleries = viewModel.galleriesFlow.collectAsLazyPagingItems()
    val searchFocusRequester = remember { FocusRequester() }
    val shortcutDispatcher = LocalShortcutDispatcher.current
    LaunchedEffect(shortcutDispatcher) {
        shortcutDispatcher.events.collect { event ->
            when (event) {
                AppShortcutEvent.FocusSearch -> runCatching { searchFocusRequester.requestFocus() }
                AppShortcutEvent.OpenFilterSheet -> viewModel.onIntent(ExploreIntent.OpenFilterSheet)
                AppShortcutEvent.Refresh -> galleries.refresh()
                else -> Unit
            }
        }
    }
    val focusManager = LocalFocusManager.current
    val haptics = LocalAppHaptics.current
    val snackbarHostState = remember { SnackbarHostState() }
    var searchFocused by remember { mutableStateOf(false) }
    var showSavePresetDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = uiState.returnContext != null) {
        haptics.tick()
        viewModel.onIntent(ExploreIntent.ReturnToSourceGallery)
    }

    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is ExploreEffect.NavigateBackToGallery -> onReturnToGallery(effect.galleryId)
                is ExploreEffect.OpenGalleryById -> onGalleryClick(effect.galleryId)
                is ExploreEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }

    val isDesktop = LocalAppContainer.current.environment.isDesktop
    val isCompactWidth = windowWidthSizeClass == WindowWidthSizeClass.Compact || isSplitPaneActive
    val systemDark = isSystemInDarkTheme()
    val isDarkTheme = when (uiState.appThemeMode) {
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK, AppThemeMode.AMOLED -> true
        AppThemeMode.SYSTEM -> systemDark
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            ExploreSearchHeader(
                uiState = uiState,
                isDesktop = isDesktop,
                isCompactWidth = isCompactWidth,
                isDarkTheme = isDarkTheme,
                searchFocused = searchFocused,
                isPrivacyModeActive = !isDesktop && isPrivacyModeActive,
                onTogglePrivacyMode = onTogglePrivacyMode,
                onTriggerPrivacyShield = onTriggerPrivacyShield,
                onFocusChange = { searchFocused = it },
                onSubmit = {
                    focusManager.clearFocus()
                    viewModel.onIntent(ExploreIntent.SubmitSearchInput)
                },
                onOpenSavePreset = { showSavePresetDialog = true },
                onIntent = viewModel::onIntent,
                searchFocusRequester = searchFocusRequester,
            )

        AnimatedVisibility(
            visible = uiState.isSuggestionsVisible && uiState.suggestions.isNotEmpty(),
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Surface(
                shape = ExpressiveShapeTokens.OrganicSquircle,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    uiState.suggestions.take(6).forEachIndexed { index, suggestion ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    focusManager.clearFocus()
                                    viewModel.onIntent(
                                        ExploreIntent.SelectSuggestion(suggestion, TagChipState.INCLUDE),
                                    )
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                if (suggestion.koName.isNotBlank()) {
                                    Text(
                                        text = suggestion.koName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = suggestion.canonical,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                } else {
                                    Text(
                                        text = suggestion.displayLabel,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        haptics.toggle(true)
                                        focusManager.clearFocus()
                                        viewModel.onIntent(
                                            ExploreIntent.SelectSuggestion(suggestion, TagChipState.INCLUDE),
                                        )
                                    },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "검색 포함",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        haptics.toggle(false)
                                        focusManager.clearFocus()
                                        viewModel.onIntent(
                                            ExploreIntent.SelectSuggestion(suggestion, TagChipState.EXCLUDE),
                                        )
                                    },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Remove,
                                        contentDescription = "검색 제외",
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                        if (index < uiState.suggestions.take(6).lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                    }
                }
            }
        }

            ExploreGalleryGrid(
                galleries = galleries,
                viewMode = uiState.exploreViewMode,
                thumbScale = uiState.exploreThumbScale,
                isCompactWidth = isCompactWidth,
                thumbServerUrl = uiState.thumbServerUrl,
                bookmarkedGalleryIds = uiState.bookmarkedGalleryIds,
                offlineGalleryIds = uiState.offlineGalleryIds,
                readGalleryIds = uiState.readGalleryIds,
                disableDiskCache = !isDesktop && uiState.isIncognitoMode,
                onGalleryClick = onGalleryClick,
                onRefresh = {
                    haptics.gestureStart()
                    galleries.refresh()
                },
                onRetry = {
                    haptics.click()
                    galleries.retry()
                },
                modifier = Modifier.weight(1f),
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            snackbar = { ShadowlessSnackbar(it) },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp),
        )
    }

    if (showSavePresetDialog) {
        var presetName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
            title = { Text("현재 검색 프리셋 저장") },
            text = {
                OutlinedTextField(
                    value = presetName,
                    onValueChange = { presetName = it.take(40) },
                    label = { Text("프리셋 이름") },
                    placeholder = { Text("예: 한국어 순애 인기순") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (presetName.isNotBlank()) {
                            haptics.confirm()
                            viewModel.onIntent(ExploreIntent.SaveSearchPreset(presetName))
                            showSavePresetDialog = false
                        }
                    },
                    shape = ExpressiveShapeTokens.Pill,
                    elevation = ShadowlessDefaults.buttonElevation(),
                ) {
                    Text("저장")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSavePresetDialog = false }) { Text("취소") }
            },
        )
    }

    if (uiState.isFilterSheetVisible) {
        ExploreFilterBottomSheet(
            queryState = uiState.queryState,
            enabledMasterFilters = uiState.enabledMasterFilters,
            totalCount = uiState.totalSearchCount,
            isCountLoading = uiState.isCountLoading,
            onDismiss = { viewModel.onIntent(ExploreIntent.CloseFilterSheet) },
            onReset = { viewModel.onIntent(ExploreIntent.ResetFilters) },
            onToggleMasterFilter = { viewModel.onIntent(ExploreIntent.ToggleMasterFilter(it)) },
            onSetAllMasterFilters = { viewModel.onIntent(ExploreIntent.SetAllMasterFilters(it)) },
            onApply = { categories, sort, uploader, minViews, maxViews, minRating, maxRating, minPages, maxPages, startDate, endDate ->
                viewModel.onIntent(
                    ExploreIntent.ApplyFilters(
                        categories = categories,
                        sort = sort,
                        uploader = uploader,
                        minViews = minViews,
                        maxViews = maxViews,
                        minRating = minRating,
                        maxRating = maxRating,
                        minPages = minPages,
                        maxPages = maxPages,
                        startDateEpochSeconds = startDate,
                        endDateEpochSeconds = endDate,
                    ),
                )
            },
        )
    }
}

@Composable
private fun ExploreSearchHeader(
    uiState: ExploreUiState,
    isDesktop: Boolean,
    isCompactWidth: Boolean,
    isDarkTheme: Boolean,
    searchFocused: Boolean,
    isPrivacyModeActive: Boolean,
    onTogglePrivacyMode: () -> Unit,
    onTriggerPrivacyShield: () -> Unit,
    onFocusChange: (Boolean) -> Unit,
    onSubmit: () -> Unit,
    onOpenSavePreset: () -> Unit,
    onIntent: (ExploreIntent) -> Unit,
    searchFocusRequester: FocusRequester? = null,
) {
    val haptics = LocalAppHaptics.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        uiState.returnContext?.let { ctx ->
            UploaderReturnBanner(
                returnContext = ctx,
                onBack = {
                    haptics.tick()
                    onIntent(ExploreIntent.ReturnToSourceGallery)
                },
            )
        }

        ExpressiveSearchBar(
            query = uiState.searchInput,
            placeholder = "태그, 제목, #번호 또는 URL 검색",
            hasActiveFilters = uiState.queryState.hasActiveAdvancedFilters ||
                uiState.enabledMasterFilters.isNotEmpty(),
            isPrivacyModeActive = isPrivacyModeActive,
            onTogglePrivacyMode = if (isDesktop) null else onTogglePrivacyMode,
            onTriggerPrivacyShield = if (isDesktop) null else onTriggerPrivacyShield,
            isDarkTheme = isDarkTheme,
            onToggleTheme = if (isDesktop) {
                { onIntent(ExploreIntent.ToggleDarkLightTheme(isDarkTheme)) }
            } else {
                null
            },
            searchFocusRequester = searchFocusRequester,
            onQueryChange = { onIntent(ExploreIntent.SearchInputChanged(it)) },
            onSearchSubmit = onSubmit,
            onClear = { onIntent(ExploreIntent.SearchInputChanged("")) },
            onFilterClick = { onIntent(ExploreIntent.OpenFilterSheet) },
            onFocusChange = onFocusChange,
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        AnimatedVisibility(
            visible = !isDesktop && isPrivacyModeActive,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Surface(
                shape = ExpressiveShapeTokens.Pill,
                color = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .clip(ExpressiveShapeTokens.Pill)
                    .clickable(onClick = onTogglePrivacyMode),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "시크릿 모드 활성화됨 · 기록 저장 안 함 (길게 눌러 화면 가리기)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (!isCompactWidth) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    LanguageTagFilterRow(
                        activePresets = uiState.queryState.activeLanguagePresets,
                        onSelectPreset = { preset -> onIntent(ExploreIntent.SelectLanguagePreset(preset)) },
                    )
                }
                ExploreViewModeControls(
                    viewMode = uiState.exploreViewMode,
                    thumbScale = uiState.exploreThumbScale,
                    onSelectViewMode = { onIntent(ExploreIntent.SelectViewMode(it)) },
                    onThumbScaleChange = { onIntent(ExploreIntent.SetThumbScale(it)) },
                )
            }
        } else {
            LanguageTagFilterRow(
                activePresets = uiState.queryState.activeLanguagePresets,
                onSelectPreset = { preset -> onIntent(ExploreIntent.SelectLanguagePreset(preset)) },
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ExploreViewModeControls(
                    viewMode = uiState.exploreViewMode,
                    thumbScale = uiState.exploreThumbScale,
                    onSelectViewMode = { onIntent(ExploreIntent.SelectViewMode(it)) },
                    onThumbScaleChange = { onIntent(ExploreIntent.SetThumbScale(it)) },
                )
            }
        }

        AnimatedVisibility(
            visible = uiState.savedPresets.isNotEmpty() || searchFocused,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                item(key = "save_preset_btn") {
                    AssistChip(
                        onClick = onOpenSavePreset,
                        label = { Text("검색 저장") },
                        leadingIcon = {
                            Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        shape = ExpressiveShapeTokens.Pill,
                    )
                }
                items(uiState.savedPresets, key = { "preset_${it.id}" }) { preset ->
                    Surface(
                        shape = ExpressiveShapeTokens.Pill,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier
                            .height(32.dp)
                            .clip(ExpressiveShapeTokens.Pill)
                            .clickable { onIntent(ExploreIntent.ApplySearchPreset(preset)) },
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = preset.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                            )
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .clickable { onIntent(ExploreIntent.DeleteSearchPreset(preset.id)) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "프리셋 삭제",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = searchFocused && uiState.searchInput.isEmpty() && uiState.recentSearches.isNotEmpty(),
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                item(key = "clear_recent") {
                    TextButton(onClick = { onIntent(ExploreIntent.ClearRecentSearches) }) {
                        Text("기록 지우기", style = MaterialTheme.typography.labelMedium)
                    }
                }
                items(uiState.recentSearches.take(10), key = { "recent_$it" }) { recent ->
                    AssistChip(
                        onClick = { onIntent(ExploreIntent.ApplyRecentSearch(recent)) },
                        label = {
                            Text(
                                text = recent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        trailingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .clickable { onIntent(ExploreIntent.RemoveRecentSearch(recent)) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "검색어 삭제",
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        },
                        shape = ExpressiveShapeTokens.Pill,
                    )
                }
            }
        }

        val activeChips = uiState.queryState.tagChips.filterNot { chip ->
            chip.state == TagChipState.INCLUDE &&
                chip.canonical.lowercase() in LanguageTagPreset.allCanonicals
        }
        val hasActiveQueryItems = activeChips.isNotEmpty() ||
            !uiState.queryState.uploader.isNullOrBlank() ||
            uiState.queryState.freeText.isNotBlank()

        if (hasActiveQueryItems) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                uiState.queryState.uploader?.let { uploader ->
                    item(key = "uploader_$uploader") {
                        Surface(
                            shape = ExpressiveShapeTokens.Pill,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier
                                .height(34.dp)
                                .clip(ExpressiveShapeTokens.Pill)
                                .clickable { onIntent(ExploreIntent.OpenFilterSheet) },
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "업로더: $uploader",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
                if (uiState.queryState.freeText.isNotBlank()) {
                    item(key = "freetext") {
                        Surface(
                            shape = ExpressiveShapeTokens.Pill,
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier.height(34.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = uiState.queryState.freeText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    maxLines = 1,
                                )
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            onIntent(ExploreIntent.SearchInputChanged(""))
                                            onIntent(ExploreIntent.SubmitSearchInput)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "검색어 제거",
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                items(activeChips, key = { it.canonical }) { chip ->
                    val label = uiState.localizedTagLabels[chip.canonical]
                        ?.takeIf { it.isNotBlank() }
                        ?: chip.displayLabel
                    ThreeStateTagChip(
                        chip = chip,
                        displayLabel = label,
                        onToggle = { onIntent(ExploreIntent.ToggleTagChip(chip.canonical)) },
                        onRemove = { onIntent(ExploreIntent.RemoveTagChip(chip.canonical)) },
                    )
                }
            }
        }

        if (uiState.overflowExcludeCount > 0) {
            Text(
                text = "255자 초과 제외 태그 ${uiState.overflowExcludeCount}건은 로컬 필터로 적용 중",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
    }
}

@Composable
private fun UploaderReturnBanner(
    returnContext: SearchReturnContext,
    onBack: () -> Unit,
) {
    Surface(
        shape = ExpressiveShapeTokens.Pill,
        color = MaterialTheme.colorScheme.secondaryContainer,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(ExpressiveShapeTokens.Pill)
            .clickable(onClick = onBack),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 14.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "이전 작품으로 돌아가기",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "업로더: ${returnContext.uploader}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (returnContext.fromGalleryTitle.isNotBlank()) {
                    Text(
                        text = returnContext.fromGalleryTitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                text = "이전 작품",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun LanguageTagFilterRow(
    activePresets: Set<LanguageTagPreset>,
    onSelectPreset: (LanguageTagPreset?) -> Unit,
) {
    val haptics = LocalAppHaptics.current
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        item(key = "lang_all") {
            LanguageTagPill(
                label = "전체",
                selected = activePresets.isEmpty(),
                onClick = {
                    if (activePresets.isNotEmpty()) haptics.tick()
                    onSelectPreset(null)
                },
            )
        }
        items(LanguageTagPreset.entries, key = { it.canonical }) { preset ->
            val selected = preset in activePresets
            LanguageTagPill(
                label = preset.label,
                selected = selected,
                onClick = {
                    haptics.toggle(!selected)
                    onSelectPreset(preset)
                },
            )
        }
    }
}

@Composable
private fun LanguageTagPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        label = "langPillBg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "langPillFg",
    )

    Surface(
        shape = ExpressiveShapeTokens.Pill,
        color = containerColor,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = Modifier
            .height(34.dp)
            .clip(ExpressiveShapeTokens.Pill)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(
                start = if (selected) 10.dp else 14.dp,
                end = 14.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(15.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun ThreeStateTagChip(
    chip: TagFilterChip,
    displayLabel: String,
    onToggle: () -> Unit,
    onRemove: () -> Unit,
) {
    val haptics = LocalAppHaptics.current
    val isInclude = chip.state == TagChipState.INCLUDE
    val containerColor = if (isInclude) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    val contentColor = if (isInclude) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }
    val prefix = if (isInclude) "+" else "-"

    Surface(
        shape = ExpressiveShapeTokens.Pill,
        color = containerColor,
        modifier = Modifier
            .height(34.dp)
            .clip(ExpressiveShapeTokens.Pill)
            .clickable {
                haptics.toggle(!isInclude)
                onToggle()
            },
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "$prefix $displayLabel",
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                textDecoration = if (isInclude) TextDecoration.None else TextDecoration.LineThrough,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .clickable {
                        haptics.tick()
                        onRemove()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "태그 제거",
                    tint = contentColor,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

internal object ExploreLayoutMetrics {
    fun gridMinCellWidthDp(
        thumbScale: Float,
        viewMode: ExploreViewMode,
        isCompactWidth: Boolean,
    ): Int {
        val s = thumbScale.coerceIn(0f, 1f)
        val (minDp, maxDp) = when {
            isCompactWidth -> 116f to 216f
            viewMode == ExploreViewMode.COVER_GRID -> 118f to 296f
            else -> 136f to 324f
        }
        return (minDp + (maxDp - minDp) * s).roundToInt()
    }

    fun listRowHeightDp(thumbScale: Float): Int {
        val s = thumbScale.coerceIn(0f, 1f)
        return (84f + 64f * s).roundToInt()
    }

    fun gridSpacingDp(thumbScale: Float): Int {
        val s = thumbScale.coerceIn(0f, 1f)
        return when {
            s <= 0.25f -> 8
            s >= 0.75f -> 14
            else -> 12
        }
    }
}

@Composable
private fun ExploreViewModeControls(
    viewMode: ExploreViewMode,
    thumbScale: Float,
    onSelectViewMode: (ExploreViewMode) -> Unit,
    onThumbScaleChange: (Float) -> Unit,
) {
    val haptics = LocalAppHaptics.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            shape = ExpressiveShapeTokens.Pill,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            modifier = Modifier.height(36.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PhotoSizeSelectSmall,
                    contentDescription = "썸네일 작게",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .clickable {
                            haptics.tick()
                            onThumbScaleChange((thumbScale - 0.25f).coerceIn(0f, 1f))
                        },
                )
                Slider(
                    value = thumbScale,
                    onValueChange = onThumbScaleChange,
                    valueRange = 0f..1f,
                    steps = 3,
                    modifier = Modifier
                        .width(104.dp)
                        .height(32.dp),
                )
                Icon(
                    imageVector = Icons.Rounded.PhotoSizeSelectLarge,
                    contentDescription = "썸네일 크게",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .clickable {
                            haptics.tick()
                            onThumbScaleChange((thumbScale + 0.25f).coerceIn(0f, 1f))
                        },
                )
            }
        }

        Surface(
            shape = ExpressiveShapeTokens.Pill,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            modifier = Modifier.height(36.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 3.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                ExploreViewMode.entries.forEach { mode ->
                    val selected = mode == viewMode
                    val icon = when (mode) {
                        ExploreViewMode.GRID -> Icons.Rounded.GridView
                        ExploreViewMode.COVER_GRID -> Icons.Rounded.PhotoLibrary
                        ExploreViewMode.LIST -> Icons.AutoMirrored.Rounded.ViewList
                    }
                    val bgColor by animateColorAsState(
                        targetValue = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            Color.Transparent
                        },
                        label = "viewModeBg",
                    )
                    val fgColor by animateColorAsState(
                        targetValue = if (selected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        label = "viewModeFg",
                    )
                    Surface(
                        shape = ExpressiveShapeTokens.Pill,
                        color = bgColor,
                        modifier = Modifier
                            .height(30.dp)
                            .clip(ExpressiveShapeTokens.Pill)
                            .clickable {
                                if (!selected) {
                                    haptics.tick()
                                    onSelectViewMode(mode)
                                }
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = if (selected) 10.dp else 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = mode.label,
                                tint = fgColor,
                                modifier = Modifier.size(17.dp),
                            )
                            if (selected) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = fgColor,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
private fun ExploreGalleryGrid(
    galleries: LazyPagingItems<Gallery>,
    viewMode: ExploreViewMode,
    thumbScale: Float,
    isCompactWidth: Boolean,
    thumbServerUrl: String,
    bookmarkedGalleryIds: Set<Long>,
    offlineGalleryIds: Set<Long>,
    readGalleryIds: Set<Long>,
    disableDiskCache: Boolean,
    onGalleryClick: (Long) -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isRefreshing = galleries.loadState.refresh is LoadState.Loading && galleries.itemCount > 0
    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val showScrollTop by remember(viewMode) {
        derivedStateOf {
            if (viewMode == ExploreViewMode.LIST) {
                listState.firstVisibleItemIndex >= 4
            } else {
                gridState.firstVisibleItemIndex >= 4
            }
        }
    }
    val minCellWidthDp = remember(thumbScale, viewMode, isCompactWidth) {
        ExploreLayoutMetrics.gridMinCellWidthDp(thumbScale, viewMode, isCompactWidth)
    }
    val spacingDp = remember(thumbScale) { ExploreLayoutMetrics.gridSpacingDp(thumbScale) }
    val lineRowHeightDp = remember(thumbScale) { ExploreLayoutMetrics.listRowHeightDp(thumbScale) }

    when (val refreshState = galleries.loadState.refresh) {
        is LoadState.Loading if galleries.itemCount == 0 -> {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ContainedLoadingIndicator()
            }
        }
        is LoadState.Error if galleries.itemCount == 0 -> {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(24.dp),
                ) {
                    Text(
                        text = "목록을 불러오지 못했습니다",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = refreshState.error.localizedMessage ?: "네트워크 또는 우회 설정을 확인해 주세요.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = onRetry,
                        shape = ExpressiveShapeTokens.Pill,
                        elevation = ShadowlessDefaults.buttonElevation(),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("다시 시도")
                    }
                }
            }
        }
        else -> {
            if (galleries.itemCount == 0 && galleries.loadState.append.endOfPaginationReached) {
                ExpressiveEmptyState(
                    icon = Icons.Rounded.SearchOff,
                    title = "조건에 맞는 작품이 없습니다",
                    subtitle = "검색 태그나 필터 조건을 조정해 보세요.",
                    modifier = modifier,
                )
            } else {
                Box(modifier = modifier.fillMaxSize()) {
                    PullToRefreshBox(
                        isRefreshing = isRefreshing,
                        onRefresh = onRefresh,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        if (viewMode == ExploreViewMode.LIST) {
                            LazyColumn(
                                state = listState,
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 4.dp,
                                    bottom = 20.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .desktopDragScroll(listState),
                            ) {
                                items(
                                    count = galleries.itemCount,
                                    key = { index -> galleries.peek(index)?.id ?: "slot_$index" },
                                ) { index ->
                                    val gallery = galleries[index] ?: return@items
                                    GalleryLineCard(
                                        gallery = gallery,
                                        thumbUrl = gallery.coverThumbnailUrl(thumbServerUrl),
                                        rowHeightDp = lineRowHeightDp,
                                        isBookmarked = gallery.id in bookmarkedGalleryIds,
                                        isOffline = gallery.id in offlineGalleryIds,
                                        isRead = gallery.id in readGalleryIds,
                                        disableDiskCache = disableDiskCache,
                                        onClick = { onGalleryClick(gallery.id) },
                                    )
                                }

                                if (galleries.loadState.append is LoadState.Loading) {
                                    item(key = "append_loading") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 18.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            ContainedLoadingIndicator()
                                        }
                                    }
                                }

                                if (galleries.loadState.append is LoadState.Error) {
                                    item(key = "append_error") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 12.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            OutlinedButton(onClick = onRetry, shape = ExpressiveShapeTokens.Pill) {
                                                Text("더 불러오기 재시도")
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Adaptive(minSize = minCellWidthDp.dp),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 4.dp,
                                    bottom = 20.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(spacingDp.dp),
                                horizontalArrangement = Arrangement.spacedBy(spacingDp.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .desktopDragScroll(gridState),
                            ) {
                                items(
                                    count = galleries.itemCount,
                                    key = { index -> galleries.peek(index)?.id ?: "slot_$index" },
                                ) { index ->
                                    val gallery = galleries[index] ?: return@items
                                    if (viewMode == ExploreViewMode.COVER_GRID) {
                                        GalleryCoverCard(
                                            gallery = gallery,
                                            thumbUrl = gallery.coverThumbnailUrl(thumbServerUrl),
                                            isBookmarked = gallery.id in bookmarkedGalleryIds,
                                            isOffline = gallery.id in offlineGalleryIds,
                                            isRead = gallery.id in readGalleryIds,
                                            disableDiskCache = disableDiskCache,
                                            onClick = { onGalleryClick(gallery.id) },
                                        )
                                    } else {
                                        GalleryGridCard(
                                            gallery = gallery,
                                            thumbUrl = gallery.coverThumbnailUrl(thumbServerUrl),
                                            compact = thumbScale <= 0.25f,
                                            isBookmarked = gallery.id in bookmarkedGalleryIds,
                                            isOffline = gallery.id in offlineGalleryIds,
                                            isRead = gallery.id in readGalleryIds,
                                            disableDiskCache = disableDiskCache,
                                            onClick = { onGalleryClick(gallery.id) },
                                        )
                                    }
                                }

                                if (galleries.loadState.append is LoadState.Loading) {
                                    item(span = { GridItemSpan(maxLineSpan) }) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 18.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            ContainedLoadingIndicator()
                                        }
                                    }
                                }

                                if (galleries.loadState.append is LoadState.Error) {
                                    item(span = { GridItemSpan(maxLineSpan) }) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 12.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            OutlinedButton(onClick = onRetry, shape = ExpressiveShapeTokens.Pill) {
                                                Text("더 불러오기 재시도")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = showScrollTop,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(16.dp),
                    ) {
                        SmallFloatingActionButton(
                            onClick = {
                                scope.launch {
                                    if (viewMode == ExploreViewMode.LIST) {
                                        listState.animateScrollToItem(0)
                                    } else {
                                        gridState.animateScrollToItem(0)
                                    }
                                }
                            },
                            shape = CircleShape,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            elevation = ShadowlessDefaults.fabElevation(),
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "맨 위로")
                        }
                    }
                }
            }
        }
    }
}

private val COVER_SCRIM_BRUSH = Brush.verticalGradient(
    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)),
)
private val GRID_SCRIM_BRUSH = Brush.verticalGradient(
    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.52f)),
)
private val CARD_SHAPE_18 = RoundedCornerShape(18.dp)
private val CARD_SHAPE_20 = RoundedCornerShape(20.dp)
private val CARD_SHAPE_24 = RoundedCornerShape(24.dp)

@Composable
private fun GalleryCoverCard(
    gallery: Gallery,
    thumbUrl: String,
    isBookmarked: Boolean,
    isOffline: Boolean,
    isRead: Boolean,
    disableDiskCache: Boolean,
    onClick: () -> Unit,
) {
    val context = LocalPlatformContext.current
    val languageTag = remember(gallery.tags) {
        gallery.tags.firstOrNull { it.namespace == "language" && it.name != "translated" }?.name
    }
    val thumbRequest = remember(context, thumbUrl, disableDiskCache) {
        ImageRequest.Builder(context)
            .data(thumbUrl)
            .size(Size(480, 680))
            .precision(Precision.INEXACT)
            .crossfade(120)
            .apply {
                if (disableDiskCache) diskCachePolicy(CachePolicy.DISABLED)
            }
            .build()
    }
    val cardShape = CARD_SHAPE_20

    Surface(
        shape = cardShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.72f)
            .clip(cardShape)
            .clickable(onClick = onClick),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = thumbRequest,
                contentDescription = gallery.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp)
                    .align(Alignment.BottomCenter)
                    .background(COVER_SCRIM_BRUSH),
            )

            if (languageTag != null) {
                Surface(
                    shape = ExpressiveShapeTokens.Pill,
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.94f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .height(22.dp),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = languageDisplayLabel(languageTag),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            maxLines = 1,
                        )
                    }
                }
            }

            if (isBookmarked || isOffline || isRead) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (isBookmarked) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                            modifier = Modifier.size(22.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Bookmark,
                                    contentDescription = "북마크됨",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                    }
                    if (isOffline) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f),
                            modifier = Modifier.size(22.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.DownloadDone,
                                    contentDescription = "오프라인 저장됨",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = gallery.title,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = ExpressiveShapeTokens.Pill,
                    color = Color.Black.copy(alpha = 0.68f),
                    modifier = Modifier.height(20.dp),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${gallery.fileCount}P",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GalleryLineCard(
    gallery: Gallery,
    thumbUrl: String,
    rowHeightDp: Int,
    isBookmarked: Boolean,
    isOffline: Boolean,
    isRead: Boolean,
    disableDiskCache: Boolean,
    onClick: () -> Unit,
) {
    val context = LocalPlatformContext.current
    val languageTag = remember(gallery.tags) {
        gallery.tags.firstOrNull { it.namespace == "language" && it.name != "translated" }?.name
    }
    val previewTags = remember(gallery.tags) {
        gallery.tags.filterNot { it.namespace == "language" }.take(6)
    }
    val thumbRequest = remember(context, thumbUrl, disableDiskCache) {
        ImageRequest.Builder(context)
            .data(thumbUrl)
            .size(Size(240, 340))
            .precision(Precision.INEXACT)
            .crossfade(120)
            .apply {
                if (disableDiskCache) diskCachePolicy(CachePolicy.DISABLED)
            }
            .build()
    }
    val cardShape = CARD_SHAPE_20

    Surface(
        shape = cardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .height(rowHeightDp.dp)
                    .aspectRatio(0.72f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                AsyncImage(
                    model = thumbRequest,
                    contentDescription = gallery.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = gallery.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = gallery.category.koreanLabel(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                    )
                    if (languageTag != null) {
                        Surface(
                            shape = ExpressiveShapeTokens.Pill,
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                        ) {
                            Text(
                                text = languageDisplayLabel(languageTag),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Surface(
                        shape = ExpressiveShapeTokens.Pill,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ) {
                        Text(
                            text = "${gallery.fileCount}P",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                    if (gallery.ratingRaw > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = String.format(Locale.US, "%.1f", gallery.ratingScore),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (isBookmarked) {
                        Icon(
                            imageVector = Icons.Rounded.Bookmark,
                            contentDescription = "북마크됨",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    if (isOffline) {
                        Icon(
                            imageVector = Icons.Rounded.DownloadDone,
                            contentDescription = "오프라인 저장됨",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    if (isRead && !isBookmarked && !isOffline) {
                        Text(
                            text = "열람",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (previewTags.isNotEmpty() && rowHeightDp >= 96) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        maxLines = 1,
                    ) {
                        previewTags.forEach { tag ->
                            Surface(
                                shape = ExpressiveShapeTokens.Pill,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Text(
                                    text = tag.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GalleryGridCard(
    gallery: Gallery,
    thumbUrl: String,
    compact: Boolean,
    isBookmarked: Boolean,
    isOffline: Boolean,
    isRead: Boolean,
    disableDiskCache: Boolean,
    onClick: () -> Unit,
) {
    val context = LocalPlatformContext.current
    val languageTag = remember(gallery.tags) {
        gallery.tags.firstOrNull { it.namespace == "language" && it.name != "translated" }?.name
    }
    val thumbRequest = remember(context, thumbUrl, disableDiskCache) {
        ImageRequest.Builder(context)
            .data(thumbUrl)
            .size(Size(480, 680))
            .precision(Precision.INEXACT)
            .crossfade(120)
            .apply {
                if (disableDiskCache) diskCachePolicy(CachePolicy.DISABLED)
            }
            .build()
    }
    val cardShape = if (compact) CARD_SHAPE_18 else CARD_SHAPE_24

    Surface(
        shape = cardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .clickable(onClick = onClick),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.72f)
                    .clip(cardShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                AsyncImage(
                    model = thumbRequest,
                    contentDescription = gallery.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .align(Alignment.BottomCenter)
                        .background(GRID_SCRIM_BRUSH),
                )

                Surface(
                    shape = ExpressiveShapeTokens.Pill,
                    color = Color.Black.copy(alpha = 0.68f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .height(24.dp),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${gallery.fileCount}P",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            maxLines = 1,
                        )
                    }
                }

                if (languageTag != null) {
                    Surface(
                        shape = ExpressiveShapeTokens.Pill,
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.94f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .height(24.dp),
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = languageDisplayLabel(languageTag),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                maxLines = 1,
                            )
                        }
                    }
                }

                if (isBookmarked || isOffline || isRead) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (isBookmarked) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                                modifier = Modifier.size(22.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Bookmark,
                                        contentDescription = "북마크됨",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                        }
                        if (isOffline) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f),
                                modifier = Modifier.size(22.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.DownloadDone,
                                        contentDescription = "오프라인 저장됨",
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                        }
                        if (isRead && !isBookmarked && !isOffline) {
                            Surface(
                                shape = ExpressiveShapeTokens.Pill,
                                color = Color.Black.copy(alpha = 0.62f),
                                modifier = Modifier.height(22.dp),
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 6.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "열람",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.padding(
                    horizontal = if (compact) 9.dp else 12.dp,
                    vertical = if (compact) 7.dp else 10.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
            ) {
                Text(
                    text = gallery.title,
                    style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleSmall,
                    maxLines = if (compact) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = gallery.category.koreanLabel(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (gallery.ratingRaw > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = String.format(Locale.US, "%.1f", gallery.ratingScore),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

private val RATING_FILTER_STOPS = (0..10).map { it * 50 }
private val PAGE_FILTER_STOPS = listOf(1, 10, 20, 30, 50, 75, 100, 150, 200, 300, 400, 500, 750, 1000, 1500, 2000)
private val VIEWS_FILTER_STOPS = listOf(
    0L,
    100L,
    500L,
    1_000L,
    2_500L,
    5_000L,
    10_000L,
    25_000L,
    50_000L,
    100_000L,
    250_000L,
    500_000L,
    1_000_000L,
)

private fun nearestIntStopIndex(stops: List<Int>, value: Int?, defaultIndex: Int): Int {
    if (value == null) return defaultIndex
    return stops.indices.minByOrNull { abs(stops[it] - value) } ?: defaultIndex
}

private fun nearestLongStopIndex(stops: List<Long>, value: Long?, defaultIndex: Int): Int {
    if (value == null) return defaultIndex
    return stops.indices.minByOrNull { abs(stops[it] - value) } ?: defaultIndex
}

private fun formatRatingStop(rawRating: Int): String =
    String.format(Locale.US, "%.1f", rawRating / 100.0)

private fun formatPageStop(pages: Int, isMaxEndpoint: Boolean): String =
    if (isMaxEndpoint) "%,dP+".format(Locale.US, pages) else "%,dP".format(Locale.US, pages)

private fun formatViewsStop(views: Long, isMaxEndpoint: Boolean): String {
    val base = when {
        views <= 0L -> "0"
        views < 1_000L -> views.toString()
        views < 10_000L -> {
            if (views % 1_000L == 0L) "${views / 1_000L}천"
            else String.format(Locale.US, "%.1f천", views / 1_000.0)
        }
        else -> {
            if (views % 10_000L == 0L) "${views / 10_000L}만"
            else String.format(Locale.US, "%.1f만", views / 10_000.0)
        }
    }
    return if (isMaxEndpoint) "$base+" else base
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ExploreFilterBottomSheet(
    queryState: ExploreQueryState,
    enabledMasterFilters: Set<MasterFilterPreset>,
    totalCount: Long?,
    isCountLoading: Boolean,
    onDismiss: () -> Unit,
    onReset: () -> Unit,
    onToggleMasterFilter: (MasterFilterPreset) -> Unit,
    onSetAllMasterFilters: (Boolean) -> Unit,
    onApply: (
        Set<GalleryCategory>,
        SearchSort,
        String?,
        Long?,
        Long?,
        Int?,
        Int?,
        Int?,
        Int?,
        Long?,
        Long?,
    ) -> Unit,
) {
    var selectedCategories by remember(queryState) { mutableStateOf(queryState.categories) }
    var selectedSort by remember(queryState) { mutableStateOf(queryState.sort) }
    var uploader by remember(queryState) { mutableStateOf(queryState.uploader.orEmpty()) }
    var startDateEpoch by remember(queryState) { mutableStateOf(queryState.startDateEpochSeconds) }
    var endDateEpoch by remember(queryState) { mutableStateOf(queryState.endDateEpochSeconds) }
    val haptics = LocalAppHaptics.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    fun dismissSmoothly(afterHide: () -> Unit = onDismiss) {
        scope.launch { sheetState.hide() }.invokeOnCompletion { afterHide() }
    }

    val initialRatingStart = remember(queryState) {
        nearestIntStopIndex(RATING_FILTER_STOPS, queryState.minRating, 0)
    }
    val initialRatingEnd = remember(queryState) {
        nearestIntStopIndex(RATING_FILTER_STOPS, queryState.maxRating, RATING_FILTER_STOPS.lastIndex)
            .coerceAtLeast(initialRatingStart)
    }
    val ratingSliderState = rememberRangeSliderState(
        initialRatingStart.toFloat(),
        initialRatingEnd.toFloat(),
        RATING_FILTER_STOPS.size - 2,
        0f..RATING_FILTER_STOPS.lastIndex.toFloat(),
    )

    val initialPageStart = remember(queryState) {
        nearestIntStopIndex(PAGE_FILTER_STOPS, queryState.minPages, 0)
    }
    val initialPageEnd = remember(queryState) {
        nearestIntStopIndex(PAGE_FILTER_STOPS, queryState.maxPages, PAGE_FILTER_STOPS.lastIndex)
            .coerceAtLeast(initialPageStart)
    }
    val pageSliderState = rememberRangeSliderState(
        initialPageStart.toFloat(),
        initialPageEnd.toFloat(),
        PAGE_FILTER_STOPS.size - 2,
        0f..PAGE_FILTER_STOPS.lastIndex.toFloat(),
    )

    val initialViewsStart = remember(queryState) {
        nearestLongStopIndex(VIEWS_FILTER_STOPS, queryState.minViews, 0)
    }
    val initialViewsEnd = remember(queryState) {
        nearestLongStopIndex(VIEWS_FILTER_STOPS, queryState.maxViews, VIEWS_FILTER_STOPS.lastIndex)
            .coerceAtLeast(initialViewsStart)
    }
    val viewsSliderState = rememberRangeSliderState(
        initialViewsStart.toFloat(),
        initialViewsEnd.toFloat(),
        VIEWS_FILTER_STOPS.size - 2,
        0f..VIEWS_FILTER_STOPS.lastIndex.toFloat(),
    )

    val sortOptions = SearchSort.entries
    val nowSec = remember { System.currentTimeMillis() / 1000L }
    val datePresets = remember(nowSec) {
        listOf(
            "전체" to (null as Long?),
            "최근 7일" to (nowSec - 7L * 86400L),
            "최근 30일" to (nowSec - 30L * 86400L),
            "최근 90일" to (nowSec - 90L * 86400L),
            "최근 1년" to (nowSec - 365L * 86400L),
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("검색 필터 및 정렬", style = MaterialTheme.typography.titleLarge)
                    val countText = when {
                        isCountLoading -> "결과 수 계산 중..."
                        totalCount != null -> "현재 조건 검색 결과: %,d건".format(totalCount)
                        else -> "카테고리 및 세부 조건 선택"
                    }
                    Text(
                        text = countText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(
                    onClick = {
                        haptics.tick()
                        dismissSmoothly(onReset)
                    },
                ) {
                    Text("초기화")
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("정렬 기준", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    sortOptions.forEach { option ->
                        FilterChip(
                            selected = selectedSort == option,
                            onClick = {
                                haptics.tick()
                                selectedSort = option
                            },
                            label = { Text(option.koreanLabel()) },
                            shape = ExpressiveShapeTokens.Pill,
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("게시 기간", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    datePresets.forEach { (label, presetStart) ->
                        val isSelected = if (presetStart == null) {
                            startDateEpoch == null && endDateEpoch == null
                        } else {
                            startDateEpoch != null && kotlin.math.abs(startDateEpoch!! - presetStart) < 86400L
                        }
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                haptics.tick()
                                startDateEpoch = presetStart
                                endDateEpoch = null
                            },
                            label = { Text(label) },
                            shape = ExpressiveShapeTokens.Pill,
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("카테고리", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    GalleryCategory.entries.forEach { category ->
                        val selected = category in selectedCategories
                        FilterChip(
                            selected = selected,
                            onClick = {
                                if (selected && selectedCategories.size > 1) {
                                    haptics.toggle(false)
                                    selectedCategories = selectedCategories - category
                                } else if (!selected) {
                                    haptics.toggle(true)
                                    selectedCategories = selectedCategories + category
                                } else {
                                    haptics.reject()
                                }
                            },
                            label = { Text(category.koreanLabel()) },
                            shape = ExpressiveShapeTokens.Pill,
                        )
                    }
                }
            }

            val allMasterEnabled = enabledMasterFilters.size == MasterFilterPreset.entries.size
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("마스터 필터 (장르 일괄 숨김)", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (enabledMasterFilters.isEmpty()) {
                                    "원치 않는 장르를 한꺼번에 제외합니다."
                                } else {
                                    "${enabledMasterFilters.size}개 그룹 적용 중 · 자동 저장"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(
                            onClick = {
                                val next = !allMasterEnabled
                                haptics.toggle(next)
                                onSetAllMasterFilters(next)
                            },
                        ) {
                            Text(if (allMasterEnabled) "전체 해제" else "전체 차단")
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        MasterFilterPreset.entries.forEach { preset ->
                            val active = preset in enabledMasterFilters
                            FilterChip(
                                selected = active,
                                onClick = {
                                    haptics.toggle(!active)
                                    onToggleMasterFilter(preset)
                                },
                                label = { Text(preset.label) },
                                shape = ExpressiveShapeTokens.Pill,
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = uploader,
                onValueChange = { uploader = it.take(64) },
                label = { Text("업로더") },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            )

            val ratingStartIdx = ratingSliderState.startValue.roundToInt().coerceIn(0, RATING_FILTER_STOPS.lastIndex)
            val ratingEndIdx = ratingSliderState.endValue.roundToInt().coerceIn(ratingStartIdx, RATING_FILTER_STOPS.lastIndex)
            val isFullRating = ratingStartIdx == 0 && ratingEndIdx == RATING_FILTER_STOPS.lastIndex
            FilterRangeSliderCard(
                title = "별점 범위",
                rangeSummary = if (isFullRating) {
                    "전체 (0.0 ~ 5.0)"
                } else {
                    "${formatRatingStop(RATING_FILTER_STOPS[ratingStartIdx])} ~ ${formatRatingStop(RATING_FILTER_STOPS[ratingEndIdx])}"
                },
                isFullRange = isFullRating,
                sliderState = ratingSliderState,
                startIndex = ratingStartIdx,
                endIndex = ratingEndIdx,
                maxIndex = RATING_FILTER_STOPS.lastIndex,
                startDisplay = formatRatingStop(RATING_FILTER_STOPS[ratingStartIdx]),
                endDisplay = formatRatingStop(RATING_FILTER_STOPS[ratingEndIdx]),
                unitLabel = "별점",
                onUpdateStart = { ratingSliderState.startValue = it.toFloat() },
                onUpdateEnd = { ratingSliderState.endValue = it.toFloat() },
            )

            val pageStartIdx = pageSliderState.startValue.roundToInt().coerceIn(0, PAGE_FILTER_STOPS.lastIndex)
            val pageEndIdx = pageSliderState.endValue.roundToInt().coerceIn(pageStartIdx, PAGE_FILTER_STOPS.lastIndex)
            val isFullPages = pageStartIdx == 0 && pageEndIdx == PAGE_FILTER_STOPS.lastIndex
            val pageStartText = formatPageStop(PAGE_FILTER_STOPS[pageStartIdx], isMaxEndpoint = false)
            val pageEndText = formatPageStop(
                PAGE_FILTER_STOPS[pageEndIdx],
                isMaxEndpoint = pageEndIdx == PAGE_FILTER_STOPS.lastIndex,
            )
            val pageRangeSummary = when {
                isFullPages -> "전체"
                pageEndIdx == PAGE_FILTER_STOPS.lastIndex -> "$pageStartText 이상"
                pageStartIdx == 0 -> "$pageEndText 이하"
                else -> "$pageStartText ~ $pageEndText"
            }
            FilterRangeSliderCard(
                title = "페이지 범위",
                rangeSummary = pageRangeSummary,
                isFullRange = isFullPages,
                sliderState = pageSliderState,
                startIndex = pageStartIdx,
                endIndex = pageEndIdx,
                maxIndex = PAGE_FILTER_STOPS.lastIndex,
                startDisplay = pageStartText,
                endDisplay = pageEndText,
                unitLabel = "페이지",
                onUpdateStart = { pageSliderState.startValue = it.toFloat() },
                onUpdateEnd = { pageSliderState.endValue = it.toFloat() },
            )

            val viewsStartIdx = viewsSliderState.startValue.roundToInt().coerceIn(0, VIEWS_FILTER_STOPS.lastIndex)
            val viewsEndIdx = viewsSliderState.endValue.roundToInt().coerceIn(viewsStartIdx, VIEWS_FILTER_STOPS.lastIndex)
            val isFullViews = viewsStartIdx == 0 && viewsEndIdx == VIEWS_FILTER_STOPS.lastIndex
            val viewsStartText = formatViewsStop(VIEWS_FILTER_STOPS[viewsStartIdx], isMaxEndpoint = false)
            val viewsEndText = formatViewsStop(
                VIEWS_FILTER_STOPS[viewsEndIdx],
                isMaxEndpoint = viewsEndIdx == VIEWS_FILTER_STOPS.lastIndex,
            )
            val viewsRangeSummary = when {
                isFullViews -> "전체"
                viewsEndIdx == VIEWS_FILTER_STOPS.lastIndex -> "$viewsStartText 이상"
                viewsStartIdx == 0 -> "$viewsEndText 이하"
                else -> "$viewsStartText ~ $viewsEndText"
            }
            FilterRangeSliderCard(
                title = "조회수 범위",
                rangeSummary = viewsRangeSummary,
                isFullRange = isFullViews,
                sliderState = viewsSliderState,
                startIndex = viewsStartIdx,
                endIndex = viewsEndIdx,
                maxIndex = VIEWS_FILTER_STOPS.lastIndex,
                startDisplay = viewsStartText,
                endDisplay = viewsEndText,
                unitLabel = "조회수",
                onUpdateStart = { viewsSliderState.startValue = it.toFloat() },
                onUpdateEnd = { viewsSliderState.endValue = it.toFloat() },
            )

            Button(
                onClick = {
                    haptics.confirm()
                    val appliedMinRating = if (ratingStartIdx > 0) RATING_FILTER_STOPS[ratingStartIdx] else null
                    val appliedMaxRating = if (ratingEndIdx < RATING_FILTER_STOPS.lastIndex) {
                        RATING_FILTER_STOPS[ratingEndIdx]
                    } else {
                        null
                    }
                    val appliedMinPages = if (pageStartIdx > 0) PAGE_FILTER_STOPS[pageStartIdx] else null
                    val appliedMaxPages = if (pageEndIdx < PAGE_FILTER_STOPS.lastIndex) {
                        PAGE_FILTER_STOPS[pageEndIdx]
                    } else {
                        null
                    }
                    val appliedMinViews = if (viewsStartIdx > 0) VIEWS_FILTER_STOPS[viewsStartIdx] else null
                    val appliedMaxViews = if (viewsEndIdx < VIEWS_FILTER_STOPS.lastIndex) {
                        VIEWS_FILTER_STOPS[viewsEndIdx]
                    } else {
                        null
                    }
                    dismissSmoothly {
                        onApply(
                            selectedCategories,
                            selectedSort,
                            uploader.ifBlank { null },
                            appliedMinViews,
                            appliedMaxViews,
                            appliedMinRating,
                            appliedMaxRating,
                            appliedMinPages,
                            appliedMaxPages,
                            startDateEpoch,
                            endDateEpoch,
                        )
                    }
                },
                shape = ExpressiveShapeTokens.Pill,
                elevation = ShadowlessDefaults.buttonElevation(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Text("필터 적용")
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterRangeSliderCard(
    title: String,
    rangeSummary: String,
    isFullRange: Boolean,
    sliderState: androidx.compose.material3.RangeSliderState,
    startIndex: Int,
    endIndex: Int,
    maxIndex: Int,
    startDisplay: String,
    endDisplay: String,
    unitLabel: String,
    onUpdateStart: (Int) -> Unit,
    onUpdateEnd: (Int) -> Unit,
) {
    val haptics = LocalAppHaptics.current
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Surface(
                    shape = ExpressiveShapeTokens.Pill,
                    color = if (isFullRange) {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                ) {
                    Text(
                        text = rangeSummary,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isFullRange) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            RangeSlider(
                state = sliderState,
                onValueChange = { range ->
                    val nextStart = range.start.roundToInt().coerceIn(0, maxIndex)
                    val nextEnd = range.endInclusive.roundToInt().coerceIn(nextStart, maxIndex)
                    if (nextStart != startIndex || nextEnd != endIndex) {
                        haptics.segmentTick()
                    }
                    sliderState.startValue = range.start
                    sliderState.endValue = range.endInclusive
                },
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RangeStepperControl(
                    label = "최소",
                    valueText = startDisplay,
                    unitLabel = unitLabel,
                    canDecrease = startIndex > 0,
                    canIncrease = startIndex + 1 <= endIndex,
                    onDecrease = {
                        haptics.tick()
                        onUpdateStart((startIndex - 1).coerceAtLeast(0))
                    },
                    onIncrease = {
                        haptics.tick()
                        onUpdateStart((startIndex + 1).coerceAtMost(endIndex))
                    },
                    modifier = Modifier.weight(1f),
                )
                RangeStepperControl(
                    label = "최대",
                    valueText = endDisplay,
                    unitLabel = unitLabel,
                    canDecrease = endIndex - 1 >= startIndex,
                    canIncrease = endIndex < maxIndex,
                    onDecrease = {
                        haptics.tick()
                        onUpdateEnd((endIndex - 1).coerceAtLeast(startIndex))
                    },
                    onIncrease = {
                        haptics.tick()
                        onUpdateEnd((endIndex + 1).coerceAtMost(maxIndex))
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun RangeStepperControl(
    label: String,
    valueText: String,
    unitLabel: String,
    canDecrease: Boolean,
    canIncrease: Boolean,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = ExpressiveShapeTokens.Pill,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            FilledTonalIconButton(
                onClick = onDecrease,
                enabled = canDecrease,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = "$label $unitLabel 감소",
                    modifier = Modifier.size(16.dp),
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            FilledTonalIconButton(
                onClick = onIncrease,
                enabled = canIncrease,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "$label $unitLabel 증가",
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
