package com.hentaichan.desktop

import androidx.lifecycle.Lifecycle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Canvas
import java.awt.Frame
import javax.swing.JPanel

class DesktopWindowRecoveryTest {

    @Test
    fun graphicsDefaultsEnableVsyncAcrossAllPlatforms() {
        assertEquals("true", desktopGraphicsDefaults("Mac OS X")["skiko.vsync.enabled"])
        assertEquals("true", desktopGraphicsDefaults("Windows 11")["skiko.vsync.enabled"])
        assertEquals("true", desktopGraphicsDefaults("Linux")["skiko.vsync.enabled"])
    }

    @Test
    fun findComposeFocusTargetSkipsNonFocusableAndFindsNestedLeaf() {
        val root = JPanel()
        val nested = JPanel()
        val nonFocusable = Canvas().apply { isFocusable = false }
        val focusable = Canvas().apply { isFocusable = true }

        nested.add(nonFocusable)
        nested.add(focusable)
        root.add(nested)

        assertSame(focusable, DesktopWindowFocusRecovery.findComposeFocusTarget(root))
        assertNull(DesktopWindowFocusRecovery.findComposeFocusTarget(nonFocusable))
        assertNull(DesktopWindowFocusRecovery.findComposeFocusTarget(null))
    }

    @Test
    fun needsFocusRestoreChecksWindowStateAndFocusHierarchy() {
        val target = JPanel()
        val child = Canvas()
        val outside = Canvas()
        target.add(child)

        assertTrue(
            DesktopWindowFocusRecovery.needsFocusRestore(
                isWindowShowing = true,
                isWindowActiveOrFocused = true,
                target = target,
                focusOwner = null,
            ),
        )
        assertTrue(
            DesktopWindowFocusRecovery.needsFocusRestore(
                isWindowShowing = true,
                isWindowActiveOrFocused = true,
                target = target,
                focusOwner = outside,
            ),
        )
        assertFalse(
            DesktopWindowFocusRecovery.needsFocusRestore(
                isWindowShowing = true,
                isWindowActiveOrFocused = true,
                target = target,
                focusOwner = target,
            ),
        )
        assertFalse(
            DesktopWindowFocusRecovery.needsFocusRestore(
                isWindowShowing = true,
                isWindowActiveOrFocused = true,
                target = target,
                focusOwner = child,
            ),
        )
        assertFalse(
            DesktopWindowFocusRecovery.needsFocusRestore(
                isWindowShowing = true,
                isWindowActiveOrFocused = false,
                target = target,
                focusOwner = null,
            ),
        )
        assertFalse(
            DesktopWindowFocusRecovery.needsFocusRestore(
                isWindowShowing = false,
                isWindowActiveOrFocused = true,
                target = target,
                focusOwner = null,
            ),
        )
    }

    @Test
    fun needsStuckLifecycleRecoveryTriggersOnlyWhenVisibleNotIconifiedAndCreated() {
        assertTrue(
            DesktopWindowFocusRecovery.needsStuckLifecycleRecovery(
                isShowing = true,
                extendedState = Frame.NORMAL,
                lifecycleState = Lifecycle.State.CREATED,
            ),
        )
        assertFalse(
            DesktopWindowFocusRecovery.needsStuckLifecycleRecovery(
                isShowing = true,
                extendedState = Frame.ICONIFIED,
                lifecycleState = Lifecycle.State.CREATED,
            ),
        )
        assertFalse(
            DesktopWindowFocusRecovery.needsStuckLifecycleRecovery(
                isShowing = false,
                extendedState = Frame.NORMAL,
                lifecycleState = Lifecycle.State.CREATED,
            ),
        )
        assertFalse(
            DesktopWindowFocusRecovery.needsStuckLifecycleRecovery(
                isShowing = true,
                extendedState = Frame.NORMAL,
                lifecycleState = Lifecycle.State.STARTED,
            ),
        )
        assertFalse(
            DesktopWindowFocusRecovery.needsStuckLifecycleRecovery(
                isShowing = true,
                extendedState = Frame.NORMAL,
                lifecycleState = Lifecycle.State.RESUMED,
            ),
        )
    }
}
