package com.hentaichan.desktop

import org.junit.Assert.assertEquals
import org.junit.Test

class WindowsWindowChromeTest {

    private val base = IntRectBounds(x = 100, y = 80, width = 1200, height = 800)

    @Test
    fun resizesSouthEastAndClampsToMinimumDimensions() {
        val grown = WindowsResizeBoundsCalculator.compute(
            start = base,
            dx = 120,
            dy = 80,
            edge = WindowsResizeEdge.SE,
            minWidth = 900,
            minHeight = 640,
        )
        assertEquals(IntRectBounds(100, 80, 1320, 880), grown)

        val shrunk = WindowsResizeBoundsCalculator.compute(
            start = base,
            dx = -500,
            dy = -500,
            edge = WindowsResizeEdge.SE,
            minWidth = 900,
            minHeight = 640,
        )
        assertEquals(IntRectBounds(100, 80, 900, 640), shrunk)
    }

    @Test
    fun resizesNorthWestKeepingRightAndBottomEdgesAnchored() {
        val moved = WindowsResizeBoundsCalculator.compute(
            start = base,
            dx = 50,
            dy = 40,
            edge = WindowsResizeEdge.NW,
            minWidth = 900,
            minHeight = 640,
        )
        assertEquals(IntRectBounds(150, 120, 1150, 760), moved)
        assertEquals(base.x + base.width, moved.x + moved.width)
        assertEquals(base.y + base.height, moved.y + moved.height)

        val clamped = WindowsResizeBoundsCalculator.compute(
            start = base,
            dx = 600,
            dy = 600,
            edge = WindowsResizeEdge.NW,
            minWidth = 900,
            minHeight = 640,
        )
        assertEquals(IntRectBounds(400, 240, 900, 640), clamped)
        assertEquals(base.x + base.width, clamped.x + clamped.width)
        assertEquals(base.y + base.height, clamped.y + clamped.height)
    }

    @Test
    fun convertsRgbToWin32BgrColorRef() {
        assertEquals(0x563412, WindowsDwmBridge.rgbToColorRef(0x123456))
        assertEquals(0x161313, WindowsDwmBridge.rgbToColorRef(0x131316))
        assertEquals(0x000000, WindowsDwmBridge.rgbToColorRef(0x000000))
    }
}
