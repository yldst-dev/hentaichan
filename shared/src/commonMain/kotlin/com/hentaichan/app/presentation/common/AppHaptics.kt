package com.hentaichan.app.presentation.common

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf

enum class HapticKind {
    TICK,
    SEGMENT_TICK,
    TOGGLE_ON,
    TOGGLE_OFF,
    CLICK,
    GESTURE_START,
    CONFIRM,
    REJECT,
    LONG_PRESS,
}

@Immutable
class AppHaptics(
    val enabled: Boolean,
    private val performer: (HapticKind) -> Unit = {},
) {
    fun tick() = perform(HapticKind.TICK)

    fun segmentTick() = perform(HapticKind.SEGMENT_TICK)

    fun toggle(checked: Boolean) = perform(if (checked) HapticKind.TOGGLE_ON else HapticKind.TOGGLE_OFF)

    fun click() = perform(HapticKind.CLICK)

    fun gestureStart() = perform(HapticKind.GESTURE_START)

    fun confirm() = perform(HapticKind.CONFIRM)

    fun reject() = perform(HapticKind.REJECT)

    fun longPress() = perform(HapticKind.LONG_PRESS)

    fun previewToggleOn() {
        performer(HapticKind.TOGGLE_ON)
    }

    private fun perform(kind: HapticKind) {
        if (!enabled) return
        performer(kind)
    }
}

val LocalAppHaptics = staticCompositionLocalOf {
    AppHaptics(enabled = false)
}
