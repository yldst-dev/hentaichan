package com.hentaichan.app.presentation.common

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf

@Immutable
class AppHaptics internal constructor(
    val enabled: Boolean,
    private val performer: (Int) -> Unit,
) {
    constructor(view: View?, enabled: Boolean) : this(
        enabled = enabled,
        performer = { constant -> view?.performHapticFeedback(constant) },
    )

    fun tick() {
        perform(HapticFeedbackConstants.CLOCK_TICK)
    }

    fun segmentTick() {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        perform(code)
    }

    fun toggle(checked: Boolean) {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (checked) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.TOGGLE_OFF
        } else {
            if (checked) HapticFeedbackConstants.CONTEXT_CLICK else HapticFeedbackConstants.CLOCK_TICK
        }
        perform(code)
    }

    fun click() {
        perform(HapticFeedbackConstants.CONTEXT_CLICK)
    }

    fun gestureStart() {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.GESTURE_START
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        perform(code)
    }

    fun confirm() {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.CONTEXT_CLICK
        }
        perform(code)
    }

    fun reject() {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.REJECT
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        perform(code)
    }

    fun longPress() {
        perform(HapticFeedbackConstants.LONG_PRESS)
    }

    fun previewToggleOn() {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            HapticFeedbackConstants.TOGGLE_ON
        } else {
            HapticFeedbackConstants.CONTEXT_CLICK
        }
        performer(code)
    }

    private fun perform(constant: Int) {
        if (!enabled) return
        performer(constant)
    }
}

val LocalAppHaptics = staticCompositionLocalOf {
    AppHaptics(view = null, enabled = false)
}
