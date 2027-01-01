package com.example.workoutbuddy

import com.example.workoutbuddy.data.Equipment
import com.example.workoutbuddy.data.database.DatabaseInitializer
import com.example.workoutbuddy.data.database.ExerciseEntity
import com.example.workoutbuddy.data.database.UserProfileEntity
import com.example.workoutbuddy.data.database.WorkoutSetEntity
import com.example.workoutbuddy.viewmodel.SetRecommendation
import com.example.workoutbuddy.viewmodel.TargetReason
import com.example.workoutbuddy.viewmodel.WorkoutProgressionHelper as Helper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationAndDecayTest {

    private val day = 86_400_000L
    private val seeds = DatabaseInitializer.getSeedExercises().associateBy { it.name }

    private fun seed(name: String): ExerciseEntity = seeds.getValue(name)

    private fun set(weight: Double? = null, reps: Int? = null, time: Int? = null, distance: Double? = null) =
        WorkoutSetEntity(workoutId = 1, exerciseId = 1, setNumber = 1, weight = weight, reps = reps, time = time, distance = distance, isCompleted = true)

    private fun recommend(name: String, last: List<WorkoutSetEntity>, lastScore: Double? = 100.0, score: Double = 100.0): SetRecommendation =
        Helper.recommendSet(seed(name), listOf(last), lastScore, lastScore, score, score, bodyWeight = 75.0)

    // --- Exercise split ---

    @Test
    fun splitExercisesHaveABodyweightAndADumbbellVersion() {
        val pairs = mapOf(
            "Walking Lunges" to "Dumbbell Walking Lunges",
            "Reverse Lunge" to "Dumbbell Reverse Lunge",
            "Standing Calf Raise" to "Dumbbell Calf Raise",
            "Step-ups" to "Dumbbell Step-ups"
        )
        for ((bodyweight, dumbbell) in pairs) {
            assertFalse(bodyweight, seed(bodyweight).usesWeight)
            assertEquals(bodyweight, "", seed(bodyweight).equipment)
            assertFalse(bodyweight, seed(bodyweight).howToSteps.contains("dumbbell", ignoreCase = true))
            assertTrue(dumbbell, seed(dumbbell).usesWeight)
            assertEquals(dumbbell, Equipment.DUMBBELL.id, seed(dumbbell).equipment)
        }
    }

    @Test
    fun everyWeightlessNameIsARealExercise() {
        assertEquals(emptySet<String>(), DatabaseInitializer.WEIGHTLESS_LIFT_NAMES - seeds.keys)
    }

    // --- Recommendations ---

    @Test
    fun bodyweightLiftNeverGetsWeight() {
        assertEquals(SetRecommendation(weight = 0.0, reps = 10), recommend("Step-ups", emptyList()))
        // It keeps adding reps without a cap, and weight logged before the split is ignored.
        assertEquals(SetRecommendation(weight = 0.0, reps = 16, reason = TargetReason.REP_UP), recommend("Step-ups", listOf(set(7.5, 15), set(0.0, 15))))
    }

    @Test
    fun detrainedLiftsComeDown() {
        assertEquals(SetRecommendation(weight = 65.0, reps = 9, reason = TargetReason.TIME_OFF), recommend("Barbell Row", listOf(set(80.0, 10)), score = 80.0))
        assertEquals(SetRecommendation(weight = 0.0, reps = 10, reason = TargetReason.TIME_OFF), recommend("Push-ups", listOf(set(0.0, 12)), score = 80.0))
    }

    @Test
    fun detrainedTargetsNeverExceedLastTime() {
        assertEquals(SetRecommendation(weight = 1.0, reps = 3, reason = TargetReason.TIME_OFF), recommend("Barbell Row", listOf(set(1.0, 3)), score = 97.0))
    }

    @Test
    fun detrainedCardioAndHoldsComeDown() {
        val run = recommend("Running", listOf(set(time = 1800, distance = 5.0)), score = 80.0)
        assertEquals(4.0, run.distance!!, 0.001)
        assertEquals(1440, run.time)
        assertEquals(45, recommend("Plank", listOf(set(time = 60)), score = 80.0).time)
        assertEquals(60, recommend("Plank", listOf(set(time = 60))).time)
    }

    // --- Decay ---

    @Test
    fun noDecayInsideGracePeriodThenThreePercentOfExcessPerDay() {
        assertEquals(150.0, Helper.decayScore(150.0, 90.0, 0L, 0L, 5 * day), 0.0001)
        assertEquals(90.0 + 60.0 * 0.97, Helper.decayScore(150.0, 90.0, 0L, 0L, 6 * day), 0.0001)
        assertEquals(90.0, Helper.decayScore(150.0, 90.0, 0L, 0L, 2000 * day), 0.0001)
        assertEquals(70.0, Helper.decayScore(70.0, 90.0, 0L, 0L, 50 * day), 0.0001)
    }

    private val profile = UserProfileEntity(
        nickname = "Sam", age = 25, height = 175.0, weight = 70.0, gender = "Male",
        strengthScore = 150.0, staminaScore = 150.0,
        lastStrengthActivityAt = day, lastStaminaActivityAt = day, lastStrengthDecayAt = day, lastStaminaDecayAt = day
    )

    @Test
    fun openingTheAppOftenDecaysNoFasterThanOpeningItOnce() {
        var often = profile
        for (hour in 1..(20 * 24)) often = Helper.applyScoreDecay(often, day + hour * 3_600_000L)
        val once = Helper.applyScoreDecay(profile, 21 * day)
        assertTrue(once.strengthScore < 150.0)
        assertEquals(once.strengthScore, often.strengthScore, 0.0001)
        assertEquals(once.staminaScore, often.staminaScore, 0.0001)
    }

    @Test
    fun strengthAndStaminaDecaySeparately() {
        val cardioOnly = Helper.applyScoreDecay(profile.copy(lastStaminaActivityAt = 20 * day), 21 * day)
        assertEquals(150.0, cardioOnly.staminaScore, 0.0001)
        assertTrue(cardioOnly.strengthScore < 150.0)
    }

    @Test
    fun unsetClocksStartNowInsteadOfDecaying() {
        val now = 20_000 * day
        val result = Helper.applyScoreDecay(
            profile.copy(lastStrengthActivityAt = 0, lastStaminaActivityAt = 0, lastStrengthDecayAt = 0, lastStaminaDecayAt = 0), now
        )
        assertEquals(150.0, result.strengthScore, 0.0001)
        assertEquals(now, result.lastStrengthActivityAt)
    }
}
