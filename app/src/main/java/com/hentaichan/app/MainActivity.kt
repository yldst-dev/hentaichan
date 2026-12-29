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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.hentaichan.app.di.LocalAppContainer
import com.hentaichan.app.domain.model.ReaderSettings
import com.hentaichan.app.domain.update.AppUpdateCheckResult
import com.hentaichan.app.domain.update.UpdateFeedParser
import com.hentaichan.app.platform.AndroidBiometricAuthenticator
import com.hentaichan.app.platform.LocalBiometricAuthenticator
import com.hentaichan.app.platform.LocalPlatformFilePicker
import com.hentaichan.app.platform.LocalShortcutDispatcher
import com.hentaichan.app.platform.ShortcutDispatcher
import com.hentaichan.app.platform.UpdateInstallState
import com.hentaichan.app.platform.calculateAndroidFoldPosture
import com.hentaichan.app.platform.createAndroidAppHaptics
import com.hentaichan.app.platform.rememberAndroidPlatformFilePicker
import com.hentaichan.app.presentation.common.FoldPostureCalculator
import com.hentaichan.app.presentation.common.LocalAppHaptics
import com.hentaichan.app.presentation.common.LocalFoldPosture
import com.hentaichan.app.presentation.common.ShadowlessDefaults
import com.hentaichan.app.presentation.common.formatByteSize
import com.hentaichan.app.presentation.lock.AppLockOverlay
import com.hentaichan.app.presentation.navigation.HentaiChanRootApp
import com.hentaichan.app.presentation.theme.ExpressiveShapeTokens
import com.hentaichan.app.presentation.theme.HentaiChanTheme
import com.hentaichan.app.presentation.viewer.VolumeKeyEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.File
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
                appUpdateChecker.checkForUpdate(manual = false)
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
                    Box(modifier = Modifier.fillMaxSize()) {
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

                        val isLocked = privacySettings.isAppLockEnabled && !isUnlocked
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
                        } else {
                            availableUpdate?.let { update ->
                                AppUpdateDialog(
                                    update = update,
                                    installState = updateInstallState,
                                    onDownloadAndInstall = {
                                        appHaptics.confirm()
                                        if (appUpdateChecker.updateInstaller.isDirectInstallerUrl(update.release.downloadUrl)) {
                                            appScope.launch {
                                                appUpdateChecker.downloadAndInstall(update.release)
                                            }
                                        } else {
                                            openVerifiedUpdateUrl(update.release.releasePageUrl)
                                            appUpdateChecker.dismissPrompt()
                                        }
                                    },
                                    onOpenInstallPermission = {
                                        appHaptics.click()
                                        appUpdateChecker.openInstallPermissionSettings()
                                    },
                                    onLaunchDownloadedApk = { apkFile ->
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

@Composable
private fun AppUpdateDialog(
    update: AppUpdateCheckResult.UpdateAvailable,
    installState: UpdateInstallState,
    onDownloadAndInstall: () -> Unit,
    onOpenInstallPermission: () -> Unit,
    onLaunchDownloadedApk: (File) -> Unit,
    onSkip: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isDownloading = installState is UpdateInstallState.Downloading
    AlertDialog(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        tonalElevation = 0.dp,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = { Text("새 업데이트가 있습니다") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = ExpressiveShapeTokens.Pill,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ) {
                        Text(
                            text = "v${update.currentVersion}",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    Text("→", style = MaterialTheme.typography.labelLarge)
                    Surface(
                        shape = ExpressiveShapeTokens.Pill,
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            text = "v${update.release.versionName}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
                if (update.release.releaseNotes.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Text(
                            text = update.release.releaseNotes,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                when (installState) {
                    is UpdateInstallState.Downloading -> {
                        val progressText = if (installState.totalBytes > 0L) {
                            "${formatByteSize(installState.downloadedBytes)} / ${formatByteSize(installState.totalBytes)}"
                        } else {
                            "${formatByteSize(installState.downloadedBytes)} 다운로드 중..."
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "릴리스 APK 다운로드 중 ($progressText)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            val fraction = installState.progressFraction
                            if (fraction != null) {
                                LinearProgressIndicator(
                                    progress = { fraction },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            } else {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                    is UpdateInstallState.ReadyToInstall -> {
                        Text(
                            text = if (installState.needsInstallPermission) {
                                "다운로드가 완료되었습니다. '알 수 없는 앱 설치' 권한을 허용한 뒤 설치 버튼을 눌러 주세요."
                            } else {
                                "다운로드가 완료되었습니다. 설치 화면이 열리지 않으면 아래 버튼을 눌러 주세요."
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    is UpdateInstallState.Failed -> {
                        Text(
                            text = installState.message,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    UpdateInstallState.Idle -> Unit
                }
            }
        },
        confirmButton = {
            when (installState) {
                is UpdateInstallState.Downloading -> Unit
                is UpdateInstallState.ReadyToInstall -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (installState.needsInstallPermission) {
                            FilledTonalButton(
                                onClick = onOpenInstallPermission,
                                shape = ExpressiveShapeTokens.Pill,
                                elevation = ShadowlessDefaults.buttonElevation(),
                            ) {
                                Text("권한 설정")
                            }
                        }
                        Button(
                            onClick = { onLaunchDownloadedApk(installState.installerFile) },
                            shape = ExpressiveShapeTokens.Pill,
                            elevation = ShadowlessDefaults.buttonElevation(),
                        ) {
                            Text("설치하기")
                        }
                    }
                }
                is UpdateInstallState.Failed -> {
                    Button(
                        onClick = onDownloadAndInstall,
                        shape = ExpressiveShapeTokens.Pill,
                        elevation = ShadowlessDefaults.buttonElevation(),
                    ) {
                        Text("다시 시도")
                    }
                }
                UpdateInstallState.Idle -> {
                    Button(
                        onClick = onDownloadAndInstall,
                        shape = ExpressiveShapeTokens.Pill,
                        elevation = ShadowlessDefaults.buttonElevation(),
                    ) {
                        Text("다운로드 및 설치")
                    }
                }
            }
        },
        dismissButton = {
            if (!isDownloading) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = onSkip) { Text("이 버전 건너뛰기") }
                    TextButton(onClick = onDismiss) { Text("나중에") }
                }
            }
        },
    )
}
