package com.hentaichan.app

import android.content.Intent
import android.os.Bundle
import androidx.core.net.toUri
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.layout.WindowInfoTracker
import com.hentaichan.app.data.preferences.SettingsRepository
import com.hentaichan.app.data.update.AppUpdateChecker
import com.hentaichan.app.data.update.AppUpdateInstaller
import com.hentaichan.app.data.update.UpdateInstallState
import com.hentaichan.app.domain.model.PrivacySettings
import com.hentaichan.app.domain.update.AppUpdateCheckResult
import com.hentaichan.app.domain.update.UpdateFeedParser
import com.hentaichan.app.presentation.common.AppHaptics
import com.hentaichan.app.presentation.common.FoldPostureCalculator
import com.hentaichan.app.presentation.common.LocalAppHaptics
import com.hentaichan.app.presentation.common.LocalFoldPosture
import com.hentaichan.app.presentation.common.ShadowlessDefaults
import com.hentaichan.app.presentation.common.formatByteSize
import com.hentaichan.app.presentation.lock.AppLockOverlay
import com.hentaichan.app.presentation.navigation.HentaiChanRootApp
import com.hentaichan.app.presentation.theme.ExpressiveShapeTokens
import com.hentaichan.app.presentation.theme.HentaiChanTheme
import com.hentaichan.app.presentation.viewer.VolumeKeyDispatcher
import com.hentaichan.app.presentation.viewer.VolumeKeyEvent
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var appUpdateChecker: AppUpdateChecker

    @Inject
    lateinit var volumeKeyDispatcher: VolumeKeyDispatcher

    private val isUnlockedState = MutableStateFlow(false)

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)

        setContent {
            val privacySettings by settingsRepository.privacySettings
                .collectAsStateWithLifecycle(initialValue = PrivacySettings())
            val hapticsEnabled by settingsRepository.hapticsEnabled
                .collectAsStateWithLifecycle(initialValue = true)
            val availableUpdate by appUpdateChecker.availableUpdate.collectAsStateWithLifecycle()
            val updateInstallState by appUpdateChecker.installState.collectAsStateWithLifecycle()
            val isUnlocked by isUnlockedState.collectAsStateWithLifecycle()
            val appScope = rememberCoroutineScope()
            val rootView = LocalView.current
            val appHaptics = remember(rootView, hapticsEnabled) {
                AppHaptics(view = rootView, enabled = hapticsEnabled)
            }
            val windowSizeClass = calculateWindowSizeClass(this)
            val windowLayoutInfo by remember(this) {
                WindowInfoTracker.getOrCreate(this).windowLayoutInfo(this)
            }.collectAsStateWithLifecycle(initialValue = null)
            val density = LocalDensity.current.density
            val foldPosture = remember(windowSizeClass.widthSizeClass, windowLayoutInfo, density) {
                FoldPostureCalculator.calculate(
                    widthSizeClass = windowSizeClass.widthSizeClass,
                    layoutInfo = windowLayoutInfo,
                    density = density,
                )
            }

            LaunchedEffect(Unit) {
                appUpdateChecker.checkForUpdate(manual = false)
            }

            LaunchedEffect(privacySettings.flagSecureEnabled) {
                if (privacySettings.flagSecureEnabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            CompositionLocalProvider(
                LocalFoldPosture provides foldPosture,
                LocalAppHaptics provides appHaptics,
            ) {
                HentaiChanTheme {
                    Box(modifier = Modifier.fillMaxSize()) {
                        HentaiChanRootApp(
                            windowWidthSizeClass = windowSizeClass.widthSizeClass,
                            loadInitialTabName = { settingsRepository.loadLastMainTab() },
                            onPersistTabName = { tabName -> settingsRepository.setLastMainTab(tabName) },
                        )

                        val isLocked = privacySettings.isAppLockEnabled && !isUnlocked
                        if (isLocked) {
                            AppLockOverlay(
                                activity = this@MainActivity,
                                privacySettings = privacySettings,
                                onVerifyPin = { pin -> settingsRepository.verifyPin(pin) },
                                onUnlocked = { isUnlockedState.value = true },
                            )
                        } else {
                            availableUpdate?.let { update ->
                                AppUpdateDialog(
                                    update = update,
                                    installState = updateInstallState,
                                    onDownloadAndInstall = {
                                        appHaptics.confirm()
                                        if (AppUpdateInstaller.isDirectApkUrl(update.release.downloadUrl)) {
                                            appScope.launch {
                                                appUpdateChecker.downloadAndInstall(
                                                    activityContext = this@MainActivity,
                                                    release = update.release,
                                                )
                                            }
                                        } else {
                                            openVerifiedUpdateUrl(update.release.releasePageUrl)
                                            appUpdateChecker.dismissPrompt()
                                        }
                                    },
                                    onOpenInstallPermission = {
                                        appHaptics.click()
                                        appUpdateChecker.openInstallPermissionSettings(this@MainActivity)
                                    },
                                    onLaunchDownloadedApk = { apkFile ->
                                        appHaptics.confirm()
                                        appUpdateChecker.launchDownloadedApk(this@MainActivity, apkFile)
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

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            isUnlockedState.value = false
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
        return super.onKeyDown(keyCode, event)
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
private fun AppUpdateDialog(
    update: AppUpdateCheckResult.UpdateAvailable,
    installState: UpdateInstallState,
    onDownloadAndInstall: () -> Unit,
    onOpenInstallPermission: () -> Unit,
    onLaunchDownloadedApk: (java.io.File) -> Unit,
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
                            onClick = { onLaunchDownloadedApk(installState.apkFile) },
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
                    TextButton(onClick = onSkip) {
                        Text("이 버전 건너뛰기")
                    }
                    TextButton(onClick = onDismiss) {
                        Text("나중에")
                    }
                }
            }
        },
    )
}
