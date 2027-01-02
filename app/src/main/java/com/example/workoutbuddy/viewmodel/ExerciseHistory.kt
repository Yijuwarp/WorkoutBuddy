package com.example.workoutbuddy.viewmodel

import com.example.workoutbuddy.data.SetField
import com.example.workoutbuddy.data.SetValues
import com.example.workoutbuddy.data.compareSets
import com.example.workoutbuddy.data.database.ExerciseEntity
import com.example.workoutbuddy.data.database.LoggedSet
import com.example.workoutbuddy.data.describeField
import com.example.workoutbuddy.data.describeSet
import com.example.workoutbuddy.data.estimatedMax
import com.example.workoutbuddy.data.formatField
import com.example.workoutbuddy.data.setFields
import com.example.workoutbuddy.data.valuesFor

/** One workout an exercise was done in. */
data class HistoryWorkout(val date: Long, val sets: List<SetValues>, val best: SetValues, val isRecord: Boolean)

/** Everything logged for an exercise. [workouts] are oldest first, and empty when it was never done. */
data class ExerciseHistory(val exercise: ExerciseEntity, val workouts: List<HistoryWorkout>) {

    val best: SetValues? = workouts.map { it.best }.maxWithOrNull { a, b -> compareSets(exercise, a, b) }

    /** How much better the best is than the first workout, such as "+10 kg". */
    val gain: String? = best?.let { gain(exercise, workouts.first().best, it) }

    /** Workouts since the last one with a record. */
    val workoutsSinceRecord: Int = (workouts.lastIndex - workouts.indexOfLast { it.isRecord }.coerceAtLeast(0)).coerceAtLeast(0)

    /** The number that shows progress best. Falls back where it was never entered. */
    val chartField: SetField = when {
        exercise.type == "LIFT" -> if (hasAny(SetField.WEIGHT)) SetField.WEIGHT else SetField.REPS
        hasAny(SetField.DISTANCE) -> SetField.DISTANCE
        else -> SetField.TIME
    }

    /** Lifts with a weight are charted by what their best set is estimated to be worth for one rep. */
    val chartsEstimate: Boolean = chartField == SetField.WEIGHT

    /** The set of [workout] that the chart shows. */
    fun chartSet(workout: HistoryWorkout): SetValues =
        if (chartsEstimate) workout.sets.maxWith(compareBy<SetValues> { it.estimatedMax() }.then { a, b -> compareSets(exercise, a, b) })
        else workout.best

    fun chartValue(workout: HistoryWorkout): Double = chartSet(workout).let { if (chartsEstimate) it.estimatedMax() else it[chartField] ?: 0.0 }

    private fun hasAny(field: SetField) = field in exercise.setFields && workouts.any { (it.best[field] ?: 0.0) > 0 }
}

/** [logged] are the completed sets of the exercise in finished workouts, oldest first. */
fun exerciseHistory(exercise: ExerciseEntity, logged: List<LoggedSet>) = ExerciseHistory(
    exercise,
    logged.groupBy { it.set.workoutId }.values.map { sets ->
        val values = sets.map { it.set.valuesFor(exercise) }
        HistoryWorkout(
            date = sets.first().workoutDate,
            sets = values,
            best = values.maxWith { a, b -> compareSets(exercise, a, b) },
            isRecord = sets.any { it.set.isPR }
        )
    }
)

/** All sets of a workout in short, such as "20 kg × 8, 8 · 22.5 kg × 6" or "10, 9, 8 reps". */
fun describeSets(exercise: ExerciseEntity, sets: List<SetValues>): String {
    fun list(field: SetField, of: List<SetValues>) = of.joinToString(", ") { formatField(field, it[field]) }
    return when {
        exercise.type == "LIFT" -> sets.inRunsOf { it.weight ?: 0.0 }.joinToString(" · ") { (weight, run) ->
            if (weight > 0) "${describeField(SetField.WEIGHT, weight)} × ${list(SetField.REPS, run)}" else "${list(SetField.REPS, run)} reps"
        }
        exercise.setFields == listOf(SetField.TIME) -> list(SetField.TIME, sets)
        else -> sets.joinToString("\n") { describeSet(exercise, it) }
    }
}

/** Splits a list wherever [key] changes. */
private fun <T, K> List<T>.inRunsOf(key: (T) -> K): List<Pair<K, List<T>>> =
    fold(emptyList()) { runs, item ->
        val last = runs.lastOrNull()
        if (last != null && last.first == key(item)) runs.dropLast(1) + (last.first to last.second + item)
        else runs + (key(item) to listOf(item))
    }
