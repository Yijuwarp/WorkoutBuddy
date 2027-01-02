package com.example.workoutbuddy

import com.example.workoutbuddy.viewmodel.WorkoutProgressionHelper.deriveRankTier
import com.example.workoutbuddy.viewmodel.WorkoutProgressionHelper.nextRank
import com.example.workoutbuddy.viewmodel.WorkoutProgressionHelper.progressCardio
import com.example.workoutbuddy.viewmodel.WorkoutProgressionHelper.progressThroughRank
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    @Test
    fun rankProgress_followsTheAverageOfBothScores() {
        assertEquals("Silver", deriveRankTier(71.0, 59.0))
        assertEquals(0.25f, progressThroughRank(71.0, 59.0), 0.001f)
        assertEquals("Gold", nextRank("Silver"))
    }

    @Test
    fun legendHasNoNextRankAndAFullBar() {
        assertEquals("Legend", nextRank("Grandmaster"))
        assertNull(nextRank("Legend"))
        assertEquals(1f, progressThroughRank(300.0, 300.0), 0.001f)
    }
}
