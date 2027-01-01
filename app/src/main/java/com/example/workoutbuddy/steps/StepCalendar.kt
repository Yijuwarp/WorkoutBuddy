package com.example.workoutbuddy.steps

import java.util.Calendar
import java.util.TimeZone

const val MS_PER_DAY = 86_400_000L

/** Local dates as whole days since 1 January 1970. java.time would need Android 8. */
object StepCalendar {
    fun dayOf(time: Long, zone: TimeZone = TimeZone.getDefault()): Long = Math.floorDiv(time + zone.getOffset(time), MS_PER_DAY)

    /** When [day] starts. Days can be 23 or 25 hours long, so its end is the start of the next one. */
    fun startOf(day: Long, zone: TimeZone = TimeZone.getDefault()): Long {
        val date = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = day * MS_PER_DAY }
        return Calendar.getInstance(zone).apply {
            clear()
            set(date.get(Calendar.YEAR), date.get(Calendar.MONTH), date.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
    }

    // 1 January 1970 was a Thursday.
    fun isMonday(day: Long): Boolean = Math.floorMod(day + 3, 7L) == 0L
}
