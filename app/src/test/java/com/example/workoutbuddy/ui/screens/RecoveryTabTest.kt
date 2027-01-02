package com.example.workoutbuddy.ui.screens

import com.example.workoutbuddy.plan.MuscleTraining
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class RecoveryTabTest {

    /** January 2027: the 2nd is a Saturday. */
    private fun at(day: Int, hour: Int) = Calendar.getInstance().apply { clear(); set(2027, Calendar.JANUARY, day, hour, 0) }.timeInMillis

    @Test
    fun readyTellsTheDayRatherThanHours() {
        val now = at(2, 9)
        assertEquals("Ready later today", readyText(at(2, 14), now))
        assertEquals("Ready tonight", readyText(at(2, 20), now))
        assertEquals("Ready tomorrow", readyText(at(3, 1), now))
        assertEquals("Ready Monday", readyText(at(4, 9), now))
    }

    @Test
    fun causesNameTheDayAndTheWorkout() {
        val now = at(2, 20)
        fun title(at: Long, category: String) = causeTitle(MuscleTraining(1, category, at, emptyMap()), now)
        assertEquals("From today’s pull workout", title(at(2, 9), "PULL"))
        assertEquals("From yesterday’s lower body workout", title(at(1, 23), "LOWER_BODY"))
        assertEquals("From today’s workout", title(at(2, 9), ""))
    }
}
