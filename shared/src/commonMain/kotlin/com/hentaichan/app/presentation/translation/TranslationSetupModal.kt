package com.hentaichan.app.presentation.translation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hentaichan.app.di.LocalAppContainer
import com.hentaichan.app.domain.translation.CodexAuthCodec
import com.hentaichan.app.domain.translation.CodexGatewaySource
import com.hentaichan.app.domain.translation.CodexLoginState
import com.hentaichan.app.domain.translation.CodexModelOption
import com.hentaichan.app.domain.translation.CodexWireApi
import com.hentaichan.app.domain.translation.DeviceAcceleratorInfo
import com.hentaichan.app.domain.translation.EmbeddedGatewayState
import com.hentaichan.app.domain.translation.LocalModelProfile
import com.hentaichan.app.domain.translation.LocalTranslationSettings
import com.hentaichan.app.domain.translation.ModelInstallStatus
import com.hentaichan.app.domain.translation.TranslationBackendMode
import com.hentaichan.app.presentation.common.CodexModelDropdown
import com.hentaichan.app.presentation.common.ExpressiveConnectedToggleGroup
import com.hentaichan.app.presentation.common.LocalAppHaptics
import com.hentaichan.app.presentation.common.ShadowlessDefaults
import com.hentaichan.app.presentation.common.formatByteSize
import com.hentaichan.app.presentation.theme.ExpressiveShapeTokens
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun TranslationSetupModalHost(
    errorBannerMessage: String? = null,
    onReady: () -> Unit,
    onDismiss: () -> Unit,
) {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val settings by container.settingsRepository.localTranslationSettings
        .collectAsStateWithLifecycle(initialValue = LocalTranslationSettings())
    val installStatus by container.localModelManager.installStatus.collectAsStateWithLifecycle()
    val embeddedGatewayState by container.embeddedCodexGatewayServer.state.collectAsStateWithLifecycle()
    val codexLoginState by container.codexOAuthManager.loginState.collectAsStateWithLifecycle()

    var codexAvailableModels by remember { mutableStateOf<List<CodexModelOption>>(emptyList()) }
    var isLoadingCodexModels by remember { mutableStateOf(false) }
    var codexModelsError by remember { mutableStateOf<String?>(null) }
    var modelsJob by remember { mutableStateOf<Job?>(null) }
    var handledReady by remember { mutableStateOf(false) }

    fun loadModels(
        gatewaySource: CodexGatewaySource,
        gatewayUrl: String,
        apiKey: String,
    ) {
        modelsJob?.cancel()
        modelsJob = scope.launch {
            isLoadingCodexModels = true
            codexModelsError = null
            val result = container.translationOrchestrator.fetchCodexModels(
                gatewaySource = gatewaySource,
                gatewayUrl = gatewayUrl,
                apiKey = apiKey,
            )
            result.onSuccess { models ->
                val currentModel = when (gatewaySource) {
                    CodexGatewaySource.OPENROUTER -> settings.openRouterModel
                    CodexGatewaySource.EMBEDDED, CodexGatewaySource.EXTERNAL -> settings.codexModel
                }
                codexAvailableModels = models
                isLoadingCodexModels = false
                codexModelsError = null
                if (models.isNotEmpty() && models.none { it.id.equals(currentModel, ignoreCase = true) }) {
                    val firstId = models.first().id
                    container.settingsRepository.updateLocalTranslationSettings { current ->
                        if (gatewaySource == CodexGatewaySource.OPENROUTER) {
                            current.copy(openRouterModel = firstId)
                        } else {
                            current.copy(codexModel = firstId)
                        }
                    }
                }
            }.onFailure { err ->
                isLoadingCodexModels = false
                codexModelsError = err.localizedMessage ?: "모델 목록을 불러오지 못했습니다."
            }
        }
    }

    val fetchKey = remember(
        settings.backendMode,
        settings.codexGatewaySource,
        settings.codexOAuthSignedIn,
        settings.codexOAuthEmail,
        settings.openRouterApiKey,
        settings.codexGatewayUrl,
        settings.codexApiKey,
    ) {
        if (settings.backendMode != TranslationBackendMode.CODEX_GATEWAY) {
            null
        } else {
            when (settings.codexGatewaySource) {
                CodexGatewaySource.EMBEDDED -> if (settings.codexOAuthSignedIn) {
                    "embedded:${settings.codexOAuthEmail}"
                } else {
                    null
                }
                CodexGatewaySource.OPENROUTER -> settings.openRouterApiKey.trim()
                    .takeIf { it.isNotEmpty() }
                    ?.let { "openrouter:$it" }
                CodexGatewaySource.EXTERNAL -> {
                    val url = settings.codexGatewayUrl.trim()
                    if (url.startsWith("http://") || url.startsWith("https://")) {
                        "external:$url|${settings.codexApiKey.trim()}"
                    } else {
                        null
                    }
                }
            }
        }
    }

    LaunchedEffect(fetchKey) {
        if (fetchKey == null) {
            modelsJob?.cancel()
            codexAvailableModels = emptyList()
            isLoadingCodexModels = false
            codexModelsError = null
        } else {
            loadModels(
                gatewaySource = settings.codexGatewaySource,
                gatewayUrl = settings.codexGatewayUrl,
                apiKey = if (settings.codexGatewaySource == CodexGatewaySource.OPENROUTER) {
                    settings.openRouterApiKey
                } else {
                    settings.codexApiKey
                },
            )
        }
    }

    LaunchedEffect(installStatus) {
        if (installStatus is ModelInstallStatus.Ready && !handledReady) {
            handledReady = true
            onReady()
        }
    }

    TranslationSetupSheet(
        translationSettings = settings,
        deviceAcceleratorInfo = container.localModelManager.deviceAcceleratorInfo,
        modelInstallStatus = installStatus,
        embeddedGatewayState = embeddedGatewayState,
        codexLoginState = codexLoginState,
        codexAvailableModels = codexAvailableModels,
        isLoadingCodexModels = isLoadingCodexModels,
        codexModelsError = codexModelsError,
        errorBannerMessage = errorBannerMessage,
        onSelectBackendMode = { mode ->
            scope.launch {
                if (mode == TranslationBackendMode.CODEX_GATEWAY) {
                    container.translationOrchestrator.releaseMemory()
                    if (settings.codexGatewaySource == CodexGatewaySource.EMBEDDED) {
                        runCatching { container.embeddedCodexGatewayServer.ensureStarted() }
                    }
                } else {
                    container.translationOrchestrator.stopEmbeddedGateway()
                }
                container.settingsRepository.updateLocalTranslationSettings {
                    it.copy(backendMode = mode)
                }
            }
        },
        onSelectGatewaySource = { source ->
            scope.launch {
                if (source == CodexGatewaySource.EMBEDDED) {
                    runCatching { container.embeddedCodexGatewayServer.ensureStarted() }
                } else {
                    container.embeddedCodexGatewayServer.stop()
                }
                container.settingsRepository.updateLocalTranslationSettings {
                    it.copy(codexGatewaySource = source)
                }
            }
        },
        onStartCodexLogin = {
            runCatching { container.embeddedCodexGatewayServer.ensureStarted() }
            container.codexOAuthManager.startBrowserLogin()
        },
        onCancelCodexLogin = { container.codexOAuthManager.cancelBrowserLogin() },
        onSelectCodexModel = { model ->
            val resolved = model.trim()
            if (resolved.isNotEmpty()) {
                scope.launch {
                    container.settingsRepository.updateLocalTranslationSettings { current ->
                        if (current.codexGatewaySource == CodexGatewaySource.OPENROUTER) {
                            current.copy(openRouterModel = resolved)
                        } else {
                            current.copy(codexModel = resolved)
                        }
                    }
                }
            }
        },
        onSaveOpenRouterApiKey = { apiKey ->
            val cleanKey = apiKey.trim()
            scope.launch {
                container.settingsRepository.updateLocalTranslationSettings {
                    it.copy(openRouterApiKey = cleanKey)
                }
                if (cleanKey.isNotEmpty()) {
                    loadModels(
                        gatewaySource = CodexGatewaySource.OPENROUTER,
                        gatewayUrl = CodexAuthCodec.OPENROUTER_API_BASE_URL,
                        apiKey = cleanKey,
                    )
                } else {
                    codexAvailableModels = emptyList()
                    codexModelsError = null
                }
            }
        },
        onRefreshCodexModels = { urlOverride, keyOverride ->
            val targetUrl = urlOverride?.trim()?.takeIf { it.isNotEmpty() } ?: settings.codexGatewayUrl
            val fallbackKey = if (settings.codexGatewaySource == CodexGatewaySource.OPENROUTER) {
                settings.openRouterApiKey
            } else {
                settings.codexApiKey
            }
            loadModels(
                gatewaySource = settings.codexGatewaySource,
                gatewayUrl = targetUrl,
                apiKey = keyOverride?.trim() ?: fallbackKey,
            )
        },
        onSaveCodexConfig = { url, key, model, wireApi ->
            val cleanUrl = url.trim()
            val cleanKey = key.trim()
            scope.launch {
                container.settingsRepository.updateLocalTranslationSettings { current ->
                    current.copy(
                        codexGatewayUrl = cleanUrl,
                        codexApiKey = cleanKey,
                        codexModel = model.trim().ifBlank {
                            current.codexModel.ifBlank { LocalTranslationSettings.DEFAULT_CODEX_MODEL }
                        },
                        codexWireApi = wireApi,
                    )
                }
                loadModels(
                    gatewaySource = CodexGatewaySource.EXTERNAL,
                    gatewayUrl = cleanUrl,
                    apiKey = cleanKey,
                )
            }
        },
        onSelectProfile = { profile ->
            scope.launch {
                container.settingsRepository.updateLocalTranslationSettings {
                    it.copy(selectedProfile = profile)
                }
            }
        },
        onStartDownload = { container.localModelManager.startDownload(settings.selectedProfile) },
        onCancelDownload = { container.localModelManager.cancelDownload() },
        onDismiss = onDismiss,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslationSetupSheet(
    translationSettings: LocalTranslationSettings,
    deviceAcceleratorInfo: DeviceAcceleratorInfo?,
    modelInstallStatus: ModelInstallStatus,
    embeddedGatewayState: EmbeddedGatewayState,
    codexLoginState: CodexLoginState,
    codexAvailableModels: List<CodexModelOption>,
    isLoadingCodexModels: Boolean,
    codexModelsError: String?,
    onSelectBackendMode: (TranslationBackendMode) -> Unit,
    onSelectGatewaySource: (CodexGatewaySource) -> Unit,
    onStartCodexLogin: () -> Unit,
    onCancelCodexLogin: () -> Unit,
    onSelectCodexModel: (String) -> Unit,
    onSaveOpenRouterApiKey: (String) -> Unit,
    onRefreshCodexModels: (String?, String?) -> Unit,
    onSaveCodexConfig: (String, String, String, CodexWireApi) -> Unit,
    onSelectProfile: (LocalModelProfile) -> Unit,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onDismiss: () -> Unit,
    errorBannerMessage: String? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val haptics = LocalAppHaptics.current
    val isCodexMode = translationSettings.backendMode == TranslationBackendMode.CODEX_GATEWAY

    fun dismissSmoothly() {
        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = if (isCodexMode) "비전 API 번역 설정" else "로컬 번역 모델 설치 (NPU · GPU)",
                style = MaterialTheme.typography.titleLarge,
            )

            if (!errorBannerMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = errorBannerMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            ExpressiveConnectedToggleGroup(
                options = TranslationBackendMode.entries,
                selected = translationSettings.backendMode,
                labelProvider = { it.shortLabel },
                onSelect = onSelectBackendMode,
            )

            if (isCodexMode) {
                val gatewaySource = translationSettings.codexGatewaySource
                Text(
                    text = "말풍선만 탐지(11MB)해 크롭 이미지로 비전 모델에 전송합니다. OCR과 로컬 LLM 없이 빠르고 원본 그림은 보내지 않습니다.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ExpressiveConnectedToggleGroup(
                    options = CodexGatewaySource.entries,
                    selected = gatewaySource,
                    labelProvider = { it.shortLabel },
                    onSelect = onSelectGatewaySource,
                )

                var codexUrl by remember(translationSettings.codexGatewayUrl) {
                    mutableStateOf(translationSettings.codexGatewayUrl)
                }
                var codexApiKey by remember(translationSettings.codexApiKey) {
                    mutableStateOf(translationSettings.codexApiKey)
                }
                var openRouterApiKey by remember(translationSettings.openRouterApiKey) {
                    mutableStateOf(translationSettings.openRouterApiKey)
                }
                var codexWireApi by remember(translationSettings.codexWireApi) {
                    mutableStateOf(translationSettings.codexWireApi)
                }

                when (gatewaySource) {
                    CodexGatewaySource.EMBEDDED -> {
                        val gw = embeddedGatewayState
                        Surface(
                            shape = ExpressiveShapeTokens.Pill,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                text = if (gw is EmbeddedGatewayState.Running) {
                                    "내장 게이트웨이 실행 중 · ${gw.baseUrl}"
                                } else {
                                    "내장 게이트웨이 자동 시작"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                        if (translationSettings.codexOAuthSignedIn) {
                            Surface(
                                shape = ExpressiveShapeTokens.Pill,
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    text = "연결됨: ${translationSettings.codexOAuthEmail.ifBlank { "OpenAI Codex" }}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        } else if (codexLoginState is CodexLoginState.WaitingForBrowser || codexLoginState is CodexLoginState.ExchangingToken) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            OutlinedButton(
                                onClick = {
                                    haptics.tick()
                                    onCancelCodexLogin()
                                },
                                shape = ExpressiveShapeTokens.Pill,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("로그인 대기 취소")
                            }
                        } else {
                            Button(
                                onClick = {
                                    haptics.confirm()
                                    onStartCodexLogin()
                                },
                                shape = ExpressiveShapeTokens.Pill,
                                elevation = ShadowlessDefaults.buttonElevation(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                            ) {
                                Text("OpenAI Codex 로그인")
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
                        FilledTonalButton(
                            onClick = {
                                haptics.confirm()
                                onSaveOpenRouterApiKey(openRouterApiKey)
                            },
                            enabled = openRouterApiKey.isNotBlank(),
                            shape = ExpressiveShapeTokens.Pill,
                            elevation = ShadowlessDefaults.buttonElevation(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                        ) {
                            Text("API 키 저장 및 모델 불러오기")
                        }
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
                    CodexGatewaySource.EMBEDDED -> translationSettings.codexOAuthSignedIn
                    CodexGatewaySource.OPENROUTER -> translationSettings.openRouterApiKey.isNotBlank()
                    CodexGatewaySource.EXTERNAL ->
                        codexUrl.trim().startsWith("http://") || codexUrl.trim().startsWith("https://")
                }
                CodexModelDropdown(
                    selectedModelId = translationSettings.activeVisionModel,
                    models = codexAvailableModels,
                    isEnabled = canSelectModel,
                    isLoading = isLoadingCodexModels,
                    placeholderText = when (gatewaySource) {
                        CodexGatewaySource.EMBEDDED -> "OpenAI 로그인 후 모델 목록이 표시됩니다"
                        CodexGatewaySource.OPENROUTER -> "OpenRouter API 키 저장 후 모델 목록이 표시됩니다"
                        CodexGatewaySource.EXTERNAL -> "게이트웨이 저장 후 모델 목록을 불러옵니다"
                    },
                    errorMessage = codexModelsError,
                    onSelectModel = onSelectCodexModel,
                    onRefreshModels = {
                        when (gatewaySource) {
                            CodexGatewaySource.EMBEDDED -> onRefreshCodexModels(null, null)
                            CodexGatewaySource.OPENROUTER -> onRefreshCodexModels(null, openRouterApiKey)
                            CodexGatewaySource.EXTERNAL -> onRefreshCodexModels(codexUrl, codexApiKey)
                        }
                    },
                )
                if (gatewaySource == CodexGatewaySource.EXTERNAL) {
                    ExpressiveConnectedToggleGroup(
                        options = CodexWireApi.entries,
                        selected = codexWireApi,
                        labelProvider = { it.shortLabel },
                        onSelect = { codexWireApi = it },
                    )
                    FilledTonalButton(
                        onClick = {
                            haptics.confirm()
                            onSaveCodexConfig(codexUrl, codexApiKey, translationSettings.codexModel, codexWireApi)
                        },
                        enabled = codexUrl.isNotBlank(),
                        shape = ExpressiveShapeTokens.Pill,
                        elevation = ShadowlessDefaults.buttonElevation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Text("게이트웨이 설정 저장")
                    }
                }
            } else {
                Text(
                    text = "LiteRT-LM 가속(NPU → GPU → YNNPACK)과 RT-DETR NNAPI로 기기 안에서 빠르게 번역합니다.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                deviceAcceleratorInfo?.let { info ->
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

                val selectableProfiles = listOf(
                    LocalModelProfile.QWEN3_0_6B_FAST,
                    LocalModelProfile.QWEN3_1_7B_BALANCED,
                    LocalModelProfile.NPU_NATIVE,
                )
                val selectedForSheet = translationSettings.selectedProfile
                    .takeIf { it in selectableProfiles } ?: LocalModelProfile.QWEN3_0_6B_FAST

                ExpressiveConnectedToggleGroup(
                    options = selectableProfiles,
                    selected = selectedForSheet,
                    labelProvider = { it.displayName },
                    onSelect = onSelectProfile,
                )

                Text(
                    text = translationSettings.selectedProfile.description,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            when (val status = modelInstallStatus) {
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
                    OutlinedButton(
                        onClick = {
                            haptics.tick()
                            onCancelDownload()
                        },
                        shape = ExpressiveShapeTokens.Pill,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Text("다운로드 취소")
                    }
                }
                is ModelInstallStatus.Error -> {
                    Text(
                        text = status.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Button(
                        onClick = {
                            haptics.confirm()
                            onStartDownload()
                        },
                        shape = ExpressiveShapeTokens.Pill,
                        elevation = ShadowlessDefaults.buttonElevation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    ) {
                        Text("다시 다운로드")
                    }
                }
                else -> {
                    val missingBytes = (status as? ModelInstallStatus.NotInstalled)?.missingBytes ?: 0L
                    if (missingBytes > 0L) {
                        val buttonText = if (isCodexMode) {
                            "말풍선 탐지기 설치 (${formatByteSize(missingBytes)})"
                        } else {
                            "모델 다운로드 시작 (${formatByteSize(missingBytes)})"
                        }
                        Button(
                            onClick = {
                                haptics.confirm()
                                onStartDownload()
                            },
                            shape = ExpressiveShapeTokens.Pill,
                            elevation = ShadowlessDefaults.buttonElevation(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                        ) {
                            Text(buttonText)
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = { dismissSmoothly() },
                shape = ExpressiveShapeTokens.Pill,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Text("닫기")
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}
