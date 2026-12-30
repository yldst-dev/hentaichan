package com.hentaichan.app.presentation.viewer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.pointerInput
import coil3.PlatformContext
import coil3.compose.LocalPlatformContext
import com.hentaichan.app.di.LocalAppContainer
import com.hentaichan.app.di.appViewModel
import com.hentaichan.app.platform.AppShortcutEvent
import com.hentaichan.app.platform.LocalDesktopTitleBarInset
import com.hentaichan.app.platform.LocalPlatformFilePicker
import com.hentaichan.app.platform.LocalShortcutDispatcher
import com.hentaichan.app.platform.PlatformImageFactory
import com.hentaichan.app.presentation.common.desktopDragScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.compose.SubcomposeAsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.request.transformations
import coil3.size.Precision
import coil3.size.Size
import com.hentaichan.app.domain.model.GalleryPage
import com.hentaichan.app.domain.model.ImageScaleMode
import com.hentaichan.app.domain.model.ReadMode
import com.hentaichan.app.domain.model.ReaderOrientationLock
import com.hentaichan.app.domain.translation.CodexGatewaySource
import com.hentaichan.app.domain.translation.CodexLoginState
import com.hentaichan.app.domain.translation.CodexWireApi
import com.hentaichan.app.domain.translation.EmbeddedGatewayState
import com.hentaichan.app.domain.translation.LocalModelProfile
import com.hentaichan.app.domain.translation.LocalTranslationSettings
import com.hentaichan.app.domain.translation.ModelInstallStatus
import com.hentaichan.app.domain.translation.PageTranslationStatus
import com.hentaichan.app.domain.translation.TranslatedBubbleBlock
import com.hentaichan.app.domain.translation.TranslationBackendMode
import com.hentaichan.app.domain.viewer.PageSlot
import com.hentaichan.app.domain.viewer.SpreadLayoutCalculator
import com.hentaichan.app.domain.viewer.ViewerReadModeResolver
import com.hentaichan.app.presentation.common.CodexModelDropdown
import com.hentaichan.app.presentation.common.ExpressiveConnectedToggleGroup
import com.hentaichan.app.presentation.common.LocalAppHaptics
import com.hentaichan.app.presentation.common.LocalFoldPosture
import com.hentaichan.app.presentation.common.ShadowlessDefaults
import com.hentaichan.app.presentation.common.formatByteSize
import com.hentaichan.app.presentation.common.shortKoreanLabel
import com.hentaichan.app.presentation.theme.ExpressiveShapeTokens
import com.hentaichan.app.presentation.theme.HentaiChanTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ViewerScreen(
    onBack: () -> Unit,
    viewModel: ViewerViewModel = appViewModel { c, h -> c.createViewerViewModel(h) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val platformContext = LocalPlatformContext.current
    val appContainer = LocalAppContainer.current
    val environment = appContainer.environment
    val fileSystem = appContainer.fileSystem
    val filePicker = LocalPlatformFilePicker.current
    val shortcutDispatcher = LocalShortcutDispatcher.current
    val viewportCaptureLayer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    val foldPosture = LocalFoldPosture.current
    val haptics = LocalAppHaptics.current

    val pages = uiState.detail?.pages.orEmpty()
    val autoCropEnabled = uiState.readerSettings.autoCropMargins
    val bgColor = viewerBackgroundColor(uiState.readerSettings.viewerBackground)
    val pageColorFilter = remember(uiState.readerSettings.colorFilter) {
        readerColorFilter(uiState.readerSettings.colorFilter)
    }
    val pageContentScale = when (uiState.readerSettings.imageScaleMode) {
        ImageScaleMode.FIT_SCREEN -> ContentScale.Fit
        ImageScaleMode.FIT_WIDTH -> ContentScale.FillWidth
        ImageScaleMode.FIT_HEIGHT -> ContentScale.FillHeight
    }
    val effectiveReadMode = remember(
        uiState.readMode,
        uiState.manualReadModeOverride,
        uiState.readerSettings.autoDoublePageOnUnfold,
        foldPosture.supportsAutoDoublePage,
    ) {
        ViewerReadModeResolver.resolve(
            selectedMode = uiState.readMode,
            manualOverrideMode = uiState.manualReadModeOverride,
            autoDoublePageOnUnfold = uiState.readerSettings.autoDoublePageOnUnfold,
            supportsAutoDoublePage = foldPosture.supportsAutoDoublePage,
        )
    }
    val effectiveSlots = remember(pages, effectiveReadMode, uiState.readerSettings.doublePageShiftOffset) {
        SpreadLayoutCalculator.buildSlots(
            pages = pages,
            doublePageEnabled = effectiveReadMode == ReadMode.DOUBLE_PAGE,
            shiftCoverOffset = uiState.readerSettings.doublePageShiftOffset,
        )
    }
    val visiblePageIndices = remember(effectiveSlots, uiState.currentPageIndex) {
        val slotIdx = SpreadLayoutCalculator.slotIndexForPage(effectiveSlots, uiState.currentPageIndex)
        effectiveSlots.getOrNull(slotIdx)?.pageIndices ?: listOf(uiState.currentPageIndex)
    }
    val combinedStatus = remember(uiState.pageTranslations, visiblePageIndices) {
        aggregateSlotTranslationStatus(visiblePageIndices, uiState.pageTranslations)
    }
    val hingeGapDp = if (
        effectiveReadMode == ReadMode.DOUBLE_PAGE &&
        (foldPosture.isBookPosture || foldPosture.isSeparating)
    ) {
        foldPosture.hingeWidthDp.coerceAtLeast(12f)
    } else {
        0f
    }

    DisposableEffect(environment, shortcutDispatcher, uiState.readerSettings.keepScreenOn) {
        environment.setKeepScreenOn(uiState.readerSettings.keepScreenOn)
        viewModel.volumeKeyDispatcher.isViewerActive = true
        shortcutDispatcher.isViewerActive = true
        onDispose {
            environment.setKeepScreenOn(false)
            viewModel.volumeKeyDispatcher.isViewerActive = false
            shortcutDispatcher.isViewerActive = false
            environment.setSystemBarsVisible(true)
        }
    }

    DisposableEffect(environment, uiState.readerSettings.customBrightness) {
        environment.setScreenBrightness(uiState.readerSettings.customBrightness)
        onDispose {
            environment.setScreenBrightness(-1f)
        }
    }

    DisposableEffect(environment, uiState.readerSettings.orientationLock) {
        environment.setOrientationLock(uiState.readerSettings.orientationLock)
        onDispose {
            environment.setOrientationLock(ReaderOrientationLock.AUTO)
        }
    }

    val latestPageCount by rememberUpdatedState(pages.size)
    val latestReadMode by rememberUpdatedState(effectiveReadMode)
    val latestDoublePageLtr by rememberUpdatedState(uiState.readerSettings.doublePageLtr)
    val latestTranslationEnabled by rememberUpdatedState(uiState.isTranslationEnabled)

    LaunchedEffect(shortcutDispatcher) {
        shortcutDispatcher.events.collect { event ->
            when (event) {
                is AppShortcutEvent.ViewerStep -> {
                    viewModel.volumeKeyDispatcher.dispatchHardwareStep(event.forward)
                }
                is AppShortcutEvent.ViewerHorizontalStep -> {
                    val forward = resolveHorizontalStepForward(
                        toRight = event.toRight,
                        readMode = latestReadMode,
                        doublePageLtr = latestDoublePageLtr,
                    )
                    viewModel.volumeKeyDispatcher.dispatchHardwareStep(forward)
                }
                is AppShortcutEvent.ViewerJumpEdge -> {
                    if (latestPageCount > 0) {
                        val target = if (event.toEnd) latestPageCount - 1 else 0
                        viewModel.onIntent(ViewerIntent.PageChanged(target))
                    }
                }
                is AppShortcutEvent.ViewerSelectReadMode -> {
                    viewModel.onIntent(ViewerIntent.SelectReadMode(event.mode))
                }
                AppShortcutEvent.ViewerToggleControls -> {
                    viewModel.onIntent(ViewerIntent.ToggleControls)
                }
                AppShortcutEvent.ViewerToggleTranslation -> {
                    viewModel.onIntent(ViewerIntent.ToggleTranslation)
                }
                is AppShortcutEvent.ViewerSetPeekOriginal -> {
                    if (latestTranslationEnabled) {
                        viewModel.onIntent(ViewerIntent.SetPeekingOriginal(event.peeking))
                    }
                }
                AppShortcutEvent.ViewerToggleBookmark -> {
                    viewModel.onIntent(ViewerIntent.TogglePageBookmark)
                }
                AppShortcutEvent.ViewerToggleAutoScroll -> {
                    viewModel.onIntent(ViewerIntent.ToggleAutoScroll)
                }
                AppShortcutEvent.ViewerToggleDisplaySheet -> {
                    viewModel.onIntent(ViewerIntent.ToggleDisplaySheet)
                }
                else -> Unit
            }
        }
    }

    LaunchedEffect(uiState.toastMessage) {
        if (uiState.toastMessage != null) {
            delay(2200L)
            viewModel.onIntent(ViewerIntent.ConsumeToast)
        }
    }

    LaunchedEffect(effectiveReadMode) {
        viewModel.onIntent(ViewerIntent.SyncEffectiveReadMode(effectiveReadMode))
    }

    LaunchedEffect(uiState.showControls, foldPosture.isTabletopPosture) {
        environment.setSystemBarsVisible(uiState.showControls || foldPosture.isTabletopPosture)
    }

    LaunchedEffect(uiState.currentPageIndex, pages, autoCropEnabled, uiState.isIncognitoMode) {
        if (pages.isEmpty()) return@LaunchedEffect
        val imageLoader = SingletonImageLoader.get(platformContext)
        val current = uiState.currentPageIndex
        val orderedIndices = buildList {
            for (ahead in 1..6) {
                val idx = current + ahead
                if (idx in pages.indices) add(idx)
            }
            if (current - 1 in pages.indices) add(current - 1)
        }
        for (idx in orderedIndices) {
            val request = buildPageImageRequest(platformContext, pages[idx], autoCropEnabled, uiState.isIncognitoMode)
            imageLoader.enqueue(request)
        }
    }

    fun launchShareImage(includeTranslation: Boolean) {
        viewModel.onIntent(
            ViewerIntent.ShareCurrentPage(includeTranslation) { file ->
                environment.shareImageFile(file, "페이지 이미지 공유")
            },
        )
    }

    suspend fun captureVisibleViewportPngBytes(): ByteArray? {
        val capturedBitmap = runCatching { viewportCaptureLayer.toImageBitmap() }.getOrNull() ?: return null
        val bgArgb = bgColor.toArgb()
        return withContext(Dispatchers.IO) {
            val rawImage = PlatformImageFactory.fromImageBitmap(capturedBitmap) ?: return@withContext null
            val trimmed = ViewerShareHelper.trimViewerLetterbox(rawImage, bgArgb)
            try {
                trimmed.toPngBytes()
            } finally {
                if (trimmed !== rawImage && !trimmed.isRecycled) trimmed.recycle()
                if (!rawImage.isRecycled) rawImage.recycle()
            }
        }
    }

    fun copyGalleryUrl() {
        val galleryId = uiState.detail?.gallery?.id ?: return
        val url = ViewerShareHelper.galleryUrl(galleryId) ?: return
        environment.copyToClipboard("작품 URL", url)
        viewModel.onIntent(ViewerIntent.ShowToast("작품 URL을 복사했습니다."))
    }

    fun copyCurrentPageUrl() {
        val galleryId = uiState.detail?.gallery?.id ?: return
        val pageOneBased = uiState.currentPageIndex + 1
        val url = ViewerShareHelper.galleryPageUrl(galleryId, uiState.currentPageIndex) ?: return
        environment.copyToClipboard("현재 페이지 URL", url)
        viewModel.onIntent(ViewerIntent.ShowToast("${pageOneBased}페이지 URL을 복사했습니다."))
    }

    fun copyVisibleViewportImage() {
        scope.launch {
            val pngBytes = captureVisibleViewportPngBytes()
            if (pngBytes == null) {
                viewModel.onIntent(ViewerIntent.ShowToast("현재 화면 이미지를 캡처하지 못했습니다."))
                return@launch
            }
            val copied = withContext(Dispatchers.IO) { environment.copyImageToClipboard(pngBytes) }
            viewModel.onIntent(
                ViewerIntent.ShowToast(
                    if (copied) "보고 있는 이미지를 클립보드에 복사했습니다." else "클립보드 복사에 실패했습니다.",
                ),
            )
        }
    }

    fun saveVisibleViewportImage() {
        scope.launch {
            val pngBytes = captureVisibleViewportPngBytes()
            if (pngBytes == null) {
                viewModel.onIntent(ViewerIntent.ShowToast("현재 화면 이미지를 캡처하지 못했습니다."))
                return@launch
            }
            val galleryId = uiState.detail?.gallery?.id ?: 0L
            val pageOneBased = uiState.currentPageIndex + 1
            val suggested = if (galleryId > 0L) {
                "g${galleryId}_p${pageOneBased}_view.png"
            } else {
                "page_${pageOneBased}_view.png"
            }
            filePicker.pickFileToWrite(
                suggestedName = suggested,
                mimeType = "image/png",
                extension = "png",
            ) { ref ->
                if (ref == null) return@pickFileToWrite
                scope.launch {
                    val saved = withContext(Dispatchers.IO) {
                        runCatching {
                            val out = fileSystem.openOutputStream(ref)
                                ?: error("파일 저장 경로를 열 수 없습니다.")
                            out.use { it.write(pngBytes) }
                            fileSystem.displayName(ref) ?: suggested
                        }
                    }
                    saved.onSuccess { name ->
                        viewModel.onIntent(ViewerIntent.ShowToast("이미지를 저장했습니다: $name"))
                    }.onFailure { err ->
                        viewModel.onIntent(ViewerIntent.ShowToast(err.localizedMessage ?: "이미지 저장에 실패했습니다."))
                    }
                }
            }
        }
    }

    HentaiChanTheme(darkTheme = true) {
        if (foldPosture.isTabletopPosture && pages.isNotEmpty() && !uiState.isLoading && uiState.errorMessage == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgColor),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    if (effectiveReadMode == ReadMode.VERTICAL) {
                        VerticalMangaReader(
                            pages = pages,
                            currentPageIndex = uiState.currentPageIndex,
                            autoCrop = autoCropEnabled,
                            disableDiskCache = uiState.isIncognitoMode,
                            colorFilter = pageColorFilter,
                            isTranslationVisible = uiState.isTranslationEnabled && !uiState.isPeekingOriginal,
                            translationSettings = uiState.translationSettings,
                            pageTranslations = uiState.pageTranslations,
                            isAutoScrolling = uiState.isAutoScrolling,
                            autoScrollSpeed = uiState.readerSettings.autoScrollSpeed,
                            volumeKeyDispatcher = viewModel.volumeKeyDispatcher,
                            onPageChanged = { viewModel.onIntent(ViewerIntent.PageChanged(it)) },
                            onCenterTap = { viewModel.onIntent(ViewerIntent.ToggleControls) },
                            onBubbleLongPress = { pageIdx, block ->
                                viewModel.onIntent(ViewerIntent.OpenBubbleEditor(pageIdx, block))
                            },
                            onReachEnd = { viewModel.onIntent(ViewerIntent.ShowEndOfGalleryPrompt) },
                        )
                    } else {
                        key(effectiveReadMode, uiState.readerSettings.doublePageLtr) {
                            PagedMangaReader(
                                pages = pages,
                                slots = effectiveSlots,
                                readMode = effectiveReadMode,
                                doublePageLtr = uiState.readerSettings.doublePageLtr,
                                currentPageIndex = uiState.currentPageIndex,
                                autoCrop = autoCropEnabled,
                                disableDiskCache = uiState.isIncognitoMode,
                                colorFilter = pageColorFilter,
                                contentScale = pageContentScale,
                                invertTapZones = uiState.readerSettings.invertTapZones,
                                hingeGapDp = 0f,
                                isTranslationVisible = uiState.isTranslationEnabled && !uiState.isPeekingOriginal,
                                translationSettings = uiState.translationSettings,
                                pageTranslations = uiState.pageTranslations,
                                volumeKeyDispatcher = viewModel.volumeKeyDispatcher,
                                onPageChanged = { viewModel.onIntent(ViewerIntent.PageChanged(it)) },
                                onCenterTap = { viewModel.onIntent(ViewerIntent.ToggleControls) },
                                onBubbleLongPress = { pageIdx, block ->
                                    viewModel.onIntent(ViewerIntent.OpenBubbleEditor(pageIdx, block))
                                },
                                onReachEnd = { viewModel.onIntent(ViewerIntent.ShowEndOfGalleryPrompt) },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(foldPosture.hingeHeightDp.coerceAtLeast(8f).dp))

                TabletopControlDeck(
                    uiState = uiState,
                    effectiveReadMode = effectiveReadMode,
                    totalPages = pages.size,
                    onBack = onBack,
                    onPrevious = {
                        val prev = (uiState.currentPageIndex - 1).coerceAtLeast(0)
                        if (prev != uiState.currentPageIndex) haptics.tick()
                        viewModel.onIntent(ViewerIntent.PageChanged(prev))
                    },
                    onNext = {
                        val next = (uiState.currentPageIndex + 1).coerceAtMost(pages.lastIndex)
                        if (next != uiState.currentPageIndex) haptics.tick()
                        viewModel.onIntent(ViewerIntent.PageChanged(next))
                    },
                    onSeekPage = { viewModel.onIntent(ViewerIntent.PageChanged(it)) },
                    onSelectReadMode = { viewModel.onIntent(ViewerIntent.SelectReadMode(it)) },
                    onToggleAutoCrop = {
                        haptics.toggle(!uiState.readerSettings.autoCropMargins)
                        viewModel.onIntent(ViewerIntent.ToggleAutoCrop)
                    },
                    onToggleInvertTapZones = {
                        haptics.toggle(!uiState.readerSettings.invertTapZones)
                        viewModel.onIntent(ViewerIntent.ToggleInvertTapZones)
                    },
                    onToggleVolumeKeys = {
                        haptics.toggle(!uiState.readerSettings.volumeKeyNavigation)
                        viewModel.onIntent(ViewerIntent.ToggleVolumeKeys)
                    },
                    onToggleTranslation = {
                        haptics.toggle(!uiState.isTranslationEnabled)
                        viewModel.onIntent(ViewerIntent.ToggleTranslation)
                    },
                    onTogglePeekOriginal = {
                        haptics.toggle(!uiState.isPeekingOriginal)
                        viewModel.onIntent(ViewerIntent.SetPeekingOriginal(!uiState.isPeekingOriginal))
                    },
                    onRetranslate = { viewModel.onIntent(ViewerIntent.RetranslateCurrentPage) },
                    onToggleBookmark = { viewModel.onIntent(ViewerIntent.TogglePageBookmark) },
                    onOpenGlossary = { viewModel.onIntent(ViewerIntent.OpenGlossaryDialog) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )
            }
            ViewerDialogsHost(
                uiState = uiState,
                onIntent = viewModel::onIntent,
                onBack = onBack,
            )
            return@HentaiChanTheme
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgColor),
        ) {
            when {
                uiState.isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        ContainedLoadingIndicator()
                    }
                }
                uiState.errorMessage != null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(24.dp),
                        ) {
                            Text(
                                text = uiState.errorMessage ?: "뷰어 로딩 실패",
                                color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Button(
                                onClick = { viewModel.onIntent(ViewerIntent.Retry) },
                                shape = ExpressiveShapeTokens.Pill,
                                elevation = ShadowlessDefaults.buttonElevation(),
                            ) {
                                Text("다시 시도")
                            }
                        }
                    }
                }
                pages.isNotEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (environment.isDesktop) {
                                    Modifier.drawWithContent {
                                        viewportCaptureLayer.record {
                                            this@drawWithContent.drawContent()
                                        }
                                        drawLayer(viewportCaptureLayer)
                                    }
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        if (effectiveReadMode == ReadMode.VERTICAL) {
                            VerticalMangaReader(
                                pages = pages,
                                currentPageIndex = uiState.currentPageIndex,
                                autoCrop = autoCropEnabled,
                                disableDiskCache = uiState.isIncognitoMode,
                                colorFilter = pageColorFilter,
                                isTranslationVisible = uiState.isTranslationEnabled && !uiState.isPeekingOriginal,
                                translationSettings = uiState.translationSettings,
                                pageTranslations = uiState.pageTranslations,
                                isAutoScrolling = uiState.isAutoScrolling,
                                autoScrollSpeed = uiState.readerSettings.autoScrollSpeed,
                                volumeKeyDispatcher = viewModel.volumeKeyDispatcher,
                                onPageChanged = { viewModel.onIntent(ViewerIntent.PageChanged(it)) },
                                onCenterTap = { viewModel.onIntent(ViewerIntent.ToggleControls) },
                                onBubbleLongPress = { pageIdx, block ->
                                    viewModel.onIntent(ViewerIntent.OpenBubbleEditor(pageIdx, block))
                                },
                                onReachEnd = { viewModel.onIntent(ViewerIntent.ShowEndOfGalleryPrompt) },
                            )
                        } else {
                            key(effectiveReadMode, uiState.readerSettings.doublePageLtr) {
                                PagedMangaReader(
                                    pages = pages,
                                    slots = effectiveSlots,
                                    readMode = effectiveReadMode,
                                    doublePageLtr = uiState.readerSettings.doublePageLtr,
                                    currentPageIndex = uiState.currentPageIndex,
                                    autoCrop = autoCropEnabled,
                                    disableDiskCache = uiState.isIncognitoMode,
                                    colorFilter = pageColorFilter,
                                    contentScale = pageContentScale,
                                    invertTapZones = uiState.readerSettings.invertTapZones,
                                    hingeGapDp = hingeGapDp,
                                    isTranslationVisible = uiState.isTranslationEnabled && !uiState.isPeekingOriginal,
                                    translationSettings = uiState.translationSettings,
                                    pageTranslations = uiState.pageTranslations,
                                    volumeKeyDispatcher = viewModel.volumeKeyDispatcher,
                                    onPageChanged = { viewModel.onIntent(ViewerIntent.PageChanged(it)) },
                                    onCenterTap = { viewModel.onIntent(ViewerIntent.ToggleControls) },
                                    onBubbleLongPress = { pageIdx, block ->
                                        viewModel.onIntent(ViewerIntent.OpenBubbleEditor(pageIdx, block))
                                    },
                                    onReachEnd = { viewModel.onIntent(ViewerIntent.ShowEndOfGalleryPrompt) },
                                )
                            }
                        }
                    }
                }
            }

            if (uiState.isTranslationEnabled && !uiState.showControls) {
                TranslationFloatingStatusPill(
                    status = combinedStatus,
                    isPeekingOriginal = uiState.isPeekingOriginal,
                    onTogglePeek = {
                        haptics.tick()
                        viewModel.onIntent(ViewerIntent.SetPeekingOriginal(!uiState.isPeekingOriginal))
                    },
                    onRetry = {
                        haptics.click()
                        viewModel.onIntent(ViewerIntent.RetranslateCurrentPage)
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(top = 12.dp, end = 12.dp),
                )
            }

            AnimatedVisibility(
                visible = uiState.toastMessage != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 64.dp),
            ) {
                uiState.toastMessage?.let { msg ->
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.92f),
                        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = uiState.showControls,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                ViewerTopOverlay(
                    title = uiState.detail?.gallery?.title.orEmpty(),
                    pageText = "${uiState.currentPageIndex + 1} / ${pages.size.coerceAtLeast(1)}",
                    isDesktop = environment.isDesktop,
                    galleryId = uiState.detail?.gallery?.id ?: 0L,
                    currentPageNumber = uiState.currentPageIndex + 1,
                    isOffline = uiState.isOfflineSource,
                    isBookmarkedPage = uiState.currentPageIndex in uiState.bookmarkedPages,
                    isTranslationEnabled = uiState.isTranslationEnabled,
                    hasCurrentTranslation = (uiState.pageTranslations[uiState.currentPageIndex] as? PageTranslationStatus.Completed)
                        ?.result?.blocks?.isNotEmpty() == true,
                    isCodexMode = uiState.translationSettings.backendMode == TranslationBackendMode.CODEX_GATEWAY,
                    onToggleBookmarkPage = {
                        haptics.tick()
                        viewModel.onIntent(ViewerIntent.TogglePageBookmark)
                    },
                    onCopyGalleryUrl = ::copyGalleryUrl,
                    onCopyPageUrl = ::copyCurrentPageUrl,
                    onCopyViewportImage = ::copyVisibleViewportImage,
                    onSaveViewportImage = ::saveVisibleViewportImage,
                    onSavePage = { includeTrans ->
                        haptics.confirm()
                        viewModel.onIntent(ViewerIntent.SaveCurrentPage(includeTrans))
                    },
                    onSharePage = { includeTrans ->
                        haptics.click()
                        launchShareImage(includeTrans)
                    },
                    onOpenDisplaySheet = {
                        haptics.click()
                        viewModel.onIntent(ViewerIntent.ToggleDisplaySheet)
                    },
                    onToggleTranslation = {
                        haptics.toggle(!uiState.isTranslationEnabled)
                        viewModel.onIntent(ViewerIntent.ToggleTranslation)
                    },
                    onBack = onBack,
                )
            }

            AnimatedVisibility(
                visible = uiState.showControls && pages.isNotEmpty(),
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                ViewerBottomOverlay(
                    uiState = uiState,
                    pages = pages,
                    effectiveReadMode = effectiveReadMode,
                    totalPages = pages.size,
                    onSeekPage = { page ->
                        scope.launch { viewModel.onIntent(ViewerIntent.PageChanged(page)) }
                    },
                    onSelectReadMode = { viewModel.onIntent(ViewerIntent.SelectReadMode(it)) },
                    onToggleAutoCrop = {
                        haptics.toggle(!uiState.readerSettings.autoCropMargins)
                        viewModel.onIntent(ViewerIntent.ToggleAutoCrop)
                    },
                    onToggleInvertTapZones = {
                        haptics.toggle(!uiState.readerSettings.invertTapZones)
                        viewModel.onIntent(ViewerIntent.ToggleInvertTapZones)
                    },
                    onToggleVolumeKeys = {
                        haptics.toggle(!uiState.readerSettings.volumeKeyNavigation)
                        viewModel.onIntent(ViewerIntent.ToggleVolumeKeys)
                    },
                    onToggleAutoScroll = {
                        haptics.toggle(!uiState.isAutoScrolling)
                        viewModel.onIntent(ViewerIntent.ToggleAutoScroll)
                    },
                    onTogglePeekOriginal = {
                        haptics.toggle(!uiState.isPeekingOriginal)
                        viewModel.onIntent(ViewerIntent.SetPeekingOriginal(!uiState.isPeekingOriginal))
                    },
                    onRetranslate = {
                        haptics.click()
                        viewModel.onIntent(ViewerIntent.RetranslateCurrentPage)
                    },
                    onOpenGlossary = {
                        haptics.click()
                        viewModel.onIntent(ViewerIntent.OpenGlossaryDialog)
                    },
                )
            }
        }

        ViewerDialogsHost(
            uiState = uiState,
            onIntent = viewModel::onIntent,
            onBack = onBack,
        )
    }
}

@Composable
private fun ViewerDialogsHost(
    uiState: ViewerUiState,
    onIntent: (ViewerIntent) -> Unit,
    onBack: () -> Unit,
) {
    if (uiState.isModelSetupSheetOpen) {
        LocalTranslationSetupSheet(
            uiState = uiState,
            onSelectBackendMode = { onIntent(ViewerIntent.SelectTranslationBackendMode(it)) },
            onSelectGatewaySource = { onIntent(ViewerIntent.SelectCodexGatewaySource(it)) },
            onStartCodexLogin = { onIntent(ViewerIntent.StartCodexOAuthLogin) },
            onCancelCodexLogin = { onIntent(ViewerIntent.CancelCodexOAuthLogin) },
            onSelectCodexModel = { onIntent(ViewerIntent.SelectCodexModel(it)) },
            onSaveOpenRouterApiKey = { onIntent(ViewerIntent.SaveOpenRouterApiKey(it)) },
            onRefreshCodexModels = { url, key -> onIntent(ViewerIntent.RefreshCodexModels(url, key)) },
            onSaveCodexConfig = { url, key, model, wireApi ->
                onIntent(ViewerIntent.SaveCodexGatewayConfig(url, key, model, wireApi))
            },
            onSelectProfile = { onIntent(ViewerIntent.SelectTranslationProfile(it)) },
            onStartDownload = { onIntent(ViewerIntent.StartModelDownload) },
            onCancelDownload = { onIntent(ViewerIntent.CancelModelDownload) },
            onDismiss = { onIntent(ViewerIntent.DismissModelSetupSheet) },
        )
    }
    if (uiState.isDisplaySheetOpen) {
        ViewerDisplaySheet(
            settings = uiState.readerSettings,
            isAutoScrolling = uiState.isAutoScrolling,
            glossaryCount = uiState.galleryGlossary.size,
            onSelectBackground = { onIntent(ViewerIntent.SelectViewerBackground(it)) },
            onSelectColorFilter = { onIntent(ViewerIntent.SelectColorFilter(it)) },
            onSetCustomBrightness = { onIntent(ViewerIntent.SetCustomBrightness(it)) },
            onSelectImageScaleMode = { onIntent(ViewerIntent.SelectImageScaleMode(it)) },
            onToggleDoublePageLtr = { onIntent(ViewerIntent.ToggleDoublePageLtr) },
            onToggleDoublePageShiftOffset = { onIntent(ViewerIntent.ToggleDoublePageShiftOffset) },
            onSelectOrientationLock = { onIntent(ViewerIntent.SelectOrientationLock(it)) },
            onToggleAutoScroll = { onIntent(ViewerIntent.ToggleAutoScroll) },
            onSetAutoScrollSpeed = { onIntent(ViewerIntent.SetAutoScrollSpeed(it)) },
            onOpenGlossary = { onIntent(ViewerIntent.OpenGlossaryDialog) },
            onDismiss = { onIntent(ViewerIntent.ToggleDisplaySheet) },
        )
    }
    uiState.editingBubble?.let { (pageIdx, block) ->
        BubbleEditDialog(
            block = block,
            isRetranslating = uiState.isRetranslatingSingleBubble,
            onSave = { newText -> onIntent(ViewerIntent.SaveEditedBubble(pageIdx, block.id, newText)) },
            onDelete = { onIntent(ViewerIntent.SaveEditedBubble(pageIdx, block.id, "")) },
            onRetranslate = { hint -> onIntent(ViewerIntent.RetranslateSingleBubble(pageIdx, block, hint)) },
            onDismiss = { onIntent(ViewerIntent.DismissBubbleEditor) },
        )
    }
    if (uiState.isGlossaryDialogOpen) {
        GalleryGlossaryDialog(
            initialEntries = uiState.galleryGlossary,
            onSave = { onIntent(ViewerIntent.SaveGlossary(it)) },
            onDismiss = { onIntent(ViewerIntent.DismissGlossaryDialog) },
        )
    }
    if (uiState.showEndOfGalleryDialog) {
        EndOfGalleryDialog(
            title = uiState.detail?.gallery?.title.orEmpty(),
            onRestart = {
                onIntent(ViewerIntent.DismissEndOfGalleryPrompt)
                onIntent(ViewerIntent.PageChanged(0))
            },
            onCloseViewer = {
                onIntent(ViewerIntent.DismissEndOfGalleryPrompt)
                onBack()
            },
            onDismiss = { onIntent(ViewerIntent.DismissEndOfGalleryPrompt) },
        )
    }
}

private fun aggregateSlotTranslationStatus(
    visibleIndices: List<Int>,
    map: Map<Int, PageTranslationStatus>,
): PageTranslationStatus {
    val statuses = visibleIndices.map { map[it] ?: PageTranslationStatus.Idle }
    statuses.firstOrNull { it is PageTranslationStatus.Running }?.let { return it }
    statuses.firstOrNull { it is PageTranslationStatus.Failed }?.let { return it }
    val completed = statuses.filterIsInstance<PageTranslationStatus.Completed>()
    if (completed.isEmpty()) return PageTranslationStatus.Idle
    if (completed.size == 1) return completed.first()
    val mergedBlocks = completed.flatMap { it.result.blocks }
    val maxElapsed = completed.maxOf { it.result.elapsedMs }
    val allCache = completed.all { it.result.fromCache }
    return PageTranslationStatus.Completed(
        completed.first().result.copy(
            blocks = mergedBlocks,
            elapsedMs = maxElapsed,
            fromCache = allCache,
        ),
    )
}

internal fun resolveHorizontalStepForward(
    toRight: Boolean,
    readMode: ReadMode,
    doublePageLtr: Boolean,
): Boolean {
    val reverseLayout = readMode == ReadMode.RTL || (readMode == ReadMode.DOUBLE_PAGE && !doublePageLtr)
    return if (reverseLayout) !toRight else toRight
}

@Composable
private fun PagedMangaReader(
    pages: List<GalleryPage>,
    slots: List<PageSlot>,
    readMode: ReadMode,
    doublePageLtr: Boolean,
    currentPageIndex: Int,
    autoCrop: Boolean,
    disableDiskCache: Boolean,
    colorFilter: ColorFilter?,
    contentScale: ContentScale,
    invertTapZones: Boolean,
    hingeGapDp: Float,
    isTranslationVisible: Boolean,
    translationSettings: LocalTranslationSettings,
    pageTranslations: Map<Int, PageTranslationStatus>,
    volumeKeyDispatcher: VolumeKeyDispatcher,
    onPageChanged: (Int) -> Unit,
    onCenterTap: () -> Unit,
    onBubbleLongPress: (Int, TranslatedBubbleBlock) -> Unit,
    onReachEnd: () -> Unit,
) {
    val safeSlots = slots.ifEmpty { pages.indices.map { PageSlot(listOf(it)) } }
    val initialSlot = remember(safeSlots, readMode, doublePageLtr) {
        SpreadLayoutCalculator.slotIndexForPage(safeSlots, currentPageIndex)
    }
    val pagerState = rememberPagerState(
        initialPage = initialSlot.coerceIn(0, (safeSlots.size - 1).coerceAtLeast(0)),
        pageCount = { safeSlots.size },
    )
    val scope = rememberCoroutineScope()
    val haptics = LocalAppHaptics.current
    val reverseLayout = readMode == ReadMode.RTL || (readMode == ReadMode.DOUBLE_PAGE && !doublePageLtr)
    var lastReportedPageIndex by remember(safeSlots) { mutableStateOf<Int?>(null) }
    var pendingTargetSlot by remember(safeSlots) { mutableStateOf<Int?>(null) }
    var stepScrollJob by remember(safeSlots) { mutableStateOf<Job?>(null) }

    LaunchedEffect(currentPageIndex, safeSlots) {
        if (currentPageIndex == lastReportedPageIndex) return@LaunchedEffect
        val targetSlot = SpreadLayoutCalculator.slotIndexForPage(safeSlots, currentPageIndex)
        if (targetSlot != pagerState.currentPage && targetSlot in safeSlots.indices) {
            stepScrollJob?.cancel()
            pendingTargetSlot = null
            pagerState.scrollToPage(targetSlot)
        }
    }

    LaunchedEffect(pagerState, safeSlots) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { slotIndex ->
                val primaryPage = safeSlots.getOrNull(slotIndex)?.primaryPageIndex ?: return@collect
                lastReportedPageIndex = primaryPage
                onPageChanged(primaryPage)
            }
    }

    fun animateToSlot(target: Int) {
        pendingTargetSlot = target
        haptics.tick()
        stepScrollJob?.cancel()
        stepScrollJob = scope.launch {
            try {
                pagerState.animateScrollToPage(target)
            } finally {
                if (pendingTargetSlot == target) {
                    pendingTargetSlot = null
                }
            }
        }
    }

    fun stepForward() {
        val base = pendingTargetSlot ?: pagerState.currentPage
        val next = base + 1
        if (next <= safeSlots.lastIndex) {
            animateToSlot(next)
        } else {
            onReachEnd()
        }
    }

    fun stepBackward() {
        val base = pendingTargetSlot ?: pagerState.currentPage
        val prev = (base - 1).coerceAtLeast(0)
        if (prev != base) {
            animateToSlot(prev)
        }
    }

    LaunchedEffect(volumeKeyDispatcher, safeSlots) {
        volumeKeyDispatcher.events.collect { event ->
            when (event) {
                VolumeKeyEvent.VOLUME_DOWN -> stepForward()
                VolumeKeyEvent.VOLUME_UP -> stepBackward()
            }
        }
    }

    HorizontalPager(
        state = pagerState,
        reverseLayout = reverseLayout,
        beyondViewportPageCount = 2,
        modifier = Modifier.fillMaxSize(),
    ) { slotIndex ->
        val slot = safeSlots[slotIndex]
        ZoomableSlotView(
            slot = slot,
            pages = pages,
            doublePageLtr = doublePageLtr,
            autoCrop = autoCrop,
            disableDiskCache = disableDiskCache,
            colorFilter = colorFilter,
            contentScale = contentScale,
            hingeGapDp = hingeGapDp,
            isTranslationVisible = isTranslationVisible,
            translationSettings = translationSettings,
            pageTranslations = pageTranslations,
            onLeftTap = {
                val forwardOnLeft = if (reverseLayout) !invertTapZones else invertTapZones
                if (forwardOnLeft) stepForward() else stepBackward()
            },
            onRightTap = {
                val forwardOnLeft = if (reverseLayout) !invertTapZones else invertTapZones
                if (forwardOnLeft) stepBackward() else stepForward()
            },
            onCenterTap = onCenterTap,
            onBubbleLongPress = onBubbleLongPress,
        )
    }
}

@Composable
private fun ZoomableSlotView(
    slot: PageSlot,
    pages: List<GalleryPage>,
    doublePageLtr: Boolean,
    autoCrop: Boolean,
    disableDiskCache: Boolean,
    colorFilter: ColorFilter?,
    contentScale: ContentScale,
    hingeGapDp: Float,
    isTranslationVisible: Boolean,
    translationSettings: LocalTranslationSettings,
    pageTranslations: Map<Int, PageTranslationStatus>,
    onLeftTap: () -> Unit,
    onRightTap: () -> Unit,
    onCenterTap: () -> Unit,
    onBubbleLongPress: (Int, TranslatedBubbleBlock) -> Unit,
) {
    val scaleAnim = remember(slot) { Animatable(1f) }
    val offsetXAnim = remember(slot) { Animatable(0f) }
    val offsetYAnim = remember(slot) { Animatable(0f) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptics = LocalAppHaptics.current
    val latestOnLeftTap by rememberUpdatedState(onLeftTap)
    val latestOnRightTap by rememberUpdatedState(onRightTap)
    val latestOnCenterTap by rememberUpdatedState(onCenterTap)
    val latestOnBubbleLongPress by rememberUpdatedState(onBubbleLongPress)
    val latestPageTranslations by rememberUpdatedState(pageTranslations)
    val latestTranslationVisible by rememberUpdatedState(isTranslationVisible)
    val shortcutDispatcher = LocalShortcutDispatcher.current

    LaunchedEffect(shortcutDispatcher, slot) {
        shortcutDispatcher.events.collect { event ->
            when (event) {
                is AppShortcutEvent.ViewerZoomDelta -> {
                    val nextScale = (scaleAnim.value * event.factor).coerceIn(1f, 4f)
                    scaleAnim.animateTo(nextScale, tween(140))
                    if (nextScale <= 1.01f) {
                        offsetXAnim.animateTo(0f, tween(140))
                        offsetYAnim.animateTo(0f, tween(140))
                    }
                }
                AppShortcutEvent.ViewerZoomReset -> {
                    scaleAnim.animateTo(1f, tween(160))
                    offsetXAnim.animateTo(0f, tween(160))
                    offsetYAnim.animateTo(0f, tween(160))
                }
                is AppShortcutEvent.ViewerVerticalScroll -> {
                    if (scaleAnim.value > 1.05f) {
                        val maxY = (containerSize.height * (scaleAnim.value - 1f)) / 2f
                        offsetYAnim.animateTo((offsetYAnim.value - event.deltaPx).coerceIn(-maxY, maxY), tween(100))
                    }
                }
                else -> Unit
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(slot) {
                detectTapGestures(
                    onDoubleTap = { tapOffset ->
                        haptics.gestureStart()
                        scope.launch {
                            if (scaleAnim.value > 1.05f) {
                                launch { scaleAnim.animateTo(1f, tween(200)) }
                                launch { offsetXAnim.animateTo(0f, tween(200)) }
                                launch { offsetYAnim.animateTo(0f, tween(200)) }
                            } else {
                                val targetScale = 2.5f
                                val w = containerSize.width.toFloat().coerceAtLeast(1f)
                                val h = containerSize.height.toFloat().coerceAtLeast(1f)
                                val maxX = w * (targetScale - 1f) / 2f
                                val maxY = h * (targetScale - 1f) / 2f
                                val targetX = ((w / 2f - tapOffset.x) * (targetScale - 1f)).coerceIn(-maxX, maxX)
                                val targetY = ((h / 2f - tapOffset.y) * (targetScale - 1f)).coerceIn(-maxY, maxY)
                                launch { scaleAnim.animateTo(targetScale, tween(200)) }
                                launch { offsetXAnim.animateTo(targetX, tween(200)) }
                                launch { offsetYAnim.animateTo(targetY, tween(200)) }
                            }
                        }
                    },
                    onLongPress = { pressOffset ->
                        if (!latestTranslationVisible || containerSize.width <= 1 || containerSize.height <= 1) return@detectTapGestures
                        val s = scaleAnim.value
                        val cx = containerSize.width * 0.5f
                        val cy = containerSize.height * 0.5f
                        val contentX = (pressOffset.x - cx - offsetXAnim.value) / s + cx
                        val contentY = (pressOffset.y - cy - offsetYAnim.value) / s + cy
                        if (slot.pageIndices.size == 2) {
                            val leftPage = if (doublePageLtr) pages[slot.pageIndices[0]] else pages[slot.pageIndices[1]]
                            val rightPage = if (doublePageLtr) pages[slot.pageIndices[1]] else pages[slot.pageIndices[0]]
                            val halfW = containerSize.width * 0.5f
                            val isLeftHalf = contentX < halfW
                            val targetPage = if (isLeftHalf) leftPage else rightPage
                            val localOffset = Offset(if (isLeftHalf) contentX else contentX - halfW, contentY)
                            val blocks = (latestPageTranslations[targetPage.index] as? PageTranslationStatus.Completed)?.result?.blocks.orEmpty()
                            val ratio = if (targetPage.image.effectiveWidth > 0 && targetPage.image.effectiveHeight > 0) {
                                targetPage.image.effectiveWidth.toFloat() / targetPage.image.effectiveHeight.toFloat()
                            } else {
                                0.72f
                            }
                            hitTestTranslationBubble(localOffset, halfW, containerSize.height.toFloat(), ratio, ContentScale.Fit, blocks, density)?.let { block ->
                                haptics.click()
                                latestOnBubbleLongPress(targetPage.index, block)
                            }
                        } else {
                            val page = pages[slot.pageIndices.first()]
                            val blocks = (latestPageTranslations[page.index] as? PageTranslationStatus.Completed)?.result?.blocks.orEmpty()
                            val ratio = if (page.image.effectiveWidth > 0 && page.image.effectiveHeight > 0) {
                                page.image.effectiveWidth.toFloat() / page.image.effectiveHeight.toFloat()
                            } else {
                                0.72f
                            }
                            hitTestTranslationBubble(Offset(contentX, contentY), containerSize.width.toFloat(), containerSize.height.toFloat(), ratio, contentScale, blocks, density)?.let { block ->
                                haptics.click()
                                latestOnBubbleLongPress(page.index, block)
                            }
                        }
                    },
                    onTap = { tapOffset ->
                        val width = containerSize.width.toFloat().coerceAtLeast(1f)
                        val ratio = tapOffset.x / width
                        when {
                            ratio < 0.30f -> latestOnLeftTap()
                            ratio > 0.70f -> latestOnRightTap()
                            else -> {
                                haptics.tick()
                                latestOnCenterTap()
                            }
                        }
                    },
                )
            }
            .pointerInput(slot) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()
                        if (zoomChange != 1f || scaleAnim.value > 1.01f) {
                            val newScale = (scaleAnim.value * zoomChange).coerceIn(1f, 4f)
                            scope.launch { scaleAnim.snapTo(newScale) }
                            if (newScale <= 1.01f) {
                                scope.launch {
                                    offsetXAnim.snapTo(0f)
                                    offsetYAnim.snapTo(0f)
                                }
                            } else {
                                val maxX = (containerSize.width * (newScale - 1f)) / 2f
                                val maxY = (containerSize.height * (newScale - 1f)) / 2f
                                val nx = (offsetXAnim.value + panChange.x).coerceIn(-maxX, maxX)
                                val ny = (offsetYAnim.value + panChange.y).coerceIn(-maxY, maxY)
                                scope.launch {
                                    offsetXAnim.snapTo(nx)
                                    offsetYAnim.snapTo(ny)
                                }
                                event.changes.forEach { it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .pointerInput(slot) {
                var lastStepAtMillis = 0L
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Scroll) {
                            val scrollDelta = event.changes.firstOrNull()?.scrollDelta ?: Offset.Zero
                            if (scrollDelta == Offset.Zero) continue
                            val zoomModifier = event.keyboardModifiers.isCtrlPressed || event.keyboardModifiers.isMetaPressed
                            if (zoomModifier) {
                                val factor = if (scrollDelta.y < 0f) 1.15f else 1f / 1.15f
                                val nextScale = (scaleAnim.value * factor).coerceIn(1f, 4f)
                                scope.launch {
                                    scaleAnim.snapTo(nextScale)
                                    if (nextScale <= 1.01f) {
                                        offsetXAnim.snapTo(0f)
                                        offsetYAnim.snapTo(0f)
                                    } else {
                                        val maxX = (containerSize.width * (nextScale - 1f)) / 2f
                                        val maxY = (containerSize.height * (nextScale - 1f)) / 2f
                                        offsetXAnim.snapTo(offsetXAnim.value.coerceIn(-maxX, maxX))
                                        offsetYAnim.snapTo(offsetYAnim.value.coerceIn(-maxY, maxY))
                                    }
                                }
                                event.changes.forEach { it.consume() }
                            } else if (scaleAnim.value > 1.05f) {
                                val maxX = (containerSize.width * (scaleAnim.value - 1f)) / 2f
                                val maxY = (containerSize.height * (scaleAnim.value - 1f)) / 2f
                                val nx = (offsetXAnim.value - scrollDelta.x * 42f).coerceIn(-maxX, maxX)
                                val ny = (offsetYAnim.value - scrollDelta.y * 42f).coerceIn(-maxY, maxY)
                                scope.launch {
                                    offsetXAnim.snapTo(nx)
                                    offsetYAnim.snapTo(ny)
                                }
                                event.changes.forEach { it.consume() }
                            } else {
                                val now = System.currentTimeMillis()
                                if (now - lastStepAtMillis >= 160L) {
                                    val dy = scrollDelta.y
                                    if (dy > 0.1f) {
                                        lastStepAtMillis = now
                                        shortcutDispatcher.dispatch(AppShortcutEvent.ViewerStep(forward = true))
                                        event.changes.forEach { it.consume() }
                                    } else if (dy < -0.1f) {
                                        lastStepAtMillis = now
                                        shortcutDispatcher.dispatch(AppShortcutEvent.ViewerStep(forward = false))
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val graphicsModifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = scaleAnim.value
                scaleY = scaleAnim.value
                translationX = offsetXAnim.value
                translationY = offsetYAnim.value
            }

        if (slot.pageIndices.size == 2) {
            val leftPage = if (doublePageLtr) pages[slot.pageIndices[0]] else pages[slot.pageIndices[1]]
            val rightPage = if (doublePageLtr) pages[slot.pageIndices[1]] else pages[slot.pageIndices[0]]
            Row(
                modifier = graphicsModifier,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MangaPageWithOverlay(
                    page = leftPage,
                    autoCrop = autoCrop,
                    disableDiskCache = disableDiskCache,
                    colorFilter = colorFilter,
                    contentScale = ContentScale.Fit,
                    isTranslationVisible = isTranslationVisible,
                    translationSettings = translationSettings,
                    translationStatus = pageTranslations[leftPage.index],
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                if (hingeGapDp > 0f) {
                    Spacer(Modifier.width(hingeGapDp.dp))
                }
                MangaPageWithOverlay(
                    page = rightPage,
                    autoCrop = autoCrop,
                    disableDiskCache = disableDiskCache,
                    colorFilter = colorFilter,
                    contentScale = ContentScale.Fit,
                    isTranslationVisible = isTranslationVisible,
                    translationSettings = translationSettings,
                    translationStatus = pageTranslations[rightPage.index],
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
        } else {
            val page = pages[slot.pageIndices.first()]
            MangaPageWithOverlay(
                page = page,
                autoCrop = autoCrop,
                disableDiskCache = disableDiskCache,
                colorFilter = colorFilter,
                contentScale = contentScale,
                isTranslationVisible = isTranslationVisible,
                translationSettings = translationSettings,
                translationStatus = pageTranslations[page.index],
                modifier = graphicsModifier,
            )
        }
    }
}

@Composable
private fun VerticalMangaReader(
    pages: List<GalleryPage>,
    currentPageIndex: Int,
    autoCrop: Boolean,
    disableDiskCache: Boolean,
    colorFilter: ColorFilter?,
    isTranslationVisible: Boolean,
    translationSettings: LocalTranslationSettings,
    pageTranslations: Map<Int, PageTranslationStatus>,
    isAutoScrolling: Boolean,
    autoScrollSpeed: Int,
    volumeKeyDispatcher: VolumeKeyDispatcher,
    onPageChanged: (Int) -> Unit,
    onCenterTap: () -> Unit,
    onBubbleLongPress: (Int, TranslatedBubbleBlock) -> Unit,
    onReachEnd: () -> Unit,
) {
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = currentPageIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0)),
    )
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptics = LocalAppHaptics.current
    var verticalScale by remember { mutableFloatStateOf(1f) }
    var verticalOffsetX by remember { mutableFloatStateOf(0f) }
    var viewportWidth by remember { mutableFloatStateOf(1f) }
    var lastReportedIndex by remember {
        mutableStateOf(currentPageIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0)))
    }
    var pendingTargetIndex by remember(pages.size) { mutableStateOf<Int?>(null) }
    var stepScrollJob by remember(pages.size) { mutableStateOf<Job?>(null) }

    LaunchedEffect(currentPageIndex, pages.size) {
        val target = currentPageIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
        if (target != lastReportedIndex && target != listState.firstVisibleItemIndex) {
            stepScrollJob?.cancel()
            pendingTargetIndex = null
            lastReportedIndex = target
            listState.scrollToItem(target)
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect { index ->
                lastReportedIndex = index
                onPageChanged(index)
            }
    }

    LaunchedEffect(isAutoScrolling, autoScrollSpeed) {
        if (!isAutoScrolling) return@LaunchedEffect
        var lastNanos = 0L
        while (isAutoScrolling) {
            withFrameNanos { frameNanos ->
                if (lastNanos == 0L) {
                    lastNanos = frameNanos
                    return@withFrameNanos
                }
                val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
                lastNanos = frameNanos
                val deltaPx = autoScrollSpeed * dt
                scope.launch {
                    if (listState.canScrollForward) {
                        listState.scrollBy(deltaPx)
                    } else {
                        onReachEnd()
                    }
                }
            }
        }
    }

    val vertShortcutDispatcher = LocalShortcutDispatcher.current
    LaunchedEffect(vertShortcutDispatcher) {
        vertShortcutDispatcher.events.collect { event ->
            when (event) {
                is AppShortcutEvent.ViewerVerticalScroll -> {
                    listState.animateScrollBy(
                        event.deltaPx,
                        tween(durationMillis = 160, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                    )
                }
                is AppShortcutEvent.ViewerZoomDelta -> {
                    verticalScale = (verticalScale * event.factor).coerceIn(1f, 3f)
                    if (verticalScale <= 1.01f) verticalOffsetX = 0f
                }
                AppShortcutEvent.ViewerZoomReset -> {
                    verticalScale = 1f
                    verticalOffsetX = 0f
                }
                else -> Unit
            }
        }
    }

    LaunchedEffect(volumeKeyDispatcher, pages) {
        volumeKeyDispatcher.events.collect { event ->
            if (pages.isEmpty()) return@collect
            val base = pendingTargetIndex ?: listState.firstVisibleItemIndex
            val target = when (event) {
                VolumeKeyEvent.VOLUME_DOWN -> (base + 1).coerceAtMost(pages.lastIndex)
                VolumeKeyEvent.VOLUME_UP -> (base - 1).coerceAtLeast(0)
            }
            if (target != base) {
                pendingTargetIndex = target
                haptics.tick()
                stepScrollJob?.cancel()
                stepScrollJob = scope.launch {
                    try {
                        listState.animateScrollToItem(target)
                    } finally {
                        if (pendingTargetIndex == target) {
                            pendingTargetIndex = null
                        }
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { viewportWidth = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()
                        if (zoomChange != 1f || (verticalScale > 1.01f && event.changes.size >= 2)) {
                            val nextScale = (verticalScale * zoomChange).coerceIn(1f, 3f)
                            verticalScale = nextScale
                            if (nextScale <= 1.01f) {
                                verticalOffsetX = 0f
                            } else {
                                val maxX = viewportWidth * (nextScale - 1f) * 0.5f
                                verticalOffsetX = (verticalOffsetX + panChange.x).coerceIn(-maxX, maxX)
                                event.changes.forEach { it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Scroll &&
                            (event.keyboardModifiers.isCtrlPressed || event.keyboardModifiers.isMetaPressed)
                        ) {
                            val dy = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                            if (dy != 0f) {
                                val factor = if (dy < 0f) 1.15f else 1f / 1.15f
                                verticalScale = (verticalScale * factor).coerceIn(1f, 3f)
                                if (verticalScale <= 1.01f) verticalOffsetX = 0f
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
                }
            },
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .desktopDragScroll(listState, enabled = verticalScale <= 1.05f)
                .graphicsLayer {
                    scaleX = verticalScale
                    scaleY = verticalScale
                    translationX = verticalOffsetX
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = {
                            haptics.gestureStart()
                            if (verticalScale > 1.05f) {
                                verticalScale = 1f
                                verticalOffsetX = 0f
                            } else {
                                verticalScale = 2.1f
                            }
                        },
                        onTap = {
                            haptics.tick()
                            onCenterTap()
                        },
                    )
                },
        ) {
            items(pages, key = { it.index }) { page ->
                val ratio = if (page.image.effectiveWidth > 0 && page.image.effectiveHeight > 0) {
                    (page.image.effectiveWidth.toFloat() / page.image.effectiveHeight.toFloat())
                        .coerceIn(0.35f, 2.5f)
                } else {
                    0.72f
                }
                var itemSize by remember { mutableStateOf(IntSize.Zero) }
                MangaPageWithOverlay(
                    page = page,
                    autoCrop = autoCrop,
                    disableDiskCache = disableDiskCache,
                    colorFilter = colorFilter,
                    contentScale = ContentScale.FillWidth,
                    isTranslationVisible = isTranslationVisible,
                    translationSettings = translationSettings,
                    translationStatus = pageTranslations[page.index],
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(ratio)
                        .onSizeChanged { itemSize = it }
                        .pointerInput(page.index, isTranslationVisible, pageTranslations[page.index]) {
                            detectTapGestures(
                                onTap = {
                                    haptics.tick()
                                    onCenterTap()
                                },
                                onLongPress = { offset ->
                                    if (!isTranslationVisible) return@detectTapGestures
                                    val blocks = (pageTranslations[page.index] as? PageTranslationStatus.Completed)
                                        ?.result?.blocks.orEmpty()
                                    hitTestTranslationBubble(
                                        tapOffset = offset,
                                        canvasWidth = itemSize.width.toFloat(),
                                        canvasHeight = itemSize.height.toFloat(),
                                        imageAspectRatio = ratio,
                                        contentScale = ContentScale.FillWidth,
                                        blocks = blocks,
                                        density = density,
                                    )?.let { block ->
                                        haptics.click()
                                        onBubbleLongPress(page.index, block)
                                    }
                                },
                            )
                        },
                )
            }
        }
    }
}

@Composable
private fun MangaPageWithOverlay(
    page: GalleryPage,
    autoCrop: Boolean,
    disableDiskCache: Boolean,
    colorFilter: ColorFilter?,
    contentScale: ContentScale,
    isTranslationVisible: Boolean,
    translationSettings: LocalTranslationSettings,
    translationStatus: PageTranslationStatus?,
    modifier: Modifier = Modifier,
) {
    val context = LocalPlatformContext.current
    var retryToken by remember(page.image.url, autoCrop) { mutableIntStateOf(0) }
    val metadataAspectRatio = remember(page.image.effectiveWidth, page.image.effectiveHeight) {
        if (page.image.effectiveWidth > 0 && page.image.effectiveHeight > 0) {
            (page.image.effectiveWidth.toFloat() / page.image.effectiveHeight.toFloat()).coerceIn(0.25f, 4f)
        } else {
            0.72f
        }
    }
    var renderedAspectRatio by remember(page.image.url, autoCrop) {
        mutableFloatStateOf(metadataAspectRatio)
    }
    val imageRequest = remember(context, page.image.url, autoCrop, disableDiskCache, retryToken) {
        buildPageImageRequest(context, page, autoCrop, disableDiskCache, retryToken)
    }

    Box(modifier = modifier) {
        MangaPageImage(
            request = imageRequest,
            contentDescription = page.name,
            contentScale = contentScale,
            colorFilter = colorFilter,
            onRetry = { retryToken++ },
            onImageDimensions = { w, h ->
                if (w > 0 && h > 0) {
                    renderedAspectRatio = (w.toFloat() / h.toFloat()).coerceIn(0.25f, 4f)
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
        val activeBlocks = when (translationStatus) {
            is PageTranslationStatus.Completed -> translationStatus.result.blocks
            is PageTranslationStatus.Running -> translationStatus.partialBlocks
            else -> emptyList()
        }
        if (isTranslationVisible && activeBlocks.isNotEmpty()) {
            MangaTranslationOverlay(
                blocks = activeBlocks,
                imageAspectRatio = renderedAspectRatio,
                contentScale = contentScale,
                fontStyle = translationSettings.overlayFontStyle,
                fontScale = translationSettings.overlayFontScale,
                strokeWidthDp = translationSettings.overlayStrokeWidth,
                opacity = translationSettings.overlayOpacity,
                ellipticalMask = translationSettings.overlayEllipticalMask,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MangaPageImage(
    request: ImageRequest,
    contentDescription: String,
    contentScale: ContentScale,
    colorFilter: ColorFilter?,
    onRetry: () -> Unit,
    onImageDimensions: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    SubcomposeAsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = contentScale,
        colorFilter = colorFilter,
        onSuccess = { state ->
            val img = state.result.image
            onImageDimensions(img.width, img.height)
        },
        loading = {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ContainedLoadingIndicator()
            }
        },
        error = {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("이미지 로드 실패", color = Color.White.copy(alpha = 0.78f))
                    OutlinedButton(onClick = onRetry, shape = ExpressiveShapeTokens.Pill) {
                        Text("다시 시도")
                    }
                }
            }
        },
        modifier = modifier,
    )
}

@Composable
private fun ViewerTopOverlay(
    title: String,
    pageText: String,
    isDesktop: Boolean,
    galleryId: Long,
    currentPageNumber: Int,
    isOffline: Boolean,
    isBookmarkedPage: Boolean,
    isTranslationEnabled: Boolean,
    hasCurrentTranslation: Boolean,
    isCodexMode: Boolean,
    onToggleBookmarkPage: () -> Unit,
    onCopyGalleryUrl: () -> Unit,
    onCopyPageUrl: () -> Unit,
    onCopyViewportImage: () -> Unit,
    onSaveViewportImage: () -> Unit,
    onSavePage: (Boolean) -> Unit,
    onSharePage: (Boolean) -> Unit,
    onOpenDisplaySheet: () -> Unit,
    onToggleTranslation: () -> Unit,
    onBack: () -> Unit,
) {
    var shareMenuExpanded by remember { mutableStateOf(false) }

    val topInset = LocalDesktopTitleBarInset.current
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.94f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = topInset)
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "닫기")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (isOffline) "$pageText · 오프라인" else pageText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onToggleBookmarkPage) {
                Icon(
                    imageVector = if (isBookmarkedPage) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    contentDescription = "페이지 북마크",
                    tint = if (isBookmarkedPage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box {
                IconButton(onClick = { shareMenuExpanded = true }) {
                    Icon(Icons.Rounded.Share, contentDescription = "저장 및 공유")
                }
                DropdownMenu(
                    expanded = shareMenuExpanded,
                    onDismissRequest = { shareMenuExpanded = false },
                ) {
                    if (isDesktop) {
                        if (galleryId > 0L) {
                            DropdownMenuItem(
                                text = { Text("작품 URL 복사") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    shareMenuExpanded = false
                                    onCopyGalleryUrl()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("현재 페이지 URL 복사 (${currentPageNumber}P)") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.AddLink, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    shareMenuExpanded = false
                                    onCopyPageUrl()
                                },
                            )
                            HorizontalDivider()
                        }
                        DropdownMenuItem(
                            text = { Text("보고 있는 이미지 클립보드 복사") },
                            leadingIcon = {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            onClick = {
                                shareMenuExpanded = false
                                onCopyViewportImage()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("보고 있는 이미지 저장...") },
                            leadingIcon = {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            onClick = {
                                shareMenuExpanded = false
                                onSaveViewportImage()
                            },
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("원본 페이지 저장") },
                            onClick = {
                                shareMenuExpanded = false
                                onSavePage(false)
                            },
                        )
                        if (hasCurrentTranslation) {
                            DropdownMenuItem(
                                text = { Text("번역본 페이지 저장") },
                                onClick = {
                                    shareMenuExpanded = false
                                    onSavePage(true)
                                },
                            )
                        }
                    } else {
                        DropdownMenuItem(
                            text = { Text("원본 페이지 저장") },
                            onClick = {
                                shareMenuExpanded = false
                                onSavePage(false)
                            },
                        )
                        if (hasCurrentTranslation) {
                            DropdownMenuItem(
                                text = { Text("번역본 페이지 저장") },
                                onClick = {
                                    shareMenuExpanded = false
                                    onSavePage(true)
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("원본 페이지 공유") },
                            onClick = {
                                shareMenuExpanded = false
                                onSharePage(false)
                            },
                        )
                        if (hasCurrentTranslation) {
                            DropdownMenuItem(
                                text = { Text("번역본 페이지 공유") },
                                onClick = {
                                    shareMenuExpanded = false
                                    onSharePage(true)
                                },
                            )
                        }
                    }
                }
            }
            IconButton(onClick = onOpenDisplaySheet) {
                Icon(Icons.Rounded.Tune, contentDescription = "표시 설정")
            }
            Surface(
                shape = ExpressiveShapeTokens.Pill,
                color = if (isTranslationEnabled) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                modifier = Modifier
                    .height(34.dp)
                    .clip(ExpressiveShapeTokens.Pill)
                    .clickable(onClick = onToggleTranslation),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Translate,
                        contentDescription = null,
                        tint = if (isTranslationEnabled) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = when {
                            isTranslationEnabled -> "번역"
                            isCodexMode -> "비전"
                            else -> "로컬"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isTranslationEnabled) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ViewerBottomOverlay(
    uiState: ViewerUiState,
    pages: List<GalleryPage>,
    effectiveReadMode: ReadMode,
    totalPages: Int,
    onSeekPage: (Int) -> Unit,
    onSelectReadMode: (ReadMode) -> Unit,
    onToggleAutoCrop: () -> Unit,
    onToggleInvertTapZones: () -> Unit,
    onToggleVolumeKeys: () -> Unit,
    onToggleAutoScroll: () -> Unit,
    onTogglePeekOriginal: () -> Unit,
    onRetranslate: () -> Unit,
    onOpenGlossary: () -> Unit,
) {
    val maxIndex = (totalPages - 1).coerceAtLeast(1)
    val haptics = LocalAppHaptics.current
    val thumbListState = rememberLazyListState()
    val pageSliderState = rememberSliderState(
        uiState.currentPageIndex.toFloat().coerceIn(0f, maxIndex.toFloat()),
        0,
        0f..maxIndex.toFloat(),
    )
    LaunchedEffect(uiState.currentPageIndex, maxIndex) {
        val target = uiState.currentPageIndex.toFloat().coerceIn(0f, maxIndex.toFloat())
        if (pageSliderState.value != target) pageSliderState.value = target
        if (uiState.currentPageIndex in pages.indices) {
            thumbListState.animateScrollToItem((uiState.currentPageIndex - 2).coerceAtLeast(0))
        }
    }
    val chipColors = FilterChipDefaults.filterChipColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        labelColor = MaterialTheme.colorScheme.onSurface,
        iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
    )

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(32.dp),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (pages.size > 1) {
                LazyRow(
                    state = thumbListState,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    itemsIndexed(pages, key = { _, p -> p.index }) { idx, page ->
                        val selected = idx == uiState.currentPageIndex
                        val bookmarked = idx in uiState.bookmarkedPages
                        Box(
                            modifier = Modifier
                                .width(42.dp)
                                .height(58.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                )
                                .clickable {
                                    haptics.tick()
                                    onSeekPage(idx)
                                },
                        ) {
                            AsyncImage(
                                model = page.thumbnail.url,
                                contentDescription = "${idx + 1}페이지",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            if (bookmarked) {
                                Icon(
                                    imageVector = Icons.Rounded.Bookmark,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(14.dp)
                                        .padding(2.dp),
                                )
                            }
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .background(Color.Black.copy(alpha = 0.62f))
                                    .fillMaxWidth()
                                    .padding(vertical = 1.dp),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "${uiState.currentPageIndex + 1}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Slider(
                    state = pageSliderState,
                    onValueChange = {
                        val targetPage = it.toInt()
                        if (targetPage != uiState.currentPageIndex) {
                            haptics.segmentTick()
                        }
                        pageSliderState.value = it
                        onSeekPage(targetPage)
                    },
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "$totalPages",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            ExpressiveConnectedToggleGroup(
                options = ReadMode.entries,
                selected = effectiveReadMode,
                labelProvider = { it.shortKoreanLabel() },
                onSelect = onSelectReadMode,
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FilterChip(
                    selected = uiState.readerSettings.autoCropMargins,
                    onClick = onToggleAutoCrop,
                    label = { Text("여백 자르기", maxLines = 1, softWrap = false) },
                    leadingIcon = {
                        Icon(Icons.Rounded.Crop, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    colors = chipColors,
                    border = null,
                    shape = ExpressiveShapeTokens.Pill,
                )
                if (LocalAppContainer.current.environment.supportsVolumeKeyNav) {
                    FilterChip(
                        selected = uiState.readerSettings.volumeKeyNavigation,
                        onClick = onToggleVolumeKeys,
                        label = { Text("볼륨키", maxLines = 1, softWrap = false) },
                        leadingIcon = {
                            Icon(
                                Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        colors = chipColors,
                        border = null,
                        shape = ExpressiveShapeTokens.Pill,
                    )
                }
                FilterChip(
                    selected = uiState.readerSettings.invertTapZones,
                    onClick = onToggleInvertTapZones,
                    label = { Text("탭 반전", maxLines = 1, softWrap = false) },
                    leadingIcon = {
                        Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    colors = chipColors,
                    border = null,
                    shape = ExpressiveShapeTokens.Pill,
                )
                if (effectiveReadMode == ReadMode.VERTICAL) {
                    FilterChip(
                        selected = uiState.isAutoScrolling,
                        onClick = onToggleAutoScroll,
                        label = { Text(if (uiState.isAutoScrolling) "스크롤 중지" else "자동 스크롤", maxLines = 1, softWrap = false) },
                        leadingIcon = {
                            Icon(
                                imageVector = if (uiState.isAutoScrolling) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        colors = chipColors,
                        border = null,
                        shape = ExpressiveShapeTokens.Pill,
                    )
                }
                if (uiState.isTranslationEnabled) {
                    FilterChip(
                        selected = uiState.isPeekingOriginal,
                        onClick = onTogglePeekOriginal,
                        label = { Text("원문 보기", maxLines = 1, softWrap = false) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        colors = chipColors,
                        border = null,
                        shape = ExpressiveShapeTokens.Pill,
                    )
                    FilterChip(
                        selected = false,
                        onClick = onRetranslate,
                        label = { Text("다시 번역", maxLines = 1, softWrap = false) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        colors = chipColors,
                        border = null,
                        shape = ExpressiveShapeTokens.Pill,
                    )
                    FilterChip(
                        selected = uiState.galleryGlossary.isNotEmpty(),
                        onClick = onOpenGlossary,
                        label = { Text("용어집", maxLines = 1, softWrap = false) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Book, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        colors = chipColors,
                        border = null,
                        shape = ExpressiveShapeTokens.Pill,
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun TabletopControlDeck(
    uiState: ViewerUiState,
    effectiveReadMode: ReadMode,
    totalPages: Int,
    onBack: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekPage: (Int) -> Unit,
    onSelectReadMode: (ReadMode) -> Unit,
    onToggleAutoCrop: () -> Unit,
    onToggleInvertTapZones: () -> Unit,
    onToggleVolumeKeys: () -> Unit,
    onToggleTranslation: () -> Unit,
    onTogglePeekOriginal: () -> Unit,
    onRetranslate: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenGlossary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val maxIndex = (totalPages - 1).coerceAtLeast(1)
    val haptics = LocalAppHaptics.current
    val pageSliderState = rememberSliderState(
        uiState.currentPageIndex.toFloat().coerceIn(0f, maxIndex.toFloat()),
        0,
        0f..maxIndex.toFloat(),
    )
    LaunchedEffect(uiState.currentPageIndex, maxIndex) {
        val target = uiState.currentPageIndex.toFloat().coerceIn(0f, maxIndex.toFloat())
        if (pageSliderState.value != target) pageSliderState.value = target
    }
    val chipColors = FilterChipDefaults.filterChipColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        labelColor = MaterialTheme.colorScheme.onSurface,
        iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
    )

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "닫기")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = uiState.detail?.gallery?.title.orEmpty(),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "테이블탑 모드 · ${uiState.currentPageIndex + 1} / $totalPages",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onToggleBookmark) {
                    Icon(
                        imageVector = if (uiState.currentPageIndex in uiState.bookmarkedPages) {
                            Icons.Rounded.Bookmark
                        } else {
                            Icons.Rounded.BookmarkBorder
                        },
                        contentDescription = "페이지 북마크",
                    )
                }
                IconButton(onClick = onToggleTranslation) {
                    Icon(
                        imageVector = Icons.Rounded.Translate,
                        contentDescription = "로컬 번역",
                        tint = if (uiState.isTranslationEnabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FilledTonalButton(
                    onClick = onPrevious,
                    enabled = uiState.currentPageIndex > 0,
                    shape = ExpressiveShapeTokens.Pill,
                    elevation = ShadowlessDefaults.buttonElevation(),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = null)
                    Text("이전 페이지")
                }
                Button(
                    onClick = onNext,
                    enabled = uiState.currentPageIndex < totalPages - 1,
                    shape = ExpressiveShapeTokens.Pill,
                    elevation = ShadowlessDefaults.buttonElevation(),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                ) {
                    Text("다음 페이지")
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("${uiState.currentPageIndex + 1}", style = MaterialTheme.typography.labelLarge)
                Slider(
                    state = pageSliderState,
                    onValueChange = {
                        val targetPage = it.toInt()
                        if (targetPage != uiState.currentPageIndex) {
                            haptics.segmentTick()
                        }
                        pageSliderState.value = it
                        onSeekPage(targetPage)
                    },
                    modifier = Modifier.weight(1f),
                )
                Text("$totalPages", style = MaterialTheme.typography.labelLarge)
            }

            ExpressiveConnectedToggleGroup(
                options = ReadMode.entries,
                selected = effectiveReadMode,
                labelProvider = { it.shortKoreanLabel() },
                onSelect = onSelectReadMode,
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FilterChip(
                    selected = uiState.readerSettings.autoCropMargins,
                    onClick = onToggleAutoCrop,
                    label = { Text("여백 자르기", maxLines = 1, softWrap = false) },
                    leadingIcon = { Icon(Icons.Rounded.Crop, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    colors = chipColors,
                    border = null,
                    shape = ExpressiveShapeTokens.Pill,
                )
                if (LocalAppContainer.current.environment.supportsVolumeKeyNav) {
                    FilterChip(
                        selected = uiState.readerSettings.volumeKeyNavigation,
                        onClick = onToggleVolumeKeys,
                        label = { Text("볼륨키", maxLines = 1, softWrap = false) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        colors = chipColors,
                        border = null,
                        shape = ExpressiveShapeTokens.Pill,
                    )
                }
                FilterChip(
                    selected = uiState.readerSettings.invertTapZones,
                    onClick = onToggleInvertTapZones,
                    label = { Text("탭 반전", maxLines = 1, softWrap = false) },
                    leadingIcon = { Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    colors = chipColors,
                    border = null,
                    shape = ExpressiveShapeTokens.Pill,
                )
                if (uiState.isTranslationEnabled) {
                    FilterChip(
                        selected = uiState.isPeekingOriginal,
                        onClick = onTogglePeekOriginal,
                        label = { Text("원문", maxLines = 1, softWrap = false) },
                        leadingIcon = { Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        colors = chipColors,
                        border = null,
                        shape = ExpressiveShapeTokens.Pill,
                    )
                    FilterChip(
                        selected = false,
                        onClick = onRetranslate,
                        label = { Text("재번역", maxLines = 1, softWrap = false) },
                        leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        colors = chipColors,
                        border = null,
                        shape = ExpressiveShapeTokens.Pill,
                    )
                    FilterChip(
                        selected = uiState.galleryGlossary.isNotEmpty(),
                        onClick = onOpenGlossary,
                        label = { Text("용어집", maxLines = 1, softWrap = false) },
                        leadingIcon = { Icon(Icons.Rounded.Book, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        colors = chipColors,
                        border = null,
                        shape = ExpressiveShapeTokens.Pill,
                    )
                }
            }
        }
    }
}

private fun buildPageImageRequest(
    context: PlatformContext,
    page: GalleryPage,
    autoCrop: Boolean,
    disableDiskCache: Boolean = false,
    retryToken: Int = 0,
): ImageRequest {
    val builder = ImageRequest.Builder(context)
        .data(page.image.url)
        .precision(Precision.INEXACT)
        .crossfade(false)
    if (disableDiskCache) {
        builder.diskCachePolicy(CachePolicy.DISABLED)
    }
    if (retryToken > 0) {
        builder.memoryCacheKey("${page.image.url}#retry_$retryToken")
        builder.diskCachePolicy(CachePolicy.DISABLED)
    }
    if (page.image.effectiveWidth > 2400 || page.image.effectiveHeight > 3600) {
        builder.size(Size(2400, 3600))
    }
    if (autoCrop) {
        builder.transformations(createAutoCropTransformation())
    }
    return builder.build()
}

@Composable
private fun TranslationFloatingStatusPill(
    status: PageTranslationStatus,
    isPeekingOriginal: Boolean,
    onTogglePeek: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (label, containerColor, contentColor, showSpinner, onClickAction) = when {
        isPeekingOriginal -> StatusPillSpec(
            label = "원문 표시 중 · 눌러서 번역",
            container = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f),
            content = MaterialTheme.colorScheme.onSecondaryContainer,
            spinner = false,
            onClick = onTogglePeek,
        )
        status is PageTranslationStatus.Running -> StatusPillSpec(
            label = status.stageLabel,
            container = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
            content = MaterialTheme.colorScheme.onSurface,
            spinner = true,
            onClick = null,
        )
        status is PageTranslationStatus.Failed -> StatusPillSpec(
            label = "번역 실패 · 다시 시도",
            container = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.94f),
            content = MaterialTheme.colorScheme.onErrorContainer,
            spinner = false,
            onClick = onRetry,
        )
        status is PageTranslationStatus.Completed -> {
            val res = status.result
            val backendPrefix = res.activeBackendLabel
                .substringBefore(" ")
                .takeIf { it.isNotBlank() }
            val timingText = if (res.fromCache || res.elapsedMs <= 0L) {
                "캐시"
            } else {
                String.format(Locale.US, "%.1f초", res.elapsedMs / 1000.0)
            }
            val summary = if (res.blocks.isEmpty()) {
                "대사 없음"
            } else if (backendPrefix != null && !res.fromCache) {
                "$backendPrefix · $timingText · ${res.blocks.size}개"
            } else {
                "$timingText · ${res.blocks.size}개 · 원문"
            }
            StatusPillSpec(
                label = summary,
                container = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f),
                content = MaterialTheme.colorScheme.onPrimaryContainer,
                spinner = false,
                onClick = onTogglePeek,
            )
        }
        else -> return
    }

    Surface(
        shape = CircleShape,
        color = containerColor,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = modifier
            .height(32.dp)
            .clip(CircleShape)
            .then(if (onClickAction != null) Modifier.clickable(onClick = onClickAction) else Modifier),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (showSpinner) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = contentColor,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}

private data class StatusPillSpec(
    val label: String,
    val container: Color,
    val content: Color,
    val spinner: Boolean,
    val onClick: (() -> Unit)?,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LocalTranslationSetupSheet(
    uiState: ViewerUiState,
    onSelectBackendMode: (TranslationBackendMode) -> Unit,
    onSelectGatewaySource: (CodexGatewaySource) -> Unit,
    onStartCodexLogin: () -> Unit,
    onCancelCodexLogin: () -> Unit,
    onSelectCodexModel: (String) -> Unit,
    onSaveOpenRouterApiKey: (String) -> Unit,
    onRefreshCodexModels: (String?, String?) -> Unit,
    onSaveCodexConfig: (String, String, String, CodexWireApi) -> Unit,
    onSelectProfile: (LocalModelProfile) -> Unit,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val haptics = LocalAppHaptics.current
    val isCodexMode = uiState.translationSettings.backendMode == TranslationBackendMode.CODEX_GATEWAY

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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = if (isCodexMode) "비전 API 번역 설정" else "로컬 번역 모델 설치 (NPU · GPU)",
                style = MaterialTheme.typography.titleLarge,
            )

            ExpressiveConnectedToggleGroup(
                options = TranslationBackendMode.entries,
                selected = uiState.translationSettings.backendMode,
                labelProvider = { it.shortLabel },
                onSelect = onSelectBackendMode,
            )

            if (isCodexMode) {
                val gatewaySource = uiState.translationSettings.codexGatewaySource
                Text(
                    text = "말풍선만 탐지(11MB)해 크롭 이미지로 비전 모델에 전송합니다. OCR과 로컬 LLM 없이 빠르고 원본 그림은 보내지 않습니다.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ExpressiveConnectedToggleGroup(
                    options = CodexGatewaySource.entries,
                    selected = gatewaySource,
                    labelProvider = { it.shortLabel },
                    onSelect = onSelectGatewaySource,
                )

                var codexUrl by remember(uiState.translationSettings.codexGatewayUrl) {
                    mutableStateOf(uiState.translationSettings.codexGatewayUrl)
                }
                var codexApiKey by remember(uiState.translationSettings.codexApiKey) {
                    mutableStateOf(uiState.translationSettings.codexApiKey)
                }
                var openRouterApiKey by remember(uiState.translationSettings.openRouterApiKey) {
                    mutableStateOf(uiState.translationSettings.openRouterApiKey)
                }
                var codexWireApi by remember(uiState.translationSettings.codexWireApi) {
                    mutableStateOf(uiState.translationSettings.codexWireApi)
                }

                when (gatewaySource) {
                    CodexGatewaySource.EMBEDDED -> {
                        val gw = uiState.embeddedGatewayState
                        Surface(
                            shape = ExpressiveShapeTokens.Pill,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                text = if (gw is EmbeddedGatewayState.Running) {
                                    "내장 게이트웨이 실행 중 · ${gw.baseUrl}"
                                } else {
                                    "내장 게이트웨이 자동 시작"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                        if (uiState.translationSettings.codexOAuthSignedIn) {
                            Surface(
                                shape = ExpressiveShapeTokens.Pill,
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    text = "연결됨: ${uiState.translationSettings.codexOAuthEmail.ifBlank { "OpenAI Codex" }}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        } else if (uiState.codexLoginState is CodexLoginState.WaitingForBrowser || uiState.codexLoginState is CodexLoginState.ExchangingToken) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            OutlinedButton(
                                onClick = {
                                    haptics.tick()
                                    onCancelCodexLogin()
                                },
                                shape = ExpressiveShapeTokens.Pill,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("로그인 대기 취소")
                            }
                        } else {
                            Button(
                                onClick = {
                                    haptics.confirm()
                                    onStartCodexLogin()
                                },
                                shape = ExpressiveShapeTokens.Pill,
                                elevation = ShadowlessDefaults.buttonElevation(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                            ) {
                                Text("OpenAI Codex 로그인")
                            }
                        }
                    }
                    CodexGatewaySource.OPENROUTER -> {
                        OutlinedTextField(
                            value = openRouterApiKey,
                            onValueChange = { openRouterApiKey = it },
                            label = { Text("OpenRouter API 키") },
                            placeholder = { Text("sk-or-v1-...") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        FilledTonalButton(
                            onClick = {
                                haptics.confirm()
                                onSaveOpenRouterApiKey(openRouterApiKey)
                            },
                            enabled = openRouterApiKey.isNotBlank(),
                            shape = ExpressiveShapeTokens.Pill,
                            elevation = ShadowlessDefaults.buttonElevation(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                        ) {
                            Text("API 키 저장 및 모델 불러오기")
                        }
                    }
                    CodexGatewaySource.EXTERNAL -> {
                        OutlinedTextField(
                            value = codexUrl,
                            onValueChange = { codexUrl = it },
                            label = { Text("외부 게이트웨이 주소") },
                            placeholder = { Text("http://192.168.0.10:8317/v1") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = codexApiKey,
                            onValueChange = { codexApiKey = it },
                            label = { Text("API 키 / 토큰 (선택)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                val canSelectModel = when (gatewaySource) {
                    CodexGatewaySource.EMBEDDED -> uiState.translationSettings.codexOAuthSignedIn
                    CodexGatewaySource.OPENROUTER -> uiState.translationSettings.openRouterApiKey.isNotBlank()
                    CodexGatewaySource.EXTERNAL ->
                        codexUrl.trim().startsWith("http://") || codexUrl.trim().startsWith("https://")
                }
                CodexModelDropdown(
                    selectedModelId = uiState.translationSettings.activeVisionModel,
                    models = uiState.codexAvailableModels,
                    isEnabled = canSelectModel,
                    isLoading = uiState.isLoadingCodexModels,
                    placeholderText = when (gatewaySource) {
                        CodexGatewaySource.EMBEDDED -> "OpenAI 로그인 후 모델 목록이 표시됩니다"
                        CodexGatewaySource.OPENROUTER -> "OpenRouter API 키 저장 후 모델 목록이 표시됩니다"
                        CodexGatewaySource.EXTERNAL -> "게이트웨이 저장 후 모델 목록을 불러옵니다"
                    },
                    errorMessage = uiState.codexModelsError,
                    onSelectModel = onSelectCodexModel,
                    onRefreshModels = {
                        when (gatewaySource) {
                            CodexGatewaySource.EMBEDDED -> onRefreshCodexModels(null, null)
                            CodexGatewaySource.OPENROUTER -> onRefreshCodexModels(null, openRouterApiKey)
                            CodexGatewaySource.EXTERNAL -> onRefreshCodexModels(codexUrl, codexApiKey)
                        }
                    },
                )
                if (gatewaySource == CodexGatewaySource.EXTERNAL) {
                    ExpressiveConnectedToggleGroup(
                        options = CodexWireApi.entries,
                        selected = codexWireApi,
                        labelProvider = { it.shortLabel },
                        onSelect = { codexWireApi = it },
                    )
                    FilledTonalButton(
                        onClick = {
                            haptics.confirm()
                            onSaveCodexConfig(codexUrl, codexApiKey, uiState.translationSettings.codexModel, codexWireApi)
                        },
                        enabled = codexUrl.isNotBlank(),
                        shape = ExpressiveShapeTokens.Pill,
                        elevation = ShadowlessDefaults.buttonElevation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Text("게이트웨이 설정 저장")
                    }
                }
            } else {
                Text(
                    text = "LiteRT-LM 가속(NPU → GPU → YNNPACK)과 RT-DETR NNAPI로 기기 안에서 빠르게 번역합니다.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                uiState.deviceAcceleratorInfo?.let { info ->
                    Surface(
                        shape = ExpressiveShapeTokens.Pill,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            text = "${info.socFamily.displayLabel} · ${info.recommendedLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }

                val selectableProfiles = listOf(
                    LocalModelProfile.QWEN3_0_6B_FAST,
                    LocalModelProfile.QWEN3_1_7B_BALANCED,
                    LocalModelProfile.NPU_NATIVE,
                )
                val selectedForSheet = uiState.translationSettings.selectedProfile
                    .takeIf { it in selectableProfiles } ?: LocalModelProfile.QWEN3_0_6B_FAST

                ExpressiveConnectedToggleGroup(
                    options = selectableProfiles,
                    selected = selectedForSheet,
                    labelProvider = { it.displayName },
                    onSelect = onSelectProfile,
                )

                Text(
                    text = uiState.translationSettings.selectedProfile.description,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            when (val status = uiState.modelInstallStatus) {
                is ModelInstallStatus.Downloading -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "${status.currentLabel} · ${(status.progress * 100f).toInt()}% (${formatByteSize(status.downloadedBytes)} / ${formatByteSize(status.totalBytes)})",
                            style = MaterialTheme.typography.labelMedium,
                        )
                        LinearProgressIndicator(
                            progress = { status.progress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            haptics.tick()
                            onCancelDownload()
                        },
                        shape = ExpressiveShapeTokens.Pill,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Text("다운로드 취소")
                    }
                }
                is ModelInstallStatus.Error -> {
                    Text(
                        text = status.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Button(
                        onClick = {
                            haptics.confirm()
                            onStartDownload()
                        },
                        shape = ExpressiveShapeTokens.Pill,
                        elevation = ShadowlessDefaults.buttonElevation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    ) {
                        Text("다시 다운로드")
                    }
                }
                else -> {
                    val missingBytes = (status as? ModelInstallStatus.NotInstalled)?.missingBytes ?: 0L
                    if (missingBytes > 0L) {
                        val buttonText = if (isCodexMode) {
                            "말풍선 탐지기 설치 (${formatByteSize(missingBytes)})"
                        } else {
                            "모델 다운로드 시작 (${formatByteSize(missingBytes)})"
                        }
                        Button(
                            onClick = {
                                haptics.confirm()
                                onStartDownload()
                            },
                            shape = ExpressiveShapeTokens.Pill,
                            elevation = ShadowlessDefaults.buttonElevation(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                        ) {
                            Text(buttonText)
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = { dismissSmoothly() },
                shape = ExpressiveShapeTokens.Pill,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Text("닫기")
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}
