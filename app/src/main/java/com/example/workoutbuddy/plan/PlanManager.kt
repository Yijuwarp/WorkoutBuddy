package com.example.workoutbuddy.plan

import com.example.workoutbuddy.data.Frequency
import com.example.workoutbuddy.data.WorkoutRepository
import com.example.workoutbuddy.data.database.ExerciseEntity
import com.example.workoutbuddy.data.database.PlanEntity
import com.example.workoutbuddy.data.database.PlanMainLiftEntity
import com.example.workoutbuddy.data.database.PlanWorkoutEntity
import com.example.workoutbuddy.data.database.WorkoutEntity
import com.example.workoutbuddy.data.database.WorkoutSetEntity
import com.example.workoutbuddy.viewmodel.SelectionRules
import com.example.workoutbuddy.viewmodel.isExerciseAvailable
import kotlinx.coroutines.flow.first
import java.util.Calendar

val PlanWorkoutEntity.planKind: PlanKind get() = PlanKind.valueOf(kind)

/** A workout the user can pick next. [recovery] is how recovered (0 to 100) each focus muscle is. */
data class PlanChoice(val workout: PlanWorkoutEntity, val readyAt: Long, val recovery: Map<String, Double>)

/** A one-off workout outside the plan. */
data class ExtraChoice(val kind: PlanKind, val recovery: Map<String, Double>)

data class PlanChoices(
    val done: Int,
    val total: Int,
    val choices: List<PlanChoice>,
    /** Freshest first. */
    val extras: List<ExtraChoice>,
    /** When the last planned workout was finished, or null before the first. */
    val lastPlannedAt: Long?
) {
    /** When the first of the choices is ready. */
    val readyAt: Long get() = choices.minOf { it.readyAt }

    /** How much of the wait since the last planned workout is over, from 0 to 1. */
    fun waited(now: Long): Float {
        if (readyAt <= now) return 1f
        val since = lastPlannedAt ?: return 0f
        return ((now - since).toFloat() / (readyAt - since)).coerceIn(0f, 1f)
    }
}

/** The plan's latest workout, when it was done today. [kind] is null for a one-off extra. */
data class DoneToday(val workout: WorkoutEntity, val kind: PlanKind?)

/** Everything the Workout tab shows about the plan, as of [now]. */
data class PlanState(
    val now: Long,
    /** The latest plan, finished or not. Null for someone who never had one. */
    val plan: PlanEntity?,
    /** Null unless the plan is active. */
    val choices: PlanChoices?,
    val today: DoneToday?,
    /** What the workout being planned or done is in the plan. Null for a one-off extra. */
    val openKind: PlanKind?
)

fun PlanEntity.toSetup() =
    PlanSetup(PlanGoal.valueOf(goal), daysPerWeek, PlanSplit.valueOf(split), weeks = totalWorkouts / daysPerWeek)

/** A lift's best set before the plan and during it. Null when it wasn't done. */
data class LiftResult(val exercise: ExerciseEntity, val start: WorkoutSetEntity?, val now: WorkoutSetEntity?)

/** What changed over a plan. Everything done during it counts, one-off extras included. */
data class PlanResults(
    val plan: PlanEntity,
    val workoutsDone: Int,
    val extras: Int,
    val lifts: List<LiftResult>,
    val strengthScore: Double,
    val staminaScore: Double
)

/** Keeps the user's plan: starting one, what comes next, and what counts towards it. */
class PlanManager(private val repository: WorkoutRepository) {

    suspend fun activePlan(): PlanEntity? = repository.getActivePlan()

    suspend fun state(now: Long = System.currentTimeMillis()): PlanState {
        val plan = repository.getLatestPlan()
        val latest = plan?.let { repository.getWorkoutsInPlan(it.id) }?.maxByOrNull { it.date }
        val today = latest?.takeIf { isSameDay(it.date, now) }?.let { workout ->
            DoneToday(workout, kind = workout.planWorkoutId?.let { workout(it) }?.planKind)
        }
        val openKind = repository.getActiveWorkoutDraft()?.planWorkoutId?.let { workout(it) }?.planKind
        return PlanState(now, plan, choices(now), today, openKind)
    }

    private fun isSameDay(a: Long, b: Long): Boolean {
        fun day(time: Long) = Calendar.getInstance().apply { timeInMillis = time }.let { it.get(Calendar.YEAR) to it.get(Calendar.DAY_OF_YEAR) }
        return day(a) == day(b)
    }

    /** Whether to remind the user to train: not while they should rest, or once the plan is finished. */
    suspend fun shouldRemind(now: Long = System.currentTimeMillis()): Boolean {
        if (repository.getLatestPlan() == null) return true // updated the app, but hasn't set up a plan yet
        return choices(now)?.let { it.readyAt <= now } ?: false
    }

    suspend fun workout(id: Long): PlanWorkoutEntity? = repository.getPlanWorkout(id)

    /** Starts a plan, replacing the current one. Returns null, changing nothing, during a workout. */
    suspend fun start(setup: PlanSetup, now: Long = System.currentTimeMillis()): Long? {
        val draft = repository.getActiveWorkoutDraft()
        if (draft?.isStarted == true) return null
        val profile = repository.getUserProfile() ?: return null
        val kinds = PlanSchedule.workouts(setup)
        val plan = PlanEntity(
            goal = setup.goal.name,
            daysPerWeek = setup.daysPerWeek,
            split = setup.split.name,
            totalWorkouts = kinds.size,
            status = PlanEntity.ACTIVE,
            startedAt = now,
            startStrengthScore = profile.strengthScore,
            startStaminaScore = profile.staminaScore
        )
        // A new plan keeps the lifts of the one before, so progress carries on.
        val kept = repository.getLatestPlan()?.let { usableLifts(repository.getPlanMainLifts(it.id)) }.orEmpty()
        val lifts = kept + chooseMissingLifts(kept)
        val planId = repository.startPlan(plan, kinds.map { it.name }, lifts.map { (lift, exercise) -> mainLiftRow(0, lift, exercise) })
        draft?.let { repository.deleteWorkout(it.id) }
        return planId
    }

    /** What can be picked next, or null without an active plan. */
    suspend fun choices(now: Long = System.currentTimeMillis()): PlanChoices? {
        val plan = activePlan() ?: return null
        val queue = queueOf(plan)
        if (queue.isEmpty()) return null
        val fatigue = Recovery.fatigueByMuscle(repository.getLoggedSetsSince(Recovery.historyStart(now)))
        val lastPlanned = repository.getLastPlannedWorkoutDate()
        return PlanChoices(
            done = plan.totalWorkouts - queue.size,
            total = plan.totalWorkouts,
            choices = PlanSchedule.choices(queue) { it.planKind }.map { workout ->
                val kind = workout.planKind
                PlanChoice(
                    workout = workout,
                    readyAt = PlanSchedule.readyAt(kind, fatigue, lastPlanned, plan.daysPerWeek),
                    recovery = PlanSchedule.recovery(kind, fatigue, now)
                )
            },
            extras = listOf(PlanKind.PUSH, PlanKind.PULL, PlanKind.LOWER, PlanKind.CARDIO)
                .map { ExtraChoice(it, PlanSchedule.recovery(it, fatigue, now)) }
                .sortedByDescending { it.recovery.values.min() },
            lastPlannedAt = lastPlanned
        )
    }

    /** The first workout still to do. */
    suspend fun next(): PlanWorkoutEntity? = activePlan()?.let { queueOf(it).firstOrNull() }

    private suspend fun queueOf(plan: PlanEntity) =
        repository.getPlanWorkouts(plan.id).filter { it.completedWorkoutId == null }

    // --- Exercises ---

    /** Exercises for a planned workout: the ones it had when last opened, else a fresh selection. */
    suspend fun exercisesFor(workout: PlanWorkoutEntity): List<Int> {
        val saved = workout.exerciseIds?.split(',')?.mapNotNull { it.toIntOrNull() }.orEmpty()
        if (saved.isNotEmpty()) {
            // From here on the open workout holds them, so shuffling it gives new ones.
            repository.updatePlanWorkout(workout.copy(exerciseIds = null))
            return saved
        }
        val plan = repository.getPlan(workout.planId) ?: return emptyList()
        return PlanExercises.choose(
            kind = workout.planKind,
            goal = PlanGoal.valueOf(plan.goal),
            lengthMinutes = repository.getUserProfile()?.workoutLengthMinutes ?: 45,
            mainLifts = mainLiftsFor(plan),
            all = repository.getAllExercises().first { it.isNotEmpty() },
            rules = repository.getSelectionRules()
        )
    }

    /** Remembers the exercises of an opened but unstarted workout, for when the user comes back to it. */
    suspend fun rememberExercises(draft: WorkoutEntity) {
        val planWorkout = draft.planWorkoutId?.let { workout(it) } ?: return
        val ids = repository.getSetsForWorkout(draft.id).map { it.exerciseId }.distinct()
        if (ids.isNotEmpty()) repository.updatePlanWorkout(planWorkout.copy(exerciseIds = ids.joinToString(",")))
    }

    /** Equipment, difficulty, length or preferences changed, so remembered exercises may no longer suit. */
    suspend fun forgetExercises() = repository.clearPlannedExercises()

    suspend fun isMainLift(exerciseId: Int): Boolean =
        activePlan()?.let { plan -> repository.getPlanMainLifts(plan.id).any { it.exerciseId == exerciseId } } ?: false

    /** What the plan now uses instead of a main lift the user ruled out, if it was one. */
    suspend fun replacementForMainLift(exerciseId: Int): ExerciseEntity? {
        val plan = activePlan() ?: return null
        val row = repository.getPlanMainLifts(plan.id).find { it.exerciseId == exerciseId } ?: return null
        return mainLiftsFor(plan)[MainLift.valueOf(row.lift)]?.takeIf { it.id != exerciseId }
    }

    // The plan's main lifts. One the user can no longer do, or marked Never, is replaced for good.
    private suspend fun mainLiftsFor(plan: PlanEntity): Map<MainLift, ExerciseEntity> {
        val kept = usableLifts(repository.getPlanMainLifts(plan.id))
        val added = chooseMissingLifts(kept)
        added.forEach { (lift, exercise) -> repository.savePlanMainLift(mainLiftRow(plan.id, lift, exercise)) }
        return kept + added
    }

    private suspend fun usableLifts(rows: List<PlanMainLiftEntity>): Map<MainLift, ExerciseEntity> {
        val rules = repository.getSelectionRules()
        return rows.mapNotNull { row ->
            val exercise = repository.getExerciseById(row.exerciseId) ?: return@mapNotNull null
            if (rules.allowsAtAll(exercise)) MainLift.valueOf(row.lift) to exercise else null
        }.toMap()
    }

    private suspend fun chooseMissingLifts(have: Map<MainLift, ExerciseEntity>): Map<MainLift, ExerciseEntity> {
        val all = repository.getAllExercises().first { it.isNotEmpty() }
        val rules = repository.getSelectionRules()
        return (MainLift.entries - have.keys)
            .mapNotNull { lift -> PlanExercises.chooseMainLift(lift, all, rules)?.let { lift to it } }
            .toMap()
    }

    private suspend fun mainLiftRow(planId: Long, lift: MainLift, exercise: ExerciseEntity): PlanMainLiftEntity {
        val latest = repository.getRecentSessions(exercise.id).firstOrNull().orEmpty().filter { it.isCompleted }
        val best = bestSet(exercise, latest)
        return PlanMainLiftEntity(planId, lift.name, exercise.id, best?.weight, best?.reps)
    }

    // --- Finishing and deleting workouts ---

    /** Call once a finished workout is saved. Ends the plan when it was the last one. */
    suspend fun onWorkoutCompleted(workout: WorkoutEntity, now: Long = System.currentTimeMillis()) {
        val planWorkout = workout.planWorkoutId?.let { workout(it) } ?: return
        repository.updatePlanWorkout(planWorkout.copy(completedWorkoutId = workout.id, exerciseIds = null))
        val plan = repository.getPlan(planWorkout.planId) ?: return
        if (plan.status != PlanEntity.ACTIVE || queueOf(plan).isNotEmpty()) return
        val profile = repository.getUserProfile()
        repository.updatePlan(
            plan.copy(
                status = PlanEntity.FINISHED,
                finishedAt = now,
                endStrengthScore = profile?.strengthScore,
                endStaminaScore = profile?.staminaScore
            )
        )
    }

    /** Call when a completed workout is deleted. A planned one goes back to its place in the queue. */
    suspend fun onWorkoutDeleted(workoutId: Long) {
        val planWorkout = repository.getPlanWorkoutCompletedBy(workoutId) ?: return
        repository.updatePlanWorkout(planWorkout.copy(completedWorkoutId = null))
        val plan = repository.getPlan(planWorkout.planId) ?: return
        if (plan.status == PlanEntity.FINISHED && activePlan() == null) {
            repository.updatePlan(
                plan.copy(status = PlanEntity.ACTIVE, finishedAt = null, endStrengthScore = null, endStaminaScore = null)
            )
        }
    }

    // --- Results ---

    suspend fun results(planId: Long): PlanResults? {
        val plan = repository.getPlan(planId) ?: return null
        val workouts = repository.getWorkoutsInPlan(planId)
        val sets = workouts.sortedBy { it.date }.flatMap { repository.getSetsForWorkout(it.id) }.filter { it.isCompleted }
        val lifts = repository.getPlanMainLifts(planId).mapNotNull { row ->
            val exercise = repository.getExerciseById(row.exerciseId) ?: return@mapNotNull null
            val during = sets.filter { it.exerciseId == row.exerciseId }
            // Never done before the plan: its first workout in the plan is the starting point.
            val start = if (row.startReps != null) {
                WorkoutSetEntity(workoutId = 0, exerciseId = row.exerciseId, setNumber = 1, weight = row.startWeight, reps = row.startReps)
            } else {
                bestSet(exercise, during.filter { it.workoutId == during.first().workoutId })
            }
            LiftResult(exercise, start, bestSet(exercise, during))
        }
        val profile = repository.getUserProfile()
        return PlanResults(
            plan = plan,
            workoutsDone = workouts.count { it.planWorkoutId != null },
            extras = workouts.count { it.planWorkoutId == null },
            lifts = lifts,
            strengthScore = plan.endStrengthScore ?: profile?.strengthScore ?: plan.startStrengthScore,
            staminaScore = plan.endStaminaScore ?: profile?.staminaScore ?: plan.startStaminaScore
        )
    }

    private fun bestSet(exercise: ExerciseEntity, sets: List<WorkoutSetEntity>): WorkoutSetEntity? =
        sets.filter { it.reps != null }.maxWithOrNull(
            if (exercise.usesWeight) compareBy<WorkoutSetEntity> { it.weight ?: 0.0 }.thenBy { it.reps ?: 0 }
            else compareBy { it.reps ?: 0 }
        )
}

// Difficulty isn't checked: a lift already in a plan stays, and some have no version easy enough.
private fun SelectionRules.allowsAtAll(exercise: ExerciseEntity) =
    isExerciseAvailable(exercise, equipment) &&
        preferences[exercise.id] != Frequency.NEVER
