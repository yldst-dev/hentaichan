package com.hentaichan.app.presentation.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.material3.WideNavigationRailValue
import androidx.compose.material3.rememberWideNavigationRailState
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.hentaichan.app.di.LocalAppContainer
import com.hentaichan.app.platform.AppShortcutEvent
import com.hentaichan.app.platform.LocalDesktopTitleBarInset
import com.hentaichan.app.platform.LocalShortcutDispatcher
import com.hentaichan.app.presentation.common.LocalAppHaptics
import com.hentaichan.app.presentation.common.LocalFoldPosture
import com.hentaichan.app.presentation.common.ShadowlessDefaults
import com.hentaichan.app.presentation.common.ShadowlessSnackbar
import com.hentaichan.app.presentation.common.formatByteSize
import com.hentaichan.app.presentation.detail.DetailScreen
import com.hentaichan.app.presentation.explore.ExploreScreen
import com.hentaichan.app.presentation.library.LibraryScreen
import com.hentaichan.app.presentation.settings.SettingsScreen
import com.hentaichan.app.presentation.theme.ExpressiveShapeTokens
import com.hentaichan.app.presentation.viewer.ViewerScreen
import kotlinx.coroutines.launch

private enum class TopDestination(
    val label: String,
    val icon: ImageVector,
) {
    EXPLORE("탐색", Icons.Rounded.Explore),
    LIBRARY("라이브러리", Icons.Rounded.CollectionsBookmark),
    SETTINGS("설정", Icons.Rounded.Settings),
}

private const val ROUTE_MAIN = "main"
private const val ROUTE_DETAIL = "detail/{galleryId}"
private const val ROUTE_VIEWER = "viewer/{galleryId}?startPage={startPage}"
private const val BACK_TRANSITION_DURATION_MS = 280

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HentaiChanRootApp(
    windowWidthSizeClass: WindowWidthSizeClass,
    isPrivacyModeActive: Boolean = false,
    onTogglePrivacyMode: () -> Unit = {},
    onTriggerPrivacyShield: () -> Unit = {},
    loadInitialTabName: suspend () -> String? = { null },
    onPersistTabName: suspend (String) -> Unit = {},
    deepLinkGalleryId: Long? = null,
    onDeepLinkConsumed: () -> Unit = {},
) {
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()
    val shortcutDispatcher = LocalShortcutDispatcher.current
    var selectedTab by rememberSaveable { mutableStateOf<TopDestination?>(null) }
    var selectedExploreGalleryId by rememberSaveable { mutableStateOf<Long?>(null) }

    LaunchedEffect(Unit) {
        if (selectedTab == null) {
            val savedName = loadInitialTabName()
            selectedTab = savedName?.let { name ->
                TopDestination.entries.firstOrNull { it.name == name }
            } ?: TopDestination.EXPLORE
        }
    }

    fun selectAndPersistTab(destination: TopDestination) {
        selectedTab = destination
        scope.launch { onPersistTabName(destination.name) }
    }

    LaunchedEffect(deepLinkGalleryId, selectedTab) {
        if (deepLinkGalleryId != null && selectedTab != null) {
            navController.navigate("detail/$deepLinkGalleryId") {
                launchSingleTop = true
            }
            onDeepLinkConsumed()
        }
    }

    LaunchedEffect(shortcutDispatcher) {
        shortcutDispatcher.events.collect { event ->
            when (event) {
                is AppShortcutEvent.SelectTab -> {
                    val dest = TopDestination.entries.getOrNull(event.tabIndex) ?: return@collect
                    selectAndPersistTab(dest)
                    if (navController.currentDestination?.route != ROUTE_MAIN) {
                        navController.popBackStack(ROUTE_MAIN, inclusive = false)
                    }
                }
                AppShortcutEvent.FocusSearch -> {
                    if (selectedTab != TopDestination.EXPLORE || navController.currentDestination?.route != ROUTE_MAIN) {
                        selectAndPersistTab(TopDestination.EXPLORE)
                        if (navController.currentDestination?.route != ROUTE_MAIN) {
                            navController.popBackStack(ROUTE_MAIN, inclusive = false)
                        }
                    }
                }
                AppShortcutEvent.NavigateBack -> {
                    val popped = navController.popBackStack()
                    if (!popped && selectedTab == TopDestination.EXPLORE && selectedExploreGalleryId != null) {
                        selectedExploreGalleryId = null
                    }
                }
                else -> Unit
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        val activeTab = selectedTab ?: return@Box
        NavHost(
            navController = navController,
            startDestination = ROUTE_MAIN,
            enterTransition = { fadeIn() },
            exitTransition = { fadeOut() },
            popEnterTransition = {
                backPopEnterTransition(fromRight = false, easing = FastOutSlowInEasing)
            },
            popExitTransition = {
                backPopExitTransition(toLeft = false, easing = FastOutSlowInEasing)
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            composable(ROUTE_MAIN) {
                EnsureSystemBarsVisible()
                MainTabShell(
                    windowWidthSizeClass = windowWidthSizeClass,
                    selectedTab = activeTab,
                    selectedExploreGalleryId = selectedExploreGalleryId,
                    isPrivacyModeActive = isPrivacyModeActive,
                    onTogglePrivacyMode = onTogglePrivacyMode,
                    onTriggerPrivacyShield = onTriggerPrivacyShield,
                    onSelectTab = ::selectAndPersistTab,
                    onSelectExploreGallery = { selectedExploreGalleryId = it },
                    onOpenDetail = { galleryId -> navController.navigate("detail/$galleryId") },
                    onOpenReader = { galleryId, startPage ->
                        navController.navigate("viewer/$galleryId?startPage=$startPage")
                    },
                )
            }

            composable(
                route = ROUTE_DETAIL,
                arguments = listOf(navArgument("galleryId") { type = NavType.LongType }),
            ) {
                EnsureSystemBarsVisible()
                DetailScreen(
                    onBack = { navController.popBackStack() },
                    onOpenReader = { galleryId, startPage ->
                        navController.navigate("viewer/$galleryId?startPage=$startPage")
                    },
                    onOpenGallery = { newerId ->
                        navController.navigate("detail/$newerId")
                    },
                    onNavigateToExplore = {
                        selectAndPersistTab(TopDestination.EXPLORE)
                        navController.popBackStack(ROUTE_MAIN, inclusive = false)
                    },
                )
            }

            composable(
                route = ROUTE_VIEWER,
                arguments = listOf(
                    navArgument("galleryId") { type = NavType.LongType },
                    navArgument("startPage") {
                        type = NavType.IntType
                        defaultValue = 0
                    },
                ),
            ) {
                ViewerScreen(
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)
@Composable
private fun MainTabShell(
    windowWidthSizeClass: WindowWidthSizeClass,
    selectedTab: TopDestination,
    selectedExploreGalleryId: Long?,
    isPrivacyModeActive: Boolean,
    onTogglePrivacyMode: () -> Unit,
    onTriggerPrivacyShield: () -> Unit,
    onSelectTab: (TopDestination) -> Unit,
    onSelectExploreGallery: (Long?) -> Unit,
    onOpenDetail: (Long) -> Unit,
    onOpenReader: (galleryId: Long, startPage: Int) -> Unit,
) {
    val foldPosture = LocalFoldPosture.current
    val haptics = LocalAppHaptics.current
    val appContainer = LocalAppContainer.current
    val isDesktop = appContainer.environment.isDesktop
    val titleBarInset = LocalDesktopTitleBarInset.current
    val useWideRail = windowWidthSizeClass != WindowWidthSizeClass.Compact || foldPosture.isBookPosture
    val railState = rememberWideNavigationRailState(WideNavigationRailValue.Collapsed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var showClearAllDialog by remember { mutableStateOf(false) }
    var isClearingAll by remember { mutableStateOf(false) }

    LaunchedEffect(foldPosture.supportsTwoPane) {
        if (!foldPosture.supportsTwoPane && selectedExploreGalleryId != null) {
            onSelectExploreGallery(null)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                snackbar = { ShadowlessSnackbar(it) },
            )
        },
        bottomBar = {
            if (!useWideRail) {
                ShortNavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    TopDestination.entries.forEach { dest ->
                        ShortNavigationBarItem(
                            selected = selectedTab == dest,
                            onClick = {
                                if (selectedTab != dest) haptics.tick()
                                onSelectTab(dest)
                            },
                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                            label = { Text(dest.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (useWideRail) {
                Box(modifier = Modifier.fillMaxHeight()) {
                    WideNavigationRail(
                        state = railState,
                        windowInsets = WindowInsets(0, 0, 0, 0),
                        header = if (titleBarInset > 0.dp) {
                            { Spacer(Modifier.height(titleBarInset + 6.dp)) }
                        } else {
                            null
                        },
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        TopDestination.entries.forEach { dest ->
                            WideNavigationRailItem(
                                railExpanded = false,
                                selected = selectedTab == dest,
                                onClick = {
                                    if (selectedTab != dest) haptics.tick()
                                    onSelectTab(dest)
                                },
                                icon = { Icon(dest.icon, contentDescription = dest.label) },
                                label = { Text(dest.label) },
                            )
                        }
                    }

                    if (isDesktop) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Surface(
                                shape = ExpressiveShapeTokens.Pill,
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.78f),
                                modifier = Modifier
                                    .size(width = 56.dp, height = 34.dp)
                                    .clip(ExpressiveShapeTokens.Pill)
                                    .clickable(enabled = !isClearingAll) {
                                        showClearAllDialog = true
                                    },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteSweep,
                                        contentDescription = "모든 기록과 캐시 삭제",
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            Text(
                                text = "기록 삭제",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    } else {
                        Surface(
                            shape = CircleShape,
                            color = if (isPrivacyModeActive) {
                                MaterialTheme.colorScheme.tertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 14.dp)
                                .clip(CircleShape)
                                .combinedClickable(
                                    onClick = onTogglePrivacyMode,
                                    onLongClick = onTriggerPrivacyShield,
                                ),
                        ) {
                            Row(
                                modifier = Modifier.padding(
                                    horizontal = 12.dp,
                                    vertical = 12.dp,
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = if (isPrivacyModeActive) Icons.Rounded.VisibilityOff else Icons.Rounded.Shield,
                                    contentDescription = if (isPrivacyModeActive) "시크릿 모드 켜짐" else "시크릿 모드 전환",
                                    tint = if (isPrivacyModeActive) {
                                        MaterialTheme.colorScheme.onTertiaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(top = titleBarInset),
            ) {
                when (selectedTab) {
                    TopDestination.EXPLORE -> {
                        val activeDetailId = if (foldPosture.supportsTwoPane) selectedExploreGalleryId else null
                        val showInlineDetailPane = activeDetailId != null
                        Row(modifier = Modifier.fillMaxSize()) {
                            ExploreScreen(
                                windowWidthSizeClass = windowWidthSizeClass,
                                isSplitPaneActive = showInlineDetailPane,
                                isPrivacyModeActive = isPrivacyModeActive,
                                onTogglePrivacyMode = onTogglePrivacyMode,
                                onTriggerPrivacyShield = onTriggerPrivacyShield,
                                onGalleryClick = { galleryId ->
                                    if (foldPosture.supportsTwoPane) {
                                        onSelectExploreGallery(galleryId)
                                    } else {
                                        onOpenDetail(galleryId)
                                    }
                                },
                                onReturnToGallery = { galleryId ->
                                    if (foldPosture.supportsTwoPane) {
                                        onSelectExploreGallery(galleryId)
                                    } else {
                                        onOpenDetail(galleryId)
                                    }
                                },
                                modifier = Modifier
                                    .weight(if (showInlineDetailPane) 0.54f else 1f)
                                    .fillMaxHeight(),
                            )

                            if (activeDetailId != null) {
                                Row(
                                    modifier = Modifier
                                        .weight(0.46f)
                                        .fillMaxHeight(),
                                ) {
                                    val hingeGap = foldPosture.hingeWidthDp.coerceAtLeast(0f)
                                    if (hingeGap > 1f) {
                                        Spacer(Modifier.width(hingeGap.dp))
                                    } else {
                                        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight(),
                                    ) {
                                        DetailScreen(
                                            galleryIdOverride = activeDetailId,
                                            isEmbeddedPane = true,
                                            onBack = { onSelectExploreGallery(null) },
                                            onOpenReader = onOpenReader,
                                            onOpenGallery = { newerId -> onSelectExploreGallery(newerId) },
                                            onNavigateToExplore = { onSelectExploreGallery(null) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    TopDestination.LIBRARY -> {
                        LibraryScreen(
                            isPrivacyModeActive = isPrivacyModeActive,
                            onTogglePrivacyMode = onTogglePrivacyMode,
                            onTriggerPrivacyShield = onTriggerPrivacyShield,
                            onOpenDetail = onOpenDetail,
                            onOpenReader = onOpenReader,
                            onNavigateToExplore = { onSelectTab(TopDestination.EXPLORE) },
                        )
                    }

                    TopDestination.SETTINGS -> {
                        SettingsScreen()
                    }
                }
            }
        }
    }

    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { if (!isClearingAll) showClearAllDialog = false },
            tonalElevation = 0.dp,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("모든 기록과 캐시 삭제") },
            text = {
                Text(
                    text = "읽기 기록, 검색 기록, 작품별 열람 기록, 이미지·번역 캐시 및 임시 파일을 모두 삭제합니다.\n\n북마크, 오프라인 다운로드 작품, AI 번역 모델 및 앱 설정은 유지됩니다.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isClearingAll) return@Button
                        isClearingAll = true
                        showClearAllDialog = false
                        scope.launch {
                            val result = runCatching { appContainer.clearAllHistoryAndCache() }
                            isClearingAll = false
                            result.onSuccess { summary ->
                                onSelectExploreGallery(null)
                                val details = buildList {
                                    if (summary.freedBytes > 0L) add("${formatByteSize(summary.freedBytes)} 정리")
                                    if (summary.clearedTranslationPages > 0) add("번역 캐시 ${summary.clearedTranslationPages}P 삭제")
                                }
                                val suffix = if (details.isEmpty()) "" else " (${details.joinToString(", ")})"
                                snackbarHostState.showSnackbar("모든 기록과 캐시를 삭제했습니다.$suffix")
                            }.onFailure { err ->
                                snackbarHostState.showSnackbar(err.localizedMessage ?: "기록 및 캐시 삭제에 실패했습니다.")
                            }
                        }
                    },
                    shape = ExpressiveShapeTokens.Pill,
                    elevation = ShadowlessDefaults.buttonElevation(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text("모두 삭제")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearAllDialog = false },
                    enabled = !isClearingAll,
                ) {
                    Text("취소")
                }
            },
        )
    }
}

private fun backPopEnterTransition(
    fromRight: Boolean,
    easing: Easing,
): EnterTransition {
    val direction = if (fromRight) 1 else -1
    return slideInHorizontally(
        animationSpec = tween(durationMillis = BACK_TRANSITION_DURATION_MS, easing = easing),
        initialOffsetX = { fullWidth -> direction * (fullWidth / 4) },
    ) + fadeIn(
        animationSpec = tween(durationMillis = BACK_TRANSITION_DURATION_MS, easing = easing),
        initialAlpha = 0.85f,
    )
}

private fun backPopExitTransition(
    toLeft: Boolean,
    easing: Easing,
): ExitTransition {
    val direction = if (toLeft) -1 else 1
    return slideOutHorizontally(
        animationSpec = tween(durationMillis = BACK_TRANSITION_DURATION_MS, easing = easing),
        targetOffsetX = { fullWidth -> direction * fullWidth },
    )
}

@Composable
private fun EnsureSystemBarsVisible() {
    val environment = LocalAppContainer.current.environment
    LaunchedEffect(environment) {
        environment.setSystemBarsVisible(true)
    }
}
