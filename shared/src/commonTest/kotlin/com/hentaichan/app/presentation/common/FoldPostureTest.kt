package com.hentaichan.app.presentation.common

import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import com.hentaichan.app.domain.model.ReadMode
import com.hentaichan.app.domain.viewer.ViewerReadModeResolver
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
            windowWidthDp = 690,
            windowHeightDp = 830,
        )

        assertEquals(FoldPostureType.BOOK, posture.type)
        assertTrue(posture.isBookPosture)
        assertFalse(posture.isTabletopPosture)
        assertTrue(posture.supportsTwoPane)
        assertTrue(posture.supportsAutoDoublePage)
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
            windowWidthDp = 830,
            windowHeightDp = 690,
        )

        assertEquals(FoldPostureType.TABLETOP, posture.type)
        assertTrue(posture.isTabletopPosture)
        assertFalse(posture.isBookPosture)
        assertEquals(18f, posture.hingeHeightDp, 0.01f)
    }

    @Test
    fun galaxyFoldUnfoldedPortraitUsesSinglePaneAndSinglePageWhileLandscapeEnablesTwoPane() {
        val coverScreen = FoldPosture(
            isUnfoldedWidth = false,
            windowWidthDp = 344,
            windowHeightDp = 840,
        )
        val foldPortrait = FoldPosture(
            isUnfoldedWidth = true,
            windowWidthDp = 690,
            windowHeightDp = 830,
        )
        val foldLandscape = FoldPosture(
            isUnfoldedWidth = true,
            windowWidthDp = 830,
            windowHeightDp = 690,
        )

        assertFalse(coverScreen.supportsTwoPane)
        assertFalse(coverScreen.supportsAutoDoublePage)

        assertFalse(foldPortrait.isLandscape)
        assertFalse(foldPortrait.supportsTwoPane)
        assertFalse(foldPortrait.supportsAutoDoublePage)

        assertTrue(foldLandscape.isLandscape)
        assertTrue(foldLandscape.supportsTwoPane)
        assertTrue(foldLandscape.supportsAutoDoublePage)
        assertEquals(WindowWidthSizeClass.Medium, FoldPostureCalculator.widthSizeClassForDp(690))
        assertEquals(WindowWidthSizeClass.Expanded, FoldPostureCalculator.widthSizeClassForDp(840))
    }

    @Test
    fun manualRtlAndLtrSelectionIsPreservedAcrossFoldablePortraitAndLandscapeRotations() {
        val autoLandscape = ViewerReadModeResolver.resolve(
            selectedMode = ReadMode.RTL,
            manualOverrideMode = null,
            autoDoublePageOnUnfold = true,
            supportsAutoDoublePage = true,
        )
        assertEquals(ReadMode.DOUBLE_PAGE, autoLandscape)

        val autoPortrait = ViewerReadModeResolver.resolve(
            selectedMode = ReadMode.RTL,
            manualOverrideMode = null,
            autoDoublePageOnUnfold = true,
            supportsAutoDoublePage = false,
        )
        assertEquals(ReadMode.RTL, autoPortrait)

        val explicitRtlInLandscape = ViewerReadModeResolver.resolve(
            selectedMode = ReadMode.RTL,
            manualOverrideMode = ReadMode.RTL,
            autoDoublePageOnUnfold = true,
            supportsAutoDoublePage = true,
        )
        assertEquals(ReadMode.RTL, explicitRtlInLandscape)

        val explicitLtrInLandscape = ViewerReadModeResolver.resolve(
            selectedMode = ReadMode.LTR,
            manualOverrideMode = ReadMode.LTR,
            autoDoublePageOnUnfold = true,
            supportsAutoDoublePage = true,
        )
        assertEquals(ReadMode.LTR, explicitLtrInLandscape)

        val explicitDoubleInPortrait = ViewerReadModeResolver.resolve(
            selectedMode = ReadMode.DOUBLE_PAGE,
            manualOverrideMode = ReadMode.DOUBLE_PAGE,
            autoDoublePageOnUnfold = false,
            supportsAutoDoublePage = false,
        )
        assertEquals(ReadMode.DOUBLE_PAGE, explicitDoubleInPortrait)
    }
}
