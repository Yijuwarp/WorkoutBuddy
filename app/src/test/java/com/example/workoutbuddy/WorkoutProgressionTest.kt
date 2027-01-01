package com.example.workoutbuddy

import com.example.workoutbuddy.viewmodel.WorkoutProgressionHelper.progressCardio
import org.junit.Assert.assertEquals
import org.junit.Test

class WorkoutProgressionTest {

    @Test
    fun cardioProgression_increasesDistanceAndTimeByFivePercent() {
        val (distance, time) = progressCardio(2.0, 600)
        assertEquals(2.1, distance!!, 0.001)
        assertEquals(630, time)
    }

    @Test
    fun cardioProgression_holdsPaceConstant() {
        val lastPace = 600.0 / 2.0
        val (distance, time) = progressCardio(2.0, 600)
        val newPace = time / distance!!
        assertEquals(lastPace, newPace, 0.001)
    }
}
