package com.hentaichan.desktop

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Button
import java.awt.event.KeyEvent
import java.awt.event.MouseEvent

class DesktopMouseMoveCoalescerTest {

    private fun mouseEvent(
        source: Button,
        id: Int,
        modifiersEx: Int = 0,
    ): MouseEvent = MouseEvent(source, id, 0L, modifiersEx, 10, 10, 0, false)

    @Test
    fun skipsConsecutiveMouseMovesWithSameSourceAndModifiers() {
        val source = Button("a")
        val nextMove = mouseEvent(source, MouseEvent.MOUSE_MOVED)
        assertTrue(
            DesktopMouseMoveCoalescer.shouldSkipRedundantMove(
                currentId = MouseEvent.MOUSE_MOVED,
                currentSource = source,
                currentModifiersEx = 0,
                nextEvent = nextMove,
            ),
        )
    }

    @Test
    fun preservesMoveWhenFollowedByDifferentEventSourceOrModifiers() {
        val sourceA = Button("a")
        val sourceB = Button("b")

        assertFalse(
            DesktopMouseMoveCoalescer.shouldSkipRedundantMove(
                MouseEvent.MOUSE_MOVED,
                sourceA,
                0,
                null,
            ),
        )
        assertFalse(
            DesktopMouseMoveCoalescer.shouldSkipRedundantMove(
                MouseEvent.MOUSE_MOVED,
                sourceA,
                0,
                mouseEvent(sourceA, MouseEvent.MOUSE_PRESSED),
            ),
        )
        assertFalse(
            DesktopMouseMoveCoalescer.shouldSkipRedundantMove(
                MouseEvent.MOUSE_MOVED,
                sourceA,
                0,
                mouseEvent(sourceA, MouseEvent.MOUSE_EXITED),
            ),
        )
        assertFalse(
            DesktopMouseMoveCoalescer.shouldSkipRedundantMove(
                MouseEvent.MOUSE_MOVED,
                sourceA,
                0,
                mouseEvent(sourceB, MouseEvent.MOUSE_MOVED),
            ),
        )
        assertFalse(
            DesktopMouseMoveCoalescer.shouldSkipRedundantMove(
                MouseEvent.MOUSE_MOVED,
                sourceA,
                0,
                mouseEvent(sourceA, MouseEvent.MOUSE_MOVED, MouseEvent.SHIFT_DOWN_MASK),
            ),
        )
        assertFalse(
            DesktopMouseMoveCoalescer.shouldSkipRedundantMove(
                MouseEvent.MOUSE_MOVED,
                sourceA,
                0,
                KeyEvent(sourceA, KeyEvent.KEY_PRESSED, 0L, 0, KeyEvent.VK_A, 'a'),
            ),
        )
    }

    @Test
    fun neverSkipsNonMoveEvents() {
        val source = Button("a")
        val nextMove = mouseEvent(source, MouseEvent.MOUSE_MOVED)

        assertFalse(
            DesktopMouseMoveCoalescer.shouldSkipRedundantMove(
                MouseEvent.MOUSE_DRAGGED,
                source,
                0,
                nextMove,
            ),
        )
        assertFalse(
            DesktopMouseMoveCoalescer.shouldSkipRedundantMove(
                MouseEvent.MOUSE_PRESSED,
                source,
                0,
                nextMove,
            ),
        )
    }
}
