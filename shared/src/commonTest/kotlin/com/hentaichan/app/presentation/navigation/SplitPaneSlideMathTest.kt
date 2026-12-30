package com.hentaichan.app.presentation.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class SplitPaneSlideMathTest {

    @Test
    fun closedProgressGivesFullWidthToPrimaryAndParksRightPaneOffEdge() {
        val frame = SplitPaneSlideMath.compute(totalWidth = 1000, progress = 0f)
        assertEquals(1000, frame.leftWidth)
        assertEquals(460, frame.rightFullWidth)
        assertEquals(1000, frame.rightOffsetX)
    }

    @Test
    fun midProgressSlidesRightPaneAtFullUncompressedWidth() {
        val frame = SplitPaneSlideMath.compute(totalWidth = 1000, progress = 0.5f)
        assertEquals(770, frame.leftWidth)
        assertEquals(460, frame.rightFullWidth)
        assertEquals(770, frame.rightOffsetX)
    }

    @Test
    fun openProgressSplitsPrimaryAndDetailCleanly() {
        val frame = SplitPaneSlideMath.compute(totalWidth = 1000, progress = 1f)
        assertEquals(540, frame.leftWidth)
        assertEquals(460, frame.rightFullWidth)
        assertEquals(540, frame.rightOffsetX)
    }

    @Test
    fun clampsOutOfRangeProgressAndNegativeWidth() {
        val under = SplitPaneSlideMath.compute(totalWidth = 1000, progress = -0.3f)
        assertEquals(1000, under.leftWidth)
        assertEquals(1000, under.rightOffsetX)

        val over = SplitPaneSlideMath.compute(totalWidth = 1000, progress = 1.4f)
        assertEquals(540, over.leftWidth)
        assertEquals(540, over.rightOffsetX)

        val zero = SplitPaneSlideMath.compute(totalWidth = -50, progress = 0.5f)
        assertEquals(0, zero.leftWidth)
        assertEquals(0, zero.rightFullWidth)
        assertEquals(0, zero.rightOffsetX)
    }
}
