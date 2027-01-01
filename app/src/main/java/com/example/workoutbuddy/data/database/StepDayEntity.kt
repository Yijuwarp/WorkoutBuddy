package com.example.workoutbuddy.data.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** One day of steps. [day] counts local dates from 1 January 1970, so it doesn't move with the time zone. */
@Entity(tableName = "step_days")
data class StepDayEntity(
    @PrimaryKey val day: Long,
    val counted: Int? = null, // from Health Connect or the phone; null when nothing was read for the day
    val correction: Int = 0, // steps the user added, or took away when negative
    val goal: Int = 0, // 0 until the day gets one
    val isOwnGoal: Boolean = false, // worked out from the user's steps, not the starting goal
    val reachedAt: Long? = null, // epoch ms when reaching the goal was counted; kept if the total drops later
    val staminaGiven: Double = 0.0,
    @ColumnInfo(defaultValue = "0") val fromWalks: Int = 0 // steps of timed walks that the source missed
) {
    /** Null when nothing is known about the day. */
    val total: Int? get() = if (counted == null && correction == 0 && fromWalks == 0) null else ((counted ?: 0) + fromWalks + correction).coerceAtLeast(0)
}
