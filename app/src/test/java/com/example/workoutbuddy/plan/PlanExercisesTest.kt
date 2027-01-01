package com.example.workoutbuddy.plan

import com.example.workoutbuddy.data.Difficulty
import com.example.workoutbuddy.data.Equipment
import com.example.workoutbuddy.data.Frequency
import com.example.workoutbuddy.data.database.DatabaseInitializer
import com.example.workoutbuddy.viewmodel.SelectionRules
import com.example.workoutbuddy.viewmodel.WorkoutProgressionHelper
import com.example.workoutbuddy.viewmodel.isExerciseAvailable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PlanExercisesTest {

    private val all = DatabaseInitializer.getSeedExercises().mapIndexed { i, e -> e.copy(id = i + 1) }
    private val byId = all.associateBy { it.id }
    private fun id(name: String) = all.first { it.name == name }.id

    private val gym = Equipment.entries.toSet()
    private val dumbbells = setOf(Equipment.DUMBBELL)

    private fun rules(equipment: Set<Equipment> = gym, difficulty: Difficulty = Difficulty.HARD, vararg prefs: Pair<String, Frequency>) =
        SelectionRules(equipment, difficulty, prefs.associate { (name, freq) -> id(name) to freq })

    private fun lifts(rules: SelectionRules) =
        MainLift.entries.mapNotNull { lift -> PlanExercises.chooseMainLift(lift, all, rules)?.let { lift to it } }.toMap()

    private fun names(rules: SelectionRules) = lifts(rules).mapValues { it.value.name }

    private fun choose(kind: PlanKind, rules: SelectionRules, goal: PlanGoal = PlanGoal.STRENGTH, minutes: Int = 45, seed: Int = 1) =
        PlanExercises.choose(kind, goal, minutes, lifts(rules), all, rules, Random(seed)).map { byId.getValue(it) }

    @Test
    fun everyMainLiftOptionExists() {
        assertEquals(emptyList<String>(), MainLift.entries.flatMap { it.options } - all.map { it.name }.toSet())
    }

    @Test
    fun mainLiftsSuitEquipmentAndDifficulty() {
        assertEquals(
            mapOf(
                MainLift.SQUAT to "Barbell Back Squat", MainLift.HINGE to "Romanian Deadlift", MainLift.BENCH to "Barbell Bench Press",
                MainLift.OVERHEAD to "Barbell Overhead Press", MainLift.ROW to "Barbell Row", MainLift.PULL_DOWN to "Lat Pulldown"
            ), names(rules())
        )
        assertEquals(
            mapOf(
                MainLift.SQUAT to "Dumbbell Squat", MainLift.HINGE to "Dumbbell Romanian Deadlift",
                MainLift.BENCH to "Push-ups", MainLift.OVERHEAD to "Dumbbell Shoulder Press"
            ), names(rules(dumbbells, Difficulty.MEDIUM))
        )
        assertEquals(
            mapOf(
                MainLift.SQUAT to "Bodyweight Squats", MainLift.HINGE to "Glute Bridge",
                MainLift.BENCH to "Push-ups", MainLift.OVERHEAD to "Pike Push-ups"
            ), names(rules(emptySet(), Difficulty.EASY))
        )
    }

    @Test
    fun beginnersStillGetEveryMainLift() {
        val easy = names(rules(gym, Difficulty.EASY))
        assertEquals("Dumbbell Step-ups", easy[MainLift.SQUAT])
        assertEquals("Dumbbell Bench Press", easy[MainLift.BENCH])
        assertEquals("Lat Pulldown", easy[MainLift.PULL_DOWN])
        assertEquals(MainLift.entries.toSet(), easy.keys)
    }

    @Test
    fun neverAndAlwaysDecideMainLifts() {
        assertEquals("Leg Press", names(rules(prefs = arrayOf("Barbell Back Squat" to Frequency.NEVER)))[MainLift.SQUAT])
        assertEquals("Pull-ups", names(rules(prefs = arrayOf("Pull-ups" to Frequency.ALWAYS)))[MainLift.PULL_DOWN])
    }

    @Test
    fun everyWorkoutIsFullAndDoable() {
        for (equipment in listOf(gym, dumbbells, emptySet())) for (difficulty in Difficulty.entries)
            for (kind in PlanKind.entries) for (goal in PlanGoal.entries) for (minutes in listOf(15, 30, 45, 60, 90)) repeat(3) { seed ->
                val rules = rules(equipment, difficulty)
                val what = "$equipment $difficulty $kind $goal $minutes"
                val picked = choose(kind, rules, goal, minutes, seed)
                assertTrue(what, picked.isNotEmpty())
                assertEquals(what, picked.size, picked.distinct().size)
                assertTrue(what, picked.all { isExerciseAvailable(it, rules.equipment) })
                if (kind != PlanKind.CARDIO) {
                    val (lifts, cardio) = WorkoutProgressionHelper.workoutSizing(minutes)
                    val wanted = if (goal == PlanGoal.LOSE_FAT) lifts else lifts + cardio
                    // Without equipment there aren't enough exercises to fill the longest workouts.
                    // Easy has one fewer, as burpees are hard.
                    val possible = if (equipment.isEmpty()) minOf(wanted, if (difficulty == Difficulty.EASY) 4 else 5) else wanted
                    assertTrue("$what ${picked.map { it.name }}", picked.count { it.type != "CARDIO" } in possible..wanted)
                    val main = kind.mainLifts.mapNotNull { lifts(rules)[it] }.take(wanted)
                    assertEquals(what, main, picked.take(main.size))
                }
            }
    }

    @Test
    fun onlyLosingFatEndsWithCardio() {
        for (minutes in listOf(15, 30, 45, 60, 90)) {
            assertEquals(1, choose(PlanKind.PUSH, rules(), PlanGoal.LOSE_FAT, minutes).count { it.type == "CARDIO" })
            assertEquals(0, choose(PlanKind.PUSH, rules(), PlanGoal.STRENGTH, minutes).count { it.type == "CARDIO" })
        }
    }

    @Test
    fun extrasVaryAndStayWithTheWorkout() {
        val workouts = (1..20).map { choose(PlanKind.PUSH, rules(), seed = it) }
        assertTrue(workouts.distinct().size > 5)
        for (workout in workouts) {
            assertEquals(listOf("Barbell Bench Press", "Barbell Overhead Press"), workout.take(2).map { it.name })
            assertTrue(workout.all { it.category == "PUSH" })
        }
        // The plan's other main lifts belong to other days.
        assertFalse((1..50).any { seed -> choose(PlanKind.LOWER, rules(), seed = seed, minutes = 90).any { it.name == "Barbell Bench Press" } })
    }

    @Test
    fun alwaysShowsUpWhereItFits() {
        val rules = rules(prefs = arrayOf("Hammer Curls" to Frequency.ALWAYS, "Burpees" to Frequency.ALWAYS))
        val pull = choose(PlanKind.PULL, rules).map { it.name }
        assertTrue("$pull", "Hammer Curls" in pull && "Burpees" in pull)
        assertFalse("Hammer Curls" in choose(PlanKind.PUSH, rules).map { it.name })
    }
}
