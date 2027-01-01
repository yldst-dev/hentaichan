package com.hentaichan.app.presentation.common

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import kotlinx.coroutines.launch

internal object DesktopHoverIndicationMath {
    const val PRESSED_ALPHA: Float = 0.12f
    const val FOCUSED_ALPHA: Float = 0.10f
    const val HOVERED_ALPHA: Float = 0.08f

    fun resolveOverlayAlpha(
        isPressed: Boolean,
        isFocused: Boolean,
        isHovered: Boolean,
    ): Float = when {
        isPressed -> PRESSED_ALPHA
        isFocused -> FOCUSED_ALPHA
        isHovered -> HOVERED_ALPHA
        else -> 0f
    }
}

object DesktopInstantHoverIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode {
        return DesktopHoverIndicationNode(interactionSource)
    }

    override fun equals(other: Any?): Boolean = other === this

    override fun hashCode(): Int = 1031
}

private class DesktopHoverIndicationNode(
    private val interactionSource: InteractionSource,
) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
    private var hoverCount = 0
    private var pressCount = 0
    private var focusCount = 0

    private fun currentAlpha(): Float = DesktopHoverIndicationMath.resolveOverlayAlpha(
        isPressed = pressCount > 0,
        isFocused = focusCount > 0,
        isHovered = hoverCount > 0,
    )

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                val prevAlpha = currentAlpha()
                when (interaction) {
                    is HoverInteraction.Enter -> hoverCount++
                    is HoverInteraction.Exit -> hoverCount = (hoverCount - 1).coerceAtLeast(0)
                    is PressInteraction.Press -> pressCount++
                    is PressInteraction.Release, is PressInteraction.Cancel -> {
                        pressCount = (pressCount - 1).coerceAtLeast(0)
                    }
                    is FocusInteraction.Focus -> focusCount++
                    is FocusInteraction.Unfocus -> focusCount = (focusCount - 1).coerceAtLeast(0)
                }
                if (currentAlpha() != prevAlpha) {
                    invalidateDraw()
                }
            }
        }
    }

    override fun onDetach() {
        hoverCount = 0
        pressCount = 0
        focusCount = 0
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        val alpha = currentAlpha()
        if (alpha > 0f) {
            drawRect(color = currentValueOf(LocalContentColor).copy(alpha = alpha))
        }
    }
}
