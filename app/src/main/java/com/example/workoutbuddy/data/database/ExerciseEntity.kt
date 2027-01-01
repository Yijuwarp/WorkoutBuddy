package com.example.workoutbuddy.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "exercises")
data class ExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val category: String, // "PUSH", "PULL", "LOWER_BODY"
    val type: String, // "LIFT", "CARDIO", "HOLD"
    val bodyPart: String,
    val calorieBurnRate: Double,
    val description: String,
    val howToSteps: String, // Newline separated steps
    val impactLevel: String, // "HIGH", "MEDIUM", "LOW"
    val youtubeUrl: String = "", // YouTube tutorial link
    val equipment: String = "", // CSV of Equipment ids; empty = bodyweight-only, always available
    val difficulty: String = "MEDIUM", // "EASY", "MEDIUM", "HARD" - see Difficulty enum
    val usesWeight: Boolean = true // false for bodyweight/unloaded lifts (Pull-ups, Push-ups, etc.)
)

/** A lift logged as reps only, with no weight to enter, rank or recommend. */
val ExerciseEntity.isBodyweightLift: Boolean get() = type == "LIFT" && !usesWeight
