package com.example.workoutbuddy.plan

import com.example.workoutbuddy.data.database.ExerciseEntity
import com.example.workoutbuddy.data.formatNumber
import com.example.workoutbuddy.viewmodel.SetRecommendation
import com.example.workoutbuddy.viewmodel.TargetReason
import com.example.workoutbuddy.viewmodel.WorkoutProgressionHelper
import kotlin.math.abs

enum class TargetChange { UP, SAME, DOWN }

/** What changed in an exercise's target since last time, and why. [label] is null the first time. */
data class TargetNote(val change: TargetChange, val label: String?, val why: String)

/** [lastWeight] is what the exercise was last done with. */
fun targetNote(exercise: ExerciseEntity, target: SetRecommendation, isMainLift: Boolean, isFinisher: Boolean, lastWeight: Double?): TargetNote {
    val weightChange = abs((target.weight ?: 0.0) - (lastWeight ?: 0.0))
    if (isFinisher) return TargetNote(TargetChange.SAME, null, "An easy pace to finish.")
    val range = if (isMainLift) WorkoutProgressionHelper.MAIN_LIFT_REPS else WorkoutProgressionHelper.EXTRA_LIFT_REPS
    return when (target.reason) {
        TargetReason.FIRST_TIME ->
            TargetNote(TargetChange.SAME, null, "You haven't logged this yet, so the target is an estimate. Change it to suit you.")
        TargetReason.WEIGHT_UP -> TargetNote(
            TargetChange.UP, "+${formatNumber(weightChange)} kg",
            "You got ${range.last} reps on every set twice in a row. Back to ${range.first} at the new weight."
        )
        TargetReason.REP_UP -> TargetNote(TargetChange.UP, "+1 rep", "You hit the target on every set last time.")
        TargetReason.CARDIO_UP -> TargetNote(TargetChange.UP, "A bit more", "You hit the target last time.")
        TargetReason.ONE_MORE_TO_GO_UP -> TargetNote(
            TargetChange.SAME, "Same",
            "You got ${range.last} reps on every set last time. Do it once more, then the weight goes up."
        )
        TargetReason.KEEP_GOING -> if (exercise.type == "LIFT" && weightChange > 0) TargetNote(
            TargetChange.SAME, null, "The closest weight you have to last time. Aim for ${target.reps} reps on every set."
        ) else TargetNote(
            TargetChange.SAME, "Same",
            if (exercise.type == "LIFT" && target.reps != null) "Aim for ${target.reps} reps on every set." else "Aim to hit this target before it goes up."
        )
        TargetReason.WEIGHT_DOWN -> TargetNote(
            TargetChange.DOWN, "−${formatNumber(weightChange)} kg",
            "You missed ${range.first} reps two workouts running, so it eases off a little."
        )
        TargetReason.TIME_OFF -> TargetNote(TargetChange.DOWN, "Easier", "You've had some time off, so it starts a little easier.")
    }
}
