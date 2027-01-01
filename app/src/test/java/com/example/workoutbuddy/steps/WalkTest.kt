package com.example.workoutbuddy.steps

import com.example.workoutbuddy.data.database.ExerciseEntity
import com.example.workoutbuddy.data.database.StepDayEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WalkTest {

    private val minute = 60_000L

    @Test
    fun lateNumbersAreSpreadOverTheTimeTheyCover() {
        val track = StepTrack(startedAt = 10 * minute)
        assertNull(track.between(10 * minute, 20 * minute))
        track.add(2 * minute, 5000) // the last step before starting
        track.add(20 * minute, 6000) // the screen was off all this time
        assertEquals(1000, track.between(10 * minute, 20 * minute))
        assertEquals("the timer ended before the app was opened", 500, track.between(10 * minute, 15 * minute))
        assertEquals(1000, track.between(10 * minute, Long.MAX_VALUE))
        track.add(21 * minute, 40) // can't go back
        assertEquals(1000, track.between(10 * minute, 21 * minute))
    }

    private fun walk(vararg stretches: Walk.Stretch, seconds: Int = 600) = Walk(7, "Walking", seconds, 0.737, stretches.toList())

    @Test
    fun plannedEndLeavesOutPauses() {
        assertEquals(10 * minute, walk(Walk.Stretch(0)).plannedEnd())
        val paused = walk(Walk.Stretch(0, 4 * minute), Walk.Stretch(9 * minute))
        assertEquals(15 * minute, paused.plannedEnd())
        assertEquals(5 * minute, paused.walkedMillis(10 * minute))
        assertEquals(15 * minute, paused.endAt(15 * minute).endedAt)
        assertEquals("pausing keeps its own end", 4 * minute, walk(Walk.Stretch(0, 4 * minute)).endAt(9 * minute).endedAt)
        assertNull(walk(Walk.Stretch(0, 4 * minute)).plannedEnd())
    }

    @Test
    fun distanceIsEstimatedUntilTheUserEntersOne() {
        val walk = walk(Walk.Stretch(0)).copy(plainDistance = 0.8)
        assertEquals(0.8, walk.distance!!, 0.0)
        assertEquals("nothing counted", 0.8, walk.copy(steps = 0).distance!!, 0.0)
        assertEquals(0.74, walk.copy(steps = 1000).distance!!, 0.0)
        assertEquals(1.5, walk.copy(steps = 1000, ownDistance = 1.5).distance!!, 0.0)
    }

    @Test
    fun onlyWalkingAndRunningHaveAStride() {
        fun stride(name: String, type: String = "CARDIO") = ExerciseEntity(
            id = 1, name = name, category = "CARDIO", type = type, bodyPart = "Cardio", usesWeight = false,
            calorieBurnRate = 5.0, description = "", howToSteps = "", impactLevel = "LOW"
        ).strideMeters(178.0)
        assertEquals(0.737, stride("Walking")!!, 0.001)
        assertEquals(0.8, stride("Running")!!, 0.001)
        assertNull(stride("Elliptical"))
        assertNull(stride("Walking Lunges", "LIFT"))
    }

    @Test
    fun aSavedWalkReadsBack() {
        val walk = walk(Walk.Stretch(5, 9), Walk.Stretch(12)).copy(ownDistance = 1.25)
        assertEquals(walk.copy(exerciseName = "", strideMeters = 0.0), WalkTracker.decode(WalkTracker.encode(walk)))
        val done = walk.endAt(20).copy(seconds = 300, plainDistance = 0.4)
        assertEquals(done.copy(exerciseName = "", strideMeters = 0.0), WalkTracker.decode(WalkTracker.encode(done)))
        assertNull(WalkTracker.decode("nonsense"))
    }

    @Test
    fun walksOnlyAddWhatTheSourceMissed() {
        val today = 20_000L
        val rows = StepRules.updateDays(listOf(StepDayEntity(today, counted = 1000, correction = 500, fromWalks = 900)), mapOf(today to 3000), today, today, mapOf(today to 200))
        assertEquals(3700, rows.single { it.day == today }.total)
    }

    private val day = 20_000L
    private val noon = StepCalendar.startOf(day) + 12 * 60 * minute

    @Test
    fun todayLeadsTheSourceOnlyUntilItCatchesUp() {
        val lead = TodayLead()
        lead.onRead(day, 1000, noon)
        lead.onTotal(noon, 50_000, noon)
        assertEquals("steps before listening are the source's", 0, lead.on(day))
        lead.onTotal(noon + minute, 50_100, noon + minute)
        assertEquals(100, lead.on(day))
        lead.onRead(day, 1060, noon + minute)
        assertEquals("still 1,100 in all", 40, lead.on(day))
        lead.onRead(day, 1150, noon + 2 * minute)
        assertEquals(0, lead.on(day))
    }

    @Test
    fun stepsTheSourceNeverCountsAreDropped() {
        val lead = TodayLead()
        lead.onRead(day, 1000, noon)
        lead.onTotal(noon, 50_000, noon)
        lead.onTotal(noon + minute, 50_100, noon + minute)
        lead.onRead(day, 1000, noon + 9 * minute)
        assertEquals(100, lead.on(day))
        lead.onRead(day, 1000, noon + 12 * minute)
        assertEquals(0, lead.on(day))
    }

    @Test
    fun theLeadDoesNotCrossMidnightOrARestart() {
        val lead = TodayLead()
        val late = StepCalendar.startOf(day + 1) - minute
        lead.onRead(day, 1000, late)
        lead.onTotal(late, 50_000, late)
        lead.onTotal(late + 2 * minute, 50_100, late + 2 * minute)
        lead.onRead(day + 1, 20, late + 2 * minute)
        assertEquals(0, lead.on(day + 1))
        lead.onTotal(late + 3 * minute, 50_110, late + 3 * minute)
        assertEquals(10, lead.on(day + 1))
        lead.onTotal(late + 4 * minute, 5, late + 4 * minute) // the phone was restarted
        lead.onTotal(late + 5 * minute, 9, late + 5 * minute)
        assertEquals(true, lead.on(day + 1) in 0..14)
    }
}
