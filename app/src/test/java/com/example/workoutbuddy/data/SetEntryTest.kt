package com.example.workoutbuddy.data

import com.example.workoutbuddy.data.database.ExerciseEntity
import com.example.workoutbuddy.data.database.WorkoutSetEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SetEntryTest {

    private fun type(field: SetField, keys: String) = keys.fold(PadText(field)) { pad, key -> pad.press(key) }

    @Test
    fun typesDecimals() {
        assertEquals(81.25, type(SetField.WEIGHT, "81.25").value!!, 0.0)
        assertEquals("0.5", type(SetField.WEIGHT, ".5").display)
        assertEquals("only two decimals", "2.35", type(SetField.DISTANCE, "2.359").display)
        assertEquals("only one point", "1.5", type(SetField.WEIGHT, "1..5").display)
        assertEquals("no leading zero", "7", type(SetField.WEIGHT, "07").display)
    }

    @Test
    fun repsTakeWholeNumbersUpToTheLimit() {
        assertEquals("12", type(SetField.REPS, "1.2").display)
        assertEquals("999", type(SetField.REPS, "9999").display)
    }

    @Test
    fun timesFillInFromTheRight() {
        assertEquals("0:05", type(SetField.TIME, "5").display)
        assertEquals("12:35", type(SetField.TIME, "1235").display)
        assertEquals(755.0, type(SetField.TIME, "1235").value!!, 0.0)
        assertEquals("1:02:05", type(SetField.TIME, "10205").display)
        assertEquals(3725.0, type(SetField.TIME, "10205").value!!, 0.0)
        assertEquals("a sixth digit is ignored", "1:02:05", type(SetField.TIME, "102059").display)
        assertEquals(90.0, type(SetField.TIME, "90").value!!, 0.0)
    }

    @Test
    fun deletingEverythingLeavesNoValue() {
        assertNull(type(SetField.WEIGHT, "8").delete().value)
        assertNull(PadText(SetField.TIME).delete().value)
    }

    @Test
    fun steppingStaysExactAndInRange() {
        var km: Double? = null
        repeat(3) { km = stepValue(SetField.DISTANCE, km, 0.1) }
        assertEquals(0.3, km!!, 0.0)
        assertEquals(0.0, stepValue(SetField.WEIGHT, 1.0, -2.5), 0.0)
        assertEquals(999.0, stepValue(SetField.WEIGHT, 998.0, 2.5), 0.0)
        assertEquals(83.75, stepValue(SetField.WEIGHT, 81.25, 2.5), 0.0)
    }

    @Test
    fun numbersAreShownWithoutRoundingAwayPlates() {
        assertEquals("80", formatNumber(80.0))
        assertEquals("77.5", formatNumber(77.5))
        assertEquals("81.25", formatNumber(81.25))
        assertEquals("0", formatNumber(0.0))
        assertEquals("100", formatNumber(100.0))
    }

    @Test
    fun everyExerciseTypeIsDescribed() {
        val bench = exercise("Barbell Bench Press", "LIFT")
        val pushUps = exercise("Push-ups", "LIFT", usesWeight = false)
        val running = exercise("Running", "CARDIO")
        val rope = exercise("Jump Rope", "CARDIO")
        val plank = exercise("Plank", "HOLD")
        val set = WorkoutSetEntity(
            workoutId = 1, exerciseId = 1, setNumber = 1,
            weight = 80.0, reps = 8, time = 720, distance = 2.1, inclinePct = 1.5
        )
        fun sets(n: Int) = List(n) { set }

        assertEquals("80 kg × 8 reps", describeSet(bench, set.valuesFor(bench)))
        assertEquals("8 reps", describeSet(pushUps, set.valuesFor(pushUps)))
        assertEquals("12:00 · 2.1 km · 1.5%", describeSet(running, set.valuesFor(running)))
        assertEquals("12:00", describeSet(rope, set.valuesFor(rope)))
        assertEquals("3 × 8 · 80 kg", describePlan(bench, sets(3)))
        assertEquals("3 × 8", describePlan(pushUps, sets(3)))
        assertEquals("12:00 · 2.1 km · 1.5%", describePlan(running, sets(1)))
        assertEquals("3 × 12:00", describePlan(plank, sets(3)))
    }

    @Test
    fun suggestedValuesFillInUntilSomethingIsEntered() {
        val bench = exercise("Barbell Bench Press", "LIFT")
        val set = WorkoutSetEntity(workoutId = 1, exerciseId = 1, setNumber = 1, reps = 6, recommendedWeight = 40.0, recommendedReps = 10)
        assertEquals(SetValues(weight = 40.0, reps = 6), set.valuesFor(bench))
    }

    @Test
    fun setsRankLikeRecords() {
        val bench = exercise("Barbell Bench Press", "LIFT")
        val running = exercise("Running", "CARDIO")
        val plank = exercise("Plank", "HOLD")
        assertTrue(compareSets(bench, SetValues(weight = 82.5, reps = 1), SetValues(weight = 80.0, reps = 12)) > 0)
        assertTrue(compareSets(bench, SetValues(weight = 80.0, reps = 9), SetValues(weight = 80.0, reps = 8)) > 0)
        assertTrue("faster wins", compareSets(running, SetValues(time = 600, distance = 2.0), SetValues(time = 700, distance = 2.0)) > 0)
        assertEquals(0, compareSets(plank, SetValues(time = 60), SetValues(time = 60)))
    }

    private fun exercise(name: String, type: String, usesWeight: Boolean = true) = ExerciseEntity(
        id = 1, name = name, type = type, category = "PUSH", bodyPart = "Chest", impactLevel = "MEDIUM",
        description = "", howToSteps = "", youtubeUrl = "", calorieBurnRate = 5.0, usesWeight = usesWeight
    )
}
