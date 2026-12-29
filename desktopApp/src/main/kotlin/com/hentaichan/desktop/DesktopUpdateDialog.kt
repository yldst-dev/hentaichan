package com.hentaichan.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hentaichan.app.domain.update.AppUpdateCheckResult
import com.hentaichan.app.platform.UpdateInstallState
import com.hentaichan.app.presentation.common.ShadowlessDefaults
import com.hentaichan.app.presentation.common.formatByteSize
import com.hentaichan.app.presentation.theme.ExpressiveShapeTokens
import java.io.File

@Composable
fun DesktopUpdateDialog(
    update: AppUpdateCheckResult.UpdateAvailable,
    installState: UpdateInstallState,
    installerLabel: String,
    onDownloadAndInstall: () -> Unit,
    onLaunchDownloaded: (File) -> Unit,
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
                    is UpdateInstallState.ReadyToInstall -> {
                        Text(
                            text = "다운로드가 완료되었습니다. 설치 이미지를 열어 앱을 업데이트해 주세요.",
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
                    Button(
                        onClick = { onLaunchDownloaded(installState.installerFile) },
                        shape = ExpressiveShapeTokens.Pill,
                        elevation = ShadowlessDefaults.buttonElevation(),
                    ) {
                        Text("설치 이미지 열기")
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
                        Text("다운로드 및 열기")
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
