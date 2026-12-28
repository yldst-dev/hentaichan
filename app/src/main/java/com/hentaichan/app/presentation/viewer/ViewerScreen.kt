package com.hentaichan.app.presentation.viewer

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.shape.CircleShape
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.SingletonImageLoader
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.request.transformations
import coil3.size.Precision
import coil3.size.Size
import com.hentaichan.app.domain.model.GalleryPage
import com.hentaichan.app.domain.model.ReadMode
import com.hentaichan.app.domain.translation.CodexGatewaySource
import com.hentaichan.app.domain.translation.CodexLoginState
import com.hentaichan.app.domain.translation.CodexWireApi
import com.hentaichan.app.domain.translation.EmbeddedGatewayState
import com.hentaichan.app.domain.translation.LocalModelProfile
import com.hentaichan.app.domain.translation.LocalTranslationSettings
import com.hentaichan.app.domain.translation.ModelInstallStatus
import com.hentaichan.app.domain.translation.PageTranslationStatus
import com.hentaichan.app.domain.translation.TranslationBackendMode
import java.util.Locale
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ViewerScreen(
    onBack: () -> Unit,
    viewModel: ViewerViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val foldPosture = LocalFoldPosture.current
    val haptics = LocalAppHaptics.current

    val pages = uiState.detail?.pages.orEmpty()
    val autoCropEnabled = uiState.readerSettings.autoCropMargins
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
    val effectiveSlots = remember(pages, effectiveReadMode) {
        SpreadLayoutCalculator.buildSlots(
            pages = pages,
            doublePageEnabled = effectiveReadMode == ReadMode.DOUBLE_PAGE,
        )
    }
    val hingeGapDp = if (
        effectiveReadMode == ReadMode.DOUBLE_PAGE &&
        (foldPosture.isBookPosture || foldPosture.isSeparating)
    ) {
        foldPosture.hingeWidthDp.coerceAtLeast(12f)
    } else {
        0f
    }

    DisposableEffect(view, uiState.readerSettings.keepScreenOn) {
        view.keepScreenOn = uiState.readerSettings.keepScreenOn
        viewModel.volumeKeyDispatcher.isViewerActive = true
        onDispose {
            view.keepScreenOn = false
            viewModel.volumeKeyDispatcher.isViewerActive = false
            setSystemBarsVisible(context, visible = true)
        }
    }

    LaunchedEffect(effectiveReadMode) {
        viewModel.onIntent(ViewerIntent.SyncEffectiveReadMode(effectiveReadMode))
    }

    LaunchedEffect(uiState.showControls, foldPosture.isTabletopPosture) {
        setSystemBarsVisible(context, visible = uiState.showControls || foldPosture.isTabletopPosture)
    }

    LaunchedEffect(uiState.currentPageIndex, pages, autoCropEnabled) {
        if (pages.isEmpty()) return@LaunchedEffect
        val imageLoader = SingletonImageLoader.get(context)
        val current = uiState.currentPageIndex
        val orderedIndices = buildList {
            for (ahead in 1..6) {
                val idx = current + ahead
                if (idx in pages.indices) add(idx)
            }
            if (current - 1 in pages.indices) add(current - 1)
        }
        for (idx in orderedIndices) {
            val request = buildPageImageRequest(context, pages[idx], autoCropEnabled)
            imageLoader.enqueue(request)
        }
    }

    HentaiChanTheme(darkTheme = true) {
        if (foldPosture.isTabletopPosture && pages.isNotEmpty() && !uiState.isLoading && uiState.errorMessage == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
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
                            isTranslationVisible = uiState.isTranslationEnabled && !uiState.isPeekingOriginal,
                            pageTranslations = uiState.pageTranslations,
                            volumeKeyDispatcher = viewModel.volumeKeyDispatcher,
                            onPageChanged = { viewModel.onIntent(ViewerIntent.PageChanged(it)) },
                            onCenterTap = { viewModel.onIntent(ViewerIntent.ToggleControls) },
                        )
                    } else {
                        key(effectiveReadMode) {
                            PagedMangaReader(
                                pages = pages,
                                slots = effectiveSlots,
                                readMode = effectiveReadMode,
                                currentPageIndex = uiState.currentPageIndex,
                                autoCrop = autoCropEnabled,
                                invertTapZones = uiState.readerSettings.invertTapZones,
                                hingeGapDp = 0f,
                                isTranslationVisible = uiState.isTranslationEnabled && !uiState.isPeekingOriginal,
                                pageTranslations = uiState.pageTranslations,
                                volumeKeyDispatcher = viewModel.volumeKeyDispatcher,
                                onPageChanged = { viewModel.onIntent(ViewerIntent.PageChanged(it)) },
                                onCenterTap = { viewModel.onIntent(ViewerIntent.ToggleControls) },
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )
            }
            if (uiState.isModelSetupSheetOpen) {
                LocalTranslationSetupSheet(
                    uiState = uiState,
                    onSelectBackendMode = { viewModel.onIntent(ViewerIntent.SelectTranslationBackendMode(it)) },
                    onSelectGatewaySource = { viewModel.onIntent(ViewerIntent.SelectCodexGatewaySource(it)) },
                    onStartCodexLogin = { viewModel.onIntent(ViewerIntent.StartCodexOAuthLogin) },
                    onCancelCodexLogin = { viewModel.onIntent(ViewerIntent.CancelCodexOAuthLogin) },
                    onSelectCodexModel = { viewModel.onIntent(ViewerIntent.SelectCodexModel(it)) },
                    onSaveOpenRouterApiKey = { viewModel.onIntent(ViewerIntent.SaveOpenRouterApiKey(it)) },
                    onRefreshCodexModels = { url, key ->
                        viewModel.onIntent(ViewerIntent.RefreshCodexModels(url, key))
                    },
                    onSaveCodexConfig = { url, key, model, wireApi ->
                        viewModel.onIntent(ViewerIntent.SaveCodexGatewayConfig(url, key, model, wireApi))
                    },
                    onSelectProfile = { viewModel.onIntent(ViewerIntent.SelectTranslationProfile(it)) },
                    onStartDownload = { viewModel.onIntent(ViewerIntent.StartModelDownload) },
                    onCancelDownload = { viewModel.onIntent(ViewerIntent.CancelModelDownload) },
                    onDismiss = { viewModel.onIntent(ViewerIntent.DismissModelSetupSheet) },
                )
            }
            return@HentaiChanTheme
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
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
                    if (effectiveReadMode == ReadMode.VERTICAL) {
                        VerticalMangaReader(
                            pages = pages,
                            currentPageIndex = uiState.currentPageIndex,
                            autoCrop = autoCropEnabled,
                            isTranslationVisible = uiState.isTranslationEnabled && !uiState.isPeekingOriginal,
                            pageTranslations = uiState.pageTranslations,
                            volumeKeyDispatcher = viewModel.volumeKeyDispatcher,
                            onPageChanged = { viewModel.onIntent(ViewerIntent.PageChanged(it)) },
                            onCenterTap = { viewModel.onIntent(ViewerIntent.ToggleControls) },
                        )
                    } else {
                        key(effectiveReadMode) {
                            PagedMangaReader(
                                pages = pages,
                                slots = effectiveSlots,
                                readMode = effectiveReadMode,
                                currentPageIndex = uiState.currentPageIndex,
                                autoCrop = autoCropEnabled,
                                invertTapZones = uiState.readerSettings.invertTapZones,
                                hingeGapDp = hingeGapDp,
                                isTranslationVisible = uiState.isTranslationEnabled && !uiState.isPeekingOriginal,
                                pageTranslations = uiState.pageTranslations,
                                volumeKeyDispatcher = viewModel.volumeKeyDispatcher,
                                onPageChanged = { viewModel.onIntent(ViewerIntent.PageChanged(it)) },
                                onCenterTap = { viewModel.onIntent(ViewerIntent.ToggleControls) },
                            )
                        }
                    }
                }
            }

            if (uiState.isTranslationEnabled && !uiState.showControls) {
                TranslationFloatingStatusPill(
                    status = uiState.pageTranslations[uiState.currentPageIndex] ?: PageTranslationStatus.Idle,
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
                visible = uiState.showControls,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                ViewerTopOverlay(
                    title = uiState.detail?.gallery?.title.orEmpty(),
                    pageText = "${uiState.currentPageIndex + 1} / ${pages.size.coerceAtLeast(1)}",
                    isOffline = uiState.isOfflineSource,
                    isTranslationEnabled = uiState.isTranslationEnabled,
                    isCodexMode = uiState.translationSettings.backendMode == TranslationBackendMode.CODEX_GATEWAY,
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
                    onTogglePeekOriginal = {
                        haptics.toggle(!uiState.isPeekingOriginal)
                        viewModel.onIntent(ViewerIntent.SetPeekingOriginal(!uiState.isPeekingOriginal))
                    },
                    onRetranslate = {
                        haptics.click()
                        viewModel.onIntent(ViewerIntent.RetranslateCurrentPage)
                    },
                )
            }
        }

        if (uiState.isModelSetupSheetOpen) {
            LocalTranslationSetupSheet(
                uiState = uiState,
                onSelectBackendMode = { viewModel.onIntent(ViewerIntent.SelectTranslationBackendMode(it)) },
                onSelectGatewaySource = { viewModel.onIntent(ViewerIntent.SelectCodexGatewaySource(it)) },
                onStartCodexLogin = { viewModel.onIntent(ViewerIntent.StartCodexOAuthLogin) },
                onCancelCodexLogin = { viewModel.onIntent(ViewerIntent.CancelCodexOAuthLogin) },
                onSelectCodexModel = { viewModel.onIntent(ViewerIntent.SelectCodexModel(it)) },
                onSaveOpenRouterApiKey = { viewModel.onIntent(ViewerIntent.SaveOpenRouterApiKey(it)) },
                onRefreshCodexModels = { url, key ->
                    viewModel.onIntent(ViewerIntent.RefreshCodexModels(url, key))
                },
                onSaveCodexConfig = { url, key, model, wireApi ->
                    viewModel.onIntent(ViewerIntent.SaveCodexGatewayConfig(url, key, model, wireApi))
                },
                onSelectProfile = { viewModel.onIntent(ViewerIntent.SelectTranslationProfile(it)) },
                onStartDownload = { viewModel.onIntent(ViewerIntent.StartModelDownload) },
                onCancelDownload = { viewModel.onIntent(ViewerIntent.CancelModelDownload) },
                onDismiss = { viewModel.onIntent(ViewerIntent.DismissModelSetupSheet) },
            )
        }
    }
}

@Composable
private fun PagedMangaReader(
    pages: List<GalleryPage>,
    slots: List<PageSlot>,
    readMode: ReadMode,
    currentPageIndex: Int,
    autoCrop: Boolean,
    invertTapZones: Boolean,
    hingeGapDp: Float,
    isTranslationVisible: Boolean,
    pageTranslations: Map<Int, PageTranslationStatus>,
    volumeKeyDispatcher: VolumeKeyDispatcher,
    onPageChanged: (Int) -> Unit,
    onCenterTap: () -> Unit,
) {
    val safeSlots = slots.ifEmpty { pages.indices.map { PageSlot(listOf(it)) } }
    val initialSlot = remember(safeSlots, readMode) {
        SpreadLayoutCalculator.slotIndexForPage(safeSlots, currentPageIndex)
    }
    val pagerState = rememberPagerState(
        initialPage = initialSlot.coerceIn(0, (safeSlots.size - 1).coerceAtLeast(0)),
        pageCount = { safeSlots.size },
    )
    val scope = rememberCoroutineScope()
    val haptics = LocalAppHaptics.current
    val reverseLayout = readMode == ReadMode.RTL || readMode == ReadMode.DOUBLE_PAGE

    LaunchedEffect(currentPageIndex, safeSlots) {
        val targetSlot = SpreadLayoutCalculator.slotIndexForPage(safeSlots, currentPageIndex)
        if (targetSlot != pagerState.currentPage && targetSlot in safeSlots.indices) {
            pagerState.scrollToPage(targetSlot)
        }
    }

    LaunchedEffect(pagerState, safeSlots) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { slotIndex ->
                val primaryPage = safeSlots.getOrNull(slotIndex)?.primaryPageIndex ?: return@collect
                onPageChanged(primaryPage)
            }
    }

    fun stepForward() {
        val next = (pagerState.currentPage + 1).coerceAtMost(safeSlots.lastIndex)
        if (next != pagerState.currentPage) {
            haptics.tick()
            scope.launch { pagerState.animateScrollToPage(next) }
        }
    }

    fun stepBackward() {
        val prev = (pagerState.currentPage - 1).coerceAtLeast(0)
        if (prev != pagerState.currentPage) {
            haptics.tick()
            scope.launch { pagerState.animateScrollToPage(prev) }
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
            autoCrop = autoCrop,
            hingeGapDp = hingeGapDp,
            isTranslationVisible = isTranslationVisible,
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
        )
    }
}

@Composable
private fun ZoomableSlotView(
    slot: PageSlot,
    pages: List<GalleryPage>,
    autoCrop: Boolean,
    hingeGapDp: Float,
    isTranslationVisible: Boolean,
    pageTranslations: Map<Int, PageTranslationStatus>,
    onLeftTap: () -> Unit,
    onRightTap: () -> Unit,
    onCenterTap: () -> Unit,
) {
    var scale by remember(slot) { mutableFloatStateOf(1f) }
    var offset by remember(slot) { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    val haptics = LocalAppHaptics.current
    val latestOnLeftTap by rememberUpdatedState(onLeftTap)
    val latestOnRightTap by rememberUpdatedState(onRightTap)
    val latestOnCenterTap by rememberUpdatedState(onCenterTap)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(slot) {
                detectTapGestures(
                    onDoubleTap = {
                        haptics.gestureStart()
                        if (scale > 1.05f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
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
                        if (zoomChange != 1f || scale > 1.01f) {
                            val newScale = (scale * zoomChange).coerceIn(1f, 4f)
                            scale = newScale
                            if (newScale <= 1.01f) {
                                offset = Offset.Zero
                            } else {
                                val maxX = (containerSize.width * (newScale - 1f)) / 2f
                                val maxY = (containerSize.height * (newScale - 1f)) / 2f
                                offset = Offset(
                                    x = (offset.x + panChange.x).coerceIn(-maxX, maxX),
                                    y = (offset.y + panChange.y).coerceIn(-maxY, maxY),
                                )
                                event.changes.forEach { it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val graphicsModifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            }

        if (slot.pageIndices.size == 2) {
            val rightPage = pages[slot.pageIndices[0]]
            val leftPage = pages[slot.pageIndices[1]]
            Row(
                modifier = graphicsModifier,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MangaPageWithOverlay(
                    page = leftPage,
                    autoCrop = autoCrop,
                    contentScale = ContentScale.Fit,
                    isTranslationVisible = isTranslationVisible,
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
                    contentScale = ContentScale.Fit,
                    isTranslationVisible = isTranslationVisible,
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
                contentScale = ContentScale.Fit,
                isTranslationVisible = isTranslationVisible,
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
    isTranslationVisible: Boolean,
    pageTranslations: Map<Int, PageTranslationStatus>,
    volumeKeyDispatcher: VolumeKeyDispatcher,
    onPageChanged: (Int) -> Unit,
    onCenterTap: () -> Unit,
) {
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = currentPageIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0)),
    )
    val scope = rememberCoroutineScope()
    val haptics = LocalAppHaptics.current
    var lastReportedIndex by remember {
        mutableStateOf(currentPageIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0)))
    }

    LaunchedEffect(currentPageIndex, pages.size) {
        val target = currentPageIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
        if (target != lastReportedIndex && target != listState.firstVisibleItemIndex) {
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

    LaunchedEffect(volumeKeyDispatcher, pages) {
        volumeKeyDispatcher.events.collect { event ->
            val current = listState.firstVisibleItemIndex
            val target = when (event) {
                VolumeKeyEvent.VOLUME_DOWN -> (current + 1).coerceAtMost(pages.lastIndex)
                VolumeKeyEvent.VOLUME_UP -> (current - 1).coerceAtLeast(0)
            }
            if (target != current) {
                haptics.tick()
                scope.launch { listState.animateScrollToItem(target) }
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(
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
            MangaPageWithOverlay(
                page = page,
                autoCrop = autoCrop,
                contentScale = ContentScale.FillWidth,
                isTranslationVisible = isTranslationVisible,
                translationStatus = pageTranslations[page.index],
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratio),
            )
        }
    }
}

@Composable
private fun MangaPageWithOverlay(
    page: GalleryPage,
    autoCrop: Boolean,
    contentScale: ContentScale,
    isTranslationVisible: Boolean,
    translationStatus: PageTranslationStatus?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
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
    val imageRequest = remember(context, page.image.url, autoCrop) {
        buildPageImageRequest(context, page, autoCrop)
    }

    Box(modifier = modifier) {
        MangaPageImage(
            request = imageRequest,
            contentDescription = page.name,
            contentScale = contentScale,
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
    onImageDimensions: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    SubcomposeAsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = contentScale,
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
                Text("이미지 로드 실패", color = Color.White.copy(alpha = 0.7f))
            }
        },
        modifier = modifier,
    )
}

@Composable
private fun ViewerTopOverlay(
    title: String,
    pageText: String,
    isOffline: Boolean,
    isTranslationEnabled: Boolean,
    isCodexMode: Boolean,
    onToggleTranslation: () -> Unit,
    onBack: () -> Unit,
) {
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
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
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
            Surface(
                shape = ExpressiveShapeTokens.Pill,
                color = if (isTranslationEnabled) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                modifier = Modifier
                    .height(36.dp)
                    .clip(ExpressiveShapeTokens.Pill)
                    .clickable(onClick = onToggleTranslation),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Translate,
                        contentDescription = null,
                        tint = if (isTranslationEnabled) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = when {
                            isTranslationEnabled -> "번역 켜짐"
                            isCodexMode -> "Codex 번역"
                            else -> "로컬 번역"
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
    effectiveReadMode: ReadMode,
    totalPages: Int,
    onSeekPage: (Int) -> Unit,
    onSelectReadMode: (ReadMode) -> Unit,
    onToggleAutoCrop: () -> Unit,
    onToggleInvertTapZones: () -> Unit,
    onToggleVolumeKeys: () -> Unit,
    onTogglePeekOriginal: () -> Unit,
    onRetranslate: () -> Unit,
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
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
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
                }
            }
            Spacer(Modifier.height(2.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                FilterChip(
                    selected = uiState.readerSettings.volumeKeyNavigation,
                    onClick = onToggleVolumeKeys,
                    label = { Text("볼륨키", maxLines = 1, softWrap = false) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    colors = chipColors,
                    border = null,
                    shape = ExpressiveShapeTokens.Pill,
                )
                FilterChip(
                    selected = uiState.readerSettings.invertTapZones,
                    onClick = onToggleInvertTapZones,
                    label = { Text("탭 반전", maxLines = 1, softWrap = false) },
                    leadingIcon = { Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    colors = chipColors,
                    border = null,
                    shape = ExpressiveShapeTokens.Pill,
                )
            }
        }
    }
}

private fun buildPageImageRequest(
    context: Context,
    page: GalleryPage,
    autoCrop: Boolean,
): ImageRequest {
    val builder = ImageRequest.Builder(context)
        .data(page.image.url)
        .precision(Precision.INEXACT)
        .crossfade(false)
    if (page.image.effectiveWidth > 2400 || page.image.effectiveHeight > 3600) {
        builder.size(Size(2400, 3600))
    }
    if (autoCrop) {
        builder.transformations(AutoCropTransformation())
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

private fun setSystemBarsVisible(context: Context, visible: Boolean) {
    val activity = context.findActivity() ?: return
    val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    if (visible) {
        controller.show(WindowInsetsCompat.Type.systemBars())
    } else {
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
