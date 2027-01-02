package com.example.workoutbuddy.notification

import com.example.workoutbuddy.data.database.WorkoutDao
import java.util.Calendar

class WorkoutTimeAnalyzer(private val dao: WorkoutDao) {

    /** When to remind next: shortly before the user usually starts on that day of the week. */
    fun nextReminderAt(now: Long = System.currentTimeMillis()): Long {
        val starts = dao.getLast100CompletedWorkouts().map { workout ->
            // Workouts are dated by when they were finished.
            Calendar.getInstance().apply { timeInMillis = workout.date - workout.durationInSeconds * 1000 }
        }
        fun reminderOn(daysAhead: Int): Long {
            val day = Calendar.getInstance().apply {
                timeInMillis = now
                add(Calendar.DAY_OF_YEAR, daysAhead)
            }
            val sameWeekday = starts.filter { it.get(Calendar.DAY_OF_WEEK) == day.get(Calendar.DAY_OF_WEEK) }
            val usual = if (sameWeekday.size >= MIN_SAMPLES_FOR_DOW) sameWeekday else starts
            val minuteOfDay = if (usual.isEmpty()) DEFAULT_MINUTE else
                (usual.map { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }.average().toInt() - LEAD_MINUTES_BEFORE).coerceAtLeast(0)
            return day.apply {
                set(Calendar.HOUR_OF_DAY, minuteOfDay / 60)
                set(Calendar.MINUTE, minuteOfDay % 60)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }
        return reminderOn(daysAhead = 0).takeIf { it > now } ?: reminderOn(daysAhead = 1)
    }

    private companion object {
        const val DEFAULT_MINUTE = 8 * 60
        const val LEAD_MINUTES_BEFORE = 5
        const val MIN_SAMPLES_FOR_DOW = 2
    }
}
