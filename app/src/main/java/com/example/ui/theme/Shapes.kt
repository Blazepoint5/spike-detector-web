package com.example.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

object ClipFinderShapes {
    val Card = RoundedCornerShape(24.dp)
    val SheetTop = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    val Pill = CircleShape
    val Thumbnail = RoundedCornerShape(16.dp)
    val Input = RoundedCornerShape(16.dp)
    val GlossBadge = RoundedCornerShape(14.dp)
}

val AppShapes = Shapes(
    extraSmall = ClipFinderShapes.GlossBadge,
    small = ClipFinderShapes.Input,
    medium = ClipFinderShapes.Card,
    large = ClipFinderShapes.SheetTop,
    extraLarge = ClipFinderShapes.SheetTop
)
