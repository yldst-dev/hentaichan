package com.hentaichan.app.platform

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

interface BiometricAuthenticator {
    val isAvailable: Boolean
    fun authenticate(
        hasPinFallback: Boolean,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    )
}

object NoOpBiometricAuthenticator : BiometricAuthenticator {
    override val isAvailable: Boolean = false
    override fun authenticate(
        hasPinFallback: Boolean,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) = Unit
}

val LocalBiometricAuthenticator = staticCompositionLocalOf<BiometricAuthenticator> { NoOpBiometricAuthenticator }
val LocalDesktopTitleBarInset = staticCompositionLocalOf<Dp> { 0.dp }

@Composable
expect fun platformDynamicColorScheme(darkTheme: Boolean): ColorScheme?
