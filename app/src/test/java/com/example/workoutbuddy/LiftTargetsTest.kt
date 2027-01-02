package com.example.workoutbuddy

import com.example.workoutbuddy.data.OwnedWeights
import com.example.workoutbuddy.data.ownedWeights
import com.example.workoutbuddy.data.database.DatabaseInitializer
import com.example.workoutbuddy.data.database.WorkoutSetEntity
import com.example.workoutbuddy.viewmodel.SetRecommendation
import com.example.workoutbuddy.viewmodel.TargetReason
import com.example.workoutbuddy.viewmodel.WorkoutProgressionHelper
import org.junit.Assert.assertEquals
import org.junit.Test

/** Every row of the weights table in the workout plan. Sessions are newest first. */
class LiftTargetsTest {

    private val seeds = DatabaseInitializer.getSeedExercises().associateBy { it.name }

    private fun target(name: String, vararg sessions: List<WorkoutSetEntity>, main: Boolean = false, owned: OwnedWeights = OwnedWeights.Any): SetRecommendation =
        WorkoutProgressionHelper.recommendSet(
            seeds.getValue(name), sessions.toList(), 100.0, 100.0, 100.0, 100.0, bodyWeight = 75.0, isMainLift = main, owned = owned
        )

    private fun sets(weight: Double, vararg reps: Int, target: Int? = null) =
        reps.map { WorkoutSetEntity(workoutId = 1, exerciseId = 1, setNumber = 1, weight = weight, reps = it, recommendedReps = target, isCompleted = true) }

    private val skipped = WorkoutSetEntity(workoutId = 1, exerciseId = 1, setNumber = 3, recommendedWeight = 80.0, recommendedReps = 8)

    private fun expect(weight: Double, reps: Int, reason: TargetReason, actual: SetRecommendation) =
        assertEquals(SetRecommendation(weight = weight, reps = reps, reason = reason), actual)

    @Test
    fun weightGoesUpAfterTwoFullWorkoutsInARow() {
        val full = sets(80.0, 8, 8, 8)
        expect(85.0, 6, TargetReason.WEIGHT_UP, target("Barbell Back Squat", full, full, main = true))
        expect(85.0, 6, TargetReason.WEIGHT_UP, target("Romanian Deadlift", full, full, main = true))
        expect(82.5, 6, TargetReason.WEIGHT_UP, target("Barbell Bench Press", full, full, main = true))
        expect(82.5, 6, TargetReason.WEIGHT_UP, target("Dumbbell Romanian Deadlift", full, full, main = true))
        expect(12.5, 8, TargetReason.WEIGHT_UP, target("Hammer Curls", sets(10.0, 12, 12, 13), sets(10.0, 12, 12, 12)))
    }

    @Test
    fun oneFullWorkoutHoldsTheWeight() {
        val full = sets(80.0, 8, 8, 8)
        expect(80.0, 8, TargetReason.ONE_MORE_TO_GO_UP, target("Barbell Row", full, main = true))
        expect(80.0, 8, TargetReason.ONE_MORE_TO_GO_UP, target("Barbell Row", full, sets(80.0, 8, 8, 7), main = true))
        // The earlier one was lighter, so this is the first at this weight.
        expect(80.0, 8, TargetReason.ONE_MORE_TO_GO_UP, target("Barbell Row", full, sets(77.5, 8, 8, 8), main = true))
    }

    @Test
    fun insideTheRangeAimsForTheTop() {
        expect(80.0, 8, TargetReason.KEEP_GOING, target("Barbell Row", sets(80.0, 8, 7, 6), main = true))
        expect(80.0, 12, TargetReason.KEEP_GOING, target("Barbell Row", sets(80.0, 8, 8, 8)))
    }

    @Test
    fun aSkippedSetMeansTheTargetWasNotMet() {
        val cutShort = sets(80.0, 8, 8) + skipped
        expect(80.0, 6, TargetReason.KEEP_GOING, target("Barbell Row", cutShort, sets(80.0, 8, 8, 8), main = true))
    }

    @Test
    fun weightComesDownOnlyAfterFallingShortTwice() {
        val short = sets(80.0, 6, 5, 4)
        expect(80.0, 6, TargetReason.KEEP_GOING, target("Barbell Row", short, sets(80.0, 7, 7, 7), main = true))
        expect(77.5, 6, TargetReason.WEIGHT_DOWN, target("Barbell Row", short, short, main = true))
        expect(2.5, 8, TargetReason.KEEP_GOING, target("Hammer Curls", sets(2.5, 5), sets(2.5, 5)))
    }

    @Test
    fun theWeightOfMostSetsDecides() {
        expect(80.0, 8, TargetReason.ONE_MORE_TO_GO_UP,
            target("Barbell Row", sets(80.0, 8, 8) + sets(85.0, 8), main = true))
        // A lighter warm-up set isn't a full set at the working weight.
        expect(80.0, 6, TargetReason.KEEP_GOING, target("Barbell Row", sets(40.0, 8) + sets(80.0, 8, 8), main = true))
    }

    @Test
    fun bodyweightLiftsGoUpARepOrSettleAtWhatWasManaged() {
        expect(0.0, 11, TargetReason.REP_UP, target("Pull-ups", sets(0.0, 10, 10, 11, target = 10), main = true))
        expect(0.0, 10, TargetReason.KEEP_GOING, target("Pull-ups", sets(0.0, 10, 9, 8, target = 10), main = true))
        expect(0.0, 4, TargetReason.KEEP_GOING, target("Pull-ups", sets(0.0, 4, 3, 2, target = 10), main = true))
    }

    private val home = OwnedWeights.parse("5,7.5")

    @Test
    fun onlyOwnedDumbbellsAreSuggested() {
        val curls = "Hammer Curls"
        assertEquals("the nearest to an estimate of 12.5", 7.5, target("Dumbbell Bench Press", owned = home).weight!!, 0.0)
        val full = sets(5.0, 12, 12, 12)
        expect(7.5, 8, TargetReason.WEIGHT_UP, target(curls, full, full, owned = home))
        expect(15.0, 8, TargetReason.WEIGHT_UP, target(curls, full, full, owned = OwnedWeights.parse("5,15")))
        val short = sets(7.5, 7, 6, 5)
        expect(5.0, 8, TargetReason.WEIGHT_DOWN, target(curls, short, short, owned = home))
        expect(5.0, 8, TargetReason.KEEP_GOING, target(curls, sets(5.0, 5), sets(5.0, 5), owned = home))
    }

    @Test
    fun theHeaviestDumbbellGetsMoreReps() {
        expect(7.5, 13, TargetReason.REP_UP, target("Hammer Curls", sets(7.5, 12, 12, 12), owned = home))
        expect(7.5, 15, TargetReason.REP_UP, target("Hammer Curls", sets(7.5, 15, 14, 14), sets(7.5, 13, 13, 13), owned = home))
    }

    @Test
    fun aWeightThatIsGoneMovesToTheNearestOwned() {
        val full = sets(10.0, 12, 12, 12)
        expect(7.5, 12, TargetReason.KEEP_GOING, target("Hammer Curls", full, full, owned = home))
        expect(5.0, 8, TargetReason.KEEP_GOING, target("Hammer Curls", sets(2.5, 12, 12), owned = home))
    }

    @Test
    fun ownedWeightsOnlyLimitDumbbells() {
        assertEquals(home, seeds.getValue("Goblet Squat").ownedWeights(home))
        assertEquals(OwnedWeights.Any, seeds.getValue("Barbell Row").ownedWeights(home))
        assertEquals("5 and 7.5 kg", home.describe())
        assertEquals(OwnedWeights.parse("7.5"), home.toggle(5.0))
    }

    private fun run(time: Int, distance: Double) = listOf(
        WorkoutSetEntity(workoutId = 1, exerciseId = 1, setNumber = 1, time = time, distance = distance, recommendedTime = 1200, recommendedDistance = 3.0, isCompleted = true)
    )

    @Test
    fun cardioGoesUpOnlyAfterTheTargetWasMet() {
        val met = target("Running", run(1200, 3.0))
        assertEquals(3.15, met.distance!!, 0.001)
        assertEquals(1260, met.time)
        assertEquals(TargetReason.CARDIO_UP, target("Running", run(1000, 3.0)).reason) // faster still counts
        val missed = target("Running", run(600, 1.5))
        assertEquals(3.0, missed.distance!!, 0.001)
        assertEquals(1200, missed.time)
        assertEquals(TargetReason.KEEP_GOING, missed.reason)
    }

    @Test
    fun finishingCardioKeepsThePaceAndStopsAtTenMinutes() {
        val short = WorkoutProgressionHelper.shortenCardio(SetRecommendation(time = 1200, distance = 3.0), 600)
        assertEquals(600, short.time)
        assertEquals(1.5, short.distance!!, 0.001)
        assertEquals(300, WorkoutProgressionHelper.shortenCardio(SetRecommendation(time = 300), 600).time)
    }
}
