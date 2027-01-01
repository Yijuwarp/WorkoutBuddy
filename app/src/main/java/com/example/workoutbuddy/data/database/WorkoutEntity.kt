package com.example.workoutbuddy.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "workouts")
data class WorkoutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: Long, // timestamp
    val category: String, // "PUSH", "PULL", "LOWER_BODY", "UPPER_BODY", "FULL_BODY", "CARDIO"
    val isCompleted: Boolean,
    val totalCalories: Double = 0.0,
    val totalSteps: Int = 0,
    val prCount: Int = 0,
    val durationInSeconds: Long = 0L,
    val totalVolumeKg: Double = 0.0,
    val startingStrengthScore: Double = 100.0,
    val startingStaminaScore: Double = 100.0,
    val intensityScore: Double = 0.0,
    val isStarted: Boolean = false,
    val strengthGain: Double = 0.0,
    val staminaGain: Double = 0.0,
    val planId: Long? = null, // plan that was active when it was finished
    val planWorkoutId: Long? = null // the planned workout it is for; null for a one-off extra
)
