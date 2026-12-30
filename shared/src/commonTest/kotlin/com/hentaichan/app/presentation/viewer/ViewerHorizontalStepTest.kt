package com.hentaichan.app.presentation.viewer

import com.hentaichan.app.domain.model.ReadMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewerHorizontalStepTest {

    @Test
    fun rtlAdvancesOnLeftAndRetreatsOnRight() {
        assertTrue(resolveHorizontalStepForward(toRight = false, readMode = ReadMode.RTL, doublePageLtr = false))
        assertFalse(resolveHorizontalStepForward(toRight = true, readMode = ReadMode.RTL, doublePageLtr = false))
    }

    @Test
    fun ltrAndVerticalAdvanceOnRightAndRetreatOnLeft() {
        assertTrue(resolveHorizontalStepForward(toRight = true, readMode = ReadMode.LTR, doublePageLtr = false))
        assertFalse(resolveHorizontalStepForward(toRight = false, readMode = ReadMode.LTR, doublePageLtr = false))
        assertTrue(resolveHorizontalStepForward(toRight = true, readMode = ReadMode.VERTICAL, doublePageLtr = false))
        assertFalse(resolveHorizontalStepForward(toRight = false, readMode = ReadMode.VERTICAL, doublePageLtr = false))
    }

    @Test
    fun doublePageFollowsDoublePageLtrSetting() {
        assertTrue(resolveHorizontalStepForward(toRight = false, readMode = ReadMode.DOUBLE_PAGE, doublePageLtr = false))
        assertFalse(resolveHorizontalStepForward(toRight = true, readMode = ReadMode.DOUBLE_PAGE, doublePageLtr = false))
        assertTrue(resolveHorizontalStepForward(toRight = true, readMode = ReadMode.DOUBLE_PAGE, doublePageLtr = true))
        assertFalse(resolveHorizontalStepForward(toRight = false, readMode = ReadMode.DOUBLE_PAGE, doublePageLtr = true))
    }
}
