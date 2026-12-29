package com.hentaichan.app.presentation.common

import com.hentaichan.app.domain.model.ExploreViewMode
import com.hentaichan.app.presentation.explore.ExploreLayoutMetrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopScrollAndExploreMetricsTest {

    @Test
    fun dragScrollRequiresVerticalIntentOverTouchSlop() {
        assertFalse(DesktopDragScrollMath.shouldStartVerticalDrag(totalDx = 0f, totalDy = 4f, touchSlop = 8f))
        assertFalse(DesktopDragScrollMath.shouldStartVerticalDrag(totalDx = 24f, totalDy = 12f, touchSlop = 8f))
        assertTrue(DesktopDragScrollMath.shouldStartVerticalDrag(totalDx = 4f, totalDy = 14f, touchSlop = 8f))
        assertTrue(DesktopDragScrollMath.shouldStartVerticalDrag(totalDx = -3f, totalDy = -20f, touchSlop = 8f))
    }

    @Test
    fun dragScrollClampsFlingVelocityAtBounds() {
        assertEquals(0f, DesktopDragScrollMath.clampFlingVelocity(35f), 0.01f)
        assertEquals(0f, DesktopDragScrollMath.clampFlingVelocity(-55f), 0.01f)
        assertEquals(600f, DesktopDragScrollMath.clampFlingVelocity(600f), 0.01f)
        assertEquals(
            DesktopDragScrollMath.MAX_FLING_VELOCITY_PX_PER_SEC,
            DesktopDragScrollMath.clampFlingVelocity(50_000f),
            0.01f,
        )
        assertEquals(
            -DesktopDragScrollMath.MAX_FLING_VELOCITY_PX_PER_SEC,
            DesktopDragScrollMath.clampFlingVelocity(-50_000f),
            0.01f,
        )
    }

    @Test
    fun exploreLayoutMetricsScaleMonotonicallyWithThumbScale() {
        val smallGrid = ExploreLayoutMetrics.gridMinCellWidthDp(0f, ExploreViewMode.GRID, isCompactWidth = false)
        val mediumGrid = ExploreLayoutMetrics.gridMinCellWidthDp(0.5f, ExploreViewMode.GRID, isCompactWidth = false)
        val largeGrid = ExploreLayoutMetrics.gridMinCellWidthDp(1f, ExploreViewMode.GRID, isCompactWidth = false)
        assertTrue(smallGrid < mediumGrid && mediumGrid < largeGrid)

        val coverMedium = ExploreLayoutMetrics.gridMinCellWidthDp(0.5f, ExploreViewMode.COVER_GRID, isCompactWidth = false)
        assertTrue(coverMedium <= mediumGrid)

        val compactMedium = ExploreLayoutMetrics.gridMinCellWidthDp(0.5f, ExploreViewMode.GRID, isCompactWidth = true)
        assertTrue(compactMedium in 140..176)

        val smallRow = ExploreLayoutMetrics.listRowHeightDp(0f)
        val largeRow = ExploreLayoutMetrics.listRowHeightDp(1f)
        assertTrue(smallRow in 76..92)
        assertTrue(largeRow > smallRow + 40)
    }

    @Test
    fun smoothWheelScrollResetsOppositeResidualAndDecaysFrameRateIndependently() {
        val boosted = DesktopDragScrollMath.wheelDeltaPx(scrollDeltaY = 1f, density = 2f)
        assertEquals(76f, boosted, 0.01f)

        val accumulated = DesktopDragScrollMath.accumulateWheelTarget(120f, 80f)
        assertEquals(200f, accumulated, 0.01f)

        val reversed = DesktopDragScrollMath.accumulateWheelTarget(200f, -60f)
        assertEquals(-60f, reversed, 0.01f)

        val step120Hz = DesktopDragScrollMath.smoothStepPx(100f, 1f / 120f)
        val step60Hz = DesktopDragScrollMath.smoothStepPx(100f, 1f / 60f)
        assertTrue(step120Hz > 0f && step120Hz < step60Hz && step60Hz < 100f)
        assertEquals(0.2f, DesktopDragScrollMath.smoothStepPx(0.2f, 1f / 120f), 0.001f)
    }
}
