package com.hentaichan.desktop

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.MenuBar
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.SingletonImageLoader
import com.hentaichan.app.data.update.AppUpdateChecker
import com.hentaichan.app.di.AppContainer
import com.hentaichan.app.di.LocalAppContainer
import com.hentaichan.app.domain.model.AppThemeMode
import com.hentaichan.app.domain.model.ReadMode
import com.hentaichan.app.domain.model.ReaderSettings
import com.hentaichan.app.domain.update.AppUpdateCheckResult
import com.hentaichan.app.domain.update.UpdateFeedParser
import com.hentaichan.app.platform.AppShortcutEvent
import com.hentaichan.app.platform.DesktopBackgroundWorkScheduler
import com.hentaichan.app.platform.DesktopPlatformEnvironment
import com.hentaichan.app.platform.DesktopPlatformFilePicker
import com.hentaichan.app.platform.DesktopPlatformFileSystem
import com.hentaichan.app.platform.DesktopUpdateInstaller
import com.hentaichan.app.platform.LocalBiometricAuthenticator
import com.hentaichan.app.platform.LocalDesktopTitleBarInset
import com.hentaichan.app.platform.LocalPlatformFilePicker
import com.hentaichan.app.platform.LocalShortcutDispatcher
import com.hentaichan.app.platform.NoOpBiometricAuthenticator
import com.hentaichan.app.platform.ShortcutDispatcher
import com.hentaichan.app.platform.UpdateInstallState
import com.hentaichan.app.presentation.common.AppHaptics
import com.hentaichan.app.presentation.common.DesktopInstantHoverIndication
import com.hentaichan.app.presentation.common.FoldPostureCalculator
import com.hentaichan.app.presentation.common.LocalAppHaptics
import com.hentaichan.app.presentation.common.LocalFoldPosture
import com.hentaichan.app.presentation.lock.AppLockOverlay
import com.hentaichan.app.presentation.navigation.HentaiChanRootApp
import com.hentaichan.app.presentation.theme.HentaiChanTheme
import com.hentaichan.app.presentation.update.AppUpdateDialog
import io.github.vinceglb.filekit.FileKit
import kotlinx.coroutines.launch
import java.awt.AWTEvent
import java.awt.Color
import java.awt.Component
import java.awt.Container
import java.awt.Dimension
import java.awt.EventQueue
import java.awt.Frame
import java.awt.KeyboardFocusManager
import java.awt.Toolkit
import java.awt.Window
import java.awt.event.AWTEventListener
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.MouseEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.awt.event.WindowFocusListener
import org.jetbrains.skiko.SkiaLayer
import java.io.File
import java.util.Properties
import javax.swing.SwingUtilities
import kotlin.math.roundToInt

private const val DEFAULT_WIDTH_DP = 1280
private const val DEFAULT_HEIGHT_DP = 840
private const val MIN_WIDTH_PX = 900
private const val MIN_HEIGHT_PX = 640
private val MAC_TITLE_BAR_HEIGHT = 28.dp
private val MAC_TRAFFIC_LIGHTS_CLEARANCE = 76.dp

internal object DesktopMouseMoveCoalescer {
    fun shouldSkipRedundantMove(
        currentId: Int,
        currentSource: Any?,
        currentModifiersEx: Int,
        nextEvent: AWTEvent?,
    ): Boolean {
        if (currentId != MouseEvent.MOUSE_MOVED) return false
        val next = nextEvent as? MouseEvent ?: return false
        return next.id == MouseEvent.MOUSE_MOVED &&
            next.source === currentSource &&
            next.modifiersEx == currentModifiersEx
    }
}

private class MouseMoveCoalescingEventQueue : EventQueue() {
    override fun dispatchEvent(event: AWTEvent) {
        if (event is MouseEvent &&
            DesktopMouseMoveCoalescer.shouldSkipRedundantMove(
                currentId = event.id,
                currentSource = event.source,
                currentModifiersEx = event.modifiersEx,
                nextEvent = peekEvent(),
            )
        ) {
            return
        }
        super.dispatchEvent(event)
    }
}

internal fun desktopGraphicsDefaults(osName: String): Map<String, String> {
    val os = osName.lowercase()
    val isMac = os.contains("mac")
    val isWindows = os.contains("win")

    return buildMap {
        put("skiko.gpu.resourceCacheLimit", "256M")
        put("compose.scrolling.smooth.enabled", "true")
        if (isMac) {
            put("apple.awt.application.name", "HentaiChan")
            put("apple.awt.application.appearance", "system")
            put("skiko.vsync.enabled", "true")
            put("skiko.renderApi", "METAL")
            put("skiko.rendering.macos.metalSynchronousLiveResize", "true")
            put("skiko.rendering.macos.waitForPreviousFrameVsyncOnRedrawImmediately", "false")
            put("sun.java2d.metal", "true")
        } else if (isWindows) {
            put("skiko.vsync.enabled", "true")
            put("skiko.renderApi", "DIRECT3D")
            put("skiko.rendering.windows.direct3DSynchronousLiveResize", "true")
            put("skiko.rendering.windows.waitForFrameVsyncOnRedrawImmediately", "false")
            put("sun.java2d.d3d", "true")
        } else {
            put("skiko.vsync.enabled", "true")
        }
    }
}

internal object DesktopWindowFocusRecovery {
    fun findComposeFocusTarget(root: Component?): Component? {
        if (root == null) return null
        return findSkiaLayer(root) ?: findFocusableLeaf(root)
    }

    private fun findSkiaLayer(component: Component): Component? {
        if (component is SkiaLayer && component.isFocusable) return component
        if (component is Container) {
            for (i in 0 until component.componentCount) {
                val found = findSkiaLayer(component.getComponent(i))
                if (found != null) return found
            }
        }
        return null
    }

    private fun findFocusableLeaf(component: Component): Component? {
        if (component !is Container) {
            return component.takeIf { it.isFocusable }
        }
        for (i in 0 until component.componentCount) {
            val found = findFocusableLeaf(component.getComponent(i))
            if (found != null) return found
        }
        return null
    }

    fun needsFocusRestore(
        isWindowShowing: Boolean,
        isWindowActiveOrFocused: Boolean,
        target: Component,
        focusOwner: Component?,
    ): Boolean {
        if (!isWindowShowing || !isWindowActiveOrFocused) return false
        return focusOwner == null ||
            (focusOwner !== target && !SwingUtilities.isDescendingFrom(focusOwner, target))
    }

    fun needsStuckLifecycleRecovery(
        isShowing: Boolean,
        extendedState: Int,
        lifecycleState: Lifecycle.State,
    ): Boolean {
        return isShowing &&
            (extendedState and Frame.ICONIFIED) == 0 &&
            lifecycleState == Lifecycle.State.CREATED
    }
}

private fun configureDesktopGraphicsProperties() {
    desktopGraphicsDefaults(System.getProperty("os.name").orEmpty()).forEach { (key, value) ->
        if (System.getProperty(key).isNullOrBlank()) {
            System.setProperty(key, value)
        }
    }
}

fun main() {
    configureDesktopGraphicsProperties()
    runCatching {
        Toolkit.getDefaultToolkit().systemEventQueue.push(MouseMoveCoalescingEventQueue())
    }

    var bringWindowToFront: () -> Unit = {}
    var requestAppExit: () -> Unit = {}
    var activeWindowRef: Window? = null
    val updateFeedUrl = System.getProperty("hentaichan.updateFeedUrl")
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?: AppUpdateChecker.DEFAULT_UPDATE_FEED_URL
    val appVersionName = System.getProperty("hentaichan.appVersion")?.trim()?.takeIf { it.isNotEmpty() } ?: "1.7.4"
    val appVersionCode = System.getProperty("hentaichan.appVersionCode")?.toIntOrNull()?.takeIf { it > 0 } ?: 12
    val environment = DesktopPlatformEnvironment(
        appVersionName = appVersionName,
        appVersionCode = appVersionCode,
        updateFeedUrl = updateFeedUrl,
        onBringToForeground = { bringWindowToFront() },
    )
    runCatching {
        FileKit.init(
            appId = "HentaiChan",
            filesDir = environment.appFilesDir,
            cacheDir = environment.appCacheDir,
        )
    }
    val fileSystem = DesktopPlatformFileSystem()
    val filePicker = DesktopPlatformFilePicker(windowProvider = { activeWindowRef })
    val container = AppContainer(
        environment = environment,
        fileSystem = fileSystem,
        workSchedulerFactory = { DesktopBackgroundWorkScheduler(it) },
        updateInstallerFactory = {
            DesktopUpdateInstaller(
                environment = environment,
                okHttpClient = it.apiOkHttpClient,
                onRequestAppExit = { SwingUtilities.invokeLater { requestAppExit() } },
            )
        },
    )
    SingletonImageLoader.setSafe { container.buildImageLoader() }
    container.startBackgroundInit()

    val savedSize = loadSavedWindowSize(environment.appFilesDir)
    val shortcutDispatcher = ShortcutDispatcher()

    application {
        val windowState = rememberWindowState(
            placement = WindowPlacement.Floating,
            position = WindowPosition(Alignment.Center),
            size = savedSize,
        )
        val privacySettings by container.settingsRepository.privacySettings.collectAsState()
        val readerSettings by container.settingsRepository.readerSettings.collectAsState(initial = ReaderSettings())
        val isPrivacyHydrated by container.settingsRepository.isPrivacyHydrated.collectAsState()
        val availableUpdate by container.appUpdateChecker.availableUpdate.collectAsState()
        val updateInstallState by container.appUpdateChecker.installState.collectAsState()
        val isViewerActive by shortcutDispatcher.viewerActiveState.collectAsState()

        var isUnlocked by remember { mutableStateOf(false) }
        var showShortcutHelp by remember { mutableStateOf(false) }
        val appScope = rememberCoroutineScope()

        val isLocked = privacySettings.isAppLockEnabled && !isUnlocked
        val isOverlayBlocking = isLocked || showShortcutHelp || availableUpdate != null

        val systemDark = isSystemInDarkTheme()
        val effectiveDarkTheme = when (readerSettings.appThemeMode) {
            AppThemeMode.LIGHT -> false
            AppThemeMode.DARK, AppThemeMode.AMOLED -> true
            AppThemeMode.SYSTEM -> systemDark
        }

        LaunchedEffect(isPrivacyHydrated, privacySettings.incognitoMode) {
            if (isPrivacyHydrated && privacySettings.incognitoMode) {
                container.settingsRepository.setIncognitoMode(false)
            }
        }

        fun toggleFullscreen() {
            windowState.placement = if (windowState.placement == WindowPlacement.Fullscreen) {
                WindowPlacement.Floating
            } else {
                WindowPlacement.Fullscreen
            }
        }

        fun toggleDarkLightTheme() {
            val next = if (effectiveDarkTheme) AppThemeMode.LIGHT else AppThemeMode.DARK
            appScope.launch {
                container.settingsRepository.updateReaderSettings { it.copy(appThemeMode = next) }
            }
        }

        fun handleShortcut(event: AppShortcutEvent): Boolean {
            return when (event) {
                AppShortcutEvent.TogglePrivacyMode, AppShortcutEvent.TriggerPrivacyShield -> false
                AppShortcutEvent.ToggleFullscreen -> {
                    toggleFullscreen()
                    true
                }
                AppShortcutEvent.OpenShortcutHelp -> {
                    showShortcutHelp = !showShortcutHelp
                    true
                }
                AppShortcutEvent.NavigateBack -> {
                    when {
                        showShortcutHelp -> {
                            showShortcutHelp = false
                            true
                        }
                        availableUpdate != null -> {
                            val isUpdateBusy = updateInstallState is UpdateInstallState.Downloading ||
                                updateInstallState is UpdateInstallState.Installing
                            if (!isUpdateBusy) {
                                container.appUpdateChecker.dismissPrompt()
                            }
                            true
                        }
                        windowState.placement == WindowPlacement.Fullscreen -> {
                            windowState.placement = WindowPlacement.Floating
                            true
                        }
                        else -> shortcutDispatcher.dispatch(event)
                    }
                }
                else -> shortcutDispatcher.dispatch(event)
            }
        }

        LaunchedEffect(shortcutDispatcher) {
            shortcutDispatcher.events.collect { event ->
                if (event == AppShortcutEvent.OpenShortcutHelp) {
                    showShortcutHelp = !showShortcutHelp
                }
            }
        }

        LaunchedEffect(Unit) {
            container.appUpdateChecker.runStartupCheck()
        }

        val windowIcon = remember { loadAppWindowIcon() }
        var lastFloatingSize by remember { mutableStateOf(savedSize) }

        LaunchedEffect(windowState.placement, windowState.size) {
            if (windowState.placement == WindowPlacement.Floating) {
                lastFloatingSize = windowState.size
            }
        }

        fun closeApplication() {
            saveWindowSize(environment.appFilesDir, lastFloatingSize)
            container.shutdown()
            exitApplication()
        }

        requestAppExit = ::closeApplication

        val currentOnPreviewKeyEvent = rememberUpdatedState<(KeyEvent) -> Boolean> { keyEvent ->
            val mapped = DesktopShortcutMapper.map(
                input = DesktopShortcutMapper.fromKeyEvent(keyEvent, isMacOs = environment.isMacOs),
                isViewerActive = shortcutDispatcher.isViewerActive,
                isTextInputFocused = shortcutDispatcher.isTextInputFocused,
                isOverlayBlocking = isOverlayBlocking,
            )
            if (mapped != null) handleShortcut(mapped) else false
        }

        Window(
            onCloseRequest = ::closeApplication,
            state = windowState,
            title = "HentaiChan",
            icon = windowIcon,
            undecorated = environment.isWindows,
            onPreviewKeyEvent = { currentOnPreviewKeyEvent.value(it) },
        ) {
            val lifecycleOwner = LocalLifecycleOwner.current

            fun recoverWindowFocusAndLifecycle(allowLifecycleDispatch: Boolean) {
                SwingUtilities.invokeLater {
                    if (!window.isDisplayable || !window.isShowing) return@invokeLater
                    if (allowLifecycleDispatch &&
                        DesktopWindowFocusRecovery.needsStuckLifecycleRecovery(
                            isShowing = window.isShowing,
                            extendedState = window.extendedState,
                            lifecycleState = lifecycleOwner.lifecycle.currentState,
                        )
                    ) {
                        window.dispatchEvent(WindowEvent(window, WindowEvent.WINDOW_DEICONIFIED))
                    }
                    val target = DesktopWindowFocusRecovery.findComposeFocusTarget(window.contentPane)
                        ?: return@invokeLater
                    val focusOwner = KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner
                    if (DesktopWindowFocusRecovery.needsFocusRestore(
                            isWindowShowing = window.isShowing,
                            isWindowActiveOrFocused = window.isFocused || window.isActive,
                            target = target,
                            focusOwner = focusOwner,
                        )
                    ) {
                        target.requestFocusInWindow()
                    }
                }
            }

            LaunchedEffect(window) {
                activeWindowRef = window
                window.minimumSize = Dimension(MIN_WIDTH_PX, MIN_HEIGHT_PX)
                if (environment.isMacOs) {
                    window.rootPane.putClientProperty("apple.awt.fullWindowContent", true)
                    window.rootPane.putClientProperty("apple.awt.transparentTitleBar", true)
                    window.rootPane.putClientProperty("apple.awt.windowTitleVisible", false)
                } else if (environment.isWindows) {
                    syncWindowsMaximizedBounds(window)
                }
                bringWindowToFront = {
                    SwingUtilities.invokeLater {
                        if (window.extendedState and java.awt.Frame.ICONIFIED != 0) {
                            window.extendedState = window.extendedState and java.awt.Frame.ICONIFIED.inv()
                        }
                        window.toFront()
                        window.requestFocus()
                        recoverWindowFocusAndLifecycle(allowLifecycleDispatch = true)
                    }
                }
            }

            DisposableEffect(window, lifecycleOwner) {
                val focusListener = object : WindowFocusListener {
                    override fun windowGainedFocus(e: WindowEvent?) {
                        recoverWindowFocusAndLifecycle(allowLifecycleDispatch = true)
                    }

                    override fun windowLostFocus(e: WindowEvent?) = Unit
                }
                val activationListener = object : WindowAdapter() {
                    override fun windowActivated(e: WindowEvent?) {
                        recoverWindowFocusAndLifecycle(allowLifecycleDispatch = true)
                    }

                    override fun windowDeiconified(e: WindowEvent?) {
                        recoverWindowFocusAndLifecycle(allowLifecycleDispatch = false)
                        SwingUtilities.invokeLater {
                            if (window.isDisplayable) {
                                window.repaint()
                            }
                        }
                    }
                }
                val mousePressListener = AWTEventListener { event ->
                    val mouseEvent = event as? MouseEvent ?: return@AWTEventListener
                    if (mouseEvent.id != MouseEvent.MOUSE_PRESSED) return@AWTEventListener
                    val component = mouseEvent.component ?: return@AWTEventListener
                    if (component === window || SwingUtilities.getWindowAncestor(component) === window) {
                        recoverWindowFocusAndLifecycle(allowLifecycleDispatch = true)
                    }
                }
                window.addWindowFocusListener(focusListener)
                window.addWindowListener(activationListener)
                Toolkit.getDefaultToolkit().addAWTEventListener(mousePressListener, AWTEvent.MOUSE_EVENT_MASK)
                onDispose {
                    window.removeWindowFocusListener(focusListener)
                    window.removeWindowListener(activationListener)
                    Toolkit.getDefaultToolkit().removeAWTEventListener(mousePressListener)
                }
            }

            if (environment.isWindows) {
                DisposableEffect(window, effectiveDarkTheme, isViewerActive, windowState.placement) {
                    val effectiveWindowDark = effectiveDarkTheme || isViewerActive
                    val borderRgb = if (effectiveWindowDark) 0x2F2F36 else 0xD8D6E0
                    val applyDwm = {
                        WindowsDwmBridge.applyWindowStyle(
                            window = window,
                            darkMode = effectiveWindowDark,
                            roundedCorners = windowState.placement == WindowPlacement.Floating,
                            borderColorRgb = borderRgb,
                        )
                    }
                    val monitorTracker = WindowsMonitorChangeTracker()
                    val compListener = object : ComponentAdapter() {
                        override fun componentMoved(e: ComponentEvent?) {
                            val gc = window.graphicsConfiguration
                            if (monitorTracker.shouldSync(gc?.device?.getIDstring(), gc?.bounds)) {
                                syncWindowsMaximizedBounds(window)
                            }
                        }

                        override fun componentResized(e: ComponentEvent?) {
                            syncWindowsMaximizedBounds(window)
                        }
                    }
                    val winListener = object : WindowAdapter() {
                        override fun windowOpened(e: WindowEvent?) {
                            val gc = window.graphicsConfiguration
                            monitorTracker.shouldSync(gc?.device?.getIDstring(), gc?.bounds)
                            syncWindowsMaximizedBounds(window)
                            applyDwm()
                        }
                    }
                    window.addComponentListener(compListener)
                    window.addWindowListener(winListener)
                    SwingUtilities.invokeLater { applyDwm() }
                    onDispose {
                        window.removeComponentListener(compListener)
                        window.removeWindowListener(winListener)
                    }
                }
            }

            LaunchedEffect(window, effectiveDarkTheme, isViewerActive, readerSettings.appThemeMode, windowState.placement) {
                val effectiveWindowDark = effectiveDarkTheme || isViewerActive
                val awtBg = when {
                    readerSettings.appThemeMode == AppThemeMode.AMOLED || isViewerActive -> Color(0x00, 0x00, 0x00)
                    effectiveDarkTheme -> Color(0x13, 0x13, 0x16)
                    else -> Color(0xFA, 0xF9, 0xFC)
                }
                window.background = awtBg
                window.contentPane.background = awtBg
                window.rootPane.background = awtBg
                if (environment.isMacOs) {
                    window.rootPane.putClientProperty(
                        "apple.awt.windowAppearance",
                        if (effectiveWindowDark) "NSAppearanceNameDarkAqua" else "NSAppearanceNameAqua",
                    )
                }
            }

            if (environment.isMacOs) {
                MenuBar {
                    Menu("이동", mnemonic = 'G') {
                        Item(
                            text = "탐색",
                            shortcut = KeyShortcut(Key.One, meta = true),
                            onClick = { handleShortcut(AppShortcutEvent.SelectTab(0)) },
                        )
                        Item(
                            text = "라이브러리",
                            shortcut = KeyShortcut(Key.Two, meta = true),
                            onClick = { handleShortcut(AppShortcutEvent.SelectTab(1)) },
                        )
                        Item(
                            text = "설정",
                            shortcut = KeyShortcut(Key.Comma, meta = true),
                            onClick = { handleShortcut(AppShortcutEvent.SelectTab(2)) },
                        )
                        Separator()
                        Item(
                            text = "검색",
                            shortcut = KeyShortcut(Key.F, meta = true),
                            onClick = { handleShortcut(AppShortcutEvent.FocusSearch) },
                        )
                        Item(
                            text = "필터 및 정렬",
                            shortcut = KeyShortcut(Key.K, meta = true),
                            onClick = { handleShortcut(AppShortcutEvent.OpenFilterSheet) },
                        )
                        Item(
                            text = "새로고침",
                            shortcut = KeyShortcut(Key.R, meta = true),
                            onClick = { handleShortcut(AppShortcutEvent.Refresh) },
                        )
                        Separator()
                        Item(
                            text = if (effectiveDarkTheme) "라이트 모드로 전환" else "다크 모드로 전환",
                            onClick = { toggleDarkLightTheme() },
                        )
                    }

                    Menu("뷰어", mnemonic = 'V') {
                        Item(
                            text = "전체 화면 전환",
                            shortcut = KeyShortcut(Key.F, ctrl = true, meta = true),
                            onClick = { handleShortcut(AppShortcutEvent.ToggleFullscreen) },
                        )
                        Separator()
                        Item(
                            text = "우→좌 읽기",
                            onClick = { handleShortcut(AppShortcutEvent.ViewerSelectReadMode(ReadMode.RTL)) },
                        )
                        Item(
                            text = "좌→우 읽기",
                            onClick = { handleShortcut(AppShortcutEvent.ViewerSelectReadMode(ReadMode.LTR)) },
                        )
                        Item(
                            text = "세로 스크롤",
                            onClick = { handleShortcut(AppShortcutEvent.ViewerSelectReadMode(ReadMode.VERTICAL)) },
                        )
                        Item(
                            text = "양면 보기",
                            onClick = { handleShortcut(AppShortcutEvent.ViewerSelectReadMode(ReadMode.DOUBLE_PAGE)) },
                        )
                        Separator()
                        Item(
                            text = "AI 번역 토글",
                            onClick = { handleShortcut(AppShortcutEvent.ViewerToggleTranslation) },
                        )
                        Item(
                            text = "확대",
                            shortcut = KeyShortcut(Key.Equals, meta = true),
                            onClick = { handleShortcut(AppShortcutEvent.ViewerZoomDelta(1.25f)) },
                        )
                        Item(
                            text = "축소",
                            shortcut = KeyShortcut(Key.Minus, meta = true),
                            onClick = { handleShortcut(AppShortcutEvent.ViewerZoomDelta(0.8f)) },
                        )
                        Item(
                            text = "배율 초기화",
                            shortcut = KeyShortcut(Key.Zero, meta = true),
                            onClick = { handleShortcut(AppShortcutEvent.ViewerZoomReset) },
                        )
                    }

                    Menu("도움말", mnemonic = 'H') {
                        Item(
                            text = "키보드 단축키",
                            shortcut = KeyShortcut(Key.F1),
                            onClick = { showShortcutHelp = true },
                        )
                        Item(
                            text = "업데이트 확인",
                            onClick = {
                                appScope.launch { container.appUpdateChecker.checkForUpdate(manual = true) }
                            },
                        )
                    }
                }
            }

            val widthDp = windowState.size.width.value.roundToInt().coerceAtLeast(360)
            val heightDp = windowState.size.height.value.roundToInt().coerceAtLeast(480)
            val widthSizeClass = remember(widthDp) { FoldPostureCalculator.widthSizeClassForDp(widthDp) }
            val foldPosture = remember(widthDp, heightDp) {
                FoldPostureCalculator.fromWindowSize(widthDp, heightDp)
            }
            val appHaptics = remember { AppHaptics(enabled = false) }
            val showIntegratedMacTitleBar = environment.isMacOs && windowState.placement != WindowPlacement.Fullscreen
            val showIntegratedWindowsTitleBar = environment.isWindows && windowState.placement != WindowPlacement.Fullscreen
            val titleBarInset = when {
                showIntegratedMacTitleBar -> MAC_TITLE_BAR_HEIGHT
                showIntegratedWindowsTitleBar -> WINDOWS_TITLE_BAR_HEIGHT
                else -> 0.dp
            }

            fun toggleWindowsMaximize() {
                syncWindowsMaximizedBounds(window)
                windowState.placement = if (windowState.placement == WindowPlacement.Maximized) {
                    WindowPlacement.Floating
                } else {
                    WindowPlacement.Maximized
                }
            }

            CompositionLocalProvider(
                LocalAppContainer provides container,
                LocalPlatformFilePicker provides filePicker,
                LocalBiometricAuthenticator provides NoOpBiometricAuthenticator,
                LocalShortcutDispatcher provides shortcutDispatcher,
                LocalFoldPosture provides foldPosture,
                LocalAppHaptics provides appHaptics,
                LocalDesktopTitleBarInset provides titleBarInset,
            ) {
                HentaiChanTheme(
                    themeMode = readerSettings.appThemeMode,
                    dynamicColor = false,
                ) {
                    if (!isPrivacyHydrated) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surface),
                        )
                        return@HentaiChanTheme
                    }

                    fun startUpdateDownload(update: AppUpdateCheckResult.UpdateAvailable) {
                        if (container.updateInstaller.isDirectInstallerUrl(update.release.downloadUrl)) {
                            appScope.launch {
                                container.appUpdateChecker.downloadAndInstall(update.release)
                            }
                        } else {
                            if (UpdateFeedParser.isSafeHttpsUrl(update.release.releasePageUrl)) {
                                environment.openExternalUrl(update.release.releasePageUrl)
                            }
                            container.appUpdateChecker.dismissPrompt()
                        }
                    }

                    CompositionLocalProvider(LocalIndication provides DesktopInstantHoverIndication) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (isLocked) {
                                AppLockOverlay(
                                    privacySettings = privacySettings,
                                    onLoadLockoutState = { container.settingsRepository.loadPinLockoutState() },
                                    onSaveLockoutState = { state -> container.settingsRepository.savePinLockoutState(state) },
                                    onVerifyPin = { pin -> container.settingsRepository.verifyPin(pin) },
                                    onUnlocked = { isUnlocked = true },
                                )
                            } else {
                                HentaiChanRootApp(
                                    windowWidthSizeClass = widthSizeClass,
                                    isPrivacyModeActive = false,
                                    onTogglePrivacyMode = {},
                                    onTriggerPrivacyShield = {},
                                    loadInitialTabName = { container.settingsRepository.loadLastMainTab() },
                                    onPersistTabName = { tabName -> container.settingsRepository.setLastMainTab(tabName) },
                                )

                                availableUpdate?.let { update ->
                                    AppUpdateDialog(
                                        update = update,
                                        installState = updateInstallState,
                                        installerLabel = container.updateInstaller.installerLabel,
                                        onDownloadAndInstall = { startUpdateDownload(update) },
                                        onOpenInstallPermission = {},
                                        onLaunchDownloaded = { file ->
                                            container.appUpdateChecker.launchDownloadedInstaller(file)
                                        },
                                        onOpenReleaseNotes = {
                                            if (UpdateFeedParser.isSafeHttpsUrl(update.release.releasePageUrl)) {
                                                environment.openExternalUrl(update.release.releasePageUrl)
                                            }
                                        },
                                        onSkip = {
                                            appScope.launch {
                                                container.appUpdateChecker.skipVersion(update.release.versionName)
                                            }
                                        },
                                        onDismiss = { container.appUpdateChecker.dismissPrompt() },
                                    )
                                }
                            }

                            if (showShortcutHelp) {
                                ShortcutHelpDialog(
                                    isMacOs = environment.isMacOs,
                                    onDismiss = { showShortcutHelp = false },
                                )
                            }

                            if (showIntegratedMacTitleBar) {
                                NativeWindowDragArea(
                                    window = window,
                                    isMacOs = true,
                                    isWindows = false,
                                    onDoubleClick = { MacOsWindowDragBridge.performZoom(window) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = MAC_TRAFFIC_LIGHTS_CLEARANCE)
                                        .height(MAC_TITLE_BAR_HEIGHT)
                                        .align(Alignment.TopStart),
                                )
                            }

                            if (showIntegratedWindowsTitleBar) {
                                WindowsUnifiedTitleBar(
                                    windowIcon = windowIcon,
                                    isMaximized = windowState.placement == WindowPlacement.Maximized,
                                    isDarkTheme = effectiveDarkTheme,
                                    forceLightContent = isViewerActive && !isLocked,
                                    isLocked = isLocked,
                                    onMinimize = { windowState.isMinimized = true },
                                    onToggleMaximize = ::toggleWindowsMaximize,
                                    onClose = ::closeApplication,
                                    onShortcut = { handleShortcut(it) },
                                    onToggleDarkLightTheme = ::toggleDarkLightTheme,
                                    onCheckUpdates = {
                                        appScope.launch { container.appUpdateChecker.checkForUpdate(manual = true) }
                                    },
                                    modifier = Modifier.align(Alignment.TopStart),
                                )
                            }

                            if (environment.isWindows && windowState.placement == WindowPlacement.Floating) {
                                WindowsFloatingBorderAndResizeHandles(
                                    window = window,
                                    minWidthPx = MIN_WIDTH_PX,
                                    minHeightPx = MIN_HEIGHT_PX,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun loadAppWindowIcon(): Painter? = runCatching {
    val stream = DesktopShortcutMapper::class.java.classLoader.getResourceAsStream("icon.png") ?: return null
    val bytes = stream.use { it.readBytes() }
    val skiaImage = org.jetbrains.skia.Image.makeFromEncoded(bytes)
    try {
        BitmapPainter(skiaImage.toComposeImageBitmap())
    } finally {
        skiaImage.close()
    }
}.getOrNull()

private fun loadSavedWindowSize(appDir: File): DpSize {
    val file = File(appDir, "window.properties")
    if (!file.exists()) return DpSize(DEFAULT_WIDTH_DP.dp, DEFAULT_HEIGHT_DP.dp)
    return runCatching {
        val props = Properties()
        file.inputStream().use(props::load)
        val w = props.getProperty("width")?.toIntOrNull()?.coerceIn(MIN_WIDTH_PX, 3840) ?: DEFAULT_WIDTH_DP
        val h = props.getProperty("height")?.toIntOrNull()?.coerceIn(MIN_HEIGHT_PX, 2160) ?: DEFAULT_HEIGHT_DP
        DpSize(w.dp, h.dp)
    }.getOrDefault(DpSize(DEFAULT_WIDTH_DP.dp, DEFAULT_HEIGHT_DP.dp))
}

private fun saveWindowSize(appDir: File, size: DpSize) {
    runCatching {
        if (!appDir.exists()) appDir.mkdirs()
        val props = Properties().apply {
            setProperty("width", size.width.value.roundToInt().coerceAtLeast(MIN_WIDTH_PX).toString())
            setProperty("height", size.height.value.roundToInt().coerceAtLeast(MIN_HEIGHT_PX).toString())
        }
        File(appDir, "window.properties").outputStream().use { props.store(it, null) }
    }
}
