package com.example.workoutbuddy.plan

import com.example.workoutbuddy.data.database.DatabaseInitializer
import com.example.workoutbuddy.data.database.LoggedSet
import com.example.workoutbuddy.data.database.WorkoutSetEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecoveryTest {

    private val day = 86_400_000L
    private val now = 20_000 * day
    private val seeds = DatabaseInitializer.getSeedExercises().associateBy { it.name }

    private fun sets(name: String, count: Int = 3, reps: Int = 10, at: Long = now, workoutId: Long = at, minutes: Int? = null) = List(count) {
        LoggedSet(
            WorkoutSetEntity(workoutId = workoutId, exerciseId = 1, setNumber = it + 1, weight = 40.0, reps = reps, time = minutes?.times(60), recommendedWeight = 40.0, recommendedReps = 10, isCompleted = true),
            at, seeds.getValue(name)
        )
    }

    private fun fatigue(vararg sets: List<LoggedSet>) = Recovery.fatigueByMuscle(sets.toList().flatten())

    private fun Map<String, MuscleFatigue>.pct(muscle: String) = this[muscle]?.fatiguePct ?: 0.0

    @Test
    fun aTypicalSessionTakesTwoDays() {
        val result = fatigue(sets("Barbell Bench Press"), sets("Cable Chest Fly"))
        assertEquals(60.0, result.pct("Chest"), 0.001)
        assertEquals(15.0, result.pct("Triceps"), 0.001)
        assertEquals(15.0, result.pct("Shoulders"), 0.001)
        assertEquals(now + 2 * day, Recovery.readyAt(result.getValue("Chest")))
    }

    @Test
    fun harderAndEasierSetsCountForMoreAndLessWithinLimits() {
        assertEquals(36.0, fatigue(sets("Barbell Row", reps = 12)).pct("Back"), 0.001)
        assertEquals(15.0, fatigue(sets("Barbell Row", reps = 1)).pct("Back"), 0.001)
        assertEquals(45.0, fatigue(sets("Barbell Row", reps = 99)).pct("Back"), 0.001)
    }

    @Test
    fun noWorkoutKeepsAMuscleWaitingThreeDays() {
        val result = fatigue(sets("Barbell Row", count = 10, reps = 20))
        assertEquals(75.0, result.pct("Back"), 0.001)
        assertTrue(Recovery.readyAt(result.getValue("Back")) < now + 3 * day)
    }

    @Test
    fun workoutsAddUpAndRecoverInBetween() {
        // 60 two days ago leaves 20, plus 30 today.
        val result = fatigue(sets("Barbell Row", at = now), sets("Barbell Row", count = 6, at = now - 2 * day))
        assertEquals(50.0, result.pct("Back"), 0.001)
        assertEquals(now, result.getValue("Back").lastUpdatedAt)
        assertEquals(30.0, Recovery.remaining(result.getValue("Back"), now + day), 0.001)
        assertEquals(0.0, Recovery.remaining(result.getValue("Back"), now + 9 * day), 0.001)
    }

    @Test
    fun drainIsWhatOneWorkoutTookFromWhatWasLeft() {
        // 60 two days ago leaves 20, and what came later doesn't count.
        val all = sets("Barbell Row", at = now) + sets("Barbell Row", count = 6, at = now - 2 * day) + sets("Barbell Row", at = now + day)
        val drain = Recovery.drain(all, now)
        assertEquals(listOf("Back", "Biceps"), drain.keys.toList())
        assertEquals(80.0, drain.getValue("Back").beforePct, 0.001)
        assertEquals(50.0, drain.getValue("Back").afterPct, 0.001)
        assertEquals(emptyMap<String, Drain>(), Recovery.drain(all, 5L))
    }

    @Test
    fun causesAreTheWorkoutsSinceTheMuscleWasRested() {
        val all = sets("Barbell Row", at = now - 9 * day) + sets("Barbell Row", count = 6, at = now - 2 * day) + sets("Lat Pulldown", at = now)
        val back = Recovery.overview(all, listOf("Back")).muscles.getValue("Back")
        assertEquals(listOf(mapOf("Lat Pulldown" to 3), mapOf("Barbell Row" to 6)), back.causes.map { it.sets })
        assertEquals(50.0, back.fatigue.fatiguePct, 0.001)
    }

    @Test
    fun aMuscleOtherWorkoutsPassByIsLeftOut() {
        fun leftOut(vararg sets: List<LoggedSet>) = Recovery.overview(sets.toList().flatten(), listOf("Back", "Calves", "Chest")).leftOut
        val rows = listOf(9, 6, 3, 0).map { sets("Barbell Row", at = now - it * day) }.toTypedArray()
        // Never trained comes before trained long ago.
        assertEquals(listOf("Chest", "Calves"), leftOut(*rows, sets("Running", count = 1, minutes = 20, at = now - 12 * day)))
        assertEquals(listOf("Chest"), leftOut(*rows, sets("Running", count = 1, minutes = 20, at = now - 4 * day)))
        // Coming back from a break leaves nothing out.
        assertEquals(emptyList<String>(), leftOut(sets("Barbell Bench Press", at = now - 20 * day), sets("Barbell Row", at = now)))
        assertEquals(emptyList<String>(), leftOut())
    }

    @Test
    fun cardioTiresLegsByHowLongItLasted() {
        assertEquals(20.0, fatigue(sets("Cycling", count = 1, minutes = 20)).pct("Quads"), 0.001)
        assertEquals(40.0, fatigue(sets("Running", count = 1, minutes = 90)).pct("Calves"), 0.001)
    }

    @Test
    fun helpersGoToTheRightMuscles() {
        fun muscles(name: String) = fatigue(sets(name)).keys
        assertEquals(setOf("Quads", "Glutes"), muscles("Leg Press"))
        assertEquals(setOf("Hamstrings"), muscles("Leg Curl (Machine)"))
        assertEquals(setOf("Back", "Biceps"), muscles("Lat Pulldown"))
        assertEquals(setOf("Triceps", "Chest", "Shoulders"), muscles("Close-Grip Bench Press"))
        assertEquals(setOf("Shoulders", "Triceps"), muscles("Pike Push-ups"))
        assertEquals(setOf("Hamstrings", "Glutes"), muscles("Romanian Deadlift"))
        assertEquals(setOf("Biceps"), muscles("Hammer Curls"))
    }
}
