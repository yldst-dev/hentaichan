package com.hentaichan.app.presentation.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FoldPostureTest {

    @Test
    fun detectsBookPostureOnVerticalHalfOpenedHinge() {
        val posture = FoldPostureCalculator.fromMetrics(
            isUnfoldedWidth = true,
            isHalfOpened = true,
            isVerticalHinge = true,
            isSeparating = true,
            hingeWidthDp = 24f,
            hingeHeightDp = 800f,
        )

        assertEquals(FoldPostureType.BOOK, posture.type)
        assertTrue(posture.isBookPosture)
        assertFalse(posture.isTabletopPosture)
        assertTrue(posture.supportsTwoPane)
        assertEquals(24f, posture.hingeWidthDp, 0.01f)
    }

    @Test
    fun detectsTabletopPostureOnHorizontalHalfOpenedHinge() {
        val posture = FoldPostureCalculator.fromMetrics(
            isUnfoldedWidth = true,
            isHalfOpened = true,
            isVerticalHinge = false,
            isSeparating = true,
            hingeWidthDp = 700f,
            hingeHeightDp = 18f,
        )

        assertEquals(FoldPostureType.TABLETOP, posture.type)
        assertTrue(posture.isTabletopPosture)
        assertFalse(posture.isBookPosture)
        assertEquals(18f, posture.hingeHeightDp, 0.01f)
    }

    @Test
    fun foldedCompactScreenDisablesTwoPaneWhileUnfoldedFlatEnablesTwoPane() {
        val folded = FoldPosture(isUnfoldedWidth = false)
        val flatUnfolded = FoldPosture(isUnfoldedWidth = true)

        assertEquals(FoldPostureType.NORMAL, folded.type)
        assertFalse(folded.supportsTwoPane)
        assertTrue(flatUnfolded.supportsTwoPane)
    }
}
