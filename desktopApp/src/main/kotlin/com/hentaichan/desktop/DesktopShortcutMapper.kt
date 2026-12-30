package com.hentaichan.desktop

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.type
import com.hentaichan.app.domain.model.ReadMode
import com.hentaichan.app.platform.AppShortcutEvent
import java.awt.event.KeyEvent as AwtKeyEvent

data class KeyInput(
    val key: Key,
    val isKeyDown: Boolean,
    val isKeyUp: Boolean,
    val isPrimaryModifier: Boolean,
    val isShift: Boolean,
    val isCtrl: Boolean,
    val isMeta: Boolean,
    val isAlt: Boolean = false,
)

object DesktopShortcutMapper {

    internal fun normalizeKey(key: Key): Key = when (key.nativeKeyCode) {
        AwtKeyEvent.VK_LEFT, AwtKeyEvent.VK_KP_LEFT -> Key.DirectionLeft
        AwtKeyEvent.VK_RIGHT, AwtKeyEvent.VK_KP_RIGHT -> Key.DirectionRight
        AwtKeyEvent.VK_UP, AwtKeyEvent.VK_KP_UP -> Key.DirectionUp
        AwtKeyEvent.VK_DOWN, AwtKeyEvent.VK_KP_DOWN -> Key.DirectionDown
        AwtKeyEvent.VK_PAGE_UP -> Key.PageUp
        AwtKeyEvent.VK_PAGE_DOWN -> Key.PageDown
        AwtKeyEvent.VK_HOME -> Key.MoveHome
        AwtKeyEvent.VK_END -> Key.MoveEnd
        else -> key
    }

    fun fromKeyEvent(event: KeyEvent, isMacOs: Boolean): KeyInput = KeyInput(
        key = normalizeKey(event.key),
        isKeyDown = event.type == KeyEventType.KeyDown,
        isKeyUp = event.type == KeyEventType.KeyUp,
        isPrimaryModifier = if (isMacOs) event.isMetaPressed else event.isCtrlPressed,
        isShift = event.isShiftPressed,
        isCtrl = event.isCtrlPressed,
        isMeta = event.isMetaPressed,
        isAlt = event.isAltPressed,
    )

    fun map(
        input: KeyInput,
        isViewerActive: Boolean,
        isTextInputFocused: Boolean,
        isOverlayBlocking: Boolean,
    ): AppShortcutEvent? {
        val key = normalizeKey(input.key)
        if (input.isKeyUp) {
            if (isViewerActive && !isTextInputFocused && !isOverlayBlocking && key == Key.O) {
                return AppShortcutEvent.ViewerSetPeekOriginal(false)
            }
            return null
        }
        if (!input.isKeyDown) return null

        if (key == Key.Escape) {
            return AppShortcutEvent.NavigateBack
        }

        if (isOverlayBlocking) return null

        if (input.isPrimaryModifier) {
            if (input.isCtrl && input.isMeta && key == Key.F) {
                return AppShortcutEvent.ToggleFullscreen
            }
            return when (key) {
                Key.One -> AppShortcutEvent.SelectTab(0)
                Key.Two -> AppShortcutEvent.SelectTab(1)
                Key.Three -> AppShortcutEvent.SelectTab(2)
                Key.Comma -> AppShortcutEvent.SelectTab(2)
                Key.F -> AppShortcutEvent.FocusSearch
                Key.K -> AppShortcutEvent.OpenFilterSheet
                Key.R -> AppShortcutEvent.Refresh
                Key.Z -> AppShortcutEvent.UndoDeletion
                Key.Equals, Key.NumPadAdd -> if (isViewerActive) AppShortcutEvent.ViewerZoomDelta(1.25f) else null
                Key.Minus, Key.NumPadSubtract -> if (isViewerActive) AppShortcutEvent.ViewerZoomDelta(0.8f) else null
                Key.Zero, Key.NumPad0 -> if (isViewerActive) AppShortcutEvent.ViewerZoomReset else null
                else -> null
            }
        }

        if (key == Key.F1) return AppShortcutEvent.OpenShortcutHelp
        if (key == Key.F5) return AppShortcutEvent.Refresh
        if (key == Key.F11) return AppShortcutEvent.ToggleFullscreen

        if (isTextInputFocused) return null

        if (input.isAlt && !isViewerActive && key == Key.DirectionLeft) {
            return AppShortcutEvent.NavigateBack
        }

        if (key == Key.Slash && input.isShift) {
            return AppShortcutEvent.OpenShortcutHelp
        }

        if (!isViewerActive) {
            return when (key) {
                Key.Slash -> AppShortcutEvent.FocusSearch
                Key.Delete, Key.Backspace -> AppShortcutEvent.DeleteSelection
                else -> null
            }
        }

        return when (key) {
            Key.DirectionLeft, Key.A -> AppShortcutEvent.ViewerHorizontalStep(toRight = false)
            Key.DirectionRight, Key.D -> AppShortcutEvent.ViewerHorizontalStep(toRight = true)
            Key.Spacebar -> AppShortcutEvent.ViewerStep(forward = !input.isShift)
            Key.PageDown -> AppShortcutEvent.ViewerStep(forward = true)
            Key.PageUp -> AppShortcutEvent.ViewerStep(forward = false)
            Key.DirectionDown, Key.S -> AppShortcutEvent.ViewerVerticalScroll(420f)
            Key.DirectionUp, Key.W -> AppShortcutEvent.ViewerVerticalScroll(-420f)
            Key.MoveHome -> AppShortcutEvent.ViewerJumpEdge(toEnd = false)
            Key.MoveEnd -> AppShortcutEvent.ViewerJumpEdge(toEnd = true)
            Key.One -> AppShortcutEvent.ViewerSelectReadMode(ReadMode.RTL)
            Key.Two -> AppShortcutEvent.ViewerSelectReadMode(ReadMode.LTR)
            Key.Three -> AppShortcutEvent.ViewerSelectReadMode(ReadMode.VERTICAL)
            Key.Four -> AppShortcutEvent.ViewerSelectReadMode(ReadMode.DOUBLE_PAGE)
            Key.Equals, Key.NumPadAdd -> AppShortcutEvent.ViewerZoomDelta(1.25f)
            Key.Minus, Key.NumPadSubtract -> AppShortcutEvent.ViewerZoomDelta(0.8f)
            Key.Zero, Key.NumPad0 -> AppShortcutEvent.ViewerZoomReset
            Key.T -> AppShortcutEvent.ViewerToggleTranslation
            Key.O -> AppShortcutEvent.ViewerSetPeekOriginal(true)
            Key.F -> AppShortcutEvent.ToggleFullscreen
            Key.I, Key.Enter, Key.NumPadEnter -> AppShortcutEvent.ViewerToggleControls
            Key.B -> AppShortcutEvent.ViewerToggleBookmark
            Key.U -> AppShortcutEvent.ViewerToggleAutoScroll
            Key.G -> AppShortcutEvent.ViewerToggleDisplaySheet
            else -> null
        }
    }
}
