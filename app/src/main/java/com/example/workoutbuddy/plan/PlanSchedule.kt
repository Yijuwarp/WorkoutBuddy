package com.example.workoutbuddy.plan

import com.example.workoutbuddy.viewmodel.WorkoutProgressionHelper.MS_PER_DAY

enum class PlanGoal { STRENGTH, LOSE_FAT, STAMINA }

enum class PlanSplit { RECOMMENDED, PUSH_PULL_LOWER }

/** What the user picked in set up. */
data class PlanSetup(
    val goal: PlanGoal,
    val daysPerWeek: Int,
    val split: PlanSplit = PlanSplit.RECOMMENDED,
    val weeks: Int = 8
) {
    init {
        require(daysPerWeek in 2..6) { "daysPerWeek must be 2 to 6" }
        require(weeks > 0) { "weeks must be positive" }
    }

    val totalWorkouts: Int get() = daysPerWeek * weeks
}

/**
 * The kinds of workout a plan is made of. [category] is what the workout is logged as, and [pools]
 * the exercise categories its extras come from.
 */
enum class PlanKind(
    val category: String,
    val focusMuscles: List<String>,
    val mainLifts: List<MainLift>,
    val pools: Set<String>
) {
    FULL_LEGS("FULL_BODY", listOf("Quads", "Glutes"), listOf(MainLift.SQUAT, MainLift.BENCH, MainLift.ROW), setOf("LOWER_BODY")),
    FULL_PUSH("FULL_BODY", listOf("Chest", "Shoulders"), listOf(MainLift.BENCH, MainLift.OVERHEAD, MainLift.ROW, MainLift.SQUAT), setOf("PUSH")),
    FULL_PULL("FULL_BODY", listOf("Back", "Biceps"), listOf(MainLift.ROW, MainLift.PULL_DOWN, MainLift.HINGE), setOf("PULL")),
    FULL("FULL_BODY", listOf("Chest", "Back", "Quads"), listOf(MainLift.SQUAT, MainLift.BENCH, MainLift.ROW, MainLift.HINGE), setOf("PUSH", "PULL", "LOWER_BODY")),
    PUSH("PUSH", listOf("Chest", "Shoulders", "Triceps"), listOf(MainLift.BENCH, MainLift.OVERHEAD), setOf("PUSH")),
    PULL("PULL", listOf("Back", "Biceps"), listOf(MainLift.ROW, MainLift.PULL_DOWN), setOf("PULL")),
    LOWER("LOWER_BODY", listOf("Quads", "Hamstrings", "Glutes"), listOf(MainLift.SQUAT, MainLift.HINGE), setOf("LOWER_BODY")),
    UPPER("UPPER_BODY", listOf("Chest", "Back", "Shoulders"), listOf(MainLift.BENCH, MainLift.ROW, MainLift.OVERHEAD, MainLift.PULL_DOWN), setOf("PUSH", "PULL")),
    CARDIO("CARDIO", listOf("Quads", "Calves"), emptyList(), emptySet())
}

object PlanSchedule {
    private const val CHOICES = 3
    private const val HOURS_PER_WEEK = 168.0
    // Lets someone train at the same time of day, or a bit earlier, without waiting.
    private const val SPACING_SLACK_HOURS = 12.0
    private const val MIN_SPACING_HOURS = 20.0

    /** The plan's workouts, in order. */
    fun workouts(setup: PlanSetup): List<PlanKind> {
        val cycle = cycleFor(setup)
        return List(setup.totalWorkouts) { cycle[it % cycle.size] }
    }

    // Every cycle holds at least three different kinds, so the picker always has a real choice.
    private fun cycleFor(setup: PlanSetup): List<PlanKind> = when {
        setup.goal == PlanGoal.STAMINA ->
            listOf(PlanKind.FULL_LEGS, PlanKind.CARDIO, PlanKind.FULL_PUSH, PlanKind.CARDIO, PlanKind.FULL_PULL, PlanKind.CARDIO)
        setup.split == PlanSplit.PUSH_PULL_LOWER || setup.daysPerWeek >= 6 ->
            listOf(PlanKind.PUSH, PlanKind.PULL, PlanKind.LOWER)
        setup.daysPerWeek <= 3 -> listOf(PlanKind.FULL_LEGS, PlanKind.FULL_PUSH, PlanKind.FULL_PULL)
        setup.daysPerWeek == 4 -> listOf(PlanKind.PUSH, PlanKind.LOWER, PlanKind.PULL, PlanKind.FULL)
        else -> listOf(PlanKind.PUSH, PlanKind.PULL, PlanKind.LOWER, PlanKind.UPPER, PlanKind.LOWER)
    }

    /** The next workouts to choose from: the first three different kinds still in the queue. */
    fun <T> choices(queue: List<T>, kindOf: (T) -> PlanKind): List<T> = queue.distinctBy(kindOf).take(CHOICES)

    /**
     * When a workout of this [kind] is ready: its focus muscles have recovered, and training days
     * are spread over the week. Times in the past mean it is ready now.
     */
    fun readyAt(kind: PlanKind, fatigue: Map<String, MuscleFatigue>, lastPlannedWorkoutAt: Long?, daysPerWeek: Int): Long {
        val recovered = kind.focusMuscles.maxOf { muscle -> fatigue[muscle]?.let { Recovery.readyAt(it) } ?: 0L }
        val spaced = lastPlannedWorkoutAt?.let { it + spacingMillis(daysPerWeek) } ?: 0L
        return maxOf(recovered, spaced)
    }

    /** How recovered (0 to 100) each of the workout's focus muscles is. */
    fun recovery(kind: PlanKind, fatigue: Map<String, MuscleFatigue>, now: Long): Map<String, Double> =
        kind.focusMuscles.associateWith { muscle -> 100.0 - (fatigue[muscle]?.let { Recovery.remaining(it, now) } ?: 0.0) }

    fun spacingMillis(daysPerWeek: Int): Long {
        val hours = (HOURS_PER_WEEK / daysPerWeek - SPACING_SLACK_HOURS).coerceAtLeast(MIN_SPACING_HOURS)
        return (hours / 24 * MS_PER_DAY).toLong()
    }
}
