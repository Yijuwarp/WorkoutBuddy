package com.example.workoutbuddy.widget

import com.example.workoutbuddy.data.formatTime
import com.example.workoutbuddy.plan.PlanKind
import com.example.workoutbuddy.plan.PlanState
import com.example.workoutbuddy.theme.WorkoutType
import com.example.workoutbuddy.ui.screens.formatWait

// Decides what the widgets say. Nothing here touches Android, so it can be tested.

/**
 * What the workout widget shows: [big], and [small] and [strong] on two lines below it.
 * [countdownTo] counts down by itself in place of [big] when there is a [label], else in place of [strong].
 */
data class WorkoutFace(
    val type: WorkoutType,
    val big: String,
    val small: String = "",
    val strong: String = "",
    /** How far the dial is filled, from 0 to 1. Without it there is no dial. */
    val dial: Float? = null,
    /** Says what the timer is for, above it. */
    val label: String? = null,
    val countdownTo: Long? = null,
    val buttons: List<WidgetButton> = emptyList()
) {
    /** What a screen reader says. Null when a timer runs, which is read by itself. */
    val spoken: String? get() = if (countdownTo != null) null else listOfNotNull(label, big, small, strong).filter { it.isNotEmpty() }.joinToString(", ")
}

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
        timer?.kind == WidgetTimer.Kind.CHECK -> WorkoutFace(type, "Time's up", "Tap to check", "and log it")
        timer?.kind == WidgetTimer.Kind.EXERCISE && timer.pausedSeconds != null -> WorkoutFace(
            type, formatTime(timer.pausedSeconds).padStart(5, '0') /* as the countdown shows it */, next?.place.orEmpty(), label = "Paused",
            buttons = if (canControl) listOf(WidgetButton.RESUME, WidgetButton.DONE) else emptyList()
        )
        timer?.kind == WidgetTimer.Kind.EXERCISE && isRunning -> WorkoutFace(
            type, "", next?.place.orEmpty(), label = "Keep going", countdownTo = timer.endsAt,
            buttons = if (canControl) listOf(WidgetButton.PAUSE, WidgetButton.DONE) else emptyList()
        )
        timer?.kind == WidgetTimer.Kind.EXERCISE -> WorkoutFace(type, "Time's up", "Tap to go on")
        next == null -> WorkoutFace(type, "All done", "Tap to finish", "your workout")
        timer?.kind == WidgetTimer.Kind.REST && isRunning -> WorkoutFace(
            type, "", "${next.exercise}, set ${next.number}", label = "Rest", countdownTo = timer.endsAt,
            buttons = listOf(WidgetButton.MORE_REST, WidgetButton.SKIP_REST)
        )
        else -> WorkoutFace(type, "Set ${next.number} of ${next.count}", next.exercise, next.numbers)
    }
}

private val NextSet.place: String get() = "$exercise, set $number of $count"

private val PlanKind.type: WorkoutType get() = WorkoutType.from(category)!!

private fun planFace(now: Long, state: PlanState): WorkoutFace {
    if (state.plan == null) return WorkoutFace(WorkoutType.FULL_BODY, "Start", "Tap to make", "a workout plan")
    val choices = state.choices ?: return WorkoutFace(WorkoutType.FULL_BODY, "Well done", "Plan finished", "Tap for a new one")
    // There can be a choice of workouts. This is the one that is ready first.
    val next = PlanKind.valueOf(choices.choices.minBy { it.readyAt }.workout.kind).type
    val wait = formatWait(choices.readyAt - now) ?: return WorkoutFace(next, next.label, "Ready", "now", dial = 1f)
    return WorkoutFace(
        next, next.label, "Next in", wait, dial = choices.waited(now),
        // Hours are refreshed now and then. The last one counts down by itself.
        countdownTo = choices.readyAt.takeIf { it - now < HOUR_MS }
    )
}

/** What the steps widget shows: either numbers or a [message] and what tapping it does. */
data class StepsFace(
    val total: Int = 0,
    val goal: Int = 0,
    /** When the steps were read, if that was a while ago. */
    val readAt: Long? = null,
    val message: String? = null,
    val hint: String = "",
    /** Tapping it leads to turning steps on rather than to the Steps page. */
    val needsSetup: Boolean = false
) {
    val isGoalMet: Boolean get() = goal in 1..total
    val fraction: Float get() = if (goal > 0) (total.toFloat() / goal).coerceAtMost(1f) else 0f
    /** Rounded down, so it never says 100% too early. */
    val share: String get() = if (isGoalMet) "met" else "${(fraction * 100).toInt()}%"
}

/** Steps older than this say when they were read. Updates come about every 15 minutes, give or take. */
private const val FRESH_MS = 45 * 60_000L

fun stepsFace(now: Long, steps: WidgetSteps): StepsFace =
    StepsFace(steps.total, steps.goal, readAt = steps.readAt.takeIf { now - it > FRESH_MS })
