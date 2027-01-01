package com.hentaichan.app.presentation.library

import androidx.compose.ui.ExperimentalComposeUiApi
import com.hentaichan.app.di.LocalAppContainer
import com.hentaichan.app.di.appViewModel
import com.hentaichan.app.platform.AppShortcutEvent
import com.hentaichan.app.platform.LocalPlatformFilePicker
import com.hentaichan.app.platform.LocalShortcutDispatcher
import com.hentaichan.app.presentation.common.desktopDragScroll
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Size
import com.hentaichan.app.presentation.translation.TranslationSetupModalHost
import com.hentaichan.app.domain.model.BlacklistType
import com.hentaichan.app.domain.model.BookmarkFolder
import com.hentaichan.app.domain.model.BookmarkType
import com.hentaichan.app.domain.model.DownloadStatus
import com.hentaichan.app.presentation.common.ExpressiveConnectedToggleGroup
import com.hentaichan.app.presentation.common.ExpressiveEmptyState
import com.hentaichan.app.presentation.common.LocalAppHaptics
import com.hentaichan.app.presentation.common.LocalFoldPosture
import com.hentaichan.app.presentation.common.ShadowlessDefaults
import com.hentaichan.app.presentation.common.ShadowlessSnackbar
import com.hentaichan.app.presentation.common.UndoDeletionBanner
import com.hentaichan.app.presentation.common.koreanLabel
import com.hentaichan.app.presentation.theme.ExpressiveShapeTokens
import kotlinx.coroutines.launch
import java.io.File

private enum class FolderPickerPurpose {
    MOVE_BOOKMARKS,
    BOOKMARK_HISTORY,
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
fun LibraryScreen(
    onOpenDetail: (Long) -> Unit,
    onOpenReader: (galleryId: Long, startPage: Int) -> Unit,
    onNavigateToExplore: () -> Unit,
    modifier: Modifier = Modifier,
    isPrivacyModeActive: Boolean = false,
    onTogglePrivacyMode: () -> Unit = {},
    onTriggerPrivacyShield: () -> Unit = {},
    viewModel: LibraryViewModel = appViewModel { c, _ -> c.createLibraryViewModel() },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val haptics = LocalAppHaptics.current
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var editingFolder by remember { mutableStateOf<BookmarkFolder?>(null) }
    var showImportSheet by remember { mutableStateOf(false) }
    var folderPickerPurpose by remember { mutableStateOf<FolderPickerPurpose?>(null) }
    var pendingCbzExport by remember { mutableStateOf<Pair<Long, Boolean>?>(null) }
    val columns = if (LocalFoldPosture.current.supportsTwoPane) 2 else 1

    val filePicker = LocalPlatformFilePicker.current
    val shortcutDispatcher = LocalShortcutDispatcher.current

    LaunchedEffect(shortcutDispatcher) {
        shortcutDispatcher.events.collect { event ->
            when (event) {
                AppShortcutEvent.UndoDeletion -> viewModel.onIntent(LibraryIntent.UndoPendingDeletion)
                AppShortcutEvent.DeleteSelection -> if (viewModel.uiState.value.isSelectionMode) {
                    viewModel.onIntent(LibraryIntent.DeleteSelected)
                }
                else -> Unit
            }
        }
    }

    BackHandler(enabled = uiState.isSelectionMode) {
        viewModel.onIntent(LibraryIntent.ClearSelection)
    }

    val offlineStorageManager = LocalAppContainer.current.offlineStorageManager
    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                LibraryEffect.NavigateToExplore -> onNavigateToExplore()
                is LibraryEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }
    LaunchedEffect(offlineStorageManager) {
        offlineStorageManager.preTranslateNotices.collect { notice ->
            snackbarHostState.showSnackbar(notice)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 12.dp),
        ) {
            if (uiState.isSelectionMode) {
                LibrarySelectionHeader(
                    selectedCount = uiState.selectedIds.size,
                    isAllSelected = uiState.isAllVisibleSelected,
                    onClose = {
                        haptics.tick()
                        viewModel.onIntent(LibraryIntent.ClearSelection)
                    },
                    onToggleSelectAll = {
                        haptics.toggle(!uiState.isAllVisibleSelected)
                        viewModel.onIntent(LibraryIntent.ToggleSelectAll)
                    },
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "라이브러리",
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 4.dp),
                    )
                    val isDesktop = LocalAppContainer.current.environment.isDesktop
                    if (!isDesktop) {
                        Surface(
                            shape = CircleShape,
                            color = if (isPrivacyModeActive) {
                                MaterialTheme.colorScheme.tertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .combinedClickable(
                                    onClick = onTogglePrivacyMode,
                                    onLongClick = onTriggerPrivacyShield,
                                ),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isPrivacyModeActive) Icons.Rounded.VisibilityOff else Icons.Rounded.Shield,
                                    contentDescription = "프라이버시 모드 빠른 전환",
                                    tint = if (isPrivacyModeActive) {
                                        MaterialTheme.colorScheme.onTertiaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    }
                    Surface(
                        shape = ExpressiveShapeTokens.Pill,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier
                            .height(40.dp)
                            .clip(ExpressiveShapeTokens.Pill)
                            .clickable(enabled = uiState.importProgress == null) {
                                haptics.click()
                                showImportSheet = true
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FileUpload,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "가져오기",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }
            }

            uiState.importProgress?.let { progress ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val countLabel = if (progress.total > 0) {
                            " (${progress.completed}/${progress.total})"
                        } else {
                            ""
                        }
                        Text(
                            text = "가져오는 중$countLabel · ${progress.stage}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (progress.total > 0) {
                            LinearProgressIndicator(
                                progress = { (progress.completed.toFloat() / progress.total.toFloat()).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            ExpressiveConnectedToggleGroup(
                options = LibraryTab.entries,
                selected = uiState.selectedTab,
                labelProvider = { it.label },
                onSelect = { viewModel.onIntent(LibraryIntent.SelectTab(it)) },
                modifier = Modifier.padding(horizontal = 16.dp),
            )

            if (!uiState.isSelectionMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = { viewModel.onIntent(LibraryIntent.SearchQueryChanged(it)) },
                        placeholder = { Text("라이브러리 내 검색", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (uiState.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { viewModel.onIntent(LibraryIntent.SearchQueryChanged("")) }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "검색어 지우기", modifier = Modifier.size(18.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = ExpressiveShapeTokens.Pill,
                        modifier = Modifier.weight(1f),
                    )
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(bottom = 6.dp),
                ) {
                    items(LibrarySortOrder.entries, key = { it.name }) { order ->
                        FilterChip(
                            selected = uiState.sortOrder == order,
                            onClick = {
                                haptics.tick()
                                viewModel.onIntent(LibraryIntent.SelectSortOrder(order))
                            },
                            label = { Text(order.label) },
                            shape = ExpressiveShapeTokens.Pill,
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(12.dp))
            }

            when (uiState.selectedTab) {
                LibraryTab.BOOKMARKS -> BookmarksSection(
                    uiState = uiState,
                    columns = columns,
                    onIntent = viewModel::onIntent,
                    onOpenDetail = onOpenDetail,
                    onManageFolder = { editingFolder = it },
                )
                LibraryTab.HISTORY -> HistorySection(
                    uiState = uiState,
                    columns = columns,
                    onIntent = viewModel::onIntent,
                    onOpenReader = onOpenReader,
                )
                LibraryTab.DOWNLOADS -> DownloadsSection(
                    uiState = uiState,
                    columns = columns,
                    onIntent = viewModel::onIntent,
                    onOpenDetail = onOpenDetail,
                    onOpenReader = onOpenReader,
                    onRequestExportCbz = { galleryId, title, includeTrans ->
                        pendingCbzExport = galleryId to includeTrans
                        val suffix = if (includeTrans) "_translated.cbz" else ".cbz"
                        val safeName = title.replace(Regex("[^A-Za-z0-9가-힣._-]"), "_").take(36).ifBlank { "gallery_$galleryId" }
                        val req = pendingCbzExport
                        pendingCbzExport = null
                        if (req != null) {
                            filePicker.pickFileToWrite(
                                suggestedName = "$safeName$suffix",
                                mimeType = "application/vnd.comicbook+zip",
                                extension = "cbz",
                            ) { ref ->
                                if (ref != null) {
                                    viewModel.onIntent(LibraryIntent.ExportDownloadCbz(req.first, ref, req.second))
                                }
                            }
                        }
                    },
                )
                LibraryTab.BLACKLIST -> BlacklistSection(
                    uiState = uiState,
                    columns = columns,
                    onIntent = viewModel::onIntent,
                )
            }
        }

        AnimatedVisibility(
            visible = uiState.isSelectionMode,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            LibrarySelectionActionBar(
                uiState = uiState,
                onMoveBookmarks = { folderPickerPurpose = FolderPickerPurpose.MOVE_BOOKMARKS },
                onBookmarkHistory = { folderPickerPurpose = FolderPickerPurpose.BOOKMARK_HISTORY },
                onIntent = viewModel::onIntent,
            )
        }

        if (uiState.selectedTab == LibraryTab.BOOKMARKS && !uiState.isSelectionMode) {
            FloatingActionButton(
                onClick = {
                    haptics.click()
                    showCreateFolderDialog = true
                },
                shape = MaterialShapes.Cookie9Sided.toShape(),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                elevation = ShadowlessDefaults.fabElevation(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(
                        end = 20.dp,
                        bottom = if (uiState.undoBanner != null) 92.dp else 20.dp,
                    )
                    .size(60.dp),
            ) {
                Icon(Icons.Rounded.CreateNewFolder, contentDescription = "새 폴더 추가")
            }
        }

        AnimatedVisibility(
            visible = uiState.undoBanner != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    bottom = if (uiState.isSelectionMode) 82.dp else 14.dp,
                ),
        ) {
            uiState.undoBanner?.let { banner ->
                UndoDeletionBanner(
                    banner = banner,
                    onUndo = { viewModel.onIntent(LibraryIntent.UndoPendingDeletion) },
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            snackbar = { ShadowlessSnackbar(it) },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    bottom = when {
                        uiState.isSelectionMode && uiState.undoBanner != null -> 154.dp
                        uiState.isSelectionMode || uiState.undoBanner != null -> 82.dp
                        else -> 12.dp
                    },
                ),
        )
    }

    folderPickerPurpose?.let { purpose ->
        BatchFolderPickerSheet(
            title = if (purpose == FolderPickerPurpose.MOVE_BOOKMARKS) {
                "이동할 폴더 선택"
            } else {
                "북마크할 폴더 선택"
            },
            folders = uiState.folders,
            onDismiss = { folderPickerPurpose = null },
            onSelectFolder = { folderId ->
                haptics.confirm()
                when (purpose) {
                    FolderPickerPurpose.MOVE_BOOKMARKS ->
                        viewModel.onIntent(LibraryIntent.MoveSelectedBookmarksToFolder(folderId))
                    FolderPickerPurpose.BOOKMARK_HISTORY ->
                        viewModel.onIntent(LibraryIntent.BookmarkSelectedHistoryToFolder(folderId))
                }
                folderPickerPurpose = null
            },
        )
    }

    if (showImportSheet) {
        ExternalImportBottomSheet(
            onDismiss = { showImportSheet = false },
            onPickBookmarks = {
                showImportSheet = false
                filePicker.pickFileToRead(listOf("*/*"), listOf("json", "db", "sqlite", "sqlite3", "txt")) { ref ->
                    if (ref != null) viewModel.onIntent(LibraryIntent.ImportExternalBookmarks(ref))
                }
            },
            onPickMangaFolder = {
                showImportSheet = false
                filePicker.pickDirectory { ref ->
                    if (ref != null) viewModel.onIntent(LibraryIntent.ImportExternalFolder(ref))
                }
            },
            onPickMangaArchives = {
                showImportSheet = false
                filePicker.pickMultipleFilesToRead(
                    listOf("application/zip", "application/vnd.comicbook+zip", "*/*"),
                    listOf("cbz", "zip"),
                ) { refs ->
                    if (refs.isNotEmpty()) viewModel.onIntent(LibraryIntent.ImportExternalArchives(refs))
                }
            },
        )
    }

    if (uiState.isTranslationSetupOpen) {
        TranslationSetupModalHost(
            errorBannerMessage = uiState.translationSetupErrorMessage,
            onReady = { viewModel.onIntent(LibraryIntent.OnTranslationSetupReady) },
            onDismiss = { viewModel.onIntent(LibraryIntent.DismissTranslationSetup) },
        )
    }

    editingFolder?.let { folder ->
        var renamed by remember(folder.id) { mutableStateOf(folder.name) }
        AlertDialog(
            onDismissRequest = { editingFolder = null },
            tonalElevation = 0.dp,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("북마크 폴더 관리") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = renamed,
                        onValueChange = { renamed = it.take(64) },
                        label = { Text("폴더 이름") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (uiState.folders.size > 1) {
                        TextButton(
                            onClick = {
                                haptics.reject()
                                viewModel.onIntent(LibraryIntent.DeleteFolder(folder.id))
                                editingFolder = null
                            },
                        ) {
                            Text("이 폴더 삭제 (안의 북마크 포함)", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (renamed.isNotBlank()) {
                            haptics.confirm()
                            viewModel.onIntent(LibraryIntent.RenameFolder(folder.id, renamed))
                            editingFolder = null
                        }
                    },
                ) {
                    Text("이름 저장")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingFolder = null }) { Text("닫기") }
            },
        )
    }

    if (showCreateFolderDialog) {
        var folderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            tonalElevation = 0.dp,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("새 북마크 폴더") },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it.take(64) },
                    label = { Text("폴더 이름") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (folderName.isNotBlank()) {
                            haptics.confirm()
                            viewModel.onIntent(LibraryIntent.CreateFolder(folderName))
                            showCreateFolderDialog = false
                        }
                    },
                ) {
                    Text("생성")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateFolderDialog = false }) {
                    Text("취소")
                }
            },
        )
    }
}

@Composable
private fun LibrarySelectionHeader(
    selectedCount: Int,
    isAllSelected: Boolean,
    onClose: () -> Unit,
    onToggleSelectAll: () -> Unit,
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "선택 취소",
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
                Text(
                    text = "${selectedCount}개 선택됨",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            TextButton(onClick = onToggleSelectAll) {
                Icon(
                    imageVector = Icons.Rounded.SelectAll,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(if (isAllSelected) "전체 해제" else "전체 선택")
            }
        }
    }
}

@Composable
private fun LibrarySelectionActionBar(
    uiState: LibraryUiState,
    onMoveBookmarks: () -> Unit,
    onBookmarkHistory: () -> Unit,
    onIntent: (LibraryIntent) -> Unit,
) {
    val haptics = LocalAppHaptics.current
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (uiState.selectedTab) {
                LibraryTab.BOOKMARKS -> {
                    val hasGalleryBookmarks = uiState.visibleBookmarks.any {
                        it.id in uiState.selectedIds && it.type == BookmarkType.GALLERY && it.galleryId != null
                    }
                    SelectionActionPillButton(
                        icon = Icons.AutoMirrored.Rounded.DriveFileMove,
                        label = "이동",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        onClick = {
                            haptics.click()
                            onMoveBookmarks()
                        },
                        modifier = Modifier.weight(1f),
                    )
                    if (hasGalleryBookmarks) {
                        SelectionActionPillButton(
                            icon = Icons.Rounded.Download,
                            label = "다운로드",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            onClick = {
                                haptics.confirm()
                                onIntent(LibraryIntent.DownloadSelectedBookmarks)
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    SelectionActionPillButton(
                        icon = Icons.Rounded.Delete,
                        label = "삭제",
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        onClick = {
                            haptics.reject()
                            onIntent(LibraryIntent.DeleteSelected)
                        },
                        modifier = Modifier.weight(1f),
                    )
                }

                LibraryTab.HISTORY -> {
                    SelectionActionPillButton(
                        icon = Icons.Rounded.BookmarkAdd,
                        label = "북마크",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        onClick = {
                            haptics.click()
                            onBookmarkHistory()
                        },
                        modifier = Modifier.weight(1f),
                    )
                    SelectionActionPillButton(
                        icon = Icons.Rounded.Delete,
                        label = "삭제",
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        onClick = {
                            haptics.reject()
                            onIntent(LibraryIntent.DeleteSelected)
                        },
                        modifier = Modifier.weight(1f),
                    )
                }

                LibraryTab.DOWNLOADS -> {
                    val selectedDownloads = uiState.downloads.filter { it.galleryId in uiState.selectedIds }
                    val canPause = selectedDownloads.any {
                        it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED
                    }
                    val canResume = selectedDownloads.any {
                        it.status == DownloadStatus.PAUSED || it.status == DownloadStatus.FAILED
                    }
                    if (canResume) {
                        SelectionActionPillButton(
                            icon = Icons.Rounded.PlayArrow,
                            label = "재개",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            onClick = {
                                haptics.confirm()
                                onIntent(LibraryIntent.ResumeSelectedDownloads)
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (canPause) {
                        SelectionActionPillButton(
                            icon = Icons.Rounded.Pause,
                            label = "일시정지",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            onClick = {
                                haptics.tick()
                                onIntent(LibraryIntent.PauseSelectedDownloads)
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    SelectionActionPillButton(
                        icon = Icons.Rounded.Delete,
                        label = "삭제",
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        onClick = {
                            haptics.reject()
                            onIntent(LibraryIntent.DeleteSelected)
                        },
                        modifier = Modifier.weight(1f),
                    )
                }

                LibraryTab.BLACKLIST -> {
                    SelectionActionPillButton(
                        icon = Icons.Rounded.Delete,
                        label = "차단 해제 (${uiState.selectedIds.size})",
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        onClick = {
                            haptics.reject()
                            onIntent(LibraryIntent.DeleteSelected)
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectionActionPillButton(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CircleShape,
        color = containerColor,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = modifier
            .height(44.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExternalImportBottomSheet(
    onDismiss: () -> Unit,
    onPickBookmarks: () -> Unit,
    onPickMangaFolder: () -> Unit,
    onPickMangaArchives: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val haptics = LocalAppHaptics.current

    fun dismissSmoothly(afterHide: () -> Unit = onDismiss) {
        scope.launch { sheetState.hide() }.invokeOnCompletion { afterHide() }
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
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("다른 앱에서 가져오기", style = MaterialTheme.typography.titleLarge)
            Text(
                text = "Mihon · Tachiyomi · Violet · EhViewer 백업 파일이나 다운로드 폴더·CBZ를 가져옵니다.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))

            ListItem(
                onClick = {
                    haptics.click()
                    dismissSmoothly(onPickBookmarks)
                },
                leadingContent = {
                    Icon(
                        imageVector = Icons.Rounded.Bookmarks,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                },
                supportingContent = {
                    Text(".tachibk, .proto.gz, .db(SQLite), .json, HTML, URL 목록 지원")
                },
            ) {
                Text("다른 앱 북마크 · 백업 가져오기", style = MaterialTheme.typography.titleSmall)
            }

            ListItem(
                onClick = {
                    haptics.click()
                    dismissSmoothly(onPickMangaFolder)
                },
                leadingContent = {
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                    )
                },
                supportingContent = {
                    Text("다른 앱의 만화 다운로드 폴더를 선택하면 하위 작품과 CBZ를 일괄 가져옵니다.")
                },
            ) {
                Text("다운로드 폴더 가져오기", style = MaterialTheme.typography.titleSmall)
            }

            ListItem(
                onClick = {
                    haptics.click()
                    dismissSmoothly(onPickMangaArchives)
                },
                leadingContent = {
                    Icon(
                        imageVector = Icons.Rounded.FolderZip,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                    )
                },
                supportingContent = {
                    Text(".cbz 또는 .zip 만화 파일을 여러 개 선택해 오프라인 보관함에 추가합니다.")
                },
            ) {
                Text("만화 압축 파일(.cbz · .zip) 가져오기", style = MaterialTheme.typography.titleSmall)
            }

            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { dismissSmoothly() },
                shape = ExpressiveShapeTokens.Pill,
                elevation = ShadowlessDefaults.buttonElevation(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Text("닫기")
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BatchFolderPickerSheet(
    title: String,
    folders: List<BookmarkFolder>,
    onDismiss: () -> Unit,
    onSelectFolder: (Long) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    fun dismissSmoothly(afterHide: () -> Unit = onDismiss) {
        scope.launch { sheetState.hide() }.invokeOnCompletion { afterHide() }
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
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            folders.forEach { folder ->
                ListItem(
                    onClick = { dismissSmoothly { onSelectFolder(folder.id) } },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Rounded.Folder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    },
                ) {
                    Text(folder.name, style = MaterialTheme.typography.bodyLarge)
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { dismissSmoothly() },
                shape = ExpressiveShapeTokens.Pill,
                elevation = ShadowlessDefaults.buttonElevation(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Text("닫기")
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SelectionCheckIndicator(selected: Boolean) {
    Box(
        modifier = Modifier.size(40.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = if (selected) "선택됨" else "선택 안 됨",
            tint = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outline
            },
            modifier = Modifier.size(24.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookmarksSection(
    uiState: LibraryUiState,
    columns: Int,
    onIntent: (LibraryIntent) -> Unit,
    onOpenDetail: (Long) -> Unit,
    onManageFolder: (BookmarkFolder) -> Unit,
) {
    val haptics = LocalAppHaptics.current
    val visibleBookmarks = uiState.visibleBookmarks

    Column(modifier = Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item(key = "all") {
                FilterChip(
                    selected = uiState.selectedFolderId == null,
                    onClick = {
                        if (uiState.selectedFolderId != null) haptics.tick()
                        onIntent(LibraryIntent.SelectFolder(null))
                    },
                    label = { Text("전체 (${uiState.bookmarks.size})") },
                    shape = ExpressiveShapeTokens.Pill,
                )
            }
            items(uiState.folders, key = { it.id }) { folder ->
                val count = uiState.bookmarkCountByFolder[folder.id] ?: 0
                val isSelected = uiState.selectedFolderId == folder.id
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        if (!isSelected) haptics.tick()
                        onIntent(LibraryIntent.SelectFolder(folder.id))
                    },
                    label = { Text("${folder.name} ($count)") },
                    trailingIcon = if (isSelected) {
                        {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .clickable { onManageFolder(folder) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "폴더 관리",
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    } else {
                        null
                    },
                    shape = ExpressiveShapeTokens.Pill,
                )
            }
        }

        if (visibleBookmarks.isEmpty()) {
            ExpressiveEmptyState(
                icon = Icons.Rounded.Bookmarks,
                title = "저장된 북마크가 없습니다",
                subtitle = "작품 상세 화면에서 폴더별로 북마크를 추가해 보세요.",
            )
        } else {
            val bookmarkGridState = rememberLazyGridState()
            LazyVerticalGrid(
                state = bookmarkGridState,
                columns = GridCells.Fixed(columns),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.desktopDragScroll(bookmarkGridState),
            ) {
                gridItems(visibleBookmarks, key = { it.id }) { item ->
                    val isSelected = item.id in uiState.selectedIds
                    val cardColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        label = "bookmarkCardBg",
                    )
                    val cardShape = RoundedCornerShape(24.dp)

                    Card(
                        shape = cardShape,
                        colors = CardDefaults.cardColors(containerColor = cardColor),
                        border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                        elevation = ShadowlessDefaults.cardElevation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .combinedClickable(
                                onClick = {
                                    if (uiState.isSelectionMode) {
                                        haptics.toggle(!isSelected)
                                        onIntent(LibraryIntent.ToggleSelection(item.id))
                                    } else if (item.type == BookmarkType.GALLERY && item.galleryId != null) {
                                        onOpenDetail(item.galleryId)
                                    } else {
                                        onIntent(LibraryIntent.SearchBookmarkTarget(item))
                                    }
                                },
                                onLongClick = {
                                    haptics.longPress()
                                    onIntent(LibraryIntent.ToggleSelection(item.id))
                                },
                            ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (item.thumbUrl.isNotBlank()) {
                                val thumbContext = LocalPlatformContext.current
                                val thumbRequest = remember(thumbContext, item.thumbUrl) {
                                    ImageRequest.Builder(thumbContext)
                                        .data(item.thumbUrl)
                                        .size(Size(180, 250))
                                        .precision(Precision.INEXACT)
                                        .build()
                                }
                                AsyncImage(
                                    model = thumbRequest,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(width = 56.dp, height = 78.dp)
                                        .clip(MaterialTheme.shapes.medium),
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                val displayTitle = if (item.type == BookmarkType.TAG) {
                                    uiState.localizedTags[item.targetKey]?.takeIf { it.isNotBlank() } ?: item.title
                                } else {
                                    item.title
                                }
                                Text(
                                    text = displayTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = when (item.type) {
                                        BookmarkType.GALLERY -> "${item.category.koreanLabel()} · ${item.fileCount}P"
                                        BookmarkType.ARTIST -> "작가 · ${item.targetKey}"
                                        BookmarkType.TAG -> "태그 · ${item.targetKey}"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (uiState.isSelectionMode) {
                                SelectionCheckIndicator(selected = isSelected)
                            } else {
                                IconButton(onClick = { onIntent(LibraryIntent.DeleteBookmark(item.id)) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "삭제")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistorySection(
    uiState: LibraryUiState,
    columns: Int,
    onIntent: (LibraryIntent) -> Unit,
    onOpenReader: (Long, Int) -> Unit,
) {
    val haptics = LocalAppHaptics.current
    val visibleHistory = uiState.visibleHistory

    Column(modifier = Modifier.fillMaxSize()) {
        if (visibleHistory.isNotEmpty() && !uiState.isSelectionMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = { onIntent(LibraryIntent.ClearAllHistory) }) {
                    Text("전체 기록 삭제", color = MaterialTheme.colorScheme.error)
                }
            }
        }
        if (visibleHistory.isEmpty()) {
            ExpressiveEmptyState(
                icon = Icons.Rounded.History,
                title = "읽기 기록이 없습니다",
                subtitle = "작품을 열람하면 마지막 페이지가 자동으로 저장됩니다.",
            )
        } else {
            val historyGridState = rememberLazyGridState()
            LazyVerticalGrid(
                state = historyGridState,
                columns = GridCells.Fixed(columns),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.desktopDragScroll(historyGridState),
            ) {
                gridItems(visibleHistory, key = { it.galleryId }) { item ->
                    val isSelected = item.galleryId in uiState.selectedIds
                    val cardColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        label = "historyCardBg",
                    )
                    val cardShape = RoundedCornerShape(24.dp)

                    Card(
                        shape = cardShape,
                        colors = CardDefaults.cardColors(containerColor = cardColor),
                        border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                        elevation = ShadowlessDefaults.cardElevation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .combinedClickable(
                                onClick = {
                                    if (uiState.isSelectionMode) {
                                        haptics.toggle(!isSelected)
                                        onIntent(LibraryIntent.ToggleSelection(item.galleryId))
                                    } else {
                                        onOpenReader(item.galleryId, item.lastReadPage)
                                    }
                                },
                                onLongClick = {
                                    haptics.longPress()
                                    onIntent(LibraryIntent.ToggleSelection(item.galleryId))
                                },
                            ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            val thumbContext = LocalPlatformContext.current
                            val thumbRequest = remember(thumbContext, item.thumbUrl) {
                                ImageRequest.Builder(thumbContext)
                                    .data(item.thumbUrl)
                                    .size(Size(180, 250))
                                    .precision(Precision.INEXACT)
                                    .build()
                            }
                            AsyncImage(
                                model = thumbRequest,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 56.dp, height = 78.dp)
                                    .clip(MaterialTheme.shapes.medium),
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Surface(
                                    shape = ExpressiveShapeTokens.Pill,
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                ) {
                                    Text(
                                        text = "p.${item.lastReadPage + 1} / ${item.fileCount}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                            if (uiState.isSelectionMode) {
                                SelectionCheckIndicator(selected = isSelected)
                            } else {
                                IconButton(onClick = { onIntent(LibraryIntent.DeleteHistory(item.galleryId)) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "기록 삭제")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DownloadsSection(
    uiState: LibraryUiState,
    columns: Int,
    onIntent: (LibraryIntent) -> Unit,
    onOpenDetail: (Long) -> Unit,
    onOpenReader: (Long, Int) -> Unit,
    onRequestExportCbz: (galleryId: Long, title: String, includeTranslations: Boolean) -> Unit,
) {
    val haptics = LocalAppHaptics.current
    val visibleDownloads = uiState.visibleDownloads

    if (visibleDownloads.isEmpty()) {
        ExpressiveEmptyState(
            icon = Icons.Rounded.DownloadDone,
            title = "오프라인 작품이 없습니다",
            subtitle = "다운로드한 작품은 기기 갤러리에 노출되지 않고 안전하게 격리됩니다.",
        )
        return
    }

    val downloadGridState = rememberLazyGridState()
    LazyVerticalGrid(
        state = downloadGridState,
        columns = GridCells.Fixed(columns),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.desktopDragScroll(downloadGridState),
    ) {
        gridItems(visibleDownloads, key = { it.galleryId }) { item ->
            val coverUri = remember(item.coverPath) {
                item.coverPath.takeIf { it.isNotBlank() }?.let { File(it).toURI().toString() }
            }
            val resumePage = uiState.lastReadPageByGallery[item.galleryId] ?: 0
            var menuExpanded by remember(item.galleryId) { mutableStateOf(false) }
            val isSelected = item.galleryId in uiState.selectedIds
            val cardColor by animateColorAsState(
                targetValue = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                label = "downloadCardBg",
            )
            val cardShape = RoundedCornerShape(24.dp)

            Card(
                shape = cardShape,
                colors = CardDefaults.cardColors(containerColor = cardColor),
                border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                elevation = ShadowlessDefaults.cardElevation(),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .combinedClickable(
                        onClick = {
                            if (uiState.isSelectionMode) {
                                haptics.toggle(!isSelected)
                                onIntent(LibraryIntent.ToggleSelection(item.galleryId))
                            } else if (item.status == DownloadStatus.COMPLETED) {
                                onOpenReader(item.galleryId, resumePage)
                            }
                        },
                        onLongClick = {
                            haptics.longPress()
                            onIntent(LibraryIntent.ToggleSelection(item.galleryId))
                        },
                    ),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (coverUri != null) {
                            val coverContext = LocalPlatformContext.current
                            val coverRequest = remember(coverContext, coverUri) {
                                ImageRequest.Builder(coverContext)
                                    .data(coverUri)
                                    .size(Size(180, 250))
                                    .precision(Precision.INEXACT)
                                    .build()
                            }
                            AsyncImage(
                                model = coverRequest,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 56.dp, height = 78.dp)
                                    .clip(MaterialTheme.shapes.medium),
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val resumeSuffix = if (resumePage > 0) " · p.${resumePage + 1}" else ""
                            Text(
                                text = "${item.status.koreanLabel()} · ${item.downloadedPages}/${item.fileCount}P$resumeSuffix",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (uiState.isSelectionMode) {
                            SelectionCheckIndicator(selected = isSelected)
                        } else {
                            when (item.status) {
                                DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> {
                                    IconButton(onClick = { onIntent(LibraryIntent.PauseDownload(item.galleryId)) }) {
                                        Icon(Icons.Rounded.Pause, contentDescription = "일시정지")
                                    }
                                }
                                DownloadStatus.PAUSED, DownloadStatus.FAILED -> {
                                    IconButton(onClick = { onIntent(LibraryIntent.ResumeDownload(item.galleryId)) }) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = "재개")
                                    }
                                }
                                DownloadStatus.COMPLETED -> Unit
                            }
                            Box {
                                IconButton(onClick = { menuExpanded = true }) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "더보기")
                                }
                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("작품 상세 보기") },
                                        onClick = {
                                            menuExpanded = false
                                            onOpenDetail(item.galleryId)
                                        },
                                    )
                                    if (item.status == DownloadStatus.COMPLETED) {
                                        DropdownMenuItem(
                                            text = { Text("전체 페이지 사전 번역") },
                                            onClick = {
                                                menuExpanded = false
                                                onIntent(LibraryIntent.PreTranslateDownload(item.galleryId))
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("원본 CBZ 내보내기") },
                                            onClick = {
                                                menuExpanded = false
                                                onRequestExportCbz(item.galleryId, item.title, false)
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("번역본 CBZ 내보내기") },
                                            onClick = {
                                                menuExpanded = false
                                                onRequestExportCbz(item.galleryId, item.title, true)
                                            },
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("삭제", color = MaterialTheme.colorScheme.error) },
                                        onClick = {
                                            menuExpanded = false
                                            onIntent(LibraryIntent.DeleteDownload(item.galleryId))
                                        },
                                    )
                                }
                            }
                        }
                    }
                    if (item.fileCount > 0 && item.status != DownloadStatus.COMPLETED) {
                        LinearProgressIndicator(
                            progress = { item.downloadedPages.toFloat() / item.fileCount.toFloat() },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BlacklistSection(
    uiState: LibraryUiState,
    columns: Int,
    onIntent: (LibraryIntent) -> Unit,
) {
    val haptics = LocalAppHaptics.current
    var inputValue by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(BlacklistType.TAG) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!uiState.isSelectionMode) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = selectedType == BlacklistType.TAG,
                    onClick = { selectedType = BlacklistType.TAG },
                    label = { Text("태그") },
                    shape = ExpressiveShapeTokens.Pill,
                )
                FilterChip(
                    selected = selectedType == BlacklistType.UPLOADER,
                    onClick = { selectedType = BlacklistType.UPLOADER },
                    label = { Text("업로더") },
                    shape = ExpressiveShapeTokens.Pill,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = inputValue,
                    onValueChange = { inputValue = it.take(128) },
                    placeholder = {
                        Text(
                            text = if (selectedType == BlacklistType.TAG) "예: other:ai_generated" else "업로더 이름",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.weight(1f),
                )
                FilledTonalButton(
                    onClick = {
                        if (inputValue.isNotBlank()) {
                            haptics.confirm()
                            onIntent(LibraryIntent.AddBlacklist(selectedType, inputValue))
                            inputValue = ""
                        }
                    },
                    shape = ExpressiveShapeTokens.Pill,
                    elevation = ShadowlessDefaults.buttonElevation(),
                ) {
                    Text("차단")
                }
            }
        }

        val visibleBlacklist = uiState.visibleBlacklist
        if (visibleBlacklist.isEmpty()) {
            ExpressiveEmptyState(
                icon = Icons.Rounded.Block,
                title = "차단 목록이 비어 있습니다",
                subtitle = "원치 않는 태그나 업로더를 로컬에서 영구 숨김 처리할 수 있습니다.",
            )
        } else {
            val blacklistGridState = rememberLazyGridState()
            LazyVerticalGrid(
                state = blacklistGridState,
                columns = GridCells.Fixed(columns),
                contentPadding = PaddingValues(bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.desktopDragScroll(blacklistGridState),
            ) {
                gridItems(visibleBlacklist, key = { it.id }) { entry ->
                    val isSelected = entry.id in uiState.selectedIds
                    val cardColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        label = "blacklistCardBg",
                    )
                    val cardShape = RoundedCornerShape(20.dp)

                    Card(
                        shape = cardShape,
                        colors = CardDefaults.cardColors(containerColor = cardColor),
                        border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                        elevation = ShadowlessDefaults.cardElevation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .combinedClickable(
                                onClick = {
                                    if (uiState.isSelectionMode) {
                                        haptics.toggle(!isSelected)
                                        onIntent(LibraryIntent.ToggleSelection(entry.id))
                                    }
                                },
                                onLongClick = {
                                    haptics.longPress()
                                    onIntent(LibraryIntent.ToggleSelection(entry.id))
                                },
                            ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                val localized = if (entry.type == BlacklistType.TAG) {
                                    uiState.localizedTags[entry.value]?.takeIf { it.isNotBlank() }
                                } else {
                                    null
                                }
                                Text(
                                    text = localized ?: entry.value,
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Text(
                                    text = when {
                                        entry.type == BlacklistType.TAG && localized != null ->
                                            "차단 태그 · ${entry.value}"
                                        entry.type == BlacklistType.TAG -> "차단 태그"
                                        else -> "차단 업로더"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (uiState.isSelectionMode) {
                                SelectionCheckIndicator(selected = isSelected)
                            } else {
                                IconButton(onClick = { onIntent(LibraryIntent.RemoveBlacklist(entry.id)) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "차단 해제")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
