package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

object HarborRadii {
    val Input = 8.dp
    val Chip = 8.dp
    val Button = 12.dp
    val Surface = 16.dp
}

val EmberShapes = Shapes(
    extraSmall = RoundedCornerShape(HarborRadii.Input),
    small = RoundedCornerShape(HarborRadii.Chip),
    medium = RoundedCornerShape(HarborRadii.Button),
    large = RoundedCornerShape(HarborRadii.Surface),
    extraLarge = RoundedCornerShape(HarborRadii.Surface)
)
