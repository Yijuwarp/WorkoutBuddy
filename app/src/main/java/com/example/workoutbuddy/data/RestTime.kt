package com.example.workoutbuddy.data

const val REST_STEP_SECONDS = 15
const val MIN_REST_SECONDS = 15
const val MAX_REST_SECONDS = 600

/** Rest after a set when the user hasn't chosen their own time for the exercise. */
fun defaultRestSeconds(impactLevel: String): Int = when (impactLevel) {
    "HEAVY" -> 180
    "HIGH" -> 120
    "LOW" -> 30
    else -> 60
}
