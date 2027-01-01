package com.hentaichan.app.presentation.settings

import androidx.compose.ui.ExperimentalComposeUiApi
import com.hentaichan.app.di.appViewModel
import com.hentaichan.app.platform.LocalPlatformFilePicker
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.FilterAltOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hentaichan.app.domain.model.AppThemeMode
import com.hentaichan.app.domain.model.DohProvider
import com.hentaichan.app.domain.model.ImageScaleMode
import com.hentaichan.app.domain.model.MasterFilterPreset
import com.hentaichan.app.domain.model.ProxyMode
import com.hentaichan.app.domain.model.ReadMode
import com.hentaichan.app.domain.model.ReaderColorFilter
import com.hentaichan.app.domain.model.ReaderOrientationLock
import com.hentaichan.app.domain.model.ViewerBackground
import com.hentaichan.app.domain.translation.CodexGatewaySource
import com.hentaichan.app.domain.translation.CodexLoginState
import com.hentaichan.app.domain.translation.CodexWireApi
import com.hentaichan.app.domain.translation.EmbeddedGatewayState
import com.hentaichan.app.domain.translation.HardwareAccelerationMode
import com.hentaichan.app.domain.translation.LocalModelProfile
import com.hentaichan.app.domain.translation.ModelInstallStatus
import com.hentaichan.app.domain.translation.OverlayFontStyle
import com.hentaichan.app.domain.translation.TranslationBackendMode
import com.hentaichan.app.domain.translation.TranslationTone
import com.hentaichan.app.presentation.common.CodexModelDropdown
import com.hentaichan.app.presentation.common.ExpressiveConnectedToggleGroup
import com.hentaichan.app.presentation.common.LocalAppHaptics
import com.hentaichan.app.presentation.common.ShadowlessDefaults
import com.hentaichan.app.presentation.common.ShadowlessSnackbar
import com.hentaichan.app.presentation.common.desktopDragScroll
import com.hentaichan.app.presentation.common.formatByteSize
import com.hentaichan.app.presentation.common.shortKoreanLabel
import com.hentaichan.app.presentation.theme.ExpressiveShapeTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private const val SETTINGS_SLIDE_DURATION_MS = 280

private enum class SettingsCategory(
    val title: String,
    val icon: ImageVector,
) {
    TRANSLATION("만화 번역", Icons.Rounded.AutoAwesome),
    VIEWER_AND_FILTER("뷰어 및 필터", Icons.AutoMirrored.Rounded.MenuBook),
    NETWORK("네트워크 및 우회", Icons.Rounded.Dns),
    PRIVACY("프라이버시 및 보안", Icons.Rounded.Shield),
    DATA_AND_APP("데이터 및 앱 정보", Icons.Rounded.Backup),
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = appViewModel { c, _ -> c.createSettingsViewModel() },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val haptics = LocalAppHaptics.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showPinDialog by remember { mutableStateOf(false) }
    var pendingExportPassword by remember { mutableStateOf<String?>(null) }
    var showBackupExportDialog by remember { mutableStateOf(false) }
    var pendingImportPassword by remember { mutableStateOf<String?>(null) }
    var showBackupImportDialog by remember { mutableStateOf(false) }
    var selectedCategoryName by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedCategory = selectedCategoryName?.let { name ->
        SettingsCategory.entries.firstOrNull { it.name == name }
    }

    BackHandler(enabled = selectedCategory != null) {
        haptics.tick()
        selectedCategoryName = null
    }

    val filePicker = LocalPlatformFilePicker.current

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
            AnimatedContent(
                targetState = selectedCategory,
                transitionSpec = {
                    val enteringSubScreen = targetState != null
                    val spec = tween<androidx.compose.ui.unit.IntOffset>(
                        durationMillis = SETTINGS_SLIDE_DURATION_MS,
                        easing = FastOutSlowInEasing,
                    )
                    val fadeSpec = tween<Float>(
                        durationMillis = SETTINGS_SLIDE_DURATION_MS,
                        easing = FastOutSlowInEasing,
                    )
                    if (enteringSubScreen) {
                        val enter = slideInHorizontally(animationSpec = spec) { fullWidth -> fullWidth } +
                            fadeIn(animationSpec = fadeSpec, initialAlpha = 0.92f)
                        val exit = slideOutHorizontally(animationSpec = spec) { fullWidth -> -fullWidth / 4 } +
                            fadeOut(animationSpec = fadeSpec, targetAlpha = 0.85f)
                        (enter togetherWith exit).apply { targetContentZIndex = 1f }
                    } else {
                        val enter = slideInHorizontally(animationSpec = spec) { fullWidth -> -fullWidth / 4 } +
                            fadeIn(animationSpec = fadeSpec, initialAlpha = 0.85f)
                        val exit = slideOutHorizontally(animationSpec = spec) { fullWidth -> fullWidth }
                        (enter togetherWith exit).apply { targetContentZIndex = 0f }
                    }
                },
                label = "settingsCategoryTransition",
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxSize()
                    .clipToBounds(),
            ) { activeCategory ->
                if (activeCategory == null) {
                    SettingsCategoryHub(
                        uiState = uiState,
                        onSelectCategory = { category ->
                            haptics.click()
                            selectedCategoryName = category.name
                        },
                    )
                } else {
                    val detailScrollState = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surface)
                            .desktopDragScroll(detailScrollState)
                            .verticalScroll(detailScrollState)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            IconButton(
                                onClick = {
                                    haptics.tick()
                                    selectedCategoryName = null
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "설정 목록으로 돌아가기",
                                )
                            }
                            Text(
                                text = activeCategory.title,
                                style = MaterialTheme.typography.headlineSmall,
                            )
                        }

                        when (activeCategory) {
                            SettingsCategory.TRANSLATION -> {
                                TranslationCategoryContent(
                                    uiState = uiState,
                                    onIntent = viewModel::onIntent,
                                    onImportCodexAuthJson = {
                                        filePicker.pickFileToRead(listOf("application/json", "*/*"), listOf("json")) { ref ->
                                            if (ref != null) viewModel.onIntent(SettingsIntent.ImportCodexAuthJsonUri(ref))
                                        }
                                    },
                                    onImportCustomModel = {
                                        filePicker.pickFileToRead(listOf("*/*"), listOf("litertlm", "task", "gguf")) { ref ->
                                            if (ref != null) viewModel.onIntent(SettingsIntent.ImportCustomModelUri(ref))
                                        }
                                    },
                                )
                            }
                            SettingsCategory.VIEWER_AND_FILTER -> {
                                ViewerAndFilterCategoryContent(
                                    uiState = uiState,
                                    onIntent = viewModel::onIntent,
                                )
                            }
                            SettingsCategory.NETWORK -> {
                                NetworkCategoryContent(
                                    uiState = uiState,
                                    onIntent = viewModel::onIntent,
                                )
                            }
                            SettingsCategory.PRIVACY -> {
                                PrivacyCategoryContent(
                                    uiState = uiState,
                                    onIntent = viewModel::onIntent,
                                    onOpenPinDialog = { showPinDialog = true },
                                )
                            }
                            SettingsCategory.DATA_AND_APP -> {
                                DataAndAppCategoryContent(
                                    uiState = uiState,
                                    onIntent = viewModel::onIntent,
                                    onExportBackup = { showBackupExportDialog = true },
                                    onImportBackup = { showBackupImportDialog = true },
                                    onImportExternalBookmarks = {
                                        filePicker.pickFileToRead(listOf("*/*"), listOf("json", "db", "sqlite", "sqlite3", "txt")) { ref ->
                                            if (ref != null) viewModel.onIntent(SettingsIntent.ImportExternalBookmarksUri(ref))
                                        }
                                    },
                                    onImportExternalFolder = {
                                        filePicker.pickDirectory { ref ->
                                            if (ref != null) viewModel.onIntent(SettingsIntent.ImportExternalFolderUri(ref))
                                        }
                                    },
                                    onImportExternalArchives = {
                                        filePicker.pickMultipleFilesToRead(
                                            listOf("application/zip", "application/vnd.comicbook+zip", "*/*"),
                                            listOf("cbz", "zip"),
                                        ) { refs ->
                                            if (refs.isNotEmpty()) viewModel.onIntent(SettingsIntent.ImportExternalArchivesUris(refs))
                                        }
                                    },
                                )
                            }
                        }

                        Spacer(Modifier.height(24.dp))
                    }
                }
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

    if (showBackupExportDialog) {
        BackupPasswordDialog(
            title = "백업 내보내기",
            description = "비밀번호를 입력하면 AES-256으로 암호화해 저장합니다. 비워두면 일반 JSON으로 저장됩니다.",
            confirmLabel = "파일 선택",
            onDismiss = { showBackupExportDialog = false },
            onConfirm = { password ->
                showBackupExportDialog = false
                pendingExportPassword = password.takeIf { it.isNotBlank() }
                val fileName = if (password.isNotBlank()) "hentaichan_backup_enc.json" else "hentaichan_backup.json"
                val pwd = pendingExportPassword
                pendingExportPassword = null
                filePicker.pickFileToWrite(
                    suggestedName = fileName,
                    mimeType = "application/json",
                    extension = "json",
                ) { ref ->
                    if (ref != null) viewModel.onIntent(SettingsIntent.ExportBackupToUri(ref, pwd))
                }
            },
        )
    }

    if (showBackupImportDialog) {
        BackupPasswordDialog(
            title = "백업 복원 (병합)",
            description = "암호화된 백업이라면 비밀번호를 입력하세요. 일반 JSON 백업은 비워두고 바로 복원할 수 있습니다.",
            confirmLabel = "파일 선택",
            onDismiss = { showBackupImportDialog = false },
            onConfirm = { password ->
                showBackupImportDialog = false
                pendingImportPassword = password.takeIf { it.isNotBlank() }
                val pwd = pendingImportPassword
                pendingImportPassword = null
                filePicker.pickFileToRead(listOf("application/json", "*/*"), listOf("json", "txt")) { ref ->
                    if (ref != null) viewModel.onIntent(SettingsIntent.ImportBackupFromUri(ref, pwd))
                }
            },
        )
    }
}

@Composable
private fun SettingsCategoryHub(
    uiState: SettingsUiState,
    onSelectCategory: (SettingsCategory) -> Unit,
) {
    val translationSummary = remember(uiState.translationSettings) {
        val ts = uiState.translationSettings
        if (ts.backendMode == TranslationBackendMode.CODEX_GATEWAY) {
            val provider = ts.codexGatewaySource.shortLabel
            val model = ts.activeVisionModel.substringAfterLast('/')
            "$provider · $model"
        } else {
            "로컬 온디바이스 · ${ts.selectedProfile.displayName}"
        }
    }

    val viewerSummary = remember(uiState.readerSettings, uiState.hapticsEnabled, uiState.enabledMasterFilters) {
        val parts = mutableListOf(uiState.readerSettings.defaultReadMode.shortKoreanLabel())
        if (uiState.hapticsEnabled) parts.add("햅틱 켜짐")
        if (uiState.enabledMasterFilters.isNotEmpty()) {
            parts.add("필터 ${uiState.enabledMasterFilters.size}개 차단")
        } else {
            parts.add("필터 해제")
        }
        parts.joinToString(" · ")
    }

    val networkSummary = remember(uiState.bypassConfig) {
        val doh = when (uiState.bypassConfig.dohProvider) {
            DohProvider.CLOUDFLARE -> "Cloudflare DoH"
            DohProvider.GOOGLE -> "Google DoH"
            DohProvider.SYSTEM -> "시스템 DNS"
        }
        val sni = if (uiState.bypassConfig.sniFragmentationEnabled) "SNI 분할 켜짐" else "SNI 분할 꺼짐"
        val proxy = if (uiState.bypassConfig.proxyMode != ProxyMode.NONE) {
            " · ${uiState.bypassConfig.proxyMode.name}"
        } else {
            ""
        }
        "$doh · $sni$proxy"
    }

    val env = com.hentaichan.app.di.LocalAppContainer.current.environment
    val privacySummary = remember(uiState.privacySettings, env.isDesktop) {
        val p = uiState.privacySettings
        if (env.isDesktop) {
            if (p.hasPinConfigured) "PIN 앱 잠금 사용" else "PIN 앱 잠금 미설정"
        } else {
            val parts = mutableListOf<String>()
            parts.add(if (p.flagSecureEnabled) "화면 가리기 켜짐" else "화면 가리기 꺼짐")
            if (p.incognitoMode) parts.add("시크릿 모드")
            if (p.hasPinConfigured || p.biometricLockEnabled) parts.add("앱 잠금 사용")
            parts.joinToString(" · ")
        }
    }

    val dataSummary = remember(uiState.tagDictionaryCount, uiState.currentVersionName) {
        "백업 및 가져오기 · 태그 %,d건 · v%s".format(uiState.tagDictionaryCount, uiState.currentVersionName)
    }

    val hubScrollState = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .desktopDragScroll(hubScrollState)
            .verticalScroll(hubScrollState)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("설정", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(2.dp))

        SettingsCategoryRowCard(
            category = SettingsCategory.TRANSLATION,
            summary = translationSummary,
            onClick = { onSelectCategory(SettingsCategory.TRANSLATION) },
        )
        SettingsCategoryRowCard(
            category = SettingsCategory.VIEWER_AND_FILTER,
            summary = viewerSummary,
            onClick = { onSelectCategory(SettingsCategory.VIEWER_AND_FILTER) },
        )
        SettingsCategoryRowCard(
            category = SettingsCategory.NETWORK,
            summary = networkSummary,
            onClick = { onSelectCategory(SettingsCategory.NETWORK) },
        )
        SettingsCategoryRowCard(
            category = SettingsCategory.PRIVACY,
            summary = privacySummary,
            onClick = { onSelectCategory(SettingsCategory.PRIVACY) },
        )
        SettingsCategoryRowCard(
            category = SettingsCategory.DATA_AND_APP,
            summary = dataSummary,
            onClick = { onSelectCategory(SettingsCategory.DATA_AND_APP) },
        )

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SettingsCategoryRowCard(
    category: SettingsCategory,
    summary: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = ExpressiveShapeTokens.OrganicSquircle,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(ExpressiveShapeTokens.OrganicSquircle)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(42.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = category.icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = category.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TranslationCategoryContent(
    uiState: SettingsUiState,
    onIntent: (SettingsIntent) -> Unit,
    onImportCodexAuthJson: () -> Unit,
    onImportCustomModel: () -> Unit,
) {
    val haptics = LocalAppHaptics.current
    val isVisionApiMode = uiState.translationSettings.backendMode == TranslationBackendMode.CODEX_GATEWAY
    val gatewaySource = uiState.translationSettings.codexGatewaySource

    SettingsSectionCard(title = "번역 엔진 및 모델 프로바이더", icon = Icons.Rounded.AutoAwesome) {
        Text("번역 방식", style = MaterialTheme.typography.labelLarge)
        ExpressiveConnectedToggleGroup(
            options = TranslationBackendMode.entries,
            selected = uiState.translationSettings.backendMode,
            labelProvider = { it.shortLabel },
            onSelect = { onIntent(SettingsIntent.SelectTranslationBackendMode(it)) },
        )

        if (isVisionApiMode) {
            Text(
                text = "말풍선만 탐지(11MB)해 번호 매긴 크롭 시트로 비전 모델에 전송합니다. OCR과 로컬 LLM 없이 빠르고 저발열이며 원본 그림은 보내지 않습니다.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text("모델 프로바이더", style = MaterialTheme.typography.labelLarge)
            ExpressiveConnectedToggleGroup(
                options = CodexGatewaySource.entries,
                selected = gatewaySource,
                labelProvider = { it.shortLabel },
                onSelect = { onIntent(SettingsIntent.SelectCodexGatewaySource(it)) },
            )

            var codexUrl by remember(uiState.translationSettings.codexGatewayUrl) {
                mutableStateOf(uiState.translationSettings.codexGatewayUrl)
            }
            var codexApiKey by remember(uiState.translationSettings.codexApiKey) {
                mutableStateOf(uiState.translationSettings.codexApiKey)
            }
            var openRouterApiKey by remember(uiState.translationSettings.openRouterApiKey) {
                mutableStateOf(uiState.translationSettings.openRouterApiKey)
            }
            var codexWireApi by remember(uiState.translationSettings.codexWireApi) {
                mutableStateOf(uiState.translationSettings.codexWireApi)
            }

            when (gatewaySource) {
                CodexGatewaySource.EMBEDDED -> {
                    val gwState = uiState.embeddedGatewayState
                    Surface(
                        shape = ExpressiveShapeTokens.OrganicSquircle,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = when (gwState) {
                                            is EmbeddedGatewayState.Running -> "내장 게이트웨이 실행 중"
                                            is EmbeddedGatewayState.Failed -> "내장 게이트웨이 오류"
                                            EmbeddedGatewayState.Stopped -> "내장 게이트웨이 대기 중"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (gwState is EmbeddedGatewayState.Running) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                    Text(
                                        text = when (gwState) {
                                            is EmbeddedGatewayState.Running ->
                                                "${gwState.baseUrl} · Codex v${uiState.codexClientVersion}"
                                            is EmbeddedGatewayState.Failed -> gwState.message
                                            EmbeddedGatewayState.Stopped ->
                                                "앱 내부 127.0.0.1 루프백 · Codex v${uiState.codexClientVersion}"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        haptics.tick()
                                        onIntent(SettingsIntent.ToggleEmbeddedGatewayServer)
                                    },
                                ) {
                                    Text(if (gwState is EmbeddedGatewayState.Running) "중지" else "시작")
                                }
                            }

                            if (uiState.translationSettings.codexOAuthSignedIn) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Surface(
                                        shape = ExpressiveShapeTokens.Pill,
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                    ) {
                                        Text(
                                            text = uiState.translationSettings.codexOAuthEmail.ifBlank { "OpenAI Codex 인증됨" },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            haptics.reject()
                                            onIntent(SettingsIntent.SignOutCodexOAuth)
                                        },
                                    ) {
                                        Text("로그아웃", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            } else {
                                when (val loginState = uiState.codexLoginState) {
                                    CodexLoginState.WaitingForBrowser, CodexLoginState.ExchangingToken -> {
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(
                                                text = if (loginState == CodexLoginState.WaitingForBrowser) {
                                                    "브라우저에서 OpenAI 로그인 완료를 기다리는 중 (localhost:1455)..."
                                                } else {
                                                    "Codex 인증 토큰 발급 중..."
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                            OutlinedButton(
                                                onClick = {
                                                    haptics.tick()
                                                    onIntent(SettingsIntent.CancelCodexOAuthLogin)
                                                },
                                                shape = ExpressiveShapeTokens.Pill,
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Text("로그인 취소")
                                            }
                                        }
                                    }
                                    else -> {
                                        if (loginState is CodexLoginState.Error) {
                                            Text(
                                                text = loginState.message,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error,
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = {
                                                    haptics.confirm()
                                                    onIntent(SettingsIntent.StartCodexOAuthLogin)
                                                },
                                                shape = ExpressiveShapeTokens.Pill,
                                                elevation = ShadowlessDefaults.buttonElevation(),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Text("OpenAI 로그인")
                                            }
                                            FilledTonalButton(
                                                onClick = {
                                                    haptics.click()
                                                    onImportCodexAuthJson()
                                                },
                                                shape = ExpressiveShapeTokens.Pill,
                                                elevation = ShadowlessDefaults.buttonElevation(),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Text("auth.json")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                CodexGatewaySource.OPENROUTER -> {
                    OutlinedTextField(
                        value = openRouterApiKey,
                        onValueChange = { openRouterApiKey = it },
                        label = { Text("OpenRouter API 키") },
                        placeholder = { Text("sk-or-v1-...") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = "API 키를 저장하면 OpenRouter에서 이미지 입력을 지원하는 비전 모델 목록만 자동으로 불러옵니다.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                CodexGatewaySource.EXTERNAL -> {
                    OutlinedTextField(
                        value = codexUrl,
                        onValueChange = { codexUrl = it },
                        label = { Text("외부 게이트웨이 주소") },
                        placeholder = { Text("http://192.168.0.10:8317/v1") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = codexApiKey,
                        onValueChange = { codexApiKey = it },
                        label = { Text("API 키 / 토큰 (선택)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            val canSelectModel = when (gatewaySource) {
                CodexGatewaySource.EMBEDDED -> uiState.translationSettings.codexOAuthSignedIn
                CodexGatewaySource.OPENROUTER -> uiState.translationSettings.openRouterApiKey.isNotBlank()
                CodexGatewaySource.EXTERNAL ->
                    codexUrl.trim().startsWith("http://") || codexUrl.trim().startsWith("https://")
            }
            CodexModelDropdown(
                selectedModelId = uiState.translationSettings.activeVisionModel,
                models = uiState.codexAvailableModels,
                isEnabled = canSelectModel,
                isLoading = uiState.isLoadingCodexModels,
                placeholderText = when (gatewaySource) {
                    CodexGatewaySource.EMBEDDED -> "OpenAI 로그인 후 모델 목록이 표시됩니다"
                    CodexGatewaySource.OPENROUTER -> "OpenRouter API 키 저장 후 모델 목록이 표시됩니다"
                    CodexGatewaySource.EXTERNAL -> "게이트웨이 저장 후 모델 목록을 불러옵니다"
                },
                errorMessage = uiState.codexModelsError,
                onSelectModel = { selectedId ->
                    onIntent(SettingsIntent.SelectCodexModel(selectedId))
                },
                onRefreshModels = {
                    when (gatewaySource) {
                        CodexGatewaySource.EMBEDDED -> onIntent(SettingsIntent.RefreshCodexModels())
                        CodexGatewaySource.OPENROUTER -> onIntent(
                            SettingsIntent.RefreshCodexModels(apiKeyOverride = openRouterApiKey),
                        )
                        CodexGatewaySource.EXTERNAL -> onIntent(
                            SettingsIntent.RefreshCodexModels(
                                gatewayUrlOverride = codexUrl,
                                apiKeyOverride = codexApiKey,
                            ),
                        )
                    }
                },
            )

            if (gatewaySource == CodexGatewaySource.EXTERNAL) {
                Text("게이트웨이 프로토콜", style = MaterialTheme.typography.labelLarge)
                ExpressiveConnectedToggleGroup(
                    options = CodexWireApi.entries,
                    selected = codexWireApi,
                    labelProvider = { it.shortLabel },
                    onSelect = { codexWireApi = it },
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (gatewaySource == CodexGatewaySource.OPENROUTER) {
                    FilledTonalButton(
                        onClick = {
                            haptics.confirm()
                            onIntent(SettingsIntent.SaveOpenRouterApiKey(openRouterApiKey))
                        },
                        shape = ExpressiveShapeTokens.Pill,
                        elevation = ShadowlessDefaults.buttonElevation(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("API 키 저장")
                    }
                } else if (gatewaySource == CodexGatewaySource.EXTERNAL) {
                    FilledTonalButton(
                        onClick = {
                            haptics.confirm()
                            onIntent(
                                SettingsIntent.SaveCodexGatewayConfig(
                                    gatewayUrl = codexUrl,
                                    apiKey = codexApiKey,
                                    model = uiState.translationSettings.codexModel,
                                    wireApi = codexWireApi,
                                ),
                            )
                        },
                        shape = ExpressiveShapeTokens.Pill,
                        elevation = ShadowlessDefaults.buttonElevation(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("게이트웨이 저장")
                    }
                }

                val testEnabled = !uiState.isTestingCodexGateway && when (gatewaySource) {
                    CodexGatewaySource.EMBEDDED -> uiState.translationSettings.codexOAuthSignedIn
                    CodexGatewaySource.OPENROUTER -> openRouterApiKey.isNotBlank()
                    CodexGatewaySource.EXTERNAL -> codexUrl.isNotBlank()
                }
                OutlinedButton(
                    onClick = {
                        haptics.click()
                        onIntent(
                            SettingsIntent.TestCodexGatewayConnection(
                                gatewaySource = gatewaySource,
                                gatewayUrl = codexUrl,
                                apiKey = if (gatewaySource == CodexGatewaySource.OPENROUTER) {
                                    openRouterApiKey
                                } else {
                                    codexApiKey
                                },
                                model = uiState.translationSettings.activeVisionModel,
                                wireApi = if (gatewaySource == CodexGatewaySource.OPENROUTER) {
                                    CodexWireApi.CHAT_COMPLETIONS
                                } else {
                                    codexWireApi
                                },
                            ),
                        )
                    },
                    enabled = testEnabled,
                    shape = ExpressiveShapeTokens.Pill,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(if (uiState.isTestingCodexGateway) "테스트 중..." else "연결 테스트")
                }
            }

            uiState.codexTestMessage?.let { testMsg ->
                Text(
                    text = testMsg,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (testMsg.startsWith("연결 성공")) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                )
            }
        } else {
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
                onSelect = { onIntent(SettingsIntent.SelectTranslationProfile(it)) },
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
                onSelect = { onIntent(SettingsIntent.SelectTranslationAcceleration(it)) },
            )
        }
    }

    SettingsSectionCard(title = "탐지기 설치 및 번역 동작", icon = Icons.Rounded.Tune) {
        when (val status = uiState.translationInstallStatus) {
            is ModelInstallStatus.Ready -> {
                val modelLabel = when {
                    isVisionApiMode -> "${gatewaySource.shortLabel} 준비 완료 · ${uiState.translationSettings.activeVisionModel}"
                    status.profile == LocalModelProfile.CUSTOM_LOCAL && status.customModelName.isNotBlank() ->
                        "${status.customModelName} (${formatByteSize(status.installedBytes)})"
                    else -> "${status.profile.displayName} 준비 완료 · ${formatByteSize(status.installedBytes)}"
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
                val msg = when {
                    isVisionApiMode && status.missingBytes == 0L && status.missingGatewayConfig -> when (gatewaySource) {
                        CodexGatewaySource.EMBEDDED ->
                            "말풍선 탐지 준비 완료 — 위에서 OpenAI 로그인 또는 auth.json을 등록해 주세요."
                        CodexGatewaySource.OPENROUTER ->
                            "말풍선 탐지 준비 완료 — 위에서 OpenRouter API 키를 저장해 주세요."
                        CodexGatewaySource.EXTERNAL ->
                            "말풍선 탐지 준비 완료 — 위에서 외부 게이트웨이 주소를 입력하고 저장해 주세요."
                    }
                    isVisionApiMode && status.missingBytes > 0L ->
                        "말풍선 탐지기 미설치 · 필요 용량 ${formatByteSize(status.missingBytes)} (OCR·LLM 불필요)"
                    status.missingCustomModel && status.missingBytes == 0L ->
                        "탐지·OCR 준비 완료 — 아래에서 .litertlm 또는 .gguf 파일을 선택해 주세요."
                    else -> "미설치 · 다운로드 필요 용량 ${formatByteSize(status.missingBytes)}"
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
            val needsDownload = when (val status = uiState.translationInstallStatus) {
                is ModelInstallStatus.NotInstalled -> status.missingBytes > 0L
                is ModelInstallStatus.Error -> true
                else -> false
            }
            if (uiState.translationInstallStatus is ModelInstallStatus.Downloading) {
                OutlinedButton(
                    onClick = {
                        haptics.tick()
                        onIntent(SettingsIntent.CancelTranslationModelDownload)
                    },
                    shape = ExpressiveShapeTokens.Pill,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("다운로드 취소")
                }
            } else if (needsDownload) {
                Button(
                    onClick = {
                        haptics.confirm()
                        onIntent(SettingsIntent.StartTranslationModelDownload)
                    },
                    shape = ExpressiveShapeTokens.Pill,
                    elevation = ShadowlessDefaults.buttonElevation(),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(if (isVisionApiMode) "말풍선 탐지기 설치 (11MB)" else "모델 다운로드")
                }
            }
            if (!isVisionApiMode && uiState.translationSettings.selectedProfile == LocalModelProfile.CUSTOM_LOCAL) {
                FilledTonalButton(
                    onClick = {
                        haptics.click()
                        onImportCustomModel()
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
                        onIntent(SettingsIntent.DeleteTranslationModels)
                    },
                    shape = ExpressiveShapeTokens.Pill,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("설치 모델 삭제", color = MaterialTheme.colorScheme.error)
                }
            }
        }

        SettingsSwitchRow(
            title = "다음 1~2페이지 백그라운드 선번역",
            subtitle = "현재 페이지를 읽는 동안 다음 페이지를 미리 번역해 대기 시간을 줄입니다.",
            checked = uiState.translationSettings.autoPrefetchNextPages,
            onCheckedChange = { onIntent(SettingsIntent.ToggleTranslationPrefetch(it)) },
        )

        if (!isVisionApiMode) {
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
                        onIntent(SettingsIntent.SetTranslationThreads(next))
                    },
                )
            }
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
                    onIntent(SettingsIntent.SetTranslationConfidence(rounded))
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
                    onIntent(SettingsIntent.ClearTranslationCache)
                },
                enabled = uiState.translationCachedPages > 0,
            ) {
                Text("캐시 비우기")
            }
        }
    }

    SettingsSectionCard(title = "번역 스타일 및 오버레이 식자", icon = Icons.Rounded.Translate) {
        Text("번역 톤 프리셋", style = MaterialTheme.typography.labelLarge)
        ExpressiveConnectedToggleGroup(
            options = TranslationTone.entries,
            selected = uiState.translationSettings.translationTone,
            labelProvider = { it.label },
            onSelect = { onIntent(SettingsIntent.SelectTranslationTone(it)) },
        )

        var customPrompt by remember(uiState.translationSettings.customPromptSuffix) {
            mutableStateOf(uiState.translationSettings.customPromptSuffix)
        }
        OutlinedTextField(
            value = customPrompt,
            onValueChange = { customPrompt = it.take(400) },
            label = { Text("커스텀 번역 지침 (선택)") },
            placeholder = { Text("예: 효과음도 한국어로 의역, 말투 유지") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth(),
        )
        FilledTonalButton(
            onClick = {
                haptics.confirm()
                onIntent(SettingsIntent.SaveCustomPromptSuffix(customPrompt))
            },
            shape = ExpressiveShapeTokens.Pill,
            elevation = ShadowlessDefaults.buttonElevation(),
        ) {
            Text("번역 지침 저장")
        }

        SettingsSwitchRow(
            title = "비한국어 작품 자동 번역 시작",
            subtitle = "한국어 태그가 없는 작품을 열 때 번역 오버레이를 자동으로 켭니다.",
            checked = uiState.translationSettings.autoTranslateNonKorean,
            onCheckedChange = { onIntent(SettingsIntent.ToggleAutoTranslateNonKorean(it)) },
        )

        Text("식자 폰트 스타일", style = MaterialTheme.typography.labelLarge)
        ExpressiveConnectedToggleGroup(
            options = OverlayFontStyle.entries,
            selected = uiState.translationSettings.overlayFontStyle,
            labelProvider = { it.label },
            onSelect = { onIntent(SettingsIntent.SelectOverlayFontStyle(it)) },
        )

        Column {
            Text(
                text = "글자 크기 배율: ${String.format(Locale.US, "%.2fx", uiState.translationSettings.overlayFontScale)}",
                style = MaterialTheme.typography.labelMedium,
            )
            Slider(
                value = uiState.translationSettings.overlayFontScale,
                onValueChange = { onIntent(SettingsIntent.SetOverlayFontScale(it)) },
                valueRange = 0.75f..1.45f,
            )
        }

        Column {
            Text(
                text = "글자 외곽선 두께: ${String.format(Locale.US, "%.1f dp", uiState.translationSettings.overlayStrokeWidth)}",
                style = MaterialTheme.typography.labelMedium,
            )
            Slider(
                value = uiState.translationSettings.overlayStrokeWidth,
                onValueChange = { onIntent(SettingsIntent.SetOverlayStrokeWidth(it)) },
                valueRange = 0f..2.5f,
            )
        }

        Column {
            Text(
                text = "말풍선 배경 불투명도: ${(uiState.translationSettings.overlayOpacity * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelMedium,
            )
            Slider(
                value = uiState.translationSettings.overlayOpacity,
                onValueChange = { onIntent(SettingsIntent.SetOverlayOpacity(it)) },
                valueRange = 0.70f..1.0f,
            )
        }

        SettingsSwitchRow(
            title = "타원형 소프트 마스크 사용",
            subtitle = "말풍선 테두리를 보존하도록 둥근 타원 형태로 배경을 채웁니다.",
            checked = uiState.translationSettings.overlayEllipticalMask,
            onCheckedChange = { onIntent(SettingsIntent.ToggleOverlayEllipticalMask(it)) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ViewerAndFilterCategoryContent(
    uiState: SettingsUiState,
    onIntent: (SettingsIntent) -> Unit,
) {
    val haptics = LocalAppHaptics.current
    val env = com.hentaichan.app.di.LocalAppContainer.current.environment

    SettingsSectionCard(title = "테마 및 외관", icon = Icons.Rounded.Palette) {
        Text("앱 테마", style = MaterialTheme.typography.labelLarge)
        ExpressiveConnectedToggleGroup(
            options = AppThemeMode.entries,
            selected = uiState.readerSettings.appThemeMode,
            labelProvider = { it.label },
            onSelect = { onIntent(SettingsIntent.SelectAppThemeMode(it)) },
        )
        if (env.supportsDynamicColor) {
            SettingsSwitchRow(
                title = "다이나믹 컬러 (Material You)",
                subtitle = "기기의 배경화면 색상을 앱 테마에 반영합니다.",
                checked = uiState.readerSettings.dynamicColorEnabled,
                onCheckedChange = { onIntent(SettingsIntent.ToggleDynamicColor(it)) },
            )
        }
    }

    SettingsSectionCard(title = "뷰어 기본 설정", icon = Icons.AutoMirrored.Rounded.MenuBook) {
        Text("기본 읽기 모드", style = MaterialTheme.typography.labelLarge)
        ExpressiveConnectedToggleGroup(
            options = ReadMode.entries,
            selected = uiState.readerSettings.defaultReadMode,
            labelProvider = { it.shortKoreanLabel() },
            onSelect = { onIntent(SettingsIntent.SelectDefaultReadMode(it)) },
        )
        Text("뷰어 배경색", style = MaterialTheme.typography.labelLarge)
        ExpressiveConnectedToggleGroup(
            options = ViewerBackground.entries,
            selected = uiState.readerSettings.viewerBackground,
            labelProvider = { it.label },
            onSelect = { onIntent(SettingsIntent.SelectViewerBackground(it)) },
        )
        Text("색상 필터", style = MaterialTheme.typography.labelLarge)
        ExpressiveConnectedToggleGroup(
            options = ReaderColorFilter.entries,
            selected = uiState.readerSettings.colorFilter,
            labelProvider = { it.label },
            onSelect = { onIntent(SettingsIntent.SelectColorFilter(it)) },
        )
        Text("이미지 맞춤", style = MaterialTheme.typography.labelLarge)
        ExpressiveConnectedToggleGroup(
            options = ImageScaleMode.entries,
            selected = uiState.readerSettings.imageScaleMode,
            labelProvider = { it.label },
            onSelect = { onIntent(SettingsIntent.SelectImageScaleMode(it)) },
        )
        if (env.supportsOrientationLock) {
            Text("화면 회전 고정", style = MaterialTheme.typography.labelLarge)
            ExpressiveConnectedToggleGroup(
                options = ReaderOrientationLock.entries,
                selected = uiState.readerSettings.orientationLock,
                labelProvider = { it.label },
                onSelect = { onIntent(SettingsIntent.SelectOrientationLock(it)) },
            )
        }
        if (env.supportsVolumeKeyNav) {
            SettingsSwitchRow(
                title = "볼륨 키로 페이지 넘기기",
                subtitle = "뷰어에서 볼륨 상/하 버튼으로 이전·다음 페이지 이동",
                checked = uiState.readerSettings.volumeKeyNavigation,
                onCheckedChange = { onIntent(SettingsIntent.ToggleVolumeKeyNav(it)) },
            )
            SettingsSwitchRow(
                title = "볼륨 키 방향 반전",
                subtitle = "볼륨 상을 다음 페이지, 볼륨 하를 이전 페이지로 바꿉니다.",
                checked = uiState.readerSettings.invertVolumeKeys,
                onCheckedChange = { onIntent(SettingsIntent.ToggleInvertVolumeKeys(it)) },
            )
        }
        SettingsSwitchRow(
            title = "좌/우 탭 영역 반전",
            subtitle = "화면 좌·우 터치 이동 방향을 반대로 전환",
            checked = uiState.readerSettings.invertTapZones,
            onCheckedChange = { onIntent(SettingsIntent.ToggleInvertTapZones(it)) },
        )
        SettingsSwitchRow(
            title = "여백 자동 자르기",
            subtitle = "단색 상하좌우 여백을 자동으로 제거해 화면을 넓게 표시",
            checked = uiState.readerSettings.autoCropMargins,
            onCheckedChange = { onIntent(SettingsIntent.ToggleAutoCrop(it)) },
        )
        SettingsSwitchRow(
            title = "열람 중 화면 켜짐 유지",
            subtitle = "뷰어 화면에서 자동 절전을 방지",
            checked = uiState.readerSettings.keepScreenOn,
            onCheckedChange = { onIntent(SettingsIntent.ToggleKeepScreenOn(it)) },
        )
        SettingsSwitchRow(
            title = "폴더블 펼침 시 자동 양면 보기",
            subtitle = "가로 펼침 또는 북 모드에서 자동으로 2페이지를 모아봅니다. 뷰어에서 직접 모드를 고르면 회전해도 유지됩니다.",
            checked = uiState.readerSettings.autoDoublePageOnUnfold,
            onCheckedChange = { onIntent(SettingsIntent.ToggleAutoDoublePageOnUnfold(it)) },
        )
        SettingsSwitchRow(
            title = "양면 왼쪽→오른쪽 (LTR)",
            subtitle = "양면 보기에서 페이지를 왼쪽에서 오른쪽 순서로 배치합니다.",
            checked = uiState.readerSettings.doublePageLtr,
            onCheckedChange = { onIntent(SettingsIntent.ToggleDoublePageLtr(it)) },
        )
        SettingsSwitchRow(
            title = "양면 표지 오프셋 (+1)",
            subtitle = "표지를 단독으로 두지 않고 첫 페이지부터 2장씩 묶어 펼칩니다.",
            checked = uiState.readerSettings.doublePageShiftOffset,
            onCheckedChange = { onIntent(SettingsIntent.ToggleDoublePageShiftOffset(it)) },
        )
    }

    if (env.supportsHaptics) {
        SettingsSectionCard(title = "햅틱 피드백", icon = Icons.Rounded.Vibration) {
            SettingsSwitchRow(
                title = "고급 햅틱 피드백",
                subtitle = "슬라이더 눈금, 스위치 전환, 페이지 넘김, 길게 누르기 시 미세 진동을 제공합니다.",
                checked = uiState.hapticsEnabled,
                onCheckedChange = { enabled ->
                    if (enabled) haptics.previewToggleOn()
                    onIntent(SettingsIntent.ToggleHaptics(enabled))
                },
                playSwitchHaptic = false,
            )
        }
    }
    if (env.isDesktop) {
        val shortcutDispatcher = com.hentaichan.app.platform.LocalShortcutDispatcher.current
        SettingsSectionCard(title = "키보드 단축키", icon = Icons.Rounded.Tune) {
            Text(
                text = "전역 탐색, 뷰어 페이지 이동, 확대/축소, AI 번역 토글을 키보드로 바로 사용할 수 있습니다.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FilledTonalButton(
                onClick = { shortcutDispatcher.dispatch(com.hentaichan.app.platform.AppShortcutEvent.OpenShortcutHelp) },
                shape = ExpressiveShapeTokens.Pill,
                elevation = ShadowlessDefaults.buttonElevation(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("단축키 안내 보기 (F1 / ?)")
            }
        }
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
            onCheckedChange = { onIntent(SettingsIntent.SetAllMasterFilters(it)) },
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
                        onIntent(SettingsIntent.ToggleMasterFilter(preset))
                    },
                    label = { Text(preset.label) },
                    shape = ExpressiveShapeTokens.Pill,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NetworkCategoryContent(
    uiState: SettingsUiState,
    onIntent: (SettingsIntent) -> Unit,
) {
    val haptics = LocalAppHaptics.current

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
            onSelect = { onIntent(SettingsIntent.SelectDohProvider(it)) },
        )

        SettingsSwitchRow(
            title = "TLS SNI 패킷 분할 우회",
            subtitle = "ClientHello 핸드셰이크의 SNI를 분할 전송해 HTTPS 차단을 우회합니다.",
            checked = uiState.bypassConfig.sniFragmentationEnabled,
            onCheckedChange = { onIntent(SettingsIntent.ToggleSniFragmentation(it)) },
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
                        onIntent(SettingsIntent.SetSniFragmentSize(nextBytes))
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
            onSelect = { onIntent(SettingsIntent.SelectProxyMode(it)) },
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
                    onIntent(SettingsIntent.UpdateProxyEndpoint(proxyHost, port))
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
                    onIntent(SettingsIntent.SetMaxConcurrentImages(nextCount))
                },
            )
        }

        SettingsSwitchRow(
            title = "Wi-Fi 전용 오프라인 다운로드",
            subtitle = "모바일 데이터 사용량을 절약하기 위해 Wi-Fi 연결 시에만 다운로드합니다.",
            checked = uiState.readerSettings.downloadWifiOnly,
            onCheckedChange = { onIntent(SettingsIntent.ToggleDownloadWifiOnly(it)) },
        )
    }
}

@Composable
private fun PrivacyCategoryContent(
    uiState: SettingsUiState,
    onIntent: (SettingsIntent) -> Unit,
    onOpenPinDialog: () -> Unit,
) {
    val haptics = LocalAppHaptics.current
    val timeoutOptions = listOf(0, 30, 60, 300)

    val env = com.hentaichan.app.di.LocalAppContainer.current.environment
    SettingsSectionCard(title = "프라이버시 및 보안", icon = Icons.Rounded.Shield) {
        if (env.supportsFlagSecure) {
            SettingsSwitchRow(
                title = "최근 앱 화면 가리기 (FLAG_SECURE)",
                subtitle = "앱 전환기 미리보기 및 화면 캡처를 차단합니다.",
                checked = uiState.privacySettings.flagSecureEnabled,
                onCheckedChange = { onIntent(SettingsIntent.ToggleFlagSecure(it)) },
            )
        }
        if (!env.isDesktop) {
            SettingsSwitchRow(
                title = "시크릿 모드",
                subtitle = "활성화 시 읽기·검색 기록 및 이미지 디스크 캐시를 남기지 않습니다.",
                checked = uiState.privacySettings.incognitoMode,
                onCheckedChange = { onIntent(SettingsIntent.ToggleIncognito(it)) },
            )
        }
        if (env.supportsFlagSecure) {
            SettingsSwitchRow(
                title = "알림에서 작품 제목 숨기기",
                subtitle = "다운로드 및 번역 진행 알림의 제목을 일반 문구로 표시합니다.",
                checked = uiState.privacySettings.hideNotificationTitles,
                onCheckedChange = { onIntent(SettingsIntent.ToggleHideNotificationTitles(it)) },
            )
        }
        if (env.supportsAppDisguise) {
            SettingsSwitchRow(
                title = "앱 아이콘 · 이름 위장 (계산기)",
                subtitle = "홈 화면 런처의 앱 이름과 아이콘을 '계산기'로 표시합니다.",
                checked = uiState.privacySettings.disguiseAppIcon,
                onCheckedChange = { onIntent(SettingsIntent.ToggleDisguiseAppIcon(it)) },
            )
        }
        if (env.supportsBiometricLock) {
            SettingsSwitchRow(
                title = "생체 인증 앱 잠금 (지문·안면)",
                subtitle = "앱 실행 또는 복귀 시 생체 인증으로 잠금을 해제합니다.",
                checked = uiState.privacySettings.biometricLockEnabled,
                onCheckedChange = { onIntent(SettingsIntent.ToggleBiometricLock(it)) },
            )
        }
        if (uiState.privacySettings.isAppLockEnabled) {
            Text("잠금 유예 시간 (백그라운드 전환 후)", style = MaterialTheme.typography.labelLarge)
            ExpressiveConnectedToggleGroup(
                options = timeoutOptions,
                selected = timeoutOptions.minBy { kotlin.math.abs(it - uiState.privacySettings.lockTimeoutSeconds) },
                labelProvider = { sec ->
                    when (sec) {
                        0 -> "즉시"
                        30 -> "30초"
                        60 -> "1분"
                        else -> "5분"
                    }
                },
                onSelect = { onIntent(SettingsIntent.SetLockTimeoutSeconds(it)) },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilledTonalButton(
                onClick = {
                    haptics.click()
                    onOpenPinDialog()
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
                        onIntent(SettingsIntent.ClearPin)
                    },
                    shape = ExpressiveShapeTokens.Pill,
                ) {
                    Text("PIN 해제", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun DataAndAppCategoryContent(
    uiState: SettingsUiState,
    onIntent: (SettingsIntent) -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onImportExternalBookmarks: () -> Unit,
    onImportExternalFolder: () -> Unit,
    onImportExternalArchives: () -> Unit,
) {
    val haptics = LocalAppHaptics.current

    SettingsSectionCard(title = "데이터 백업 · 복원 및 외부 가져오기", icon = Icons.Rounded.Backup) {
        Text(
            text = "JSON 백업/복원과 더불어 Mihon·Tachiyomi(.tachibk), Violet·EhViewer(.db/.json), 다운로드 폴더 및 CBZ/ZIP 만화를 가져올 수 있습니다.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onExportBackup,
                shape = ExpressiveShapeTokens.Pill,
                elevation = ShadowlessDefaults.buttonElevation(),
                modifier = Modifier.weight(1f),
            ) {
                Text("백업 내보내기")
            }
            OutlinedButton(
                onClick = onImportBackup,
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
                    onImportExternalBookmarks()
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
                    onImportExternalFolder()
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
                onImportExternalArchives()
            },
            shape = ExpressiveShapeTokens.Pill,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("압축 파일(.cbz · .zip) 가져오기")
        }
    }

    SettingsSectionCard(title = "WebDAV 클라우드 동기화", icon = Icons.Rounded.CloudSync) {
        var davUrl by remember(uiState.webDavConfig.serverUrl) { mutableStateOf(uiState.webDavConfig.serverUrl) }
        var davUser by remember(uiState.webDavConfig.username) { mutableStateOf(uiState.webDavConfig.username) }
        var davPass by remember(uiState.webDavConfig.password) { mutableStateOf(uiState.webDavConfig.password) }
        var davFile by remember(uiState.webDavConfig.remoteFileName) { mutableStateOf(uiState.webDavConfig.remoteFileName) }
        var davAutoSync by remember(uiState.webDavConfig.autoSyncOnStart) { mutableStateOf(uiState.webDavConfig.autoSyncOnStart) }

        Text(
            text = "북마크, 읽기 기록, 블랙리스트, 용어집, 검색 프리셋을 NAS나 Nextcloud WebDAV에 양방향 병합 동기화합니다.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = davUrl,
            onValueChange = { davUrl = it },
            label = { Text("WebDAV 폴더 주소") },
            placeholder = { Text("https://cloud.example.com/remote.php/dav/files/user/manga") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = davUser,
                onValueChange = { davUser = it },
                label = { Text("아이디") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = davPass,
                onValueChange = { davPass = it },
                label = { Text("비밀번호") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
        }
        OutlinedTextField(
            value = davFile,
            onValueChange = { davFile = it },
            label = { Text("동기화 파일 이름") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        SettingsSwitchRow(
            title = "앱 시작 시 자동 동기화",
            subtitle = "백그라운드에서 원격 데이터와 조용히 병합합니다.",
            checked = davAutoSync,
            onCheckedChange = { davAutoSync = it },
        )
        if (uiState.webDavConfig.lastSyncedAtMillis > 0L) {
            val formatted = remember(uiState.webDavConfig.lastSyncedAtMillis) {
                SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(uiState.webDavConfig.lastSyncedAtMillis))
            }
            Text("마지막 동기화: $formatted", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        uiState.webDavStatusMessage?.let { msg ->
            Text(msg, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                onClick = {
                    haptics.confirm()
                    onIntent(SettingsIntent.SaveWebDavConfig(davUrl, davUser, davPass, davFile, davAutoSync))
                },
                shape = ExpressiveShapeTokens.Pill,
                elevation = ShadowlessDefaults.buttonElevation(),
                modifier = Modifier.weight(1f),
            ) {
                Text("저장")
            }
            OutlinedButton(
                onClick = {
                    haptics.click()
                    onIntent(SettingsIntent.TestWebDavConnection(davUrl, davUser, davPass, davFile))
                },
                enabled = !uiState.isTestingWebDav && davUrl.isNotBlank(),
                shape = ExpressiveShapeTokens.Pill,
                modifier = Modifier.weight(1f),
            ) {
                Text(if (uiState.isTestingWebDav) "테스트 중..." else "연결 테스트")
            }
        }
        Button(
            onClick = {
                haptics.confirm()
                onIntent(SettingsIntent.SaveWebDavConfig(davUrl, davUser, davPass, davFile, davAutoSync))
                onIntent(SettingsIntent.SyncWebDavNow)
            },
            enabled = !uiState.isSyncingWebDav && davUrl.isNotBlank(),
            shape = ExpressiveShapeTokens.Pill,
            elevation = ShadowlessDefaults.buttonElevation(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (uiState.isSyncingWebDav) "동기화 중..." else "지금 동기화")
        }
    }

    SettingsSectionCard(title = "저장소 및 캐시 관리", icon = Icons.Rounded.Storage) {
        val usage = uiState.storageUsage
        StorageMetricRow("오프라인 만화", formatByteSize(usage.offlineGalleryBytes))
        StorageMetricRow("이미지 캐시", formatByteSize(usage.imageCacheBytes))
        StorageMetricRow("번역 모델", formatByteSize(usage.translationModelBytes))
        StorageMetricRow("번역 캐시", "%,d페이지".format(usage.translationCachedPages))
        StorageMetricRow("총 사용량", formatByteSize(usage.totalBytes))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    haptics.tick()
                    onIntent(SettingsIntent.RefreshStorageUsage)
                },
                enabled = !uiState.isLoadingStorage,
                shape = ExpressiveShapeTokens.Pill,
                modifier = Modifier.weight(1f),
            ) {
                Text(if (uiState.isLoadingStorage) "계산 중..." else "다시 계산")
            }
            FilledTonalButton(
                onClick = {
                    haptics.confirm()
                    onIntent(SettingsIntent.ClearImageCache)
                },
                shape = ExpressiveShapeTokens.Pill,
                elevation = ShadowlessDefaults.buttonElevation(),
                modifier = Modifier.weight(1f),
            ) {
                Text("이미지 캐시 비우기")
            }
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
                onIntent(SettingsIntent.SyncTagDictionary)
            },
            enabled = !uiState.isSyncingTags,
            shape = ExpressiveShapeTokens.Pill,
            elevation = ShadowlessDefaults.buttonElevation(),
        ) {
            Text(if (uiState.isSyncingTags) "동기화 중..." else "원격 태그 사전 갱신 (/js/data.js)")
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
            title = "앱 실행 시 새 버전 알림",
            subtitle = "앱을 켤 때 새 버전이 있으면 체인지 로그와 함께 업데이트 선택 창을 띄웁니다.",
            checked = uiState.updateSettings.autoCheckEnabled,
            onCheckedChange = { onIntent(SettingsIntent.ToggleAutoUpdateCheck(it)) },
        )

        Button(
            onClick = {
                haptics.click()
                onIntent(SettingsIntent.CheckForUpdateNow)
            },
            enabled = !uiState.isCheckingUpdate,
            shape = ExpressiveShapeTokens.Pill,
            elevation = ShadowlessDefaults.buttonElevation(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (uiState.isCheckingUpdate) "확인 중..." else "지금 업데이트 확인")
        }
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

@Composable
private fun StorageMetricRow(
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun BackupPasswordDialog(
    title: String,
    description: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        tonalElevation = 0.dp,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it.take(128) },
                    label = { Text("비밀번호 (선택)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(password) },
                shape = ExpressiveShapeTokens.Pill,
                elevation = ShadowlessDefaults.buttonElevation(),
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("취소") }
        },
    )
}
