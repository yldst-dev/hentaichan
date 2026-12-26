package com.hentaichan.app.presentation.common

import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.compositionLocalOf
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowLayoutInfo

enum class FoldPostureType {
    NORMAL,
    BOOK,
    TABLETOP,
}

data class FoldPosture(
    val type: FoldPostureType = FoldPostureType.NORMAL,
    val isUnfoldedWidth: Boolean = false,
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

    val supportsTwoPane: Boolean
        get() = isUnfoldedWidth || isBookPosture
}

object FoldPostureCalculator {

    fun calculate(
        widthSizeClass: WindowWidthSizeClass,
        layoutInfo: WindowLayoutInfo?,
        density: Float,
    ): FoldPosture {
        val safeDensity = density.coerceAtLeast(1f)
        val isUnfoldedWidth = widthSizeClass != WindowWidthSizeClass.Compact
        val feature = layoutInfo?.displayFeatures
            ?.filterIsInstance<FoldingFeature>()
            ?.firstOrNull()
            ?: return FoldPosture(isUnfoldedWidth = isUnfoldedWidth)

        return fromMetrics(
            isUnfoldedWidth = isUnfoldedWidth,
            isHalfOpened = feature.state == FoldingFeature.State.HALF_OPENED,
            isVerticalHinge = feature.orientation == FoldingFeature.Orientation.VERTICAL,
            isSeparating = feature.isSeparating,
            hingeWidthDp = feature.bounds.width() / safeDensity,
            hingeHeightDp = feature.bounds.height() / safeDensity,
            hingeLeftDp = feature.bounds.left / safeDensity,
            hingeTopDp = feature.bounds.top / safeDensity,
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
            hingeWidthDp = hingeWidthDp.coerceAtLeast(0f),
            hingeHeightDp = hingeHeightDp.coerceAtLeast(0f),
            hingeLeftDp = hingeLeftDp.coerceAtLeast(0f),
            hingeTopDp = hingeTopDp.coerceAtLeast(0f),
            isSeparating = isSeparating,
        )
    }
}

val LocalFoldPosture = compositionLocalOf { FoldPosture() }
