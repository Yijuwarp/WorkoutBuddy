package com.example.workoutbuddy.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.workoutbuddy.data.database.WorkoutEntity
import com.example.workoutbuddy.data.database.WorkoutSetEntity
import com.example.workoutbuddy.data.formatNumber
import com.example.workoutbuddy.theme.*
import com.example.workoutbuddy.ui.components.CalendarWidget
import com.example.workoutbuddy.ui.components.DialogPanel
import com.example.workoutbuddy.ui.components.FullScreenDialog
import com.example.workoutbuddy.ui.components.PrimaryButton
import com.example.workoutbuddy.ui.components.ScreenTitle
import com.example.workoutbuddy.ui.components.SecondaryButton
import com.example.workoutbuddy.ui.components.WarmCard
import com.example.workoutbuddy.ui.components.WorkoutTypeTag
import com.example.workoutbuddy.viewmodel.ExerciseDetailState
import com.example.workoutbuddy.viewmodel.WorkoutDetailState
import com.example.workoutbuddy.viewmodel.WorkoutPerformanceCalculator
import com.example.workoutbuddy.viewmodel.WorkoutViewModel
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt

@Composable
fun LogScreen(
    viewModel: WorkoutViewModel,
    modifier: Modifier = Modifier
) {
    val completedWorkouts by viewModel.allCompletedWorkouts.collectAsState()
    val selectedDate by viewModel.selectedDate.collectAsState()
    val workoutsForSelectedDate by viewModel.workoutsForSelectedDate.collectAsState()
    val selectedWorkoutDetail by viewModel.selectedWorkoutDetail.collectAsState()

    // Determine what to show in the list
    val listToShow = if (selectedDate != null) workoutsForSelectedDate else completedWorkouts

    val isLandscape = LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE

    val calendar: @Composable () -> Unit = {
        CalendarWidget(
            completedWorkouts = completedWorkouts,
            selectedDate = selectedDate,
            onDateSelected = { timestamp ->
                viewModel.selectedDate.value = if (selectedDate == timestamp) null else timestamp
            }
        )
    }
    val history: LazyListScope.() -> Unit = {
        if (selectedDate != null) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Workouts on this day",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                        color = Warm.colors.ink
                    )
                    TextButton(onClick = { viewModel.selectedDate.value = null }) {
                        Text("Clear filter", style = MaterialTheme.typography.labelMedium, color = Warm.colors.ink)
                    }
                }
            }
        }
        if (listToShow.isEmpty()) {
            item { EmptyMessage("No workouts on this day.") }
        } else {
            items(listToShow) { workout ->
                CompletedWorkoutItem(
                    workout = workout,
                    onClick = { viewModel.loadWorkoutDetail(workout.id) },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }
    }

    Box(modifier = modifier.fillMaxSize().background(Warm.colors.page)) {
        if (completedWorkouts.isEmpty()) {
            Column(modifier = Modifier.fillMaxSize()) {
                ScreenTitle("Log")
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyMessage("No workouts yet. Finish one and it will show up here.")
                }
            }
        } else if (isLandscape) {
            Row(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .weight(0.46f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                ) {
                    calendar()
                }
                LazyColumn(
                    modifier = Modifier.weight(0.54f).fillMaxHeight(),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = history
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item { calendar() }
                history()
            }
        }

        selectedWorkoutDetail?.let { detail ->
            WorkoutDetailDialog(
                detail = detail,
                onDismiss = { viewModel.closeWorkoutDetail() },
                onDelete = { viewModel.deleteCompletedWorkout(detail.workout.id) }
            )
        }
    }
}

@Composable
private fun EmptyMessage(text: String) {
    Text(
        text = text,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 40.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = Warm.colors.muted,
        textAlign = TextAlign.Center
    )
}

@Composable
private fun CompletedWorkoutItem(
    workout: WorkoutEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dateText = remember(workout.date) {
        val thisYear = Calendar.getInstance().get(Calendar.YEAR)
        val year = Calendar.getInstance().apply { timeInMillis = workout.date }.get(Calendar.YEAR)
        SimpleDateFormat(if (year == thisYear) "EEE d MMM" else "EEE d MMM yyyy", Locale.getDefault())
            .format(Date(workout.date))
    }
    val type = WorkoutType.from(workout.category)
    val duration = formatMinutes(workout.durationInSeconds)
    val summary = if (workout.totalVolumeKg > 0) "${formatVolume(workout.totalVolumeKg)} · $duration" else duration

    WarmCard(modifier = modifier, onClick = onClick) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (type != null) {
                WorkoutTypeTag(type)
            } else {
                Text(workout.category.replace("_", " "), style = MaterialTheme.typography.labelMedium, color = Warm.colors.ink)
            }
            Text(dateText, style = MaterialTheme.typography.labelSmall, color = Warm.colors.muted)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(summary, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = Warm.colors.ink)
            if (workout.prCount > 0) {
                Text(
                    if (workout.prCount == 1) "1 record" else "${workout.prCount} records",
                    style = MaterialTheme.typography.labelMedium,
                    color = Warm.colors.record
                )
            }
        }
    }
}

// --- Workout Detail Dialog ---

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkoutDetailDialog(
    detail: WorkoutDetailState,
    onDismiss: () -> Unit,
    onDelete: () -> Unit
) {
    val workout = detail.workout
    val dateText = remember(workout.date) {
        SimpleDateFormat("d MMMM yyyy, h:mm a", Locale.getDefault()).format(Date(workout.date))
    }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val stats = buildList {
        add(formatMinutes(workout.durationInSeconds) to "duration")
        if (workout.totalVolumeKg > 0) add(formatVolume(workout.totalVolumeKg) to "lifted")
        add("${workout.totalCalories.toInt()} kcal" to "burned")
        if (workout.totalSteps > 0) add(String.format("%,d", workout.totalSteps) to "steps")
        if (workout.strengthGain > 0.0) add("+${String.format("%.1f", workout.strengthGain)}" to "strength")
        if (workout.staminaGain > 0.0) add("+${String.format("%.1f", workout.staminaGain)}" to "stamina")
    }

    FullScreenDialog(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.safeDrawingPadding()) {
            ScreenTitle(
                text = WorkoutType.from(workout.category)?.label ?: workout.category.replace("_", " "),
                onBack = onDismiss,
                backDescription = "Close"
            )

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Text(dateText, style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted)
                }

                items(stats.chunked(2)) { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { (value, label) ->
                            WarmCard(modifier = Modifier.weight(1f)) {
                                Text(value, style = MaterialTheme.typography.titleLarge, color = Warm.colors.ink)
                                Text(label, style = MaterialTheme.typography.labelSmall, color = Warm.colors.muted)
                            }
                        }
                    }
                }

                if (detail.muscleImpacts.isNotEmpty()) {
                    item {
                        Text(
                            "Muscles worked",
                            modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
                            style = MaterialTheme.typography.titleSmall,
                            color = Warm.colors.ink
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            detail.muscleImpacts.forEach { (muscle, score) ->
                                val impact = when {
                                    score >= 3.0 -> "heavy"
                                    score >= 1.5 -> "medium"
                                    else -> "light"
                                }
                                Surface(
                                    shape = PillShape,
                                    color = Warm.colors.page,
                                    contentColor = Warm.colors.ink,
                                    border = BorderStroke(1.5.dp, Warm.colors.outline)
                                ) {
                                    Text(
                                        "$muscle: $impact",
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }
                }

                items(detail.exerciseDetails) { exerciseDetail ->
                    ExerciseSetsCard(exerciseDetail)
                }
            }

            SecondaryButton(
                text = "Delete workout",
                onClick = { confirmDelete = true },
                color = Warm.colors.bad,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    }

    if (confirmDelete) DeleteWorkoutDialog(onDelete, onDismiss = { confirmDelete = false })
}

@Composable
private fun DeleteWorkoutDialog(onDelete: () -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        DialogPanel {
            Text("Delete this workout?", style = MaterialTheme.typography.titleLarge)
            Text(
                "Its sets, records and score gains are removed. This can't be undone.",
                Modifier.padding(top = 8.dp, bottom = 18.dp),
                style = MaterialTheme.typography.bodyMedium
            )
            SecondaryButton("Delete", onDelete, Modifier.fillMaxWidth(), color = Warm.colors.bad)
            Spacer(Modifier.height(10.dp))
            PrimaryButton("Keep it", onDismiss, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ExerciseSetsCard(detail: ExerciseDetailState) {
    WarmCard {
        Text(detail.exercise.name, style = MaterialTheme.typography.titleSmall, color = Warm.colors.ink)
        detail.sets.forEach { set ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Set ${set.setNumber}",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = Warm.colors.muted
                )
                if (set.isPR) {
                    Text("Record", style = MaterialTheme.typography.labelMedium, color = Warm.colors.record)
                }
                Text(setText(detail, set), style = MaterialTheme.typography.labelMedium, color = Warm.colors.ink)
            }
        }
    }
}

private fun setText(detail: ExerciseDetailState, set: WorkoutSetEntity): String = when (detail.exercise.type) {
    "LIFT" -> {
        val weight = set.weight ?: 0.0
        if (weight > 0.0) "${formatNumber(weight)} kg × ${set.reps ?: 0}" else "${set.reps ?: 0} reps"
    }
    "CARDIO" -> {
        val isTimeOnly = WorkoutPerformanceCalculator.isTimeOnlyCardio(detail.exercise.name, detail.exercise.category)
        val distance = set.distance ?: 0.0
        if (isTimeOnly || distance <= 0.0) {
            formatTime(set.time ?: 0)
        } else {
            // Records also go by incline, so leaving it out makes them look wrong.
            val incline = set.inclinePct?.takeIf { it > 0.0 }?.let { ", ${formatNumber(it)}%" }.orEmpty()
            "${formatTime(set.time ?: 0)} (${formatNumber(distance)} km$incline)"
        }
    }
    "HOLD" -> formatTime(set.time ?: 0)
    else -> ""
}

private fun formatVolume(kg: Double): String = String.format("%,d kg", kg.roundToInt())

internal fun formatMinutes(seconds: Long): String =
    if (seconds < 60) "<1 min" else "${(seconds + 30) / 60} min"

private fun formatTime(seconds: Int): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) {
        String.format("%d:%02d:%02d", h, m, s)
    } else {
        String.format("%d:%02d", m, s)
    }
}
