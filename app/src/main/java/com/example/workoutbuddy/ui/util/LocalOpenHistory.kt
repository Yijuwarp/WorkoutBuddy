package com.example.workoutbuddy.ui.util

import androidx.compose.runtime.staticCompositionLocalOf

/** Opens the history page of an exercise, given its id, from any screen that shows one. */
val LocalOpenHistory = staticCompositionLocalOf<(Int) -> Unit> { {} }
