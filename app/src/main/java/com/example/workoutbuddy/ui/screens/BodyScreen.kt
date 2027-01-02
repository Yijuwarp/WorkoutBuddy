package com.example.workoutbuddy.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.workoutbuddy.theme.Warm
import com.example.workoutbuddy.ui.components.ExerciseThumbnail
import com.example.workoutbuddy.ui.components.MuscleGroupAnatomicalIcon
import com.example.workoutbuddy.ui.components.READY_PERCENT
import com.example.workoutbuddy.ui.components.ScreenTitle
import com.example.workoutbuddy.ui.components.SegmentedPills
import com.example.workoutbuddy.ui.components.WarmCard
import com.example.workoutbuddy.ui.components.WarmProgressBar
import com.example.workoutbuddy.ui.components.recoveryColor
import com.example.workoutbuddy.ui.util.LocalOpenHistory
import com.example.workoutbuddy.viewmodel.ExerciseResultSummary
import com.example.workoutbuddy.viewmodel.ExerciseTrend
import com.example.workoutbuddy.viewmodel.RECOVERY_MUSCLE_GROUPS
import com.example.workoutbuddy.viewmodel.WorkoutViewModel
import kotlin.math.roundToInt

private enum class BodyTab(val label: String) { RESULTS("Results"), RECOVERY("Recovery") }

private val ListPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)

@Composable
fun BodyScreen(
    viewModel: WorkoutViewModel,
    modifier: Modifier = Modifier
) {
    var tab by rememberSaveable { mutableStateOf(BodyTab.RESULTS) }

    LaunchedEffect(Unit) {
        viewModel.refreshExerciseResultSummaries()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Warm.colors.page)
    ) {
        ScreenTitle("Body")
        SegmentedPills(
            options = BodyTab.entries.map { it.label },
            selectedIndex = tab.ordinal,
            onSelect = { tab = BodyTab.entries[it] },
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        when (tab) {
            BodyTab.RESULTS -> ResultsTab(viewModel)
            BodyTab.RECOVERY -> RecoveryTab(viewModel)
        }
    }
}

@Composable
private fun ResultsTab(viewModel: WorkoutViewModel) {
    val results by viewModel.exerciseResultSummaries.collectAsState()
    // What needs attention comes first.
    val groups = listOf(
        "Time for a change" to results.filter { it.trend == ExerciseTrend.FLAT || it.trend == ExerciseTrend.DOWN },
        "Getting stronger" to results.filter { it.trend == ExerciseTrend.UP },
        "Just started" to results.filter { it.trend == ExerciseTrend.NEW }
    ).filter { it.second.isNotEmpty() }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = ListPadding) {
        if (groups.isEmpty()) item {
            Text(
                "Log a few exercises and your results will show up here.",
                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = Warm.colors.muted,
                textAlign = TextAlign.Center
            )
        }
        groups.forEach { (title, rows) ->
            item { GroupTitle(title) }
            item {
                WarmCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 3.dp)) {
                    rows.forEachIndexed { index, result ->
                        if (index > 0) HorizontalDivider(color = Warm.colors.line)
                        ResultRow(result)
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupTitle(text: String) {
    Text(text, Modifier.padding(top = 12.dp, bottom = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun ResultRow(result: ExerciseResultSummary) {
    val openHistory = LocalOpenHistory.current
    val (label, color) = when (result.trend) {
        ExerciseTrend.FLAT -> "Steady" to Warm.colors.muted
        ExerciseTrend.DOWN -> "Down" to Warm.colors.bad
        ExerciseTrend.UP, ExerciseTrend.NEW -> result.gain to Warm.colors.good
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Show history") { openHistory(result.exerciseId) }.padding(vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ExerciseThumbnail(result.name, Modifier.size(42.dp))
        Column(Modifier.weight(1f)) {
            Text(result.name, style = MaterialTheme.typography.titleSmall)
            Text("Best ${result.best}", style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted)
        }
        Text("${label.orEmpty()} ›".trim(), style = MaterialTheme.typography.titleSmall, color = color)
    }
}

@Composable
private fun RecoveryTab(viewModel: WorkoutViewModel) {
    val recoveryByGroup by viewModel.muscleGroupRecovery.collectAsState()
    val (ready, recovering) = RECOVERY_MUSCLE_GROUPS
        .map { it to WorkoutViewModel.currentRecoveryPct(recoveryByGroup[it]).roundToInt() }
        .partition { (_, percent) -> percent >= READY_PERCENT }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = ListPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (recovering.isNotEmpty()) item { GroupTitle("Still recovering") }
        items(recovering.sortedBy { it.second }) { (muscle, percent) ->
            WarmCard(Modifier.semantics(mergeDescendants = true) {}) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MuscleGroupAnatomicalIcon(muscle, size = 48.dp)
                    Column(Modifier.weight(1f)) {
                        Row(Modifier.padding(bottom = 6.dp)) {
                            Text(muscle, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                            Text("$percent%", style = MaterialTheme.typography.titleSmall)
                        }
                        WarmProgressBar(percent / 100f, color = recoveryColor(percent))
                    }
                }
            }
        }
        if (ready.isNotEmpty()) {
            item { GroupTitle("Ready to train") }
            item {
                WarmCard {
                    val columns = if (LocalDensity.current.fontScale > 1.2f) 3 else 4
                    ready.chunked(columns).forEach { row ->
                        Row(Modifier.padding(vertical = 6.dp)) {
                            row.forEach { (muscle, _) ->
                                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                    MuscleGroupAnatomicalIcon(muscle, size = 54.dp)
                                    Text(muscle, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                }
                            }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}
