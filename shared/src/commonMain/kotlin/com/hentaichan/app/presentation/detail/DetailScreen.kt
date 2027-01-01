package com.hentaichan.app.presentation.detail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import coil3.compose.LocalPlatformContext
import com.hentaichan.app.di.LocalAppContainer
import com.hentaichan.app.di.appViewModel
import com.hentaichan.app.platform.LocalDesktopTitleBarInset
import com.hentaichan.app.presentation.common.desktopDragScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Size
import com.hentaichan.app.domain.model.DownloadStatus
import com.hentaichan.app.domain.model.Gallery
import com.hentaichan.app.domain.model.GalleryDetail
import com.hentaichan.app.domain.model.GalleryTag
import com.hentaichan.app.domain.model.ServerConfig
import com.hentaichan.app.domain.search.TagFallbackTranslator
import kotlinx.coroutines.launch
import com.hentaichan.app.presentation.common.LocalAppHaptics
import com.hentaichan.app.presentation.common.LocalFoldPosture
import com.hentaichan.app.presentation.common.ShadowlessDefaults
import com.hentaichan.app.presentation.common.ShadowlessSnackbar
import com.hentaichan.app.presentation.common.UndoDeletionBanner
import com.hentaichan.app.presentation.common.formatByteSize
import com.hentaichan.app.presentation.common.koreanLabel
import com.hentaichan.app.presentation.common.namespaceContainerColor
import com.hentaichan.app.presentation.common.namespaceContentColor
import com.hentaichan.app.presentation.common.namespaceKoreanLabel
import com.hentaichan.app.presentation.theme.ExpressiveShapeTokens
import com.hentaichan.app.presentation.translation.TranslationSetupModalHost

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DetailScreen(
    onBack: () -> Unit,
    onOpenReader: (galleryId: Long, startPage: Int) -> Unit,
    onOpenGallery: (galleryId: Long) -> Unit,
    onNavigateToExplore: () -> Unit,
    galleryIdOverride: Long? = null,
    isEmbeddedPane: Boolean = false,
    viewModel: DetailViewModel = appViewModel(
        key = when {
            isEmbeddedPane -> "detail_embedded"
            galleryIdOverride != null -> "detail_$galleryIdOverride"
            else -> null
        },
    ) { c, h -> c.createDetailViewModel(h) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val foldPosture = LocalFoldPosture.current
    val haptics = LocalAppHaptics.current
    val environment = LocalAppContainer.current.environment
    val platformContext = LocalPlatformContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(galleryIdOverride) {
        if (galleryIdOverride != null && galleryIdOverride != 0L) {
            viewModel.selectGallery(galleryIdOverride)
        }
    }

    LaunchedEffect(uiState.detail?.gallery?.id, uiState.lastReadPage, uiState.isIncognitoMode) {
        val pages = uiState.detail?.pages ?: return@LaunchedEffect
        if (pages.isEmpty()) return@LaunchedEffect
        val imageLoader = SingletonImageLoader.get(platformContext)
        val start = (uiState.lastReadPage ?: 0).coerceIn(0, pages.lastIndex)
        val end = (start + 2).coerceAtMost(pages.lastIndex)
        for (idx in start..end) {
            val page = pages[idx]
            val request = ImageRequest.Builder(platformContext)
                .data(page.image.url)
                .precision(Precision.INEXACT)
                .size(Size(2200, 3200))
                .apply {
                    if (uiState.isIncognitoMode) diskCachePolicy(CachePolicy.DISABLED)
                }
                .build()
            imageLoader.enqueue(request)
        }
    }

    val offlineStorageManager = LocalAppContainer.current.offlineStorageManager
    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                DetailEffect.NavigateToExplore -> onNavigateToExplore()
                is DetailEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }
    LaunchedEffect(offlineStorageManager) {
        offlineStorageManager.preTranslateNotices.collect { notice ->
            snackbarHostState.showSnackbar(notice)
        }
    }

    Scaffold(
        containerColor = if (isEmbeddedPane) {
            MaterialTheme.colorScheme.surfaceContainerLowest
        } else {
            MaterialTheme.colorScheme.surface
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            val topInset = if (isEmbeddedPane) 0.dp else LocalDesktopTitleBarInset.current
            TopAppBar(
                windowInsets = if (isEmbeddedPane) WindowInsets(0, 0, 0, 0) else TopAppBarDefaults.windowInsets,
                modifier = if (topInset > 0.dp) Modifier.padding(top = topInset) else Modifier,
                title = {
                    Text(
                        text = uiState.detail?.gallery?.title ?: "작품 상세",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    if (!isEmbeddedPane) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "뒤로")
                        }
                    }
                },
                actions = {
                    uiState.detail?.gallery?.takeIf { it.id > 0L }?.let { gallery ->
                        IconButton(
                            onClick = {
                                haptics.click()
                                val shareUrl = "${ServerConfig.BASE_URL}/r/${gallery.id}"
                                val opened = environment.shareText(gallery.title, "${gallery.title}\n$shareUrl")
                                if (!opened) {
                                    scope.launch { snackbarHostState.showSnackbar("작품 링크를 클립보드에 복사했습니다.") }
                                }
                            },
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = "작품 공유")
                        }
                    }
                    if (isEmbeddedPane) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.Rounded.Close, contentDescription = "상세 패널 닫기")
                        }
                    }
                },
            )
        },
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                snackbar = { ShadowlessSnackbar(it) },
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 84.dp),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when {
                uiState.isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        ContainedLoadingIndicator()
                    }
                }
                uiState.errorMessage != null -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(24.dp),
                        ) {
                            Text(uiState.errorMessage ?: "오류 발생", style = MaterialTheme.typography.bodyLarge)
                            Button(
                                onClick = { viewModel.onIntent(DetailIntent.Retry) },
                                shape = ExpressiveShapeTokens.Pill,
                                elevation = ShadowlessDefaults.buttonElevation(),
                            ) {
                                Text("다시 시도")
                            }
                        }
                    }
                }
                uiState.detail != null -> {
                    DetailContent(
                        uiState = uiState,
                        detail = uiState.detail!!,
                        useTwoColumnLayout = !isEmbeddedPane && foldPosture.supportsTwoPane,
                        onOpenNewerVersion = onOpenGallery,
                        onOpenPage = { pageIdx ->
                            haptics.click()
                            onOpenReader(uiState.detail!!.gallery.id, pageIdx)
                        },
                        onCopyGalleryId = { id ->
                            environment.copyToClipboard("gallery_id", id.toString())
                            haptics.confirm()
                            scope.launch {
                                snackbarHostState.showSnackbar("작품 번호 #${id}를 복사했습니다.")
                            }
                        },
                        onIntent = viewModel::onIntent,
                        modifier = Modifier.fillMaxSize(),
                    )

                    DetailBottomActionBar(
                        uiState = uiState,
                        detail = uiState.detail!!,
                        isEmbeddedPane = isEmbeddedPane,
                        onRead = {
                            haptics.click()
                            val startPage = uiState.lastReadPage ?: 0
                            onOpenReader(uiState.detail!!.gallery.id, startPage)
                        },
                        onBookmark = {
                            haptics.click()
                            viewModel.onIntent(DetailIntent.OpenBookmarkSheet)
                        },
                        onPreTranslate = {
                            haptics.confirm()
                            viewModel.onIntent(DetailIntent.StartPreTranslate)
                        },
                        onDownload = {
                            haptics.confirm()
                            viewModel.onIntent(DetailIntent.ToggleDownload)
                        },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )

                    AnimatedVisibility(
                        visible = uiState.undoBanner != null,
                        enter = fadeIn() + slideInVertically { it / 2 },
                        exit = fadeOut() + slideOutVertically { it / 2 },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .then(if (isEmbeddedPane) Modifier else Modifier.navigationBarsPadding())
                            .padding(start = 20.dp, end = 20.dp, bottom = 92.dp),
                    ) {
                        uiState.undoBanner?.let { banner ->
                            UndoDeletionBanner(
                                banner = banner,
                                onUndo = { viewModel.onIntent(DetailIntent.UndoPendingDeletion) },
                            )
                        }
                    }
                }
            }
        }
    }

    uiState.selectedTagForMenu?.let { tag ->
        TagContextMenuBottomSheet(
            tag = tag,
            localizedName = uiState.localizedTags[tag.canonical],
            onDismiss = { viewModel.onIntent(DetailIntent.DismissTagMenu) },
            onSearchOnly = {
                haptics.confirm()
                viewModel.onIntent(DetailIntent.SearchOnlyTag(tag))
            },
            onInclude = {
                haptics.confirm()
                viewModel.onIntent(DetailIntent.IncludeTagInSearch(tag))
            },
            onExclude = {
                haptics.confirm()
                viewModel.onIntent(DetailIntent.ExcludeTagFromSearch(tag))
            },
            onBlock = {
                haptics.reject()
                viewModel.onIntent(DetailIntent.BlockTagPermanently(tag))
            },
        )
    }

    if (uiState.isBookmarkSheetOpen) {
        BookmarkFolderBottomSheet(
            uiState = uiState,
            onDismiss = { viewModel.onIntent(DetailIntent.CloseBookmarkSheet) },
            onToggleFolder = { viewModel.onIntent(DetailIntent.ToggleFolderBookmark(it)) },
            onCreateFolder = { viewModel.onIntent(DetailIntent.CreateFolderAndBookmark(it)) },
            onBookmarkTargetTag = { viewModel.onIntent(DetailIntent.BookmarkTargetTag(it)) },
        )
    }

    if (uiState.isTranslationSetupOpen) {
        TranslationSetupModalHost(
            errorBannerMessage = uiState.translationSetupErrorMessage,
            onReady = { viewModel.onIntent(DetailIntent.OnTranslationSetupReady) },
            onDismiss = { viewModel.onIntent(DetailIntent.DismissTranslationSetup) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailContent(
    uiState: DetailUiState,
    detail: GalleryDetail,
    useTwoColumnLayout: Boolean,
    onOpenNewerVersion: (Long) -> Unit,
    onOpenPage: (Int) -> Unit,
    onCopyGalleryId: (Long) -> Unit,
    onIntent: (DetailIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val gallery = detail.gallery
    val coverModel = remember(gallery, uiState.thumbServerUrl) {
        gallery.originalThumbUrl.takeIf { it.startsWith("file://") }
            ?: gallery.coverThumbnailUrl(uiState.thumbServerUrl)
    }
    val groupedTags = remember(gallery.tags) {
        gallery.tags.groupBy { it.namespace }
    }

    if (useTwoColumnLayout) {
        Row(
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            val leftScrollState = rememberScrollState()
            val rightScrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .weight(0.45f)
                    .desktopDragScroll(leftScrollState)
                    .verticalScroll(leftScrollState),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                DetailHeaderMetadataSection(
                    uiState = uiState,
                    detail = detail,
                    coverModel = coverModel,
                    onOpenNewerVersion = onOpenNewerVersion,
                    onCopyGalleryId = onCopyGalleryId,
                    onIntent = onIntent,
                )
                Spacer(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .height(104.dp),
                )
            }
            Column(
                modifier = Modifier
                    .weight(0.55f)
                    .desktopDragScroll(rightScrollState)
                    .verticalScroll(rightScrollState),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DetailTagsSection(
                    groupedTags = groupedTags,
                    localizedTags = uiState.localizedTags,
                    onTagClick = { onIntent(DetailIntent.OpenTagMenu(it)) },
                )
                if (detail.pages.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DetailPagePreviewSection(
                        detail = detail,
                        disableDiskCache = uiState.isIncognitoMode,
                        onOpenPage = onOpenPage,
                    )
                }
                Spacer(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .height(104.dp),
                )
            }
        }
        return
    }

    val scrollState = rememberScrollState()
    Column(
        modifier = modifier
            .fillMaxSize()
            .desktopDragScroll(scrollState)
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        DetailHeaderMetadataSection(
            uiState = uiState,
            detail = detail,
            coverModel = coverModel,
            onOpenNewerVersion = onOpenNewerVersion,
            onCopyGalleryId = onCopyGalleryId,
            onIntent = onIntent,
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        DetailTagsSection(
            groupedTags = groupedTags,
            localizedTags = uiState.localizedTags,
            onTagClick = { onIntent(DetailIntent.OpenTagMenu(it)) },
        )

        if (detail.pages.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DetailPagePreviewSection(
                detail = detail,
                disableDiskCache = uiState.isIncognitoMode,
                onOpenPage = onOpenPage,
            )
        }

        Spacer(
            modifier = Modifier
                .navigationBarsPadding()
                .height(104.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailHeaderMetadataSection(
    uiState: DetailUiState,
    detail: GalleryDetail,
    coverModel: String,
    onOpenNewerVersion: (Long) -> Unit,
    onCopyGalleryId: (Long) -> Unit,
    onIntent: (DetailIntent) -> Unit,
) {
    val gallery = detail.gallery
    gallery.currentGid?.let { newerGid ->
            Surface(
                shape = ExpressiveShapeTokens.OrganicSquircle,
                color = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NewReleases,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        Text(
                            text = "최신 버전이 있습니다 (#$newerGid)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                    TextButton(onClick = { onOpenNewerVersion(newerGid) }) {
                        Text("이동")
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val coverContext = LocalPlatformContext.current
            val coverRequest = remember(coverContext, coverModel, uiState.isIncognitoMode) {
                ImageRequest.Builder(coverContext)
                    .data(coverModel)
                    .apply { if (uiState.isIncognitoMode) diskCachePolicy(CachePolicy.DISABLED) }
                    .build()
            }
            AsyncImage(
                model = coverRequest,
                contentDescription = gallery.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(136.dp)
                    .aspectRatio(0.72f)
                    .clip(ExpressiveShapeTokens.AsymmetricMediaCard)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = ExpressiveShapeTokens.Pill,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.height(28.dp),
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = gallery.category.koreanLabel(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                            )
                        }
                    }
                    Surface(
                        shape = ExpressiveShapeTokens.Pill,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .height(28.dp)
                            .clip(ExpressiveShapeTokens.Pill)
                            .clickable { onCopyGalleryId(gallery.id) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "#${gallery.id}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "작품 번호 복사",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                }

                Text(
                    text = gallery.title,
                    style = MaterialTheme.typography.titleMedium,
                )

                if (gallery.titleJapanese.isNotBlank()) {
                    Text(
                        text = gallery.titleJapanese,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.height(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = String.format(Locale.US, "%.2f", gallery.ratingScore),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    Text(
                        text = "${detail.pages.size.takeIf { it > 0 } ?: gallery.fileCount}페이지",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                        text = formatByteSize(gallery.fileSizeBytes),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                val metaParts = remember(gallery.views, gallery.postedAtMillis) {
                    buildList {
                        if (gallery.views > 0L) add("조회 %,d".format(Locale.US, gallery.views))
                        if (gallery.postedAtMillis > 0L) {
                            add(SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(gallery.postedAtMillis)))
                        }
                    }.joinToString(" · ")
                }
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                val versionLinks = remember(gallery.parentGid, gallery.firstGid, gallery.id) {
                    buildList {
                        gallery.parentGid?.takeIf { it > 0L && it != gallery.id }?.let { add("이전 버전 #$it" to it) }
                        gallery.firstGid?.takeIf { it > 0L && it != gallery.id && it != gallery.parentGid }?.let {
                            add("최초 버전 #$it" to it)
                        }
                    }
                }
                if (versionLinks.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        versionLinks.forEach { (label, targetGid) ->
                            AssistChip(
                                onClick = { onOpenNewerVersion(targetGid) },
                                label = { Text(label) },
                                leadingIcon = { Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(15.dp)) },
                                shape = ExpressiveShapeTokens.Pill,
                            )
                        }
                    }
                }

                gallery.uploader?.takeIf { it.isNotBlank() }?.let { uploader ->
                    AssistChip(
                        onClick = { onIntent(DetailIntent.SearchUploader(uploader)) },
                        label = { Text(uploader) },
                        leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                        shape = ExpressiveShapeTokens.Pill,
                    )
                }
            }
        }

        uiState.offlineSummary?.let { offline ->
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "오프라인 저장: ${offline.status.koreanLabel()} (${offline.downloadedPages}/${offline.fileCount})",
                            style = MaterialTheme.typography.labelLarge,
                        )
                        TextButton(onClick = { onIntent(DetailIntent.DeleteDownload) }) {
                            Text("삭제", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    if (offline.fileCount > 0 && offline.status != DownloadStatus.COMPLETED) {
                        LinearProgressIndicator(
                            progress = { offline.downloadedPages.toFloat() / offline.fileCount.toFloat() },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailTagsSection(
    groupedTags: Map<String, List<GalleryTag>>,
    localizedTags: Map<String, String>,
    onTagClick: (GalleryTag) -> Unit,
) {
    val haptics = LocalAppHaptics.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("태그 (눌러서 검색·제외·차단)", style = MaterialTheme.typography.titleMedium)
        groupedTags.forEach { (namespace, tags) ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = namespaceKoreanLabel(namespace),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    tags.forEach { tag ->
                        val localized = localizedTags[tag.canonical]
                        val label = if (!localized.isNullOrBlank()) {
                            localized
                        } else {
                            TagFallbackTranslator.cleanTagText(tag.name)
                        }
                        Surface(
                            shape = ExpressiveShapeTokens.Pill,
                            color = namespaceContainerColor(namespace),
                            modifier = Modifier
                                .height(32.dp)
                                .clip(ExpressiveShapeTokens.Pill)
                                .clickable {
                                    haptics.tick()
                                    onTagClick(tag)
                                },
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = namespaceContentColor(namespace),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailPagePreviewSection(
    detail: GalleryDetail,
    disableDiskCache: Boolean,
    onOpenPage: (Int) -> Unit,
) {
    val environment = LocalAppContainer.current.environment
    val platformContext = LocalPlatformContext.current
    var expanded by remember(detail.gallery.id) { mutableStateOf(false) }
    val previewCount = if (expanded) detail.pages.size else minOf(detail.pages.size, 18)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "페이지 미리보기 (${detail.pages.size}페이지)",
                style = MaterialTheme.typography.titleMedium,
            )
            if (detail.pages.size > 18) {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) "접기" else "전체 보기")
                }
            }
        }

        if (!expanded) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(detail.pages.take(previewCount), key = { it.index }) { page ->
                    val req = remember(platformContext, page.thumbnail.url, disableDiskCache) {
                        ImageRequest.Builder(platformContext)
                            .data(page.thumbnail.url)
                            .size(Size(240, 340))
                            .precision(Precision.INEXACT)
                            .apply { if (disableDiskCache) diskCachePolicy(CachePolicy.DISABLED) }
                            .build()
                    }
                    Box(
                        modifier = Modifier
                            .width(86.dp)
                            .aspectRatio(0.72f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable { onOpenPage(page.index) },
                    ) {
                        AsyncImage(
                            model = req,
                            contentDescription = "${page.index + 1}페이지",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Surface(
                            shape = ExpressiveShapeTokens.Pill,
                            color = Color.Black.copy(alpha = 0.65f),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp),
                        ) {
                            Text(
                                text = "${page.index + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
            }
        } else {
            val chunked = remember(detail.pages) { detail.pages.chunked(4) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                chunked.forEach { rowPages ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowPages.forEach { page ->
                            val req = remember(platformContext, page.thumbnail.url, disableDiskCache) {
                                ImageRequest.Builder(platformContext)
                                    .data(page.thumbnail.url)
                                    .size(Size(240, 340))
                                    .precision(Precision.INEXACT)
                                    .apply { if (disableDiskCache) diskCachePolicy(CachePolicy.DISABLED) }
                                    .build()
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(0.72f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .clickable { onOpenPage(page.index) },
                            ) {
                                AsyncImage(
                                    model = req,
                                    contentDescription = "${page.index + 1}페이지",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                Surface(
                                    shape = ExpressiveShapeTokens.Pill,
                                    color = Color.Black.copy(alpha = 0.65f),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(4.dp),
                                ) {
                                    Text(
                                        text = "${page.index + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                    )
                                }
                            }
                        }
                        repeat(4 - rowPages.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailBottomActionBar(
    uiState: DetailUiState,
    detail: GalleryDetail,
    isEmbeddedPane: Boolean,
    onRead: () -> Unit,
    onBookmark: () -> Unit,
    onPreTranslate: () -> Unit,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val canRead = detail.gallery.isReadable || uiState.offlineSummary?.status == DownloadStatus.COMPLETED
    val readLabel = uiState.lastReadPage?.let { "이어보기 (p.${it + 1})" } ?: "읽기"
    val downloadIcon = when (uiState.offlineSummary?.status) {
        DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> Icons.Rounded.Pause
        DownloadStatus.COMPLETED -> Icons.Rounded.CheckCircle
        else -> Icons.Rounded.Download
    }
    val surfaceColor = if (isEmbeddedPane) {
        MaterialTheme.colorScheme.surfaceContainerLowest
    } else {
        MaterialTheme.colorScheme.surface
    }
    val bottomInsetModifier = if (isEmbeddedPane) {
        Modifier
    } else {
        Modifier.windowInsetsPadding(WindowInsets.navigationBars)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        surfaceColor.copy(alpha = 0.88f),
                        surfaceColor,
                    ),
                ),
            )
            .then(bottomInsetModifier)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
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
                Button(
                    onClick = onRead,
                    enabled = canRead,
                    shape = CircleShape,
                    elevation = ShadowlessDefaults.buttonElevation(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 13.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (canRead) readLabel else "미지원 작품")
                }

                FilledTonalIconButton(
                    onClick = onBookmark,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = if (uiState.isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = "북마크",
                    )
                }

                FilledTonalIconButton(
                    onClick = onPreTranslate,
                    enabled = canRead,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(Icons.Rounded.Translate, contentDescription = "전체 사전 번역")
                }

                FilledTonalIconButton(
                    onClick = onDownload,
                    enabled = detail.gallery.isReadable,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(downloadIcon, contentDescription = "다운로드")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TagContextMenuBottomSheet(
    tag: GalleryTag,
    localizedName: String?,
    onDismiss: () -> Unit,
    onSearchOnly: () -> Unit,
    onInclude: () -> Unit,
    onExclude: () -> Unit,
    onBlock: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    fun dismissSmoothly(afterHide: () -> Unit) {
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
                .padding(bottom = 24.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                val heading = localizedName?.takeIf { it.isNotBlank() }
                    ?: TagFallbackTranslator.cleanTagText(tag.name)
                Text(heading, style = MaterialTheme.typography.titleLarge)
                Text(
                    text = tag.canonical,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider()
            ListItem(
                onClick = { dismissSmoothly(onSearchOnly) },
                leadingContent = { Icon(Icons.Rounded.Search, contentDescription = null) },
            ) {
                Text("이 태그만 단독 검색")
            }
            ListItem(
                onClick = { dismissSmoothly(onInclude) },
                leadingContent = { Icon(Icons.Rounded.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            ) {
                Text("현재 검색에 포함 (+)")
            }
            ListItem(
                onClick = { dismissSmoothly(onExclude) },
                leadingContent = { Icon(Icons.Rounded.Remove, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            ) {
                Text("현재 검색에서 제외 (-)")
            }
            ListItem(
                onClick = { dismissSmoothly(onBlock) },
                leadingContent = { Icon(Icons.Rounded.Block, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            ) {
                Text("영구 차단 (글로벌 블랙리스트)")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun BookmarkFolderBottomSheet(
    uiState: DetailUiState,
    onDismiss: () -> Unit,
    onToggleFolder: (Long) -> Unit,
    onCreateFolder: (String) -> Unit,
    onBookmarkTargetTag: (GalleryTag) -> Unit,
) {
    var newFolderName by remember { mutableStateOf("") }
    val haptics = LocalAppHaptics.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    fun dismissSmoothly() {
        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("북마크 폴더 선택", style = MaterialTheme.typography.titleLarge)

            uiState.bookmarkFolders.forEach { folder ->
                val checked = folder.id in uiState.bookmarkedFolderIds
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            haptics.toggle(!checked)
                            onToggleFolder(folder.id)
                        }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = {
                            haptics.toggle(!checked)
                            onToggleFolder(folder.id)
                        },
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(folder.name, style = MaterialTheme.typography.bodyLarge)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it.take(64) },
                    label = { Text("새 폴더 이름") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                FilledTonalButton(
                    onClick = {
                        if (newFolderName.isNotBlank()) {
                            haptics.confirm()
                            onCreateFolder(newFolderName)
                            newFolderName = ""
                        }
                    },
                    shape = ExpressiveShapeTokens.Pill,
                    elevation = ShadowlessDefaults.buttonElevation(),
                ) {
                    Text("추가")
                }
            }

            val quickBookmarkTags = remember(uiState.detail) {
                uiState.detail?.gallery?.tags
                    ?.filter { it.namespace in setOf("artist", "group", "parody") }
                    ?.take(10)
                    .orEmpty()
            }
            if (quickBookmarkTags.isNotEmpty()) {
                Text("작가 · 그룹 · 원작 북마크", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    quickBookmarkTags.forEach { tag ->
                        val label = uiState.localizedTags[tag.canonical]?.takeIf { it.isNotBlank() }
                            ?: TagFallbackTranslator.cleanTagText(tag.name)
                        AssistChip(
                            onClick = {
                                haptics.confirm()
                                onBookmarkTargetTag(tag)
                            },
                            label = { Text("${namespaceKoreanLabel(tag.namespace)}: $label") },
                            shape = ExpressiveShapeTokens.Pill,
                        )
                    }
                }
            }

            Button(
                onClick = {
                    haptics.confirm()
                    dismissSmoothly()
                },
                shape = ExpressiveShapeTokens.Pill,
                elevation = ShadowlessDefaults.buttonElevation(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Text("완료")
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}
