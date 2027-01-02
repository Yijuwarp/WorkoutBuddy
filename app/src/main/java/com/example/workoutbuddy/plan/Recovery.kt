package com.example.workoutbuddy.plan

import com.example.workoutbuddy.data.database.ExerciseEntity
import com.example.workoutbuddy.data.database.LoggedSet
import com.example.workoutbuddy.data.database.WorkoutSetEntity
import com.example.workoutbuddy.viewmodel.WorkoutPerformanceCalculator
import com.example.workoutbuddy.viewmodel.WorkoutProgressionHelper.MS_PER_DAY
import com.example.workoutbuddy.viewmodel.WorkoutProgressionHelper.RECOVERY_PCT_PER_DAY

/** How tired a muscle was (0 to 100) right after it was last trained. It recovers from there. */
data class MuscleFatigue(val fatiguePct: Double, val lastUpdatedAt: Long)

/** What one workout did for a muscle: how many sets of each exercise. */
data class MuscleTraining(val workoutId: Long, val category: String, val at: Long, val sets: Map<String, Int>)

/** How tired a muscle is and why: [causes] are the workouts since it was last fully rested, newest first. */
data class MuscleStatus(val fatigue: MuscleFatigue, val causes: List<MuscleTraining>)

/** What the Recovery screen shows. [leftOut] has the muscles that other workouts keep passing by, the longest first. */
data class RecoveryOverview(val muscles: Map<String, MuscleStatus> = emptyMap(), val leftOut: List<String> = emptyList())

/** How recovered a muscle was (0 to 100) before a workout and right after it. */
data class Drain(val beforePct: Double, val afterPct: Double)

/**
 * Works out how tired each muscle is from the sets actually logged, so undoing a set or deleting a
 * workout also undoes its effect.
 */
object Recovery {
    /** Older workouts no longer make a difference: a fully tired muscle recovers in 5 days. */
    const val HISTORY_DAYS = 14

    /** Tired enough to count as ready to train again. */
    const val READY_FATIGUE_PCT = 20.0

    /** Left out means over a week and several workouts without it, so that a break doesn't count. */
    private const val LEFT_OUT_DAYS = 7
    private const val LEFT_OUT_WORKOUTS = 3

    private const val MAIN_MUSCLE_PER_SET = 10.0
    private const val HELPER_MUSCLE_PER_SET = 5.0
    private const val CARDIO_PER_MINUTE = 1.0
    private const val MAX_PER_CARDIO_SET = 40.0
    private const val MAX_PER_WORKOUT = 75.0
    private val EFFORT_RANGE = 0.5..1.5

    fun historyStart(now: Long): Long = now - (HISTORY_DAYS * MS_PER_DAY).toLong()

    fun fatigueByMuscle(sets: List<LoggedSet>): Map<String, MuscleFatigue> =
        statusByMuscle(byWorkout(sets)).mapValues { it.value.fatigue }

    /** [sets] has to be the whole history, or a muscle trained long ago looks like one never trained. */
    fun overview(sets: List<LoggedSet>, muscles: List<String>): RecoveryOverview {
        val workouts = byWorkout(sets)
        val status = statusByMuscle(workouts)
        val dates = workouts.map { it.first().workoutDate }
        val leftOut = muscles.filter { muscle ->
            val last = status[muscle]?.fatigue?.lastUpdatedAt
            val without = if (last == null) dates else dates.filter { it > last }
            without.size >= LEFT_OUT_WORKOUTS && dates.last() - (last ?: dates.first()) > LEFT_OUT_DAYS * MS_PER_DAY
        }
        return RecoveryOverview(status, leftOut.sortedBy { status[it]?.fatigue?.lastUpdatedAt ?: 0L })
    }

    private fun byWorkout(sets: List<LoggedSet>): List<List<LoggedSet>> =
        sets.groupBy { it.set.workoutId }.values.sortedBy { it.first().workoutDate }

    private fun statusByMuscle(workouts: List<List<LoggedSet>>): Map<String, MuscleStatus> {
        val status = mutableMapOf<String, MuscleStatus>()
        for (workout in workouts) {
            val (at, category) = workout.first().let { it.workoutDate to it.workoutCategory }
            for ((muscle, added) in fatigueFromWorkout(workout)) {
                if (added <= 0) continue
                val before = status[muscle]
                val left = before?.let { remaining(it.fatigue, at) } ?: 0.0
                val training = MuscleTraining(workout.first().set.workoutId, category, at, setsFor(muscle, workout))
                status[muscle] = MuscleStatus(
                    MuscleFatigue((left + added).coerceAtMost(100.0), at),
                    listOf(training) + before?.causes.orEmpty().takeIf { left > 0 }.orEmpty()
                )
            }
        }
        return status
    }

    private fun setsFor(muscle: String, workout: List<LoggedSet>): Map<String, Int> =
        workout.filter { logged -> logged.exercise?.let { fatigueFromSet(it, logged.set)[muscle] ?: 0.0 > 0 } ?: false }
            .groupingBy { it.exercise!!.name }.eachCount()

    /** What one workout did to the muscles it used, the most tired ones first. [sets] also has the workouts before it. */
    fun drain(sets: List<LoggedSet>, workoutId: Long): Map<String, Drain> {
        val (workout, others) = sets.partition { it.set.workoutId == workoutId }
        val at = workout.firstOrNull()?.workoutDate ?: return emptyMap()
        val earlier = fatigueByMuscle(others.filter { it.workoutDate <= at })
        return fatigueFromWorkout(workout).filterValues { it > 0 }.toList().sortedByDescending { it.second }.associate { (muscle, added) ->
            val left = earlier[muscle]?.let { remaining(it, at) } ?: 0.0
            muscle to Drain(100 - left, 100 - (left + added).coerceAtMost(100.0))
        }
    }

    fun remaining(fatigue: MuscleFatigue, now: Long): Double {
        val days = (now - fatigue.lastUpdatedAt) / MS_PER_DAY
        return (fatigue.fatiguePct - RECOVERY_PCT_PER_DAY * days).coerceIn(0.0, 100.0)
    }

    /** When the muscle is 80% recovered. */
    fun readyAt(fatigue: MuscleFatigue): Long {
        val days = (fatigue.fatiguePct - READY_FATIGUE_PCT).coerceAtLeast(0.0) / RECOVERY_PCT_PER_DAY
        return fatigue.lastUpdatedAt + (days * MS_PER_DAY).toLong()
    }

    private fun fatigueFromWorkout(sets: List<LoggedSet>): Map<String, Double> {
        val total = mutableMapOf<String, Double>()
        for (logged in sets) {
            val exercise = logged.exercise ?: continue
            for ((muscle, amount) in fatigueFromSet(exercise, logged.set)) {
                total[muscle] = ((total[muscle] ?: 0.0) + amount).coerceAtMost(MAX_PER_WORKOUT)
            }
        }
        return total
    }

    private fun fatigueFromSet(exercise: ExerciseEntity, set: WorkoutSetEntity): Map<String, Double> {
        if (exercise.type == "CARDIO") {
            val amount = ((set.time ?: 0) / 60.0 * CARDIO_PER_MINUTE).coerceAtMost(MAX_PER_CARDIO_SET)
            return cardioMuscles(exercise.name).associateWith { amount }
        }
        val effort = WorkoutPerformanceCalculator.ratioToTarget(set, exercise).coerceIn(EFFORT_RANGE)
        val main = WorkoutPerformanceCalculator.muscleGroupsForBodyPart(exercise.bodyPart)
        return helperMuscles(exercise).associateWith { HELPER_MUSCLE_PER_SET * effort } +
            main.associateWith { MAIN_MUSCLE_PER_SET * effort }
    }

    private fun cardioMuscles(name: String): List<String> = when {
        name.contains("Running", ignoreCase = true) -> listOf("Quads", "Hamstrings", "Calves")
        name.contains("Walking", ignoreCase = true) -> listOf("Quads", "Calves")
        name.contains("Cycling", ignoreCase = true) -> listOf("Quads", "Glutes")
        name.contains("Elliptical", ignoreCase = true) -> listOf("Quads", "Glutes")
        name.contains("Stair", ignoreCase = true) -> listOf("Quads", "Glutes", "Calves")
        name.contains("Rowing", ignoreCase = true) -> listOf("Back", "Quads")
        name.contains("Jump Rope", ignoreCase = true) -> listOf("Calves")
        name.contains("Battle Ropes", ignoreCase = true) -> listOf("Shoulders")
        else -> emptyList()
    }

    /** Muscles that work hard in a lift without being what it is listed for. */
    private fun helperMuscles(exercise: ExerciseEntity): List<String> {
        fun named(vararg words: String) = words.any { exercise.name.contains(it, ignoreCase = true) }
        return when {
            named("Leg Press", "Leg Curl", "Leg Extension") -> if (named("Leg Press")) listOf("Glutes") else emptyList()
            named("Close-Grip Bench", "Dips") -> listOf("Chest", "Shoulders")
            named("Overhead Press", "Shoulder Press", "Arnold Press", "Pike Push-ups") -> listOf("Triceps")
            named("Bench Press", "Dumbbell Press", "Push-ups") -> listOf("Triceps", "Shoulders")
            named("Upright Row") -> emptyList()
            named("Row", "Pulldown", "Pull-ups", "Chin-ups") -> listOf("Biceps")
            named("Deadlift", "Good Morning") -> listOf("Glutes")
            named("Hip Thrust", "Glute Bridge") -> listOf("Hamstrings")
            named("Squat", "Lunge") -> listOf("Glutes")
            else -> emptyList()
        }
    }
}
