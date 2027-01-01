package com.example.workoutbuddy.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingFlat
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.workoutbuddy.theme.Warm
import com.example.workoutbuddy.ui.components.MuscleGroupAnatomicalIcon
import com.example.workoutbuddy.ui.components.ScreenTitle
import com.example.workoutbuddy.ui.components.SegmentedPills
import com.example.workoutbuddy.ui.components.WarmCard
import com.example.workoutbuddy.ui.components.WarmProgressBar
import com.example.workoutbuddy.viewmodel.ExerciseResultSummary
import com.example.workoutbuddy.viewmodel.ExerciseTrend
import com.example.workoutbuddy.viewmodel.RECOVERY_MUSCLE_GROUPS
import com.example.workoutbuddy.viewmodel.WorkoutViewModel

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
    val profile by viewModel.userProfile.collectAsState()
    val summaries by viewModel.exerciseResultSummaries.collectAsState()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = ListPadding,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        profile?.let { p ->
            item {
                ProfileScoresCard(
                    nickname = p.nickname,
                    strengthScore = p.strengthScore,
                    staminaScore = p.staminaScore
                )
            }
        }

        if (summaries.isEmpty()) {
            item {
                Text(
                    "Log a few exercises and your records will show up here.",
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Warm.colors.muted,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            items(summaries) { summary ->
                ExerciseResultCard(summary)
            }
        }
    }
}

@Composable
private fun ExerciseResultCard(summary: ExerciseResultSummary) {
    val colors = Warm.colors
    val (trendIcon, trendText, trendColor) = when (summary.trend) {
        ExerciseTrend.UP -> Triple(Icons.AutoMirrored.Filled.TrendingUp, "Improving", colors.good)
        ExerciseTrend.DOWN -> Triple(Icons.AutoMirrored.Filled.TrendingDown, "Declining", colors.bad)
        ExerciseTrend.FLAT -> Triple(Icons.AutoMirrored.Filled.TrendingFlat, "Steady", colors.muted)
    }

    WarmCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(summary.name, style = MaterialTheme.typography.titleSmall, color = colors.ink)
                Text("Personal record", style = MaterialTheme.typography.labelSmall, color = colors.muted)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = trendIcon,
                        contentDescription = "Trend " + summary.trend.name.lowercase(),
                        tint = trendColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(trendText, style = MaterialTheme.typography.labelSmall, color = trendColor)
                }
                Text(summary.prLabel, style = MaterialTheme.typography.titleMedium, color = colors.record)
            }
        }
    }
}

@Composable
private fun RecoveryTab(viewModel: WorkoutViewModel) {
    val recoveryByGroup by viewModel.muscleGroupRecovery.collectAsState()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = ListPadding,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(RECOVERY_MUSCLE_GROUPS) { group ->
            val recoveryPct = WorkoutViewModel.currentRecoveryPct(recoveryByGroup[group])
            val barColor = when {
                recoveryPct >= 80 -> Warm.colors.good
                recoveryPct >= 40 -> Warm.colors.warning
                else -> Warm.colors.bad
            }
            WarmCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MuscleGroupAnatomicalIcon(muscleGroup = group, size = 40.dp)
                    Text(
                        group.replace("_", " "),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                        color = Warm.colors.ink
                    )
                    Text(
                        "${recoveryPct.toInt()}%",
                        style = MaterialTheme.typography.titleMedium,
                        color = Warm.colors.ink
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                WarmProgressBar(fraction = (recoveryPct / 100.0).toFloat(), color = barColor)
            }
        }
    }
}
