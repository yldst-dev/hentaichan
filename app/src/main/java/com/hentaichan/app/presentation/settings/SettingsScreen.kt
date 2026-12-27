package com.hentaichan.app.presentation.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.FilterAltOff
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hentaichan.app.domain.model.DohProvider
import com.hentaichan.app.domain.model.MasterFilterPreset
import com.hentaichan.app.domain.model.ProxyMode
import com.hentaichan.app.domain.model.ReadMode
import com.hentaichan.app.domain.translation.HardwareAccelerationMode
import com.hentaichan.app.domain.translation.LocalModelProfile
import com.hentaichan.app.domain.translation.ModelInstallStatus
import com.hentaichan.app.presentation.common.ExpressiveConnectedToggleGroup
import com.hentaichan.app.presentation.common.LocalAppHaptics
import com.hentaichan.app.presentation.common.ShadowlessDefaults
import com.hentaichan.app.presentation.common.ShadowlessSnackbar
import com.hentaichan.app.presentation.common.formatByteSize
import com.hentaichan.app.presentation.common.shortKoreanLabel
import com.hentaichan.app.presentation.theme.ExpressiveShapeTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val haptics = LocalAppHaptics.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showPinDialog by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            viewModel.onIntent(SettingsIntent.ExportBackupToUri(uri))
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.onIntent(SettingsIntent.ImportBackupFromUri(uri))
        }
    }

    val modelImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.onIntent(SettingsIntent.ImportCustomModelUri(uri))
        }
    }

    val externalBookmarkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.onIntent(SettingsIntent.ImportExternalBookmarksUri(uri))
        }
    }

    val externalFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            viewModel.onIntent(SettingsIntent.ImportExternalFolderUri(uri))
        }
    }

    val externalArchiveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.onIntent(SettingsIntent.ImportExternalArchivesUris(uris))
        }
    }

    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            if (effect is SettingsEffect.ShowMessage) {
                snackbarHostState.showSnackbar(effect.message)
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                snackbar = { ShadowlessSnackbar(it) },
            )
        },
        modifier = modifier,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
            Text("설정", style = MaterialTheme.typography.headlineMedium)

            SettingsSectionCard(title = "네트워크 및 SNI 검열 우회", icon = Icons.Rounded.Dns) {
                Text("DoH (DNS over HTTPS)", style = MaterialTheme.typography.labelLarge)
                ExpressiveConnectedToggleGroup(
                    options = DohProvider.entries,
                    selected = uiState.bypassConfig.dohProvider,
                    labelProvider = { provider ->
                        when (provider) {
                            DohProvider.CLOUDFLARE -> "Cloudflare"
                            DohProvider.GOOGLE -> "Google"
                            DohProvider.SYSTEM -> "시스템"
                        }
                    },
                    onSelect = { viewModel.onIntent(SettingsIntent.SelectDohProvider(it)) },
                )

                SettingsSwitchRow(
                    title = "TLS SNI 패킷 분할 우회",
                    subtitle = "ClientHello 핸드셰이크의 SNI를 분할 전송해 HTTPS 차단을 우회합니다.",
                    checked = uiState.bypassConfig.sniFragmentationEnabled,
                    onCheckedChange = { viewModel.onIntent(SettingsIntent.ToggleSniFragmentation(it)) },
                )

                if (uiState.bypassConfig.sniFragmentationEnabled) {
                    val fragSliderState = rememberSliderState(
                        uiState.bypassConfig.sniFragmentSizeBytes.toFloat(),
                        0,
                        16f..128f,
                    )
                    LaunchedEffect(uiState.bypassConfig.sniFragmentSizeBytes) {
                        val target = uiState.bypassConfig.sniFragmentSizeBytes.toFloat()
                        if (fragSliderState.value != target) fragSliderState.value = target
                    }
                    Column {
                        Text(
                            text = "기본 분할 크기: ${uiState.bypassConfig.sniFragmentSizeBytes} bytes",
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Slider(
                            state = fragSliderState,
                            onValueChange = {
                                val nextBytes = it.roundToInt()
                                if (nextBytes != uiState.bypassConfig.sniFragmentSizeBytes) {
                                    haptics.segmentTick()
                                }
                                fragSliderState.value = it
                                viewModel.onIntent(SettingsIntent.SetSniFragmentSize(nextBytes))
                            },
                        )
                    }
                }

                Text("사용자 지정 프록시", style = MaterialTheme.typography.labelLarge)
                ExpressiveConnectedToggleGroup(
                    options = ProxyMode.entries,
                    selected = uiState.bypassConfig.proxyMode,
                    labelProvider = { mode ->
                        when (mode) {
                            ProxyMode.NONE -> "사용 안 함"
                            ProxyMode.HTTP -> "HTTP"
                            ProxyMode.SOCKS5 -> "SOCKS5"
                        }
                    },
                    onSelect = { viewModel.onIntent(SettingsIntent.SelectProxyMode(it)) },
                )

                if (uiState.bypassConfig.proxyMode != ProxyMode.NONE) {
                    var proxyHost by remember(uiState.bypassConfig.proxyHost) {
                        mutableStateOf(uiState.bypassConfig.proxyHost)
                    }
                    var proxyPort by remember(uiState.bypassConfig.proxyPort) {
                        mutableStateOf(
                            uiState.bypassConfig.proxyPort.takeIf { it > 0 }?.toString().orEmpty(),
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = proxyHost,
                            onValueChange = { proxyHost = it },
                            label = { Text("호스트") },
                            singleLine = true,
                            modifier = Modifier.weight(2f),
                        )
                        OutlinedTextField(
                            value = proxyPort,
                            onValueChange = { proxyPort = it.filter(Char::isDigit).take(5) },
                            label = { Text("포트") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            haptics.confirm()
                            val port = proxyPort.toIntOrNull()?.coerceIn(1, 65535) ?: 0
                            viewModel.onIntent(SettingsIntent.UpdateProxyEndpoint(proxyHost, port))
                        },
                        shape = ExpressiveShapeTokens.Pill,
                        elevation = ShadowlessDefaults.buttonElevation(),
                    ) {
                        Text("프록시 적용")
                    }
                }

                val concurrentSliderState = rememberSliderState(
                    uiState.bypassConfig.maxConcurrentImageDownloads.toFloat().coerceIn(2f, 16f),
                    13,
                    2f..16f,
                )
                LaunchedEffect(uiState.bypassConfig.maxConcurrentImageDownloads) {
                    val target = uiState.bypassConfig.maxConcurrentImageDownloads.toFloat().coerceIn(2f, 16f)
                    if (concurrentSliderState.value != target) concurrentSliderState.value = target
                }
                Column {
                    Text(
                        text = "이미지 동시 다운로드 수: ${uiState.bypassConfig.maxConcurrentImageDownloads}",
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Slider(
                        state = concurrentSliderState,
                        onValueChange = {
                            val nextCount = it.roundToInt()
                            if (nextCount != uiState.bypassConfig.maxConcurrentImageDownloads) {
                                haptics.segmentTick()
                            }
                            concurrentSliderState.value = it
                            viewModel.onIntent(SettingsIntent.SetMaxConcurrentImages(nextCount))
                        },
                    )
                }
            }

            SettingsSectionCard(title = "로컬 태그 사전 (Room FTS4)", icon = Icons.Rounded.Translate) {
                Text(
                    text = "색인된 태그: %,d건".format(uiState.tagDictionaryCount),
                    style = MaterialTheme.typography.bodyMedium,
                )
                FilledTonalButton(
                    onClick = {
                        haptics.confirm()
                        viewModel.onIntent(SettingsIntent.SyncTagDictionary)
                    },
                    enabled = !uiState.isSyncingTags,
                    shape = ExpressiveShapeTokens.Pill,
                    elevation = ShadowlessDefaults.buttonElevation(),
                ) {
                    Text(if (uiState.isSyncingTags) "동기화 중..." else "원격 태그 사전 갱신 (/js/data.js)")
                }
            }

            SettingsSectionCard(title = "로컬 만화 번역 (NPU · GPU 가속)", icon = Icons.Rounded.AutoAwesome) {
                Text(
                    text = "RT-DETR NNAPI + CharSpot OCR + LiteRT-LM(NPU → GPU → YNNPACK) 스트리밍 가속으로 기기 내에서 빠르게 번역합니다.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                uiState.deviceAcceleratorInfo?.let { info ->
                    Surface(
                        shape = ExpressiveShapeTokens.Pill,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            text = "${info.socFamily.displayLabel} · ${info.recommendedLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }

                Text("번역 모델 프로파일", style = MaterialTheme.typography.labelLarge)
                ExpressiveConnectedToggleGroup(
                    options = LocalModelProfile.entries,
                    selected = uiState.translationSettings.selectedProfile,
                    labelProvider = { it.displayName },
                    onSelect = { viewModel.onIntent(SettingsIntent.SelectTranslationProfile(it)) },
                )

                Text(
                    text = uiState.translationSettings.selectedProfile.description,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Text("하드웨어 가속 엔진", style = MaterialTheme.typography.labelLarge)
                ExpressiveConnectedToggleGroup(
                    options = HardwareAccelerationMode.entries,
                    selected = uiState.translationSettings.accelerationMode,
                    labelProvider = { it.shortLabel },
                    onSelect = { viewModel.onIntent(SettingsIntent.SelectTranslationAcceleration(it)) },
                )

                when (val status = uiState.translationInstallStatus) {
                    is ModelInstallStatus.Ready -> {
                        val modelLabel = if (status.profile == LocalModelProfile.CUSTOM_LOCAL && status.customModelName.isNotBlank()) {
                            "${status.customModelName} (${formatByteSize(status.installedBytes)})"
                        } else {
                            "${status.profile.displayName} 준비 완료 · ${formatByteSize(status.installedBytes)}"
                        }
                        Surface(
                            shape = ExpressiveShapeTokens.Pill,
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                text = modelLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                    is ModelInstallStatus.Downloading -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "${status.currentLabel} · ${(status.progress * 100f).toInt()}% (${formatByteSize(status.downloadedBytes)} / ${formatByteSize(status.totalBytes)})",
                                style = MaterialTheme.typography.labelMedium,
                            )
                            LinearProgressIndicator(
                                progress = { status.progress },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    is ModelInstallStatus.NotInstalled -> {
                        val msg = if (status.missingCustomModel && status.missingBytes == 0L) {
                            "탐지·OCR 준비 완료 — 아래에서 .litertlm 또는 .gguf 파일을 선택해 주세요."
                        } else {
                            "미설치 · 다운로드 필요 용량 ${formatByteSize(status.missingBytes)}"
                        }
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    is ModelInstallStatus.Error -> {
                        Text(
                            text = status.message,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (uiState.translationInstallStatus is ModelInstallStatus.Downloading) {
                        OutlinedButton(
                            onClick = {
                                haptics.tick()
                                viewModel.onIntent(SettingsIntent.CancelTranslationModelDownload)
                            },
                            shape = ExpressiveShapeTokens.Pill,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("다운로드 취소")
                        }
                    } else if (uiState.translationInstallStatus !is ModelInstallStatus.Ready) {
                        Button(
                            onClick = {
                                haptics.confirm()
                                viewModel.onIntent(SettingsIntent.StartTranslationModelDownload)
                            },
                            shape = ExpressiveShapeTokens.Pill,
                            elevation = ShadowlessDefaults.buttonElevation(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("모델 다운로드")
                        }
                    }
                    if (uiState.translationSettings.selectedProfile == LocalModelProfile.CUSTOM_LOCAL) {
                        FilledTonalButton(
                            onClick = {
                                haptics.click()
                                modelImportLauncher.launch(arrayOf("*/*"))
                            },
                            enabled = !uiState.isImportingCustomModel,
                            shape = ExpressiveShapeTokens.Pill,
                            elevation = ShadowlessDefaults.buttonElevation(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(if (uiState.isImportingCustomModel) "복사 중..." else "모델 불러오기")
                        }
                    }
                    if (uiState.translationInstallStatus is ModelInstallStatus.Ready) {
                        OutlinedButton(
                            onClick = {
                                haptics.reject()
                                viewModel.onIntent(SettingsIntent.DeleteTranslationModels)
                            },
                            shape = ExpressiveShapeTokens.Pill,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("모델 삭제", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }

                SettingsSwitchRow(
                    title = "다음 1~2페이지 백그라운드 선번역",
                    subtitle = "현재 페이지를 읽는 동안 다음 페이지를 미리 번역해 대기 시간을 줄입니다.",
                    checked = uiState.translationSettings.autoPrefetchNextPages,
                    onCheckedChange = { viewModel.onIntent(SettingsIntent.ToggleTranslationPrefetch(it)) },
                )

                val threadSliderState = rememberSliderState(
                    uiState.translationSettings.threadCount.toFloat(),
                    3,
                    2f..6f,
                )
                LaunchedEffect(uiState.translationSettings.threadCount) {
                    val target = uiState.translationSettings.threadCount.toFloat()
                    if (threadSliderState.value != target) threadSliderState.value = target
                }
                Column {
                    Text(
                        text = "CPU 추론 스레드 수: ${uiState.translationSettings.threadCount}",
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Slider(
                        state = threadSliderState,
                        onValueChange = {
                            val next = it.roundToInt()
                            if (next != uiState.translationSettings.threadCount) haptics.segmentTick()
                            threadSliderState.value = it
                            viewModel.onIntent(SettingsIntent.SetTranslationThreads(next))
                        },
                    )
                }

                val confSliderState = rememberSliderState(
                    uiState.translationSettings.confidenceThreshold,
                    8,
                    0.15f..0.60f,
                )
                LaunchedEffect(uiState.translationSettings.confidenceThreshold) {
                    val target = uiState.translationSettings.confidenceThreshold
                    if (kotlin.math.abs(confSliderState.value - target) > 0.005f) {
                        confSliderState.value = target
                    }
                }
                Column {
                    Text(
                        text = "말풍선 탐지 임계값: ${String.format(Locale.US, "%.2f", uiState.translationSettings.confidenceThreshold)}",
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Slider(
                        state = confSliderState,
                        onValueChange = {
                            val rounded = (it * 20f).roundToInt() / 20f
                            if (kotlin.math.abs(rounded - uiState.translationSettings.confidenceThreshold) > 0.005f) {
                                haptics.segmentTick()
                            }
                            confSliderState.value = it
                            viewModel.onIntent(SettingsIntent.SetTranslationConfidence(rounded))
                        },
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "번역 캐시: %,d페이지 저장됨".format(uiState.translationCachedPages),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    TextButton(
                        onClick = {
                            haptics.tick()
                            viewModel.onIntent(SettingsIntent.ClearTranslationCache)
                        },
                        enabled = uiState.translationCachedPages > 0,
                    ) {
                        Text("캐시 비우기")
                    }
                }
            }

            SettingsSectionCard(title = "햅틱 피드백", icon = Icons.Rounded.Vibration) {
                SettingsSwitchRow(
                    title = "고급 햅틱 피드백",
                    subtitle = "슬라이더 눈금, 스위치 전환, 페이지 넘김, 길게 누르기 시 미세 진동을 제공합니다.",
                    checked = uiState.hapticsEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled) haptics.previewToggleOn()
                        viewModel.onIntent(SettingsIntent.ToggleHaptics(enabled))
                    },
                    playSwitchHaptic = false,
                )
            }

            SettingsSectionCard(title = "마스터 필터 (장르 일괄 차단)", icon = Icons.Rounded.FilterAltOff) {
                val allMasterEnabled = uiState.enabledMasterFilters.size == MasterFilterPreset.entries.size
                val blockedTagCount = remember(uiState.enabledMasterFilters) {
                    MasterFilterPreset.collectBlockedTags(uiState.enabledMasterFilters).size
                }
                SettingsSwitchRow(
                    title = "전체 마스터 필터 일괄 차단",
                    subtitle = if (blockedTagCount > 0) {
                        "현재 ${uiState.enabledMasterFilters.size}개 그룹 (총 ${blockedTagCount}개 태그)을 탐색 목록에서 숨기는 중입니다."
                    } else {
                        "게이물, 스캇물, 네토라레, 고어 등 원치 않는 장르를 한 번에 숨깁니다."
                    },
                    checked = allMasterEnabled,
                    onCheckedChange = { viewModel.onIntent(SettingsIntent.SetAllMasterFilters(it)) },
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    MasterFilterPreset.entries.forEach { preset ->
                        val active = preset in uiState.enabledMasterFilters
                        FilterChip(
                            selected = active,
                            onClick = {
                                haptics.toggle(!active)
                                viewModel.onIntent(SettingsIntent.ToggleMasterFilter(preset))
                            },
                            label = { Text(preset.label) },
                            shape = ExpressiveShapeTokens.Pill,
                        )
                    }
                }
            }

            SettingsSectionCard(title = "뷰어 기본 설정", icon = Icons.AutoMirrored.Rounded.MenuBook) {
                Text("기본 읽기 모드", style = MaterialTheme.typography.labelLarge)
                ExpressiveConnectedToggleGroup(
                    options = ReadMode.entries,
                    selected = uiState.readerSettings.defaultReadMode,
                    labelProvider = { it.shortKoreanLabel() },
                    onSelect = { viewModel.onIntent(SettingsIntent.SelectDefaultReadMode(it)) },
                )
                SettingsSwitchRow(
                    title = "볼륨 키로 페이지 넘기기",
                    subtitle = "뷰어에서 볼륨 상/하 버튼으로 이전·다음 페이지 이동",
                    checked = uiState.readerSettings.volumeKeyNavigation,
                    onCheckedChange = { viewModel.onIntent(SettingsIntent.ToggleVolumeKeyNav(it)) },
                )
                SettingsSwitchRow(
                    title = "좌/우 탭 영역 반전",
                    subtitle = "화면 좌·우 터치 이동 방향을 반대로 전환",
                    checked = uiState.readerSettings.invertTapZones,
                    onCheckedChange = { viewModel.onIntent(SettingsIntent.ToggleInvertTapZones(it)) },
                )
                SettingsSwitchRow(
                    title = "여백 자동 자르기",
                    subtitle = "단색 상하좌우 여백을 자동으로 제거해 화면을 넓게 표시",
                    checked = uiState.readerSettings.autoCropMargins,
                    onCheckedChange = { viewModel.onIntent(SettingsIntent.ToggleAutoCrop(it)) },
                )
                SettingsSwitchRow(
                    title = "열람 중 화면 켜짐 유지",
                    subtitle = "뷰어 화면에서 자동 절전을 방지",
                    checked = uiState.readerSettings.keepScreenOn,
                    onCheckedChange = { viewModel.onIntent(SettingsIntent.ToggleKeepScreenOn(it)) },
                )
                SettingsSwitchRow(
                    title = "폴더블 펼침 시 자동 양면 보기",
                    subtitle = "가로 펼침 또는 북 모드에서 자동으로 2페이지를 모아봅니다. 뷰어에서 직접 모드를 고르면 회전해도 유지됩니다.",
                    checked = uiState.readerSettings.autoDoublePageOnUnfold,
                    onCheckedChange = { viewModel.onIntent(SettingsIntent.ToggleAutoDoublePageOnUnfold(it)) },
                )
            }

            SettingsSectionCard(title = "프라이버시 및 보안", icon = Icons.Rounded.Shield) {
                SettingsSwitchRow(
                    title = "최근 앱 화면 가리기 (FLAG_SECURE)",
                    subtitle = "앱 전환기 미리보기 및 화면 캡처를 차단합니다.",
                    checked = uiState.privacySettings.flagSecureEnabled,
                    onCheckedChange = { viewModel.onIntent(SettingsIntent.ToggleFlagSecure(it)) },
                )
                SettingsSwitchRow(
                    title = "시크릿 모드",
                    subtitle = "활성화 시 읽기 기록과 검색 기록을 DB에 남기지 않습니다.",
                    checked = uiState.privacySettings.incognitoMode,
                    onCheckedChange = { viewModel.onIntent(SettingsIntent.ToggleIncognito(it)) },
                )
                SettingsSwitchRow(
                    title = "생체 인증 앱 잠금 (지문·안면)",
                    subtitle = "앱 실행 또는 복귀 시 생체 인증으로 잠금을 해제합니다.",
                    checked = uiState.privacySettings.biometricLockEnabled,
                    onCheckedChange = { viewModel.onIntent(SettingsIntent.ToggleBiometricLock(it)) },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(
                        onClick = {
                            haptics.click()
                            showPinDialog = true
                        },
                        shape = ExpressiveShapeTokens.Pill,
                        elevation = ShadowlessDefaults.buttonElevation(),
                    ) {
                        Text(if (uiState.privacySettings.hasPinConfigured) "PIN 변경" else "PIN 설정")
                    }
                    if (uiState.privacySettings.hasPinConfigured) {
                        OutlinedButton(
                            onClick = {
                                haptics.reject()
                                viewModel.onIntent(SettingsIntent.ClearPin)
                            },
                            shape = ExpressiveShapeTokens.Pill,
                        ) {
                            Text("PIN 해제", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            SettingsSectionCard(title = "데이터 백업 · 복원 및 외부 가져오기", icon = Icons.Rounded.Backup) {
                Text(
                    text = "JSON 백업/복원과 더불어 Mihon·Tachiyomi(.tachibk), Violet·EhViewer(.db/.json), 다운로드 폴더 및 CBZ/ZIP 만화를 가져올 수 있습니다.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { exportLauncher.launch("hentaichan_backup.json") },
                        shape = ExpressiveShapeTokens.Pill,
                        elevation = ShadowlessDefaults.buttonElevation(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("백업 내보내기")
                    }
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                        shape = ExpressiveShapeTokens.Pill,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("백업 복원")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(
                        onClick = {
                            haptics.click()
                            externalBookmarkLauncher.launch(arrayOf("*/*"))
                        },
                        shape = ExpressiveShapeTokens.Pill,
                        elevation = ShadowlessDefaults.buttonElevation(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("다른 앱 북마크")
                    }
                    FilledTonalButton(
                        onClick = {
                            haptics.click()
                            externalFolderLauncher.launch(null)
                        },
                        shape = ExpressiveShapeTokens.Pill,
                        elevation = ShadowlessDefaults.buttonElevation(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("만화 폴더")
                    }
                }
                OutlinedButton(
                    onClick = {
                        haptics.click()
                        externalArchiveLauncher.launch(
                            arrayOf("application/zip", "application/vnd.comicbook+zip", "*/*"),
                        )
                    },
                    shape = ExpressiveShapeTokens.Pill,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("압축 파일(.cbz · .zip) 가져오기")
                }
            }

            SettingsSectionCard(title = "앱 업데이트", icon = Icons.Rounded.SystemUpdate) {
                val lastCheckedText = remember(uiState.updateSettings.lastCheckedAtMillis) {
                    val millis = uiState.updateSettings.lastCheckedAtMillis
                    if (millis <= 0L) {
                        "아직 확인하지 않음"
                    } else {
                        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(millis))
                    }
                }

                Text(
                    text = "현재 버전: v${uiState.currentVersionName} (${uiState.currentVersionCode})",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "마지막 확인: $lastCheckedText",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                uiState.updateStatusMessage?.let { status ->
                    Text(
                        text = status,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                SettingsSwitchRow(
                    title = "앱 실행 시 자동 업데이트 확인",
                    subtitle = "12시간 주기로 GitHub 릴리스의 새 버전을 확인하고 자동 설치를 안내합니다.",
                    checked = uiState.updateSettings.autoCheckEnabled,
                    onCheckedChange = { viewModel.onIntent(SettingsIntent.ToggleAutoUpdateCheck(it)) },
                )

                Button(
                    onClick = {
                        haptics.click()
                        viewModel.onIntent(SettingsIntent.CheckForUpdateNow)
                    },
                    enabled = !uiState.isCheckingUpdate,
                    shape = ExpressiveShapeTokens.Pill,
                    elevation = ShadowlessDefaults.buttonElevation(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (uiState.isCheckingUpdate) "확인 중..." else "지금 업데이트 확인")
                }
            }

            Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showPinDialog) {
        PinSetupDialog(
            onDismiss = { showPinDialog = false },
            onSave = { pin ->
                viewModel.onIntent(SettingsIntent.SavePin(pin))
                showPinDialog = false
            },
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit,
) {
    Card(
        shape = ExpressiveShapeTokens.OrganicSquircle,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        elevation = ShadowlessDefaults.cardElevation(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(34.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    playSwitchHaptic: Boolean = true,
) {
    val haptics = LocalAppHaptics.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = { next ->
                if (playSwitchHaptic) haptics.toggle(next)
                onCheckedChange(next)
            },
        )
    }
}

@Composable
private fun PinSetupDialog(
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    val haptics = LocalAppHaptics.current
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        tonalElevation = 0.dp,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = { Text("앱 잠금 PIN 설정") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = pin,
                    onValueChange = {
                        pin = it.filter(Char::isDigit).take(8)
                        errorText = null
                    },
                    label = { Text("PIN 입력 (4~8자리 숫자)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = {
                        confirmPin = it.filter(Char::isDigit).take(8)
                        errorText = null
                    },
                    label = { Text("PIN 확인") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                )
                errorText?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    when {
                        pin.length < 4 -> {
                            haptics.reject()
                            errorText = "PIN은 최소 4자리 이상이어야 합니다."
                        }
                        pin != confirmPin -> {
                            haptics.reject()
                            errorText = "PIN이 일치하지 않습니다."
                        }
                        else -> {
                            haptics.confirm()
                            onSave(pin)
                        }
                    }
                },
            ) {
                Text("저장")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("취소")
            }
        },
    )
}
