package com.example.workoutbuddy.plan

import com.example.workoutbuddy.data.Difficulty
import com.example.workoutbuddy.data.Frequency
import com.example.workoutbuddy.data.database.ExerciseEntity
import com.example.workoutbuddy.viewmodel.SelectionRules
import com.example.workoutbuddy.viewmodel.WorkoutProgressionHelper
import com.example.workoutbuddy.viewmodel.exercisePools
import com.example.workoutbuddy.viewmodel.isExerciseAvailable
import com.example.workoutbuddy.viewmodel.selectWorkoutExercises
import kotlin.random.Random

/** The lifts kept for a whole plan. [options] are in order of preference. */
enum class MainLift(val options: List<String>) {
    SQUAT(listOf("Barbell Back Squat", "Leg Press", "Dumbbell Squat", "Goblet Squat", "Dumbbell Step-ups", "Bodyweight Squats")),
    HINGE(listOf("Romanian Deadlift", "Dumbbell Romanian Deadlift", "Hip Thrust", "Glute Bridge")),
    BENCH(listOf("Barbell Bench Press", "Dumbbell Bench Press", "Push-ups")),
    OVERHEAD(listOf("Barbell Overhead Press", "Dumbbell Shoulder Press", "Pike Push-ups")),
    ROW(listOf("Barbell Row", "Seated Cable Row", "Dumbbell Row", "Inverted Row")),
    PULL_DOWN(listOf("Lat Pulldown", "Pull-ups", "Chin-ups"))
}

object PlanExercises {
    private const val MAX_PER_MUSCLE = 2

    /**
     * The exercise to use for a main lift, or null when nothing suits the user's equipment.
     * One marked Always wins. If every option is above the difficulty setting, the easiest is used:
     * there is no easy press, row or pulldown, and a plan without them would miss half the body.
     */
    fun chooseMainLift(lift: MainLift, all: List<ExerciseEntity>, rules: SelectionRules): ExerciseEntity? {
        val byName = all.associateBy { it.name }
        val possible = lift.options.mapNotNull { byName[it] }
            .filter { isExerciseAvailable(it, rules.equipment) && rules.preferences[it.id] != Frequency.NEVER }
        return possible.find { rules.preferences[it.id] == Frequency.ALWAYS }
            ?: possible.find { tier(it) <= rules.difficulty.tier }
            ?: possible.minByOrNull { tier(it) }
    }

    private fun tier(exercise: ExerciseEntity) = (Difficulty.fromName(exercise.difficulty) ?: Difficulty.MEDIUM).tier

    /** Exercises that suit a workout of this kind, before equipment and preferences. */
    fun fits(kind: PlanKind, exercise: ExerciseEntity): Boolean = when {
        kind == PlanKind.CARDIO -> exercise.type == "CARDIO" || isFullBody(exercise)
        else -> exercise.category in kind.pools || isFullBody(exercise) || exercise.type == "CARDIO"
    }

    private fun isFullBody(exercise: ExerciseEntity) =
        exercise.category == "FULL_BODY" || exercise.bodyPart.contains("Full Body", ignoreCase = true)

    /** Picks a workout's exercises: main lifts first, then extras that change every time. */
    fun choose(
        kind: PlanKind,
        goal: PlanGoal,
        lengthMinutes: Int,
        mainLifts: Map<MainLift, ExerciseEntity>,
        all: List<ExerciseEntity>,
        rules: SelectionRules,
        rng: Random = Random.Default
    ): List<Int> {
        val (pool, cardioPool) = exercisePools(kind.category, all)
        if (kind == PlanKind.CARDIO) {
            val (count, cardioCount) = WorkoutProgressionHelper.cardioWorkoutSizing(lengthMinutes)
            return selectWorkoutExercises(pool, cardioPool, rules, count, Int.MAX_VALUE, cardioCount, rng = rng)
        }

        // Only losing fat ends with cardio; otherwise that time goes to another lift.
        val (lifts, cardio) = WorkoutProgressionHelper.workoutSizing(lengthMinutes)
        val finisher = if (goal == PlanGoal.LOSE_FAT) 1 else 0
        val count = if (finisher == 1) lifts else lifts + cardio

        val main = kind.mainLifts.mapNotNull { mainLifts[it] }.take(count)
        val planLifts = mainLifts.values.map { it.id }.toSet()
        val (fullBody, focused) = all
            .filter { it.type != "CARDIO" && fits(kind, it) && it !in main }
            .filter { it.id !in planLifts || rules.preferences[it.id] == Frequency.ALWAYS }
            .partition { isFullBody(it) }
        // Jumping jacks and the like only fill in when there aren't enough proper exercises.
        val alwaysFullBody = fullBody.filter { rules.preferences[it.id] == Frequency.ALWAYS }
        val picked = main.map { it.id } + selectWorkoutExercises(
            focused + alwaysFullBody, emptyList(), rules, count - main.size, MAX_PER_MUSCLE, cardioCount = 0, alreadyPicked = main, rng = rng
        )
        // With little equipment a muscle can run out. A full body day then borrows other lifts first.
        val spare = if (kind.category == "FULL_BODY") all.filter { it.category in PlanKind.FULL.pools && it.type != "CARDIO" && it.id !in planLifts } else emptyList()
        val filled = listOf(spare, fullBody).fold(picked) { soFar, fillers ->
            if (soFar.size >= count) soFar else soFar + selectWorkoutExercises(
                fillers.filter { it.id !in soFar && rules.preferences[it.id] != Frequency.ALWAYS }, emptyList(), rules, count - soFar.size, MAX_PER_MUSCLE, cardioCount = 0, rng = rng
            )
        }
        val cardioPicks = selectWorkoutExercises(emptyList(), cardioPool, rules, 0, MAX_PER_MUSCLE, finisher, rng = rng)
        return (filled + cardioPicks).distinct()
    }
}
