package com.hentaichan.app.presentation.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

val ExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

object ExpressiveShapeTokens {
    val Pill = CircleShape
    val OrganicSquircle = RoundedCornerShape(28.dp)
    val ExtraLargeCard = RoundedCornerShape(32.dp)
    val AsymmetricMediaCard = RoundedCornerShape(
        topStart = 36.dp,
        topEnd = 24.dp,
        bottomEnd = 36.dp,
        bottomStart = 24.dp,
    )
}
