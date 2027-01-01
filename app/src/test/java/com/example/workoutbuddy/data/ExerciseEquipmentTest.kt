package com.example.workoutbuddy.data

import com.example.workoutbuddy.data.Equipment.*
import com.example.workoutbuddy.data.database.DatabaseInitializer
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The equipment every exercise needs, written out by hand from its how-to. Tags are guessed from
 * names, so a new exercise has to be added here too.
 */
class ExerciseEquipmentTest {

    private val expected: Map<String, Set<Equipment>> = listOf(
        setOf(BARBELL, WEIGHT_BENCH) to listOf(
            "Barbell Bench Press", "Incline Barbell Bench Press", "Decline Barbell Bench Press", "Close-Grip Bench Press",
            "Skull Crushers", "Hip Thrust"
        ),
        setOf(BARBELL) to listOf(
            "Barbell Overhead Press", "Barbell Deadlift", "Romanian Deadlift", "Barbell Row", "Barbell Bicep Curl", "T-Bar Row",
            "Shrugs", "Barbell Upright Row", "Barbell Back Squat", "Front Squat", "Barbell Lunge", "Good Mornings", "Sumo Deadlift",
            // The bar sits at hip height in a rack.
            "Inverted Row"
        ),
        setOf(DUMBBELL, WEIGHT_BENCH) to listOf(
            "Dumbbell Bench Press", "Incline Dumbbell Press", "Decline Dumbbell Press", "Dumbbell Fly", "Dumbbell Pullover",
            "Dumbbell Skull Crushers", "Dumbbell Row", "Preacher Curl", "Chest-Supported Row", "Bulgarian Split Squat"
        ),
        // Anything that only needs a seat or a step has no bench tag, as a chair or a stair will do.
        setOf(DUMBBELL) to listOf(
            "Dumbbell Shoulder Press", "Dumbbell Lateral Raises", "Dumbbell Front Raises", "Arnold Press", "Overhead Tricep Extension",
            "Dumbbell Deadlift", "Dumbbell Bicep Curls", "Hammer Curls", "Reverse Fly (Dumbbell)", "Dumbbell Upright Row",
            "Concentration Curl", "Dumbbell Squat", "Goblet Squat", "Dumbbell Walking Lunges", "Dumbbell Reverse Lunge",
            "Dumbbell Calf Raise", "Dumbbell Step-ups", "Dumbbell Romanian Deadlift", "Dumbbell Sumo Deadlift"
        ),
        setOf(CABLE_MACHINE) to listOf(
            "Cable Lateral Raise", "Cable Chest Fly", "Tricep Pushdown (Cable)", "Seated Cable Row", "Face Pulls", "Cable Bicep Curl"
        ),
        setOf(LAT_PULLDOWN_MACHINE) to listOf("Lat Pulldown", "Close-Grip Lat Pulldown"),
        // The leg press machine stands in for weight machines that have no entry of their own.
        setOf(LEG_PRESS_MACHINE) to listOf(
            "Leg Press", "Hack Squat (Machine)", "Leg Curl (Machine)", "Leg Extension (Machine)", "Seated Calf Raise", "Pec Deck Machine"
        ),
        // The pull-up bar stands in for dip bars.
        setOf(PULL_UP_BAR) to listOf("Pull-ups", "Chin-ups", "Dips"),
        setOf(AB_WHEEL) to listOf("Ab Wheel Rollout"),
        // The bike stands in for an elliptical.
        setOf(STATIONARY_BIKE) to listOf("Cycling", "Elliptical Trainer (EFX)"),
        setOf(ROWING_MACHINE) to listOf("Rowing Machine"),
        setOf(JUMP_ROPE) to listOf("Jump Rope"),
        setOf(STAIR_MACHINE) to listOf("Stair Climber"),
        setOf(BATTLE_ROPES) to listOf("Battle Ropes"),
        emptySet<Equipment>() to listOf(
            "Pike Push-ups", "Push-ups", "Plank", "Hollow Body Hold", "Walking Lunges", "Reverse Lunge", "Glute Bridge",
            "Standing Calf Raise", "Bodyweight Squats", "Step-ups", "Side Plank", "Jumping Jacks", "High Knees", "Burpees",
            "Mountain Climbers", "Butt Kicks", "Skater Jumps", "Running", "Walking"
        )
    ).flatMap { (equipment, names) -> names.map { it to equipment } }.toMap()

    @Test
    fun everyExerciseNeedsTheRightEquipment() {
        val actual = DatabaseInitializer.getSeedExercises().associate { it.name to Equipment.parseCsv(it.equipment) }
        assertEquals("exercises listed here", actual.keys, expected.keys)
        val wrong = actual.filter { (name, equipment) -> equipment != expected[name] }
            .map { (name, equipment) -> "$name: expected ${expected[name]} but was $equipment" }
        assertEquals(emptyList<String>(), wrong)
    }
}
