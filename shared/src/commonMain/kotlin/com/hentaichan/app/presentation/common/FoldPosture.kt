package com.hentaichan.app.presentation.common

import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.compositionLocalOf

enum class FoldPostureType {
    NORMAL,
    BOOK,
    TABLETOP,
}

data class FoldPosture(
    val type: FoldPostureType = FoldPostureType.NORMAL,
    val isUnfoldedWidth: Boolean = false,
    val windowWidthDp: Int = 0,
    val windowHeightDp: Int = 0,
    val hingeWidthDp: Float = 0f,
    val hingeHeightDp: Float = 0f,
    val hingeLeftDp: Float = 0f,
    val hingeTopDp: Float = 0f,
    val isSeparating: Boolean = false,
) {
    val isBookPosture: Boolean
        get() = type == FoldPostureType.BOOK

    val isTabletopPosture: Boolean
        get() = type == FoldPostureType.TABLETOP

    val isLandscape: Boolean
        get() = windowWidthDp > 0 && windowHeightDp > 0 && windowWidthDp > windowHeightDp

    val supportsTwoPane: Boolean
        get() = when {
            isBookPosture -> true
            !isUnfoldedWidth -> false
            windowWidthDp <= 0 || windowHeightDp <= 0 -> true
            windowWidthDp >= EXPANDED_TWO_PANE_WIDTH_DP -> true
            isLandscape && windowWidthDp >= LANDSCAPE_TWO_PANE_WIDTH_DP -> true
            else -> false
        }

    val supportsAutoDoublePage: Boolean
        get() = isBookPosture || (isUnfoldedWidth && (isLandscape || (windowWidthDp == 0 && windowHeightDp == 0)))

    companion object {
        const val LANDSCAPE_TWO_PANE_WIDTH_DP = 720
        const val EXPANDED_TWO_PANE_WIDTH_DP = 840
    }
}

object FoldPostureCalculator {

    fun widthSizeClassForDp(widthDp: Int): WindowWidthSizeClass = when {
        widthDp >= 840 -> WindowWidthSizeClass.Expanded
        widthDp >= 600 -> WindowWidthSizeClass.Medium
        else -> WindowWidthSizeClass.Compact
    }

    fun fromWindowSize(
        windowWidthDp: Int,
        windowHeightDp: Int,
    ): FoldPosture {
        val safeW = windowWidthDp.coerceAtLeast(0)
        val safeH = windowHeightDp.coerceAtLeast(0)
        val widthClass = widthSizeClassForDp(safeW)
        return FoldPosture(
            type = FoldPostureType.NORMAL,
            isUnfoldedWidth = widthClass != WindowWidthSizeClass.Compact,
            windowWidthDp = safeW,
            windowHeightDp = safeH,
        )
    }

    fun fromMetrics(
        isUnfoldedWidth: Boolean,
        isHalfOpened: Boolean,
        isVerticalHinge: Boolean,
        isSeparating: Boolean,
        hingeWidthDp: Float,
        hingeHeightDp: Float,
        hingeLeftDp: Float = 0f,
        hingeTopDp: Float = 0f,
        windowWidthDp: Int = 0,
        windowHeightDp: Int = 0,
    ): FoldPosture {
        val type = when {
            isHalfOpened && isVerticalHinge -> FoldPostureType.BOOK
            isHalfOpened && !isVerticalHinge -> FoldPostureType.TABLETOP
            isSeparating && isVerticalHinge -> FoldPostureType.BOOK
            else -> FoldPostureType.NORMAL
        }
        return FoldPosture(
            type = type,
            isUnfoldedWidth = isUnfoldedWidth,
            windowWidthDp = windowWidthDp.coerceAtLeast(0),
            windowHeightDp = windowHeightDp.coerceAtLeast(0),
            hingeWidthDp = hingeWidthDp.coerceAtLeast(0f),
            hingeHeightDp = hingeHeightDp.coerceAtLeast(0f),
            hingeLeftDp = hingeLeftDp.coerceAtLeast(0f),
            hingeTopDp = hingeTopDp.coerceAtLeast(0f),
            isSeparating = isSeparating,
        )
    }
}

val LocalFoldPosture = compositionLocalOf { FoldPosture() }
