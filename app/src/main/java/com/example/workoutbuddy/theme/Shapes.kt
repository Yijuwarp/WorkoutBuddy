package com.example.workoutbuddy.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/** Cards and fields are softly rounded, dialogs a little more, and buttons are full pills. */
val Shapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

val PillShape = CircleShape
val SheetShape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
