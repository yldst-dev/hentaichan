package com.hentaichan.desktop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Rectangle

class NativeWindowDragTest {
    @Test
    fun `isDoubleClick accepts quick close taps and rejects first, slow, or distant taps`() {
        assertTrue(
            WindowDragGestureMath.isDoubleClick(
                prevTimeMs = 1000L,
                nowMs = 1220L,
                prevX = 100f,
                prevY = 12f,
                nowX = 104f,
                nowY = 14f,
            ),
        )
        assertFalse(
            WindowDragGestureMath.isDoubleClick(
                prevTimeMs = 0L,
                nowMs = 1220L,
                prevX = 100f,
                prevY = 12f,
                nowX = 100f,
                nowY = 12f,
            ),
        )
        assertFalse(
            WindowDragGestureMath.isDoubleClick(
                prevTimeMs = 1000L,
                nowMs = 1400L,
                prevX = 100f,
                prevY = 12f,
                nowX = 100f,
                nowY = 12f,
            ),
        )
        assertFalse(
            WindowDragGestureMath.isDoubleClick(
                prevTimeMs = 1000L,
                nowMs = 1150L,
                prevX = 100f,
                prevY = 12f,
                nowX = 112f,
                nowY = 12f,
            ),
        )
    }

    @Test
    fun `exceededDragThreshold honors drag slop`() {
        assertFalse(WindowDragGestureMath.exceededDragThreshold(10f, 10f, 11f, 10.5f))
        assertTrue(WindowDragGestureMath.exceededDragThreshold(10f, 10f, 12f, 10f))
        assertTrue(WindowDragGestureMath.exceededDragThreshold(10f, 10f, 11f, 11f))
    }

    @Test
    fun `toCocoaWindowPoint converts top-left coordinates and clamps bounds`() {
        val (x, y) = WindowDragGestureMath.toCocoaWindowPoint(
            xInWindow = 250,
            yInWindow = 14,
            windowWidth = 1280,
            windowHeight = 840,
        )
        assertEquals(250.0, x, 0.0)
        assertEquals(826.0, y, 0.0)

        val (cx, cy) = WindowDragGestureMath.toCocoaWindowPoint(
            xInWindow = -20,
            yInWindow = 999,
            windowWidth = 500,
            windowHeight = 400,
        )
        assertEquals(0.0, cx, 0.0)
        assertEquals(0.0, cy, 0.0)
    }

    @Test
    fun `packScreenLParam handles positive and negative monitor coordinates`() {
        val positive = WindowDragGestureMath.packScreenLParam(screenX = 320, screenY = 120)
        assertEquals(320L, positive and 0xFFFFL)
        assertEquals(120L, (positive ushr 16) and 0xFFFFL)

        val negative = WindowDragGestureMath.packScreenLParam(screenX = -100, screenY = -20)
        assertEquals((-100).toShort(), (negative and 0xFFFFL).toShort())
        assertEquals((-20).toShort(), ((negative ushr 16) and 0xFFFFL).toShort())
    }

    @Test
    fun `WindowsMonitorChangeTracker syncs only on first call or monitor change`() {
        val tracker = WindowsMonitorChangeTracker()
        val main = Rectangle(0, 0, 1920, 1080)
        val secondary = Rectangle(1920, 0, 1920, 1080)

        assertTrue(tracker.shouldSync("Display1", main))
        assertFalse(tracker.shouldSync("Display1", main))
        assertTrue(tracker.shouldSync("Display2", secondary))
        assertFalse(tracker.shouldSync("Display2", secondary))
    }
}
