package com.hentaichan.app.presentation.common

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.MutableInteractionSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopHoverIndicationTest {
    @Test
    fun `resolveOverlayAlpha returns zero when inactive`() {
        assertEquals(
            0f,
            DesktopHoverIndicationMath.resolveOverlayAlpha(
                isPressed = false,
                isFocused = false,
                isHovered = false,
            ),
            0f,
        )
    }

    @Test
    fun `resolveOverlayAlpha returns expected state alphas`() {
        assertEquals(
            DesktopHoverIndicationMath.HOVERED_ALPHA,
            DesktopHoverIndicationMath.resolveOverlayAlpha(
                isPressed = false,
                isFocused = false,
                isHovered = true,
            ),
            0f,
        )
        assertEquals(
            DesktopHoverIndicationMath.FOCUSED_ALPHA,
            DesktopHoverIndicationMath.resolveOverlayAlpha(
                isPressed = false,
                isFocused = true,
                isHovered = false,
            ),
            0f,
        )
        assertEquals(
            DesktopHoverIndicationMath.PRESSED_ALPHA,
            DesktopHoverIndicationMath.resolveOverlayAlpha(
                isPressed = true,
                isFocused = false,
                isHovered = false,
            ),
            0f,
        )
    }

    @Test
    fun `resolveOverlayAlpha prioritizes pressed over focused and hovered`() {
        assertEquals(
            DesktopHoverIndicationMath.PRESSED_ALPHA,
            DesktopHoverIndicationMath.resolveOverlayAlpha(
                isPressed = true,
                isFocused = true,
                isHovered = true,
            ),
            0f,
        )
        assertEquals(
            DesktopHoverIndicationMath.FOCUSED_ALPHA,
            DesktopHoverIndicationMath.resolveOverlayAlpha(
                isPressed = false,
                isFocused = true,
                isHovered = true,
            ),
            0f,
        )
    }

    @Test
    fun `singleton equality and hashCode stay stable`() {
        val other: IndicationNodeFactory = object : IndicationNodeFactory {
            override fun create(interactionSource: androidx.compose.foundation.interaction.InteractionSource) =
                DesktopInstantHoverIndication.create(interactionSource)

            override fun equals(other: Any?): Boolean = other === this

            override fun hashCode(): Int = 1031
        }
        assertTrue(DesktopInstantHoverIndication == DesktopInstantHoverIndication)
        assertEquals(1031, DesktopInstantHoverIndication.hashCode())
        assertFalse(DesktopInstantHoverIndication == other)
        assertTrue(DesktopInstantHoverIndication.create(MutableInteractionSource()) !== DesktopInstantHoverIndication.create(MutableInteractionSource()))
    }
}
