package com.example.workoutbuddy.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.workoutbuddy.data.Frequency
import com.example.workoutbuddy.data.describePlan
import com.example.workoutbuddy.plan.TargetChange
import com.example.workoutbuddy.plan.TargetNote
import com.example.workoutbuddy.theme.Warm
import com.example.workoutbuddy.viewmodel.ActiveExerciseState

/**
 * An exercise of the current workout with its target and how many sets are done. [isPreview] shows
 * what changed since last time instead of sets, and [isPlanned] what the exercise is for in the plan.
 */
@Composable
fun ExerciseListItem(
    exerciseState: ActiveExerciseState,
    isPreview: Boolean,
    isPlanned: Boolean,
    onReplaceExercise: () -> Unit,
    onRemoveExercise: () -> Unit,
    onClick: () -> Unit,
    currentFrequency: Frequency?,
    onSetFrequency: (Frequency?) -> Unit
) {
    val exercise = exerciseState.exercise
    val total = exerciseState.sets.size
    val completed = exerciseState.sets.count { it.isCompleted }
    var showOptions by rememberSaveable { mutableStateOf(false) }
    var showFrequency by rememberSaveable { mutableStateOf(false) }

    WarmCard(onClick = onClick, contentPadding = PaddingValues(start = 14.dp, top = 10.dp, bottom = 12.dp, end = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ExerciseThumbnail(exerciseName = exercise.name, modifier = Modifier.size(52.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(exercise.name, style = MaterialTheme.typography.titleMedium, color = Warm.colors.ink)
                Text(
                    text = "${if (isPreview && isPlanned) exerciseState.role else exercise.bodyPart} · ${describePlan(exercise, exerciseState.sets).keepTogether()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Warm.colors.muted
                )
            }
            if (isPreview) exerciseState.target?.note?.let { TargetChangeLabel(it) }
            if (total > 0 && completed == total) {
                CheckMark(checked = true, modifier = Modifier.padding(start = 8.dp).semantics { contentDescription = "Completed" })
            }
            IconButton(onClick = { showOptions = true }) {
                Icon(Icons.Default.MoreVert, contentDescription = "Exercise Options", tint = Warm.colors.muted)
            }
        }
        if (!isPreview) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                WarmProgressBar(if (total > 0) completed.toFloat() / total else 0f, Modifier.weight(1f))
                Spacer(Modifier.width(12.dp))
                Text("$completed/$total", style = MaterialTheme.typography.labelMedium, color = Warm.colors.ink)
            }
        }
    }

    if (showOptions) {
        ExerciseOptionsSheet(
            exerciseName = exercise.name,
            onDismiss = { showOptions = false },
            onReplace = onReplaceExercise,
            onRemove = onRemoveExercise,
            onFrequency = { showFrequency = true }
        )
    }
    if (showFrequency) {
        Dialog(onDismissRequest = { showFrequency = false }) {
            DialogPanel {
                Text("How often should we show ${exercise.name}?", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(20.dp))
                FrequencySlider(
                    currentFrequency = currentFrequency,
                    onFrequencyChange = { frequency ->
                        onSetFrequency(frequency)
                        // Never swaps the exercise right away, so this dialog would be about an
                        // exercise that is no longer here.
                        if (frequency == Frequency.NEVER) showFrequency = false
                    }
                )
            }
        }
    }
}

/** What an exercise is for in a planned workout. */
val ActiveExerciseState.role: String
    get() = when {
        exercise.type == "CARDIO" -> "Cardio"
        target?.isMainLift == true -> "Main lift"
        else -> "Extra"
    }

/** How the target differs from last time, such as "↑ +5 kg". Nothing the first time. */
@Composable
fun TargetChangeLabel(note: TargetNote, modifier: Modifier = Modifier) {
    val label = note.label ?: return
    val (sign, color) = when (note.change) {
        TargetChange.UP -> "↑" to Warm.colors.good
        TargetChange.SAME -> "=" to Warm.colors.muted
        TargetChange.DOWN -> "↓" to Warm.colors.warning
    }
    Text("$sign $label", modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1)
}

/** Stops "3 × 8" from being split over two lines. */
private fun String.keepTogether() = replace(" × ", "\u00A0×\u00A0")

@Composable
fun ExerciseOptionsSheet(
    exerciseName: String,
    onDismiss: () -> Unit,
    onReplace: () -> Unit,
    onRemove: () -> Unit,
    onFrequency: (() -> Unit)? = null
) {
    MenuSheet(exerciseName, onDismiss) {
        MenuRow("Replace exercise", onClick = { onDismiss(); onReplace() })
        if (onFrequency != null) MenuRow("Control frequency", onClick = { onDismiss(); onFrequency() })
        MenuRow("Remove exercise", color = Warm.colors.bad, onClick = { onDismiss(); onRemove() })
    }
}
