package com.example.workoutbuddy.data.database

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/** A workout plan: a fixed number of workouts built around a goal. At most one is active. */
@Entity(tableName = "plans")
data class PlanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val goal: String, // PlanGoal name
    val daysPerWeek: Int,
    val split: String, // PlanSplit name
    val totalWorkouts: Int,
    val status: String, // ACTIVE, FINISHED or REPLACED
    val startedAt: Long,
    val finishedAt: Long? = null,
    val startStrengthScore: Double,
    val startStaminaScore: Double,
    val endStrengthScore: Double? = null,
    val endStaminaScore: Double? = null
) {
    companion object {
        const val ACTIVE = "ACTIVE"
        const val FINISHED = "FINISHED"
        const val REPLACED = "REPLACED"
    }
}

/** One workout in a plan's queue. It is done once [completedWorkoutId] is set. */
@Entity(
    tableName = "plan_workouts",
    foreignKeys = [ForeignKey(PlanEntity::class, parentColumns = ["id"], childColumns = ["planId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("planId")]
)
data class PlanWorkoutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val planId: Long,
    val position: Int,
    val kind: String, // PlanKind name
    val exerciseIds: String? = null, // CSV, kept while another workout is open so coming back shows the same ones
    val completedWorkoutId: Long? = null
)

/** The exercise used for a main lift throughout a plan, and where the user was with it at the start. */
@Entity(
    tableName = "plan_main_lifts",
    primaryKeys = ["planId", "lift"],
    foreignKeys = [ForeignKey(PlanEntity::class, parentColumns = ["id"], childColumns = ["planId"], onDelete = ForeignKey.CASCADE)]
)
data class PlanMainLiftEntity(
    val planId: Long,
    val lift: String, // MainLift name
    val exerciseId: Int,
    val startWeight: Double? = null, // null when it had never been done
    val startReps: Int? = null
)

/** A completed set with the exercise and the date and category of its workout. */
data class LoggedSet(
    @Embedded val set: WorkoutSetEntity,
    val workoutDate: Long,
    @Relation(parentColumn = "exerciseId", entityColumn = "id") val exercise: ExerciseEntity?,
    val workoutCategory: String = ""
)
