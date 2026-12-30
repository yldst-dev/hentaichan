package com.hentaichan.app

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.layout.WindowInfoTracker
import androidx.window.layout.WindowMetricsCalculator
import com.hentaichan.app.data.update.StartupUpdateState
import com.hentaichan.app.di.LocalAppContainer
import com.hentaichan.app.domain.model.ReaderSettings
import com.hentaichan.app.domain.update.AppUpdateCheckResult
import com.hentaichan.app.domain.update.UpdateFeedParser
import com.hentaichan.app.platform.AndroidBiometricAuthenticator
import com.hentaichan.app.platform.LocalBiometricAuthenticator
import com.hentaichan.app.platform.LocalPlatformFilePicker
import com.hentaichan.app.platform.LocalShortcutDispatcher
import com.hentaichan.app.platform.ShortcutDispatcher
import com.hentaichan.app.platform.calculateAndroidFoldPosture
import com.hentaichan.app.platform.createAndroidAppHaptics
import com.hentaichan.app.platform.rememberAndroidPlatformFilePicker
import com.hentaichan.app.presentation.common.FoldPostureCalculator
import com.hentaichan.app.presentation.common.LocalAppHaptics
import com.hentaichan.app.presentation.common.LocalFoldPosture
import com.hentaichan.app.presentation.lock.AppLockOverlay
import com.hentaichan.app.presentation.navigation.HentaiChanRootApp
import com.hentaichan.app.presentation.theme.HentaiChanTheme
import com.hentaichan.app.presentation.update.AppUpdateDialog
import com.hentaichan.app.presentation.update.StartupUpdateGate
import com.hentaichan.app.presentation.viewer.VolumeKeyEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class MainActivity : FragmentActivity() {

    private val appContainer
        get() = (application as HentaiChanApplication).appContainer

    private val settingsRepository get() = appContainer.settingsRepository
    private val appUpdateChecker get() = appContainer.appUpdateChecker
    private val volumeKeyDispatcher get() = appContainer.volumeKeyDispatcher

    private val isUnlockedState = MutableStateFlow(false)
    private val isPrivacyCurtainState = MutableStateFlow(false)
    private val pendingDeepLinkGalleryId = MutableStateFlow<Long?>(null)
    private var backgroundedAtMillis: Long = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        applyFlagSecure(true)
        extractDeepLinkGalleryId(intent)?.let { pendingDeepLinkGalleryId.value = it }

        setContent {
            val container = remember { appContainer }
            val shortcutDispatcher = remember { ShortcutDispatcher() }
            val biometricAuthenticator = remember(this) { AndroidBiometricAuthenticator(this) }
            val filePicker = rememberAndroidPlatformFilePicker()

            val privacySettings by settingsRepository.privacySettings
                .collectAsStateWithLifecycle()
            val readerSettings by settingsRepository.readerSettings
                .collectAsStateWithLifecycle(initialValue = ReaderSettings())
            val isPrivacyHydrated by settingsRepository.isPrivacyHydrated
                .collectAsStateWithLifecycle()
            val hapticsEnabled by settingsRepository.hapticsEnabled
                .collectAsStateWithLifecycle(initialValue = true)
            val startupUpdateState by appUpdateChecker.startupState.collectAsStateWithLifecycle()
            val availableUpdate by appUpdateChecker.availableUpdate.collectAsStateWithLifecycle()
            val updateInstallState by appUpdateChecker.installState.collectAsStateWithLifecycle()
            val isUnlocked by isUnlockedState.collectAsStateWithLifecycle()
            val isPrivacyCurtainActive by isPrivacyCurtainState.collectAsStateWithLifecycle()
            val deepLinkGalleryId by pendingDeepLinkGalleryId.collectAsStateWithLifecycle()
            val appScope = rememberCoroutineScope()
            val rootView = LocalView.current
            val appHaptics = remember(rootView, hapticsEnabled) {
                createAndroidAppHaptics(view = rootView, enabled = hapticsEnabled)
            }
            val configuration = LocalConfiguration.current
            val density = LocalDensity.current.density
            val windowBounds = remember(this, configuration) {
                WindowMetricsCalculator.getOrCreate().computeCurrentWindowMetrics(this).bounds
            }
            val safeDensity = density.coerceAtLeast(1f)
            val windowWidthDp = remember(windowBounds, safeDensity) {
                (windowBounds.width() / safeDensity).roundToInt()
            }
            val windowHeightDp = remember(windowBounds, safeDensity) {
                (windowBounds.height() / safeDensity).roundToInt()
            }
            val windowWidthSizeClass = remember(windowWidthDp) {
                FoldPostureCalculator.widthSizeClassForDp(windowWidthDp)
            }
            val windowLayoutInfo by remember(this) {
                WindowInfoTracker.getOrCreate(this).windowLayoutInfo(this)
            }.collectAsStateWithLifecycle(initialValue = null)
            val foldPosture = remember(
                windowWidthSizeClass,
                windowLayoutInfo,
                safeDensity,
                windowWidthDp,
                windowHeightDp,
            ) {
                calculateAndroidFoldPosture(
                    widthSizeClass = windowWidthSizeClass,
                    layoutInfo = windowLayoutInfo,
                    density = safeDensity,
                    windowWidthDp = windowWidthDp,
                    windowHeightDp = windowHeightDp,
                )
            }

            LaunchedEffect(Unit) {
                appUpdateChecker.runStartupCheck()
            }

            LaunchedEffect(privacySettings.flagSecureEnabled, privacySettings.incognitoMode) {
                applyFlagSecure(privacySettings.flagSecureEnabled || privacySettings.incognitoMode)
            }

            CompositionLocalProvider(
                LocalAppContainer provides container,
                LocalPlatformFilePicker provides filePicker,
                LocalBiometricAuthenticator provides biometricAuthenticator,
                LocalShortcutDispatcher provides shortcutDispatcher,
                LocalFoldPosture provides foldPosture,
                LocalAppHaptics provides appHaptics,
            ) {
                HentaiChanTheme(
                    themeMode = readerSettings.appThemeMode,
                    dynamicColor = readerSettings.dynamicColorEnabled,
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
                        appHaptics.confirm()
                        if (appUpdateChecker.updateInstaller.isDirectInstallerUrl(update.release.downloadUrl)) {
                            appScope.launch {
                                appUpdateChecker.downloadAndInstall(update.release)
                            }
                        } else {
                            openVerifiedUpdateUrl(update.release.releasePageUrl)
                            appUpdateChecker.dismissPrompt()
                        }
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        val isLocked = privacySettings.isAppLockEnabled && !isUnlocked
                        val isStartupUpdateActive = startupUpdateState !is StartupUpdateState.Ready

                        if (isLocked) {
                            BackHandler(enabled = true) {
                                finish()
                            }
                            AppLockOverlay(
                                privacySettings = privacySettings,
                                onLoadLockoutState = { settingsRepository.loadPinLockoutState() },
                                onSaveLockoutState = { state -> settingsRepository.savePinLockoutState(state) },
                                onVerifyPin = { pin -> settingsRepository.verifyPin(pin) },
                                onUnlocked = {
                                    isUnlockedState.value = true
                                    isPrivacyCurtainState.value = false
                                },
                            )
                        } else if (isPrivacyCurtainActive) {
                            BackHandler(enabled = true) {}
                            QuickPrivacyCurtainOverlay(
                                onDismiss = {
                                    appHaptics.tick()
                                    isPrivacyCurtainState.value = false
                                },
                            )
                        } else if (isStartupUpdateActive) {
                            StartupUpdateGate(
                                startupState = startupUpdateState,
                                installState = updateInstallState,
                                installerLabel = appUpdateChecker.updateInstaller.installerLabel,
                                onDownloadAndInstall = ::startUpdateDownload,
                                onOpenInstallPermission = {
                                    appHaptics.click()
                                    appUpdateChecker.openInstallPermissionSettings()
                                },
                                onLaunchDownloaded = { apkFile ->
                                    appHaptics.confirm()
                                    appUpdateChecker.launchDownloadedInstaller(apkFile)
                                },
                                onSkip = { version ->
                                    appHaptics.tick()
                                    appScope.launch { appUpdateChecker.skipVersion(version) }
                                },
                                onContinueToApp = {
                                    appHaptics.tick()
                                    appUpdateChecker.dismissPrompt()
                                },
                            )
                        } else {
                            HentaiChanRootApp(
                                windowWidthSizeClass = windowWidthSizeClass,
                                isPrivacyModeActive = privacySettings.incognitoMode,
                                onTogglePrivacyMode = {
                                    val next = settingsRepository.toggleQuickPrivacyMode()
                                    applyFlagSecure(next || settingsRepository.privacySettings.value.flagSecureEnabled)
                                    appHaptics.toggle(next)
                                },
                                onTriggerPrivacyShield = {
                                    appHaptics.confirm()
                                    applyFlagSecure(true)
                                    if (privacySettings.isAppLockEnabled) {
                                        isUnlockedState.value = false
                                    } else {
                                        isPrivacyCurtainState.value = true
                                    }
                                },
                                loadInitialTabName = { settingsRepository.loadLastMainTab() },
                                onPersistTabName = { tabName -> settingsRepository.setLastMainTab(tabName) },
                                deepLinkGalleryId = deepLinkGalleryId,
                                onDeepLinkConsumed = { pendingDeepLinkGalleryId.value = null },
                            )

                            availableUpdate?.let { update ->
                                AppUpdateDialog(
                                    update = update,
                                    installState = updateInstallState,
                                    installerLabel = appUpdateChecker.updateInstaller.installerLabel,
                                    onDownloadAndInstall = { startUpdateDownload(update) },
                                    onOpenInstallPermission = {
                                        appHaptics.click()
                                        appUpdateChecker.openInstallPermissionSettings()
                                    },
                                    onLaunchDownloaded = { apkFile ->
                                        appHaptics.confirm()
                                        appUpdateChecker.launchDownloadedInstaller(apkFile)
                                    },
                                    onSkip = {
                                        appHaptics.tick()
                                        appScope.launch {
                                            appUpdateChecker.skipVersion(update.release.versionName)
                                        }
                                    },
                                    onDismiss = {
                                        appHaptics.tick()
                                        appUpdateChecker.dismissPrompt()
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractDeepLinkGalleryId(intent)?.let { pendingDeepLinkGalleryId.value = it }
    }

    override fun onStart() {
        super.onStart()
        val timeoutSec = settingsRepository.privacySettings.value.lockTimeoutSeconds
        if (backgroundedAtMillis > 0L && timeoutSec > 0) {
            val elapsedMs = System.currentTimeMillis() - backgroundedAtMillis
            if (elapsedMs >= timeoutSec * 1000L) {
                isUnlockedState.value = false
            }
        }
        backgroundedAtMillis = 0L
    }

    override fun onResume() {
        super.onResume()
        appUpdateChecker.refreshInstallPermission()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            val timeoutSec = settingsRepository.privacySettings.value.lockTimeoutSeconds
            if (timeoutSec <= 0) {
                isUnlockedState.value = false
            } else {
                backgroundedAtMillis = System.currentTimeMillis()
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (volumeKeyDispatcher.shouldIntercept()) {
            when (keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP -> {
                    if (volumeKeyDispatcher.dispatch(VolumeKeyEvent.VOLUME_UP)) return true
                }
                KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    if (volumeKeyDispatcher.dispatch(VolumeKeyEvent.VOLUME_DOWN)) return true
                }
            }
        }
        if (volumeKeyDispatcher.isViewerActive) {
            when (keyCode) {
                KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_SPACE -> {
                    if (volumeKeyDispatcher.dispatchHardwareStep(isNext = true)) return true
                }
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_PAGE_UP -> {
                    if (volumeKeyDispatcher.dispatchHardwareStep(isNext = false)) return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun extractDeepLinkGalleryId(intent: Intent?): Long? {
        if (intent?.action != Intent.ACTION_VIEW) return null
        val raw = intent.dataString ?: return null
        return DEEP_LINK_ID_REGEX.find(raw)?.groupValues?.getOrNull(1)?.toLongOrNull()
    }

    companion object {
        private val DEEP_LINK_ID_REGEX = Regex("""/(?:articles|reader|galleries|g|r)/(\d+)""")
    }

    private fun applyFlagSecure(enabled: Boolean) {
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        runCatching {
            if (window.decorView.isAttachedToWindow) {
                windowManager.updateViewLayout(window.decorView, window.attributes)
            }
        }
    }

    private fun openVerifiedUpdateUrl(url: String) {
        if (!UpdateFeedParser.isSafeHttpsUrl(url)) return
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
            }
            startActivity(intent)
        }
    }
}

@Composable
private fun QuickPrivacyCurtainOverlay(
    onDismiss: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { onDismiss() })
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(32.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.VisibilityOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(40.dp),
            )
            Text(
                text = "프라이버시 가림막 활성화됨",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "화면을 두 번 탭하면 돌아갑니다",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
