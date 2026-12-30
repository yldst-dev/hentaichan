package com.hentaichan.desktop

import androidx.compose.ui.input.key.Key
import com.hentaichan.app.domain.model.ReadMode
import com.hentaichan.app.platform.AppShortcutEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.awt.event.KeyEvent as AwtKeyEvent

class DesktopShortcutMapperTest {

    private fun down(
        key: Key,
        primary: Boolean = false,
        shift: Boolean = false,
        ctrl: Boolean = false,
        meta: Boolean = false,
        alt: Boolean = false,
    ) = KeyInput(
        key = key,
        isKeyDown = true,
        isKeyUp = false,
        isPrimaryModifier = primary,
        isShift = shift,
        isCtrl = ctrl,
        isMeta = meta,
        isAlt = alt,
    )

    private fun up(key: Key) = KeyInput(
        key = key,
        isKeyDown = false,
        isKeyUp = true,
        isPrimaryModifier = false,
        isShift = false,
        isCtrl = false,
        isMeta = false,
    )

    @Test
    fun mapsGlobalNavigationAndDisablesSecretModeShortcuts() {
        assertEquals(
            AppShortcutEvent.SelectTab(0),
            DesktopShortcutMapper.map(down(Key.One, primary = true), isViewerActive = false, isTextInputFocused = false, isOverlayBlocking = false),
        )
        assertEquals(
            AppShortcutEvent.SelectTab(2),
            DesktopShortcutMapper.map(down(Key.Comma, primary = true), isViewerActive = false, isTextInputFocused = true, isOverlayBlocking = false),
        )
        assertNull(
            DesktopShortcutMapper.map(down(Key.P, primary = true, shift = true), isViewerActive = true, isTextInputFocused = true, isOverlayBlocking = false),
        )
        assertNull(
            DesktopShortcutMapper.map(down(Key.L, primary = true), isViewerActive = false, isTextInputFocused = true, isOverlayBlocking = false),
        )
        assertNull(
            DesktopShortcutMapper.map(down(Key.F9), isViewerActive = false, isTextInputFocused = true, isOverlayBlocking = false),
        )
        assertEquals(
            AppShortcutEvent.ViewerVerticalScroll(420f),
            DesktopShortcutMapper.map(down(Key.DirectionDown), isViewerActive = true, isTextInputFocused = false, isOverlayBlocking = false),
        )
    }

    @Test
    fun suppressesSingleKeyShortcutsWhileTextFieldFocused() {
        assertNull(
            DesktopShortcutMapper.map(down(Key.Slash), isViewerActive = false, isTextInputFocused = true, isOverlayBlocking = false),
        )
        assertNull(
            DesktopShortcutMapper.map(down(Key.T), isViewerActive = true, isTextInputFocused = true, isOverlayBlocking = false),
        )
        assertEquals(
            AppShortcutEvent.NavigateBack,
            DesktopShortcutMapper.map(down(Key.Escape), isViewerActive = true, isTextInputFocused = true, isOverlayBlocking = false),
        )
        assertEquals(
            AppShortcutEvent.FocusSearch,
            DesktopShortcutMapper.map(down(Key.F, primary = true), isViewerActive = false, isTextInputFocused = true, isOverlayBlocking = false),
        )
    }

    @Test
    fun mapsViewerNavigationModesZoomAndPeek() {
        assertEquals(
            AppShortcutEvent.ViewerHorizontalStep(toRight = true),
            DesktopShortcutMapper.map(down(Key.DirectionRight), isViewerActive = true, isTextInputFocused = false, isOverlayBlocking = false),
        )
        assertEquals(
            AppShortcutEvent.ViewerHorizontalStep(toRight = false),
            DesktopShortcutMapper.map(down(Key.DirectionLeft), isViewerActive = true, isTextInputFocused = false, isOverlayBlocking = false),
        )
        assertEquals(
            AppShortcutEvent.ViewerHorizontalStep(toRight = false),
            DesktopShortcutMapper.map(down(Key.A), isViewerActive = true, isTextInputFocused = false, isOverlayBlocking = false),
        )
        assertEquals(
            AppShortcutEvent.ViewerHorizontalStep(toRight = true),
            DesktopShortcutMapper.map(down(Key.D), isViewerActive = true, isTextInputFocused = false, isOverlayBlocking = false),
        )
        assertEquals(
            AppShortcutEvent.ViewerStep(forward = false),
            DesktopShortcutMapper.map(down(Key.Spacebar, shift = true), isViewerActive = true, isTextInputFocused = false, isOverlayBlocking = false),
        )
        assertEquals(
            AppShortcutEvent.ViewerSelectReadMode(ReadMode.DOUBLE_PAGE),
            DesktopShortcutMapper.map(down(Key.Four), isViewerActive = true, isTextInputFocused = false, isOverlayBlocking = false),
        )
        assertEquals(
            AppShortcutEvent.ViewerToggleTranslation,
            DesktopShortcutMapper.map(down(Key.T), isViewerActive = true, isTextInputFocused = false, isOverlayBlocking = false),
        )
        assertEquals(
            AppShortcutEvent.ViewerSetPeekOriginal(true),
            DesktopShortcutMapper.map(down(Key.O), isViewerActive = true, isTextInputFocused = false, isOverlayBlocking = false),
        )
        assertEquals(
            AppShortcutEvent.ViewerSetPeekOriginal(false),
            DesktopShortcutMapper.map(up(Key.O), isViewerActive = true, isTextInputFocused = false, isOverlayBlocking = false),
        )
        assertEquals(
            AppShortcutEvent.ToggleFullscreen,
            DesktopShortcutMapper.map(down(Key.F, primary = true, ctrl = true, meta = true), isViewerActive = true, isTextInputFocused = false, isOverlayBlocking = false),
        )
    }

    @Test
    fun blocksNonEscapeShortcutsDuringLockOrCurtain() {
        assertNull(
            DesktopShortcutMapper.map(down(Key.One, primary = true), isViewerActive = false, isTextInputFocused = false, isOverlayBlocking = true),
        )
        assertEquals(
            AppShortcutEvent.NavigateBack,
            DesktopShortcutMapper.map(down(Key.Escape), isViewerActive = false, isTextInputFocused = false, isOverlayBlocking = true),
        )
    }

    @Test
    fun supportsWindowsAltLeftBackAndF11Fullscreen() {
        assertEquals(
            AppShortcutEvent.NavigateBack,
            DesktopShortcutMapper.map(down(Key.DirectionLeft, alt = true), isViewerActive = false, isTextInputFocused = false, isOverlayBlocking = false),
        )
        assertNull(
            DesktopShortcutMapper.map(down(Key.DirectionLeft, alt = true), isViewerActive = false, isTextInputFocused = true, isOverlayBlocking = false),
        )
        assertEquals(
            AppShortcutEvent.ToggleFullscreen,
            DesktopShortcutMapper.map(down(Key.F11), isViewerActive = false, isTextInputFocused = false, isOverlayBlocking = false),
        )
    }

    @Test
    fun normalizesNumpadAndExtendedArrowKeyLocations() {
        val numpadLeft = Key(AwtKeyEvent.VK_LEFT, AwtKeyEvent.KEY_LOCATION_NUMPAD)
        val numpadRight = Key(AwtKeyEvent.VK_RIGHT, AwtKeyEvent.KEY_LOCATION_NUMPAD)
        val kpLeft = Key(AwtKeyEvent.VK_KP_LEFT, AwtKeyEvent.KEY_LOCATION_NUMPAD)
        val kpRight = Key(AwtKeyEvent.VK_KP_RIGHT, AwtKeyEvent.KEY_LOCATION_NUMPAD)
        val kpDown = Key(AwtKeyEvent.VK_KP_DOWN, AwtKeyEvent.KEY_LOCATION_NUMPAD)
        val numpadPageDown = Key(AwtKeyEvent.VK_PAGE_DOWN, AwtKeyEvent.KEY_LOCATION_NUMPAD)

        assertEquals(
            AppShortcutEvent.ViewerHorizontalStep(toRight = false),
            DesktopShortcutMapper.map(down(numpadLeft), isViewerActive = true, isTextInputFocused = false, isOverlayBlocking = false),
        )
        assertEquals(
            AppShortcutEvent.ViewerHorizontalStep(toRight = true),
            DesktopShortcutMapper.map(down(numpadRight), isViewerActive = true, isTextInputFocused = false, isOverlayBlocking = false),
        )
        assertEquals(
            AppShortcutEvent.ViewerHorizontalStep(toRight = false),
            DesktopShortcutMapper.map(down(kpLeft), isViewerActive = true, isTextInputFocused = false, isOverlayBlocking = false),
        )
        assertEquals(
            AppShortcutEvent.ViewerHorizontalStep(toRight = true),
            DesktopShortcutMapper.map(down(kpRight), isViewerActive = true, isTextInputFocused = false, isOverlayBlocking = false),
        )
        assertEquals(
            AppShortcutEvent.ViewerVerticalScroll(420f),
            DesktopShortcutMapper.map(down(kpDown), isViewerActive = true, isTextInputFocused = false, isOverlayBlocking = false),
        )
        assertEquals(
            AppShortcutEvent.ViewerStep(forward = true),
            DesktopShortcutMapper.map(down(numpadPageDown), isViewerActive = true, isTextInputFocused = false, isOverlayBlocking = false),
        )
        assertEquals(
            AppShortcutEvent.NavigateBack,
            DesktopShortcutMapper.map(down(numpadLeft, alt = true), isViewerActive = false, isTextInputFocused = false, isOverlayBlocking = false),
        )
    }
}
