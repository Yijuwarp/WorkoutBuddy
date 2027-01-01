package com.example.workoutbuddy.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.workoutbuddy.R

internal val MUSCLE_GROUP_DRAWINGS = mapOf(
    "Chest" to R.drawable.ic_muscle_chest,
    "Shoulders" to R.drawable.ic_muscle_shoulders,
    "Traps" to R.drawable.ic_muscle_traps,
    "Back" to R.drawable.ic_muscle_back,
    "Lats" to R.drawable.ic_muscle_lats,
    "Biceps" to R.drawable.ic_muscle_biceps,
    "Triceps" to R.drawable.ic_muscle_triceps,
    "Core" to R.drawable.ic_muscle_core,
    "Glutes" to R.drawable.ic_muscle_glutes,
    "Quads" to R.drawable.ic_muscle_quads,
    "Hamstrings" to R.drawable.ic_muscle_hamstrings,
    "Calves" to R.drawable.ic_muscle_calves,
    "Full Body" to R.drawable.ic_muscle_full_body,
    "Cardio" to R.drawable.ic_muscle_cardio
)

/** Close-up of a muscle group with the muscle in red. Always shown next to the group's name. */
@Composable
fun MuscleGroupAnatomicalIcon(muscleGroup: String, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    Image(
        painter = painterResource(MUSCLE_GROUP_DRAWINGS[muscleGroup] ?: R.drawable.ic_muscle_full_body),
        contentDescription = null,
        modifier = modifier.size(size).clip(CircleShape)
    )
}
