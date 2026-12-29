package com.hentaichan.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.MenuBar
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import coil3.SingletonImageLoader
import com.hentaichan.app.di.AppContainer
import com.hentaichan.app.di.LocalAppContainer
import com.hentaichan.app.domain.model.AppThemeMode
import com.hentaichan.app.domain.model.ReadMode
import com.hentaichan.app.domain.model.ReaderSettings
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
import com.hentaichan.app.presentation.common.AppHaptics
import com.hentaichan.app.presentation.common.FoldPostureCalculator
import com.hentaichan.app.presentation.common.LocalAppHaptics
import com.hentaichan.app.presentation.common.LocalFoldPosture
import com.hentaichan.app.presentation.lock.AppLockOverlay
import com.hentaichan.app.presentation.navigation.HentaiChanRootApp
import com.hentaichan.app.presentation.theme.HentaiChanTheme
import kotlinx.coroutines.launch
import java.awt.Color
import java.awt.Dimension
import java.io.File
import java.util.Properties
import javax.swing.SwingUtilities
import kotlin.math.roundToInt

private const val DEFAULT_WIDTH_DP = 1280
private const val DEFAULT_HEIGHT_DP = 840
private const val MIN_WIDTH_PX = 900
private const val MIN_HEIGHT_PX = 640
private val MAC_TITLE_BAR_HEIGHT = 28.dp

private fun configureDesktopGraphicsProperties() {
    val defaults = mapOf(
        "apple.awt.application.name" to "HentaiChan",
        "apple.awt.application.appearance" to "system",
        "skiko.renderApi" to "METAL",
        "skiko.vsync.enabled" to "true",
        "skiko.buffering" to "TRIPLE",
        "skiko.rendering.macos.metalSynchronousLiveResize" to "true",
        "skiko.rendering.macos.waitForPreviousFrameVsyncOnRedrawImmediately" to "true",
        "skiko.vsync.framelimit.fallback.enabled" to "false",
        "skiko.swing.frame.pacing" to "true",
        "sun.java2d.metal" to "true",
        "compose.scrolling.smooth.enabled" to "true",
    )
    defaults.forEach { (key, value) ->
        if (System.getProperty(key).isNullOrBlank()) {
            System.setProperty(key, value)
        }
    }
}

fun main() {
    configureDesktopGraphicsProperties()

    var bringWindowToFront: () -> Unit = {}
    val updateFeedUrl = System.getProperty("hentaichan.updateFeedUrl").orEmpty().trim()
    val appVersionName = System.getProperty("hentaichan.appVersion")?.trim()?.takeIf { it.isNotEmpty() } ?: "1.5.0"
    val appVersionCode = System.getProperty("hentaichan.appVersionCode")?.toIntOrNull()?.takeIf { it > 0 } ?: 6
    val environment = DesktopPlatformEnvironment(
        appVersionName = appVersionName,
        appVersionCode = appVersionCode,
        updateFeedUrl = updateFeedUrl,
        onBringToForeground = { bringWindowToFront() },
    )
    val fileSystem = DesktopPlatformFileSystem()
    val filePicker = DesktopPlatformFilePicker()
    val container = AppContainer(
        environment = environment,
        fileSystem = fileSystem,
        workSchedulerFactory = { DesktopBackgroundWorkScheduler(it) },
        updateInstallerFactory = { DesktopUpdateInstaller(environment, it.apiOkHttpClient) },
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

        var isUnlocked by remember { mutableStateOf(false) }
        var showShortcutHelp by remember { mutableStateOf(false) }
        val appScope = rememberCoroutineScope()

        val isLocked = privacySettings.isAppLockEnabled && !isUnlocked
        val isOverlayBlocking = isLocked || showShortcutHelp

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

        LaunchedEffect(Unit) {
            container.appUpdateChecker.checkForUpdate(manual = false)
        }

        val windowIcon = remember { loadAppWindowIcon() }
        Window(
            onCloseRequest = {
                saveWindowSize(environment.appFilesDir, windowState.size)
                container.shutdown()
                exitApplication()
            },
            state = windowState,
            title = "HentaiChan",
            icon = windowIcon,
            onPreviewKeyEvent = { keyEvent ->
                val mapped = DesktopShortcutMapper.map(
                    input = DesktopShortcutMapper.fromKeyEvent(keyEvent, isMacOs = environment.isMacOs),
                    isViewerActive = shortcutDispatcher.isViewerActive,
                    isTextInputFocused = shortcutDispatcher.isTextInputFocused,
                    isOverlayBlocking = isOverlayBlocking,
                )
                if (mapped != null) handleShortcut(mapped) else false
            },
        ) {
            LaunchedEffect(window) {
                window.minimumSize = Dimension(MIN_WIDTH_PX, MIN_HEIGHT_PX)
                if (environment.isMacOs) {
                    window.rootPane.putClientProperty("apple.awt.fullWindowContent", true)
                    window.rootPane.putClientProperty("apple.awt.transparentTitleBar", true)
                    window.rootPane.putClientProperty("apple.awt.windowTitleVisible", false)
                }
                bringWindowToFront = {
                    SwingUtilities.invokeLater {
                        window.toFront()
                        window.requestFocus()
                    }
                }
            }

            LaunchedEffect(window, effectiveDarkTheme, readerSettings.appThemeMode) {
                val awtBg = when {
                    readerSettings.appThemeMode == AppThemeMode.AMOLED -> Color(0x00, 0x00, 0x00)
                    effectiveDarkTheme -> Color(0x13, 0x13, 0x16)
                    else -> Color(0xFA, 0xF9, 0xFC)
                }
                window.background = awtBg
                window.contentPane.background = awtBg
                window.rootPane.background = awtBg
                if (environment.isMacOs) {
                    window.rootPane.putClientProperty(
                        "apple.awt.windowAppearance",
                        if (effectiveDarkTheme) "NSAppearanceNameDarkAqua" else "NSAppearanceNameAqua",
                    )
                }
            }

            MenuBar {
                Menu("이동", mnemonic = 'G') {
                    Item(
                        text = "탐색",
                        shortcut = KeyShortcut(Key.One, meta = environment.isMacOs, ctrl = !environment.isMacOs),
                        onClick = { handleShortcut(AppShortcutEvent.SelectTab(0)) },
                    )
                    Item(
                        text = "라이브러리",
                        shortcut = KeyShortcut(Key.Two, meta = environment.isMacOs, ctrl = !environment.isMacOs),
                        onClick = { handleShortcut(AppShortcutEvent.SelectTab(1)) },
                    )
                    Item(
                        text = "설정",
                        shortcut = KeyShortcut(Key.Comma, meta = environment.isMacOs, ctrl = !environment.isMacOs),
                        onClick = { handleShortcut(AppShortcutEvent.SelectTab(2)) },
                    )
                    Separator()
                    Item(
                        text = "검색",
                        shortcut = KeyShortcut(Key.F, meta = environment.isMacOs, ctrl = !environment.isMacOs),
                        onClick = { handleShortcut(AppShortcutEvent.FocusSearch) },
                    )
                    Item(
                        text = "필터 및 정렬",
                        shortcut = KeyShortcut(Key.K, meta = environment.isMacOs, ctrl = !environment.isMacOs),
                        onClick = { handleShortcut(AppShortcutEvent.OpenFilterSheet) },
                    )
                    Item(
                        text = "새로고침",
                        shortcut = KeyShortcut(Key.R, meta = environment.isMacOs, ctrl = !environment.isMacOs),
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
                        shortcut = KeyShortcut(Key.F, ctrl = true, meta = environment.isMacOs),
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
                        shortcut = KeyShortcut(Key.Equals, meta = environment.isMacOs, ctrl = !environment.isMacOs),
                        onClick = { handleShortcut(AppShortcutEvent.ViewerZoomDelta(1.25f)) },
                    )
                    Item(
                        text = "축소",
                        shortcut = KeyShortcut(Key.Minus, meta = environment.isMacOs, ctrl = !environment.isMacOs),
                        onClick = { handleShortcut(AppShortcutEvent.ViewerZoomDelta(0.8f)) },
                    )
                    Item(
                        text = "배율 초기화",
                        shortcut = KeyShortcut(Key.Zero, meta = environment.isMacOs, ctrl = !environment.isMacOs),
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

            val widthDp = windowState.size.width.value.roundToInt().coerceAtLeast(360)
            val heightDp = windowState.size.height.value.roundToInt().coerceAtLeast(480)
            val widthSizeClass = remember(widthDp) { FoldPostureCalculator.widthSizeClassForDp(widthDp) }
            val foldPosture = remember(widthDp, heightDp) {
                FoldPostureCalculator.fromWindowSize(widthDp, heightDp)
            }
            val appHaptics = remember { AppHaptics(enabled = false) }
            val showIntegratedMacTitleBar = environment.isMacOs && windowState.placement != WindowPlacement.Fullscreen
            val titleBarInset = if (showIntegratedMacTitleBar) MAC_TITLE_BAR_HEIGHT else 0.dp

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

                    Box(modifier = Modifier.fillMaxSize()) {
                        HentaiChanRootApp(
                            windowWidthSizeClass = widthSizeClass,
                            isPrivacyModeActive = false,
                            onTogglePrivacyMode = {},
                            onTriggerPrivacyShield = {},
                            loadInitialTabName = { container.settingsRepository.loadLastMainTab() },
                            onPersistTabName = { tabName -> container.settingsRepository.setLastMainTab(tabName) },
                        )

                        if (showIntegratedMacTitleBar) {
                            WindowDraggableArea(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(MAC_TITLE_BAR_HEIGHT)
                                    .align(Alignment.TopStart),
                            )
                        }

                        if (isLocked) {
                            AppLockOverlay(
                                privacySettings = privacySettings,
                                onLoadLockoutState = { container.settingsRepository.loadPinLockoutState() },
                                onSaveLockoutState = { state -> container.settingsRepository.savePinLockoutState(state) },
                                onVerifyPin = { pin -> container.settingsRepository.verifyPin(pin) },
                                onUnlocked = { isUnlocked = true },
                            )
                        } else {
                            availableUpdate?.let { update ->
                                DesktopUpdateDialog(
                                    update = update,
                                    installState = updateInstallState,
                                    installerLabel = container.updateInstaller.installerLabel,
                                    onDownloadAndInstall = {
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
                                    },
                                    onLaunchDownloaded = { file ->
                                        container.appUpdateChecker.launchDownloadedInstaller(file)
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
