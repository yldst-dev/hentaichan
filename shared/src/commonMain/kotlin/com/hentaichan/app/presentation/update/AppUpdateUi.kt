package com.hentaichan.app.presentation.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.hentaichan.app.domain.update.AppUpdateCheckResult
import com.hentaichan.app.domain.update.ChangelogEntry
import com.hentaichan.app.domain.update.UpdateChangelogFormatter
import com.hentaichan.app.domain.update.UpdateFeedParser
import com.hentaichan.app.platform.UpdateInstallState
import com.hentaichan.app.presentation.common.ShadowlessDefaults
import com.hentaichan.app.presentation.common.formatByteSize
import com.hentaichan.app.presentation.theme.ExpressiveShapeTokens
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppUpdateDialog(
    update: AppUpdateCheckResult.UpdateAvailable,
    installState: UpdateInstallState,
    installerLabel: String,
    onDownloadAndInstall: () -> Unit,
    onOpenInstallPermission: () -> Unit,
    onLaunchDownloaded: (File) -> Unit,
    onOpenReleaseNotes: () -> Unit,
    onSkip: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isBusy = installState is UpdateInstallState.Downloading || installState is UpdateInstallState.Installing
    Dialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isBusy,
            dismissOnClickOutside = !isBusy,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Surface(
            shape = ExpressiveShapeTokens.OrganicSquircle,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .widthIn(max = 480.dp),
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
                        modifier = Modifier.size(42.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdateAlt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "새 업데이트가 있습니다",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "원할 때 직접 업데이트하거나 건너뛸 수 있습니다.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                AppUpdateDetailsContent(
                    update = update,
                    installState = installState,
                    installerLabel = installerLabel,
                    onOpenReleaseNotes = onOpenReleaseNotes,
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!isBusy) {
                        TextButton(
                            onClick = onSkip,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = "이 버전 건너뛰기",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!isBusy) {
                            TextButton(onClick = onDismiss) {
                                Text("나중에")
                            }
                        }
                        AppUpdatePrimaryActions(
                            installState = installState,
                            onDownloadAndInstall = onDownloadAndInstall,
                            onOpenInstallPermission = onOpenInstallPermission,
                            onLaunchDownloaded = onLaunchDownloaded,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppUpdateDetailsContent(
    update: AppUpdateCheckResult.UpdateAvailable,
    installState: UpdateInstallState,
    installerLabel: String,
    onOpenReleaseNotes: () -> Unit,
) {
    val publishedDate = remember(update.release.publishedAt) {
        UpdateChangelogFormatter.formatPublishedDate(update.release.publishedAt)
    }
    val changelogEntries = remember(update.release.releaseNotes) {
        UpdateChangelogFormatter.parse(update.release.releaseNotes)
    }
    val canOpenReleasePage = remember(update.release.releasePageUrl) {
        UpdateFeedParser.isSafeHttpsUrl(update.release.releasePageUrl)
    }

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
            Text(
                text = "→",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
            if (publishedDate != null) {
                Spacer(Modifier.weight(1f))
                Text(
                    text = publishedDate,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "체인지 로그",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (canOpenReleasePage) {
                    TextButton(
                        onClick = onOpenReleaseNotes,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "GitHub에서 보기",
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 68.dp, max = 240.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (changelogEntries.isEmpty()) {
                        Text(
                            text = "등록된 변경 사항이 없습니다. GitHub 릴리스 페이지에서 상세 내역을 확인할 수 있습니다.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        changelogEntries.forEach { entry ->
                            when (entry) {
                                is ChangelogEntry.Heading -> {
                                    Text(
                                        text = entry.text,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }

                                is ChangelogEntry.Bullet -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Text(
                                            text = "•",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            text = entry.text,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }

                                is ChangelogEntry.Paragraph -> {
                                    Text(
                                        text = entry.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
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
                Text("업데이트")
            }
        }
    }
}
