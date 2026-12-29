package com.hentaichan.app.presentation.lock

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.hentaichan.app.domain.model.PinLockoutState
import com.hentaichan.app.domain.model.PrivacySettings
import com.hentaichan.app.presentation.common.LocalAppHaptics
import com.hentaichan.app.presentation.common.ShadowlessDefaults
import com.hentaichan.app.presentation.theme.ExpressiveShapeTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppLockOverlay(
    activity: FragmentActivity,
    privacySettings: PrivacySettings,
    onLoadLockoutState: suspend () -> PinLockoutState,
    onSaveLockoutState: suspend (PinLockoutState) -> Unit,
    onVerifyPin: suspend (String) -> Boolean,
    onUnlocked: () -> Unit,
) {
    var pinInput by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var failedAttempts by remember { mutableIntStateOf(0) }
    var lockedUntilMillis by remember { mutableLongStateOf(0L) }
    var remainingCooldownSec by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val haptics = LocalAppHaptics.current

    LaunchedEffect(Unit) {
        val persisted = onLoadLockoutState()
        failedAttempts = persisted.failedAttempts
        lockedUntilMillis = persisted.lockedUntilMillis
    }

    val canUseBiometric = remember(activity, privacySettings.biometricLockEnabled) {
        if (!privacySettings.biometricLockEnabled) {
            false
        } else {
            val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK
            BiometricManager.from(activity).canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
        }
    }

    fun launchBiometricPrompt() {
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    haptics.confirm()
                    onUnlocked()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    haptics.reject()
                    errorMessage = errString.toString()
                }
            },
        )
        val infoBuilder = BiometricPrompt.PromptInfo.Builder()
            .setTitle("앱 잠금 해제")
            .setSubtitle("생체 정보로 본인 확인을 진행해 주세요.")
        if (privacySettings.hasPinConfigured) {
            infoBuilder.setNegativeButtonText("PIN으로 해제")
        } else {
            infoBuilder.setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL,
            )
        }
        prompt.authenticate(infoBuilder.build())
    }

    LaunchedEffect(canUseBiometric) {
        if (canUseBiometric) {
            launchBiometricPrompt()
        }
    }

    LaunchedEffect(lockedUntilMillis) {
        while (lockedUntilMillis > System.currentTimeMillis()) {
            remainingCooldownSec = ((lockedUntilMillis - System.currentTimeMillis()) / 1000L).toInt() + 1
            delay(500L)
        }
        remainingCooldownSec = 0
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = ExpressiveShapeTokens.ExtraLargeCard,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.widthIn(max = 400.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Surface(
                    shape = MaterialShapes.Cookie9Sided.toShape(),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(72.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }

                Text("잠겨 있습니다", style = MaterialTheme.typography.headlineSmall)

                if (privacySettings.hasPinConfigured) {
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = {
                            pinInput = it.filter(Char::isDigit).take(8)
                            errorMessage = null
                        },
                        enabled = remainingCooldownSec == 0,
                        label = { Text("PIN 번호") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Button(
                        onClick = {
                            if (remainingCooldownSec > 0) return@Button
                            scope.launch {
                                if (onVerifyPin(pinInput)) {
                                    haptics.confirm()
                                    pinInput = ""
                                    failedAttempts = 0
                                    lockedUntilMillis = 0L
                                    onSaveLockoutState(PinLockoutState(0, 0L))
                                    onUnlocked()
                                } else {
                                    haptics.reject()
                                    pinInput = ""
                                    failedAttempts++
                                    if (failedAttempts >= 5) {
                                        lockedUntilMillis = System.currentTimeMillis() + 30_000L
                                        failedAttempts = 0
                                        onSaveLockoutState(PinLockoutState(0, lockedUntilMillis))
                                        errorMessage = "5회 연속 실패하여 30초간 입력이 제한됩니다."
                                    } else {
                                        onSaveLockoutState(PinLockoutState(failedAttempts, lockedUntilMillis))
                                        errorMessage = "PIN이 일치하지 않습니다. ($failedAttempts/5)"
                                    }
                                }
                            }
                        },
                        enabled = pinInput.length >= 4 && remainingCooldownSec == 0,
                        shape = ExpressiveShapeTokens.Pill,
                        elevation = ShadowlessDefaults.buttonElevation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Text(
                            if (remainingCooldownSec > 0) "${remainingCooldownSec}초 후 재시도" else "잠금 해제",
                        )
                    }
                }

                if (canUseBiometric) {
                    FilledTonalButton(
                        onClick = ::launchBiometricPrompt,
                        shape = ExpressiveShapeTokens.Pill,
                        elevation = ShadowlessDefaults.buttonElevation(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.Fingerprint, contentDescription = null)
                            Text("생체 인증으로 해제")
                        }
                    }
                }

                errorMessage?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}
