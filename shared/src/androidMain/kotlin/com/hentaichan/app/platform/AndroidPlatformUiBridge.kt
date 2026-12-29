package com.hentaichan.app.platform

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowLayoutInfo
import com.hentaichan.app.presentation.common.AppHaptics
import com.hentaichan.app.presentation.common.FoldPosture
import com.hentaichan.app.presentation.common.FoldPostureCalculator
import com.hentaichan.app.presentation.common.HapticKind

@Composable
actual fun platformDynamicColorScheme(darkTheme: Boolean): ColorScheme? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val context = LocalContext.current
    return if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
}

class AndroidBiometricAuthenticator(
    private val activity: FragmentActivity,
) : BiometricAuthenticator {
    override val isAvailable: Boolean
        get() {
            val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK
            return BiometricManager.from(activity).canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
        }

    override fun authenticate(
        hasPinFallback: Boolean,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    onError(errString.toString())
                }
            },
        )
        val infoBuilder = BiometricPrompt.PromptInfo.Builder()
            .setTitle("앱 잠금 해제")
            .setSubtitle("생체 정보로 본인 확인을 진행해 주세요.")
        if (hasPinFallback) {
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
}

fun createAndroidAppHaptics(view: View?, enabled: Boolean): AppHaptics {
    return AppHaptics(enabled = enabled) { kind ->
        val code = when (kind) {
            HapticKind.TICK -> HapticFeedbackConstants.CLOCK_TICK
            HapticKind.SEGMENT_TICK -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            }
            HapticKind.TOGGLE_ON -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.TOGGLE_ON
            } else {
                HapticFeedbackConstants.CONTEXT_CLICK
            }
            HapticKind.TOGGLE_OFF -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.TOGGLE_OFF
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            }
            HapticKind.CLICK -> HapticFeedbackConstants.CONTEXT_CLICK
            HapticKind.GESTURE_START -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.GESTURE_START
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            }
            HapticKind.CONFIRM -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.CONFIRM
            } else {
                HapticFeedbackConstants.CONTEXT_CLICK
            }
            HapticKind.REJECT -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.REJECT
            } else {
                HapticFeedbackConstants.LONG_PRESS
            }
            HapticKind.LONG_PRESS -> HapticFeedbackConstants.LONG_PRESS
        }
        view?.performHapticFeedback(code)
    }
}

fun calculateAndroidFoldPosture(
    widthSizeClass: WindowWidthSizeClass,
    layoutInfo: WindowLayoutInfo?,
    density: Float,
    windowWidthDp: Int = 0,
    windowHeightDp: Int = 0,
): FoldPosture {
    val safeDensity = density.coerceAtLeast(1f)
    val isUnfoldedWidth = widthSizeClass != WindowWidthSizeClass.Compact
    val feature = layoutInfo?.displayFeatures
        ?.filterIsInstance<FoldingFeature>()
        ?.firstOrNull()
        ?: return FoldPosture(
            isUnfoldedWidth = isUnfoldedWidth,
            windowWidthDp = windowWidthDp.coerceAtLeast(0),
            windowHeightDp = windowHeightDp.coerceAtLeast(0),
        )

    return FoldPostureCalculator.fromMetrics(
        isUnfoldedWidth = isUnfoldedWidth,
        isHalfOpened = feature.state == FoldingFeature.State.HALF_OPENED,
        isVerticalHinge = feature.orientation == FoldingFeature.Orientation.VERTICAL,
        isSeparating = feature.isSeparating,
        hingeWidthDp = feature.bounds.width() / safeDensity,
        hingeHeightDp = feature.bounds.height() / safeDensity,
        hingeLeftDp = feature.bounds.left / safeDensity,
        hingeTopDp = feature.bounds.top / safeDensity,
        windowWidthDp = windowWidthDp,
        windowHeightDp = windowHeightDp,
    )
}
