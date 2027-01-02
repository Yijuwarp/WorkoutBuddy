package com.example.workoutbuddy.viewmodel

import com.example.workoutbuddy.data.SetField
import com.example.workoutbuddy.data.database.LoggedSet
import com.example.workoutbuddy.data.database.ExerciseEntity
import com.example.workoutbuddy.data.database.WorkoutEntity
import com.example.workoutbuddy.data.database.WorkoutSetEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkoutResultsTest {

    private fun exercise(name: String, type: String = "LIFT", bodyPart: String = "Back", usesWeight: Boolean = true) = ExerciseEntity(
        id = 1, name = name, category = if (type == "CARDIO") "CARDIO" else "PULL", type = type, bodyPart = bodyPart, usesWeight = usesWeight,
        calorieBurnRate = 5.0, description = "", howToSteps = "", impactLevel = "LOW"
    )

    private val row = exercise("Barbell Row")
    private val plank = exercise("Plank", type = "HOLD", bodyPart = "Core", usesWeight = false)
    private val running = exercise("Running", type = "CARDIO", bodyPart = "Cardio", usesWeight = false)

    private fun lift(workout: Long, weight: Double, reps: Int, isPR: Boolean = false) =
        WorkoutSetEntity(workoutId = workout, exerciseId = 1, setNumber = 1, weight = weight, reps = reps, isCompleted = true, isPR = isPR)

    private fun lifts(vararg sets: Pair<Double, Int>) =
        exerciseResult(row, sets.mapIndexed { i, (weight, reps) -> lift(i.toLong(), weight, reps) })!!

    @Test
    fun gainIsMeasuredFromTheFirstWorkout() {
        assertEquals(ExerciseResultSummary(1, "Barbell Row", "60 kg × 8 reps", "+10 kg", ExerciseTrend.UP), lifts(50.0 to 8, 55.0 to 8, 60.0 to 8))
        assertEquals("+2 reps", lifts(50.0 to 8, 50.0 to 9, 50.0 to 10).gain)
        assertEquals("more weight with fewer reps is a gain", "+5 kg", lifts(50.0 to 10, 55.0 to 6).gain)
    }

    @Test
    fun historyGroupsSetsByWorkout() {
        fun on(date: Long, set: WorkoutSetEntity) = LoggedSet(set, date, row)
        val history = exerciseHistory(row, listOf(
            on(100, lift(1, 20.0, 8)), on(100, lift(1, 20.0, 7)), on(100, lift(1, 22.5, 6)),
            on(200, lift(2, 25.0, 6, isPR = true)),
            on(300, lift(3, 20.0, 8)), on(400, lift(4, 20.0, 8)), on(500, lift(5, 20.0, 8))
        ))
        assertEquals(listOf(100L, 200L, 300L, 400L, 500L), history.workouts.map { it.date })
        assertEquals("20 kg × 8, 7 · 22.5 kg × 6", describeSets(row, history.workouts.first().sets))
        assertEquals(25.0, history.best!!.weight!!, 0.0)
        assertEquals("+2.5 kg", history.gain)
        assertEquals(3, history.workoutsSinceRecord)
        assertEquals(SetField.WEIGHT, history.chartField)
    }

    @Test
    fun theChartCountsMoreRepsAsProgress() {
        fun on(date: Long, set: WorkoutSetEntity) = LoggedSet(set, date, row)
        val history = exerciseHistory(row, listOf(
            on(100, lift(1, 7.5, 8)), on(200, lift(2, 7.5, 14)), on(300, lift(3, 20.0, 12)), on(300, lift(3, 22.5, 1))
        ))
        assertEquals(listOf(9.5, 11.0, 28.0), history.workouts.map { history.chartValue(it) })
        assertEquals("the set worth the most, not the heaviest", 20.0, history.chartSet(history.workouts.last()).weight!!, 0.0)
        assertEquals("the best is still what was lifted", 22.5, history.best!!.weight!!, 0.0)

        // Without any weight there is nothing to estimate.
        val bodyweight = exerciseHistory(row, listOf(on(100, lift(1, 0.0, 9))))
        assertEquals(9.0, bodyweight.chartValue(bodyweight.workouts.single()), 0.0)
    }

    @Test
    fun historyOfOtherKindsOfExercise() {
        fun set(time: Int, km: Double? = null) = LoggedSet(WorkoutSetEntity(workoutId = 1, exerciseId = 1, setNumber = 1, time = time, distance = km, isCompleted = true), 0, null)
        val run = exerciseHistory(running, listOf(set(720, 2.1), set(600, 1.8)))
        assertEquals("12:00 · 2.1 km\n10:00 · 1.8 km", describeSets(running, run.workouts.single().sets))
        assertEquals(SetField.DISTANCE, run.chartField)
        assertEquals("without a distance", SetField.TIME, exerciseHistory(running, listOf(set(720))).chartField)
        assertEquals("1:15, 1:05", describeSets(plank, exerciseHistory(plank, listOf(set(75), set(65))).workouts.single().sets))
        val none = exerciseHistory(plank, emptyList())
        assertNull(none.best)
        assertNull(none.gain)
        assertEquals(0, none.workoutsSinceRecord)
    }

    @Test
    fun onlyThreeWorkoutsWithoutProgressCountAsStalled() {
        assertEquals(ExerciseTrend.NEW, lifts(50.0 to 8).trend)
        assertEquals(ExerciseTrend.NEW, lifts(50.0 to 8, 50.0 to 8).trend)
        assertEquals(ExerciseTrend.FLAT, lifts(50.0 to 8, 50.0 to 8, 50.0 to 8).trend)
        assertEquals(ExerciseTrend.FLAT, lifts(40.0 to 8, 50.0 to 8, 50.0 to 8, 50.0 to 8).trend)
        assertEquals(ExerciseTrend.DOWN, lifts(50.0 to 8, 50.0 to 8, 45.0 to 8).trend)
        assertNull(exerciseResult(row, emptyList()))
    }

    @Test
    fun holdsGainTimeAndCardioGainsDistance() {
        fun hold(workout: Long, time: Int) = WorkoutSetEntity(workoutId = workout, exerciseId = 1, setNumber = 1, time = time, isCompleted = true)
        fun run(workout: Long, km: Double, time: Int) = hold(workout, time).copy(distance = km)
        assertEquals("+0:15", exerciseResult(plank, listOf(hold(1, 30), hold(2, 45)))!!.gain)
        assertEquals("+0.5 km", exerciseResult(running, listOf(run(1, 2.0, 900), run(2, 2.5, 1100)))!!.gain)
        assertNull("only faster", exerciseResult(running, listOf(run(1, 2.0, 900), run(2, 2.0, 800)))!!.gain)
    }

    @Test
    fun summaryListsRecordsAndMusclesWithTheMostSetsFirst() {
        val curl = exercise("Dumbbell Bicep Curls", bodyPart = "Biceps")
        val detail = WorkoutDetailState(
            WorkoutEntity(date = 0, category = "PULL", isCompleted = true),
            listOf(
                ExerciseDetailState(curl, listOf(lift(1, 12.0, 10))),
                ExerciseDetailState(row, listOf(lift(1, 50.0, 8), lift(1, 52.5, 8, isPR = true))),
                ExerciseDetailState(running, listOf(lift(1, 0.0, 0)))
            )
        )
        assertEquals(4, detail.setCount)
        assertEquals(listOf("Barbell Row" to "52.5 kg × 8 reps"), detail.records)
        assertEquals(listOf("Back", "Biceps", "Cardio"), detail.muscles)
    }
}
