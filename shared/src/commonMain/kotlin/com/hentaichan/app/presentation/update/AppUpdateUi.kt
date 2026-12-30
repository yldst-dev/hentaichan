package com.hentaichan.app.presentation.update

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdateAlt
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hentaichan.app.data.update.StartupUpdateState
import com.hentaichan.app.domain.update.AppUpdateCheckResult
import com.hentaichan.app.platform.LocalDesktopTitleBarInset
import com.hentaichan.app.platform.UpdateInstallState
import com.hentaichan.app.presentation.common.ShadowlessDefaults
import com.hentaichan.app.presentation.common.formatByteSize
import com.hentaichan.app.presentation.theme.ExpressiveShapeTokens
import java.io.File

@Composable
fun StartupUpdateGate(
    startupState: StartupUpdateState,
    installState: UpdateInstallState,
    installerLabel: String,
    onDownloadAndInstall: (AppUpdateCheckResult.UpdateAvailable) -> Unit,
    onOpenInstallPermission: () -> Unit,
    onLaunchDownloaded: (File) -> Unit,
    onSkip: (String) -> Unit,
    onContinueToApp: () -> Unit,
) {
    val topInset = LocalDesktopTitleBarInset.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .padding(top = topInset)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        when (startupState) {
            StartupUpdateState.Checking -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(56.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdateAlt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }
                    Text(
                        text = "HentaiChan",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "업데이트 확인 중...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LinearProgressIndicator(
                        modifier = Modifier.width(180.dp),
                    )
                }
            }

            is StartupUpdateState.Prompting -> {
                val update = startupState.update
                val isBusy = installState is UpdateInstallState.Downloading || installState is UpdateInstallState.Installing
                Surface(
                    shape = ExpressiveShapeTokens.OrganicSquircle,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 460.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(40.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.SystemUpdateAlt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            Text(
                                text = "새 업데이트가 있습니다",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        AppUpdateDetailsContent(
                            update = update,
                            installState = installState,
                            installerLabel = installerLabel,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (!isBusy) {
                                TextButton(onClick = { onSkip(update.release.versionName) }) {
                                    Text("이 버전 건너뛰기")
                                }
                                TextButton(onClick = onContinueToApp) {
                                    Text("나중에")
                                }
                            }
                            AppUpdatePrimaryActions(
                                installState = installState,
                                onDownloadAndInstall = { onDownloadAndInstall(update) },
                                onOpenInstallPermission = onOpenInstallPermission,
                                onLaunchDownloaded = onLaunchDownloaded,
                            )
                        }
                    }
                }
            }

            StartupUpdateState.Ready -> Unit
        }
    }
}

@Composable
fun AppUpdateDialog(
    update: AppUpdateCheckResult.UpdateAvailable,
    installState: UpdateInstallState,
    installerLabel: String,
    onDownloadAndInstall: () -> Unit,
    onOpenInstallPermission: () -> Unit,
    onLaunchDownloaded: (File) -> Unit,
    onSkip: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isBusy = installState is UpdateInstallState.Downloading || installState is UpdateInstallState.Installing
    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        tonalElevation = 0.dp,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = { Text("새 업데이트가 있습니다") },
        text = {
            AppUpdateDetailsContent(
                update = update,
                installState = installState,
                installerLabel = installerLabel,
            )
        },
        confirmButton = {
            AppUpdatePrimaryActions(
                installState = installState,
                onDownloadAndInstall = onDownloadAndInstall,
                onOpenInstallPermission = onOpenInstallPermission,
                onLaunchDownloaded = onLaunchDownloaded,
            )
        },
        dismissButton = {
            if (!isBusy) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = onSkip) { Text("이 버전 건너뛰기") }
                    TextButton(onClick = onDismiss) { Text("나중에") }
                }
            }
        },
    )
}

@Composable
private fun AppUpdateDetailsContent(
    update: AppUpdateCheckResult.UpdateAvailable,
    installState: UpdateInstallState,
    installerLabel: String,
) {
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
                    .heightIn(max = 220.dp)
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
                        text = "$installerLabel 다운로드 중 ($progressText)",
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

            is UpdateInstallState.Installing -> {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "업데이트를 적용하고 앱을 다시 시작하는 중...",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }

            is UpdateInstallState.ReadyToInstall -> {
                Text(
                    text = if (installState.needsInstallPermission) {
                        "다운로드가 완료되었습니다. '알 수 없는 앱 설치' 권한을 허용한 뒤 설치 버튼을 눌러 주세요."
                    } else {
                        "다운로드가 완료되었습니다. 설치가 자동으로 시작되지 않으면 아래 버튼을 눌러 주세요."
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
}

@Composable
private fun AppUpdatePrimaryActions(
    installState: UpdateInstallState,
    onDownloadAndInstall: () -> Unit,
    onOpenInstallPermission: () -> Unit,
    onLaunchDownloaded: (File) -> Unit,
) {
    when (installState) {
        is UpdateInstallState.Downloading,
        is UpdateInstallState.Installing,
        -> Unit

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
                    onClick = { onLaunchDownloaded(installState.installerFile) },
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
                Text("지금 업데이트")
            }
        }
    }
}
