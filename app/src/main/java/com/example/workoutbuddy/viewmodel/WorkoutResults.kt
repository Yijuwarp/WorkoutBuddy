package com.example.workoutbuddy.viewmodel

import com.example.workoutbuddy.plan.Drain
import com.example.workoutbuddy.data.SetField
import com.example.workoutbuddy.data.SetValues
import com.example.workoutbuddy.data.compareSets
import com.example.workoutbuddy.data.database.ExerciseEntity
import com.example.workoutbuddy.data.database.WorkoutEntity
import com.example.workoutbuddy.data.database.WorkoutSetEntity
import com.example.workoutbuddy.data.describeField
import com.example.workoutbuddy.data.describeSet
import com.example.workoutbuddy.data.setFields
import com.example.workoutbuddy.data.valuesFor

data class ExerciseDetailState(val exercise: ExerciseEntity, val sets: List<WorkoutSetEntity>)

/** A finished workout with the sets that were logged, as every summary shows it. */
data class WorkoutDetailState(
    val workout: WorkoutEntity,
    val exerciseDetails: List<ExerciseDetailState>,
    /** What it did to each muscle, the most tired one first. */
    val drain: Map<String, Drain> = emptyMap()
) {
    val setCount: Int = exerciseDetails.sumOf { it.sets.size }

    /** Exercise name and winning set of every record broken. */
    val records: List<Pair<String, String>> = exerciseDetails.flatMap { (exercise, sets) ->
        sets.filter { it.isPR }.map { exercise.name to describeSet(exercise, it.valuesFor(exercise)) }
    }

    /** The muscles trained, the most tired or else those with the most sets first. */
    val muscles: List<String> = drain.keys.toList().ifEmpty { exerciseDetails
        .flatMap { (exercise, sets) -> musclesShownFor(exercise).map { it to sets.size } }
        .groupBy({ it.first }, { it.second })
        .toList().sortedByDescending { (_, sets) -> sets.sum() }.map { it.first } }
}

// Cardio and whole-body exercises name no single muscle, but have a picture of their own.
private fun musclesShownFor(exercise: ExerciseEntity): List<String> =
    WorkoutPerformanceCalculator.muscleGroupsForBodyPart(exercise.bodyPart)
        .ifEmpty { listOf(if (exercise.type == "CARDIO") "Cardio" else "Full Body") }

/** [NEW] means there are too few workouts to tell. */
enum class ExerciseTrend { UP, FLAT, DOWN, NEW }

/** An exercise's best set ever, and how much better it is than in the first workout, such as "+10 kg". */
data class ExerciseResultSummary(val exerciseId: Int, val name: String, val best: String, val gain: String?, val trend: ExerciseTrend)

private const val TREND_WORKOUTS = 3

/** [sets] are all completed sets of the exercise, oldest first. Null when there are none. */
fun exerciseResult(exercise: ExerciseEntity, sets: List<WorkoutSetEntity>): ExerciseResultSummary? {
    val byRank = Comparator<SetValues> { a, b -> compareSets(exercise, a, b) }
    val bestPerWorkout = sets.groupBy { it.workoutId }.values.map { workout -> workout.map { it.valuesFor(exercise) }.maxWith(byRank) }
    val best = bestPerWorkout.maxWithOrNull(byRank) ?: return null
    val recent = bestPerWorkout.takeLast(TREND_WORKOUTS)
    val change = byRank.compare(recent.last(), recent.first())
    val trend = when {
        change > 0 -> ExerciseTrend.UP
        recent.size < TREND_WORKOUTS -> ExerciseTrend.NEW
        change < 0 -> ExerciseTrend.DOWN
        else -> ExerciseTrend.FLAT
    }
    return ExerciseResultSummary(exercise.id, exercise.name, describeSet(exercise, best), gain(exercise, bestPerWorkout.first(), best), trend)
}

internal fun gain(exercise: ExerciseEntity, first: SetValues, best: SetValues): String? {
    val compared = when {
        exercise.type == "LIFT" -> listOf(SetField.WEIGHT, SetField.REPS)
        SetField.DISTANCE in exercise.setFields -> listOf(SetField.DISTANCE)
        else -> listOf(SetField.TIME)
    }
    // More weight counts on its own, even when it took fewer reps.
    val field = compared.firstOrNull { (best[it] ?: 0.0) != (first[it] ?: 0.0) } ?: return null
    val difference = (best[field] ?: 0.0) - (first[field] ?: 0.0)
    return if (difference > 0) "+${describeField(field, difference)}" else null
}
