package com.example.workoutbuddy.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

// The rest time the user chose for an exercise. Only exercises they changed get a row; the rest
// use the default for their impact level (see defaultRestSeconds). Kept apart from the exercises
// table, whose rows are refreshed from the built-in list on app updates.
@Entity(tableName = "exercise_rest_times")
data class ExerciseRestTimeEntity(
    @PrimaryKey val exerciseId: Int,
    val seconds: Int
)
