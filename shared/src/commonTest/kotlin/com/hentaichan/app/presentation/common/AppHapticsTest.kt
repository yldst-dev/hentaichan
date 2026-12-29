package com.hentaichan.app.presentation.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppHapticsTest {

    @Test
    fun disabledHapticsSuppressesAllFeedbackCallsExceptPreview() {
        val events = mutableListOf<HapticKind>()
        val haptics = AppHaptics(enabled = false) { events.add(it) }

        haptics.tick()
        haptics.segmentTick()
        haptics.toggle(true)
        haptics.toggle(false)
        haptics.click()
        haptics.gestureStart()
        haptics.confirm()
        haptics.reject()
        haptics.longPress()

        assertTrue(events.isEmpty())

        haptics.previewToggleOn()
        assertEquals(1, events.size)
    }

    @Test
    fun enabledHapticsDispatchesEverySemanticCue() {
        val events = mutableListOf<HapticKind>()
        val haptics = AppHaptics(enabled = true) { events.add(it) }

        haptics.tick()
        haptics.segmentTick()
        haptics.toggle(true)
        haptics.toggle(false)
        haptics.click()
        haptics.gestureStart()
        haptics.confirm()
        haptics.reject()
        haptics.longPress()

        assertEquals(9, events.size)
    }
}
