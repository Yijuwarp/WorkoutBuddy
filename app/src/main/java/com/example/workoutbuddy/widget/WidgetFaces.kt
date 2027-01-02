package com.example.workoutbuddy.widget

import com.example.workoutbuddy.data.formatTime
import com.example.workoutbuddy.plan.PlanKind
import com.example.workoutbuddy.plan.PlanState
import com.example.workoutbuddy.theme.WorkoutType
import com.example.workoutbuddy.ui.screens.formatWait

// Decides what the widgets say. Nothing here touches Android, so it can be tested.

/** What the workout widget shows. [countdownTo] counts down by itself in place of [big]. */
data class WorkoutFace(
    val type: WorkoutType,
    val label: String,
    val big: String,
    val detail: String,
    val countdownTo: Long? = null,
    val buttons: List<WidgetButton> = emptyList()
)

/** The set to do next, such as set 2 of 3 with "22.5 kg × 7 reps". */
data class NextSet(val exercise: String, val number: Int, val count: Int, val numbers: String)

/** A workout that was started. [next] is null once every set is done. */
data class OpenWorkout(val type: WorkoutType, val next: NextSet?)

private const val HOUR_MS = 3_600_000L

/** [canControl] is whether the app is there to pause or finish a timed exercise. */
fun workoutFace(now: Long, plan: PlanState, workout: OpenWorkout?, timer: WidgetTimer?, canControl: Boolean): WorkoutFace =
    if (workout != null) openWorkoutFace(now, workout, timer, canControl) else planFace(now, plan)

private fun openWorkoutFace(now: Long, workout: OpenWorkout, timer: WidgetTimer?, canControl: Boolean): WorkoutFace {
    val (type, next) = workout
    val isRunning = timer != null && timer.endsAt > now
    return when {
        timer?.kind == WidgetTimer.Kind.CHECK -> WorkoutFace(type, "Time's up", "Done", "Tap to check and log it")
        timer?.kind == WidgetTimer.Kind.EXERCISE && timer.pausedSeconds != null -> WorkoutFace(
            type, "Paused", formatTime(timer.pausedSeconds).padStart(5, '0') /* as the countdown shows it */, next?.place.orEmpty(),
            buttons = if (canControl) listOf(WidgetButton.RESUME, WidgetButton.DONE) else emptyList()
        )
        timer?.kind == WidgetTimer.Kind.EXERCISE && isRunning -> WorkoutFace(
            type, "Keep going", "", next?.place.orEmpty(), countdownTo = timer.endsAt,
            buttons = if (canControl) listOf(WidgetButton.PAUSE, WidgetButton.DONE) else emptyList()
        )
        timer?.kind == WidgetTimer.Kind.EXERCISE -> WorkoutFace(type, "Time's up", "Done", "Tap to go on")
        next == null -> WorkoutFace(type, "All sets done", "Finish", "Tap to complete your workout")
        timer?.kind == WidgetTimer.Kind.REST && isRunning -> WorkoutFace(
            type, "Rest", "", "${next.exercise}, set ${next.number}", countdownTo = timer.endsAt,
            buttons = listOf(WidgetButton.MORE_REST, WidgetButton.SKIP_REST)
        )
        else -> WorkoutFace(
            type, if (timer?.kind == WidgetTimer.Kind.REST) "Rest over" else "Next up", "Set ${next.number}", "${next.exercise}\n${next.numbers}"
        )
    }
}

private val NextSet.place: String get() = "$exercise, set $number of $count"

private val PlanKind.type: WorkoutType get() = WorkoutType.from(category)!!

private fun planFace(now: Long, state: PlanState): WorkoutFace {
    if (state.plan == null) return WorkoutFace(WorkoutType.FULL_BODY, "Your workouts", "Start", "Tap to make a plan")
    val choices = state.choices ?: return WorkoutFace(WorkoutType.FULL_BODY, "Plan finished", "Well done", "Tap to pick your next one")
    val wait = formatWait(choices.readyAt - now)
    val today = state.today
    if (wait == null) {
        val ready = choices.choices.minBy { it.readyAt }.workout.let { PlanKind.valueOf(it.kind) }
        return WorkoutFace(ready.type, "Ready to train", ready.type.label, ready.focusMuscles.joinToString(", "))
    }
    if (today != null) {
        val type = WorkoutType.from(today.workout.category) ?: WorkoutType.FULL_BODY
        return WorkoutFace(type, "Done today", type.label, "Next in $wait")
    }
    val names = choices.choices.map { PlanKind.valueOf(it.workout.kind).type.label }.distinct()
        .mapIndexed { i, name -> if (i == 0) name else name.replaceFirstChar(Char::lowercase) }
    return WorkoutFace(
        WorkoutType.FULL_BODY, "Next workout in", wait,
        listOf(names.dropLast(1).joinToString(", "), names.last()).filter { it.isNotEmpty() }.joinToString(" or "),
        // Hours are refreshed now and then. The last one counts down by itself.
        countdownTo = choices.readyAt.takeIf { it - now < HOUR_MS }
    )
}

/** What the steps widget shows: either numbers or a [message]. */
data class StepsFace(
    val total: Int = 0,
    val goal: Int = 0,
    /** When the steps were read, if that was a while ago. */
    val readAt: Long? = null,
    val message: String? = null,
    /** Tapping it leads to turning steps on rather than to the Steps page. */
    val needsSetup: Boolean = false
)

/** Steps older than this say when they were read. Updates come about every 15 minutes, give or take. */
private const val FRESH_MS = 45 * 60_000L

fun stepsFace(now: Long, steps: WidgetSteps): StepsFace =
    StepsFace(steps.total, steps.goal, readAt = steps.readAt.takeIf { now - it > FRESH_MS })
