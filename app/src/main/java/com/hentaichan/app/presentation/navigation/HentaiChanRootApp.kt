package com.hentaichan.app.presentation.navigation

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.BackEventCompat
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuOpen
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.hentaichan.app.presentation.common.LocalAppHaptics
import com.hentaichan.app.presentation.common.LocalFoldPosture
import com.hentaichan.app.presentation.detail.DetailScreen
import com.hentaichan.app.presentation.explore.ExploreScreen
import com.hentaichan.app.presentation.library.LibraryScreen
import com.hentaichan.app.presentation.settings.SettingsScreen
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

    LaunchedEffect(deepLinkGalleryId, selectedTab) {
        if (deepLinkGalleryId != null && selectedTab != null) {
            navController.navigate("detail/$deepLinkGalleryId") {
                launchSingleTop = true
            }
            onDeepLinkConsumed()
        }
    }

    fun selectAndPersistTab(destination: TopDestination) {
        selectedTab = destination
        scope.launch { onPersistTabName(destination.name) }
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
            predictivePopEnterTransition = { swipeEdge ->
                backPopEnterTransition(
                    fromRight = swipeEdge == BackEventCompat.EDGE_RIGHT,
                    easing = LinearEasing,
                )
            },
            predictivePopExitTransition = { swipeEdge ->
                backPopExitTransition(
                    toLeft = swipeEdge == BackEventCompat.EDGE_RIGHT,
                    easing = LinearEasing,
                )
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
    val useWideRail = windowWidthSizeClass != WindowWidthSizeClass.Compact || foldPosture.isBookPosture
    val railState = rememberWideNavigationRailState(WideNavigationRailValue.Collapsed)
    val scope = rememberCoroutineScope()

    LaunchedEffect(foldPosture.supportsTwoPane) {
        if (!foldPosture.supportsTwoPane && selectedExploreGalleryId != null) {
            onSelectExploreGallery(null)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets.safeDrawing,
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
                val expanded = railState.targetValue == WideNavigationRailValue.Expanded
                WideNavigationRail(
                    state = railState,
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    header = {
                        IconButton(
                            onClick = {
                                haptics.toggle(!expanded)
                                scope.launch { railState.toggle() }
                            },
                            modifier = Modifier.padding(start = 12.dp),
                        ) {
                            Icon(
                                imageVector = if (expanded) Icons.AutoMirrored.Rounded.MenuOpen else Icons.Rounded.Menu,
                                contentDescription = if (expanded) "메뉴 접기" else "메뉴 펼치기",
                            )
                        }
                    },
                ) {
                    TopDestination.entries.forEach { dest ->
                        WideNavigationRailItem(
                            railExpanded = expanded,
                            selected = selectedTab == dest,
                            onClick = {
                                if (selectedTab != dest) haptics.tick()
                                onSelectTab(dest)
                            },
                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                            label = { Text(dest.label) },
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Surface(
                        shape = CircleShape,
                        color = if (isPrivacyModeActive) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                            .clip(CircleShape)
                            .combinedClickable(
                                onClick = onTogglePrivacyMode,
                                onLongClick = onTriggerPrivacyShield,
                            ),
                    ) {
                        Row(
                            modifier = Modifier.padding(
                                horizontal = if (expanded) 14.dp else 12.dp,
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
                            if (expanded) {
                                Text(
                                    text = if (isPrivacyModeActive) "시크릿 켜짐" else "프라이버시",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isPrivacyModeActive) {
                                        MaterialTheme.colorScheme.onTertiaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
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
    val context = LocalContext.current
    LaunchedEffect(context) {
        val activity = context.findHostActivity() ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        controller.show(WindowInsetsCompat.Type.systemBars())
    }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}
