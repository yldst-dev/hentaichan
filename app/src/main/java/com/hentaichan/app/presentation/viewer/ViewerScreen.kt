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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.SingletonImageLoader
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import coil3.request.transformations
import com.hentaichan.app.domain.model.GalleryPage
import com.hentaichan.app.domain.model.ReadMode
import com.hentaichan.app.domain.viewer.PageSlot
import com.hentaichan.app.domain.viewer.SpreadLayoutCalculator
import com.hentaichan.app.presentation.common.ExpressiveConnectedToggleGroup
import com.hentaichan.app.presentation.common.LocalAppHaptics
import com.hentaichan.app.presentation.common.LocalFoldPosture
import com.hentaichan.app.presentation.common.ShadowlessDefaults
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
    val effectiveReadMode = remember(uiState.readMode, uiState.readerSettings.autoDoublePageOnUnfold, foldPosture) {
        if (
            uiState.readerSettings.autoDoublePageOnUnfold &&
            (foldPosture.isUnfoldedWidth || foldPosture.isBookPosture) &&
            (uiState.readMode == ReadMode.RTL || uiState.readMode == ReadMode.LTR)
        ) {
            ReadMode.DOUBLE_PAGE
        } else {
            uiState.readMode
        }
    }
    val effectiveSlots = remember(pages, effectiveReadMode) {
        SpreadLayoutCalculator.buildSlots(
            pages = pages,
            doublePageEnabled = effectiveReadMode == ReadMode.DOUBLE_PAGE,
        )
    }
    val hingeGapDp = if (foldPosture.isBookPosture || foldPosture.isSeparating) {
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
            setSystemBarsVisible(context, view, visible = true)
        }
    }

    LaunchedEffect(uiState.showControls, foldPosture.isTabletopPosture) {
        setSystemBarsVisible(context, view, visible = uiState.showControls || foldPosture.isTabletopPosture)
    }

    LaunchedEffect(uiState.currentPageIndex, pages, autoCropEnabled) {
        if (pages.isEmpty()) return@LaunchedEffect
        val imageLoader = SingletonImageLoader.get(context)
        val start = (uiState.currentPageIndex - 2).coerceAtLeast(0)
        val end = (uiState.currentPageIndex + 3).coerceAtMost(pages.lastIndex)
        for (idx in start..end) {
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
                            initialPageIndex = uiState.currentPageIndex,
                            autoCrop = autoCropEnabled,
                            volumeKeyDispatcher = viewModel.volumeKeyDispatcher,
                            onPageChanged = { viewModel.onIntent(ViewerIntent.PageChanged(it)) },
                            onCenterTap = { viewModel.onIntent(ViewerIntent.ToggleControls) },
                        )
                    } else {
                        PagedMangaReader(
                            pages = pages,
                            slots = effectiveSlots,
                            readMode = effectiveReadMode,
                            currentPageIndex = uiState.currentPageIndex,
                            autoCrop = autoCropEnabled,
                            invertTapZones = uiState.readerSettings.invertTapZones,
                            hingeGapDp = 0f,
                            volumeKeyDispatcher = viewModel.volumeKeyDispatcher,
                            onPageChanged = { viewModel.onIntent(ViewerIntent.PageChanged(it)) },
                            onCenterTap = { viewModel.onIntent(ViewerIntent.ToggleControls) },
                        )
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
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
                            initialPageIndex = uiState.currentPageIndex,
                            autoCrop = autoCropEnabled,
                            volumeKeyDispatcher = viewModel.volumeKeyDispatcher,
                            onPageChanged = { viewModel.onIntent(ViewerIntent.PageChanged(it)) },
                            onCenterTap = { viewModel.onIntent(ViewerIntent.ToggleControls) },
                        )
                    } else {
                        PagedMangaReader(
                            pages = pages,
                            slots = effectiveSlots,
                            readMode = effectiveReadMode,
                            currentPageIndex = uiState.currentPageIndex,
                            autoCrop = autoCropEnabled,
                            invertTapZones = uiState.readerSettings.invertTapZones,
                            hingeGapDp = hingeGapDp,
                            volumeKeyDispatcher = viewModel.volumeKeyDispatcher,
                            onPageChanged = { viewModel.onIntent(ViewerIntent.PageChanged(it)) },
                            onCenterTap = { viewModel.onIntent(ViewerIntent.ToggleControls) },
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
                    isOffline = uiState.isOfflineSource,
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
                )
            }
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
        beyondViewportPageCount = 1,
        modifier = Modifier.fillMaxSize(),
    ) { slotIndex ->
        val slot = safeSlots[slotIndex]
        ZoomableSlotView(
            slot = slot,
            pages = pages,
            autoCrop = autoCrop,
            hingeGapDp = hingeGapDp,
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
    onLeftTap: () -> Unit,
    onRightTap: () -> Unit,
    onCenterTap: () -> Unit,
) {
    var scale by remember(slot) { mutableFloatStateOf(1f) }
    var offset by remember(slot) { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    val context = LocalContext.current
    val haptics = LocalAppHaptics.current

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
                            ratio < 0.30f -> onLeftTap()
                            ratio > 0.70f -> onRightTap()
                            else -> {
                                haptics.tick()
                                onCenterTap()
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
                MangaPageImage(
                    request = buildPageImageRequest(context, leftPage, autoCrop),
                    contentDescription = leftPage.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                if (hingeGapDp > 0f) {
                    Spacer(Modifier.width(hingeGapDp.dp))
                }
                MangaPageImage(
                    request = buildPageImageRequest(context, rightPage, autoCrop),
                    contentDescription = rightPage.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
        } else {
            val page = pages[slot.pageIndices.first()]
            MangaPageImage(
                request = buildPageImageRequest(context, page, autoCrop),
                contentDescription = page.name,
                contentScale = ContentScale.Fit,
                modifier = graphicsModifier,
            )
        }
    }
}

@Composable
private fun VerticalMangaReader(
    pages: List<GalleryPage>,
    initialPageIndex: Int,
    autoCrop: Boolean,
    volumeKeyDispatcher: VolumeKeyDispatcher,
    onPageChanged: (Int) -> Unit,
    onCenterTap: () -> Unit,
) {
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = initialPageIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0)),
    )
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalAppHaptics.current

    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect { index -> onPageChanged(index) }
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
            MangaPageImage(
                request = buildPageImageRequest(context, page, autoCrop),
                contentDescription = page.name,
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratio),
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
    modifier: Modifier = Modifier,
) {
    SubcomposeAsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = contentScale,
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
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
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
    if (autoCrop) {
        builder.transformations(AutoCropTransformation())
    }
    return builder.build()
}

private fun setSystemBarsVisible(context: Context, view: android.view.View, visible: Boolean) {
    val activity = context.findActivity() ?: return
    val controller = WindowCompat.getInsetsController(activity.window, view)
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
