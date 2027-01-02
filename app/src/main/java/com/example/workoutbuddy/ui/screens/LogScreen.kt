package com.example.workoutbuddy.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.workoutbuddy.data.database.WorkoutEntity
import com.example.workoutbuddy.theme.*
import com.example.workoutbuddy.ui.components.CalendarWidget
import com.example.workoutbuddy.ui.components.ScreenTitle
import com.example.workoutbuddy.ui.components.WarmCard
import com.example.workoutbuddy.ui.components.WorkoutTypeTag
import com.example.workoutbuddy.viewmodel.WorkoutViewModel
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
            LoggedWorkout(
                detail = detail,
                onBack = { viewModel.closeWorkoutDetail() },
                onDuration = { viewModel.updateCompletedWorkoutDuration(detail.workout.id, it) },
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
    val dateText = remember(workout.date) { formatDay(workout.date) }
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

private fun formatVolume(kg: Double): String = String.format("%,d kg", kg.roundToInt())
