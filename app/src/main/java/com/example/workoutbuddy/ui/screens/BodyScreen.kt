package com.example.workoutbuddy.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.example.workoutbuddy.theme.*
import com.example.workoutbuddy.viewmodel.ExerciseTrend
import com.example.workoutbuddy.viewmodel.WorkoutViewModel

private enum class BodyTab { RESULTS, RECOVERY }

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
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outline), RoundedCornerShape(12.dp))
        ) {
            listOf(BodyTab.RESULTS to "Results", BodyTab.RECOVERY to "Recovery").forEach { (t, label) ->
                val selected = tab == t
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) Warm.colors.ink else Color.Transparent)
                        .clickable(onClickLabel = "Select " + label + " tab") { tab = t }
                .semantics {
                    role = Role.Tab
                    this.selected = selected
                    contentDescription = label + " tab"
                }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (selected) Warm.colors.onInk else Warm.colors.muted,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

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
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            profile?.let { p ->
                ProfileScoresCard(
                    nickname = p.nickname,
                    strengthScore = p.strengthScore,
                    staminaScore = p.staminaScore,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
        }

        if (summaries.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Log a few exercises and your PRs will show up here.",
                        color = Warm.colors.muted,
                        fontSize = 13.sp
                    )
                }
            }
        } else {
            items(summaries) { summary ->
                ExerciseResultCard(summary = summary)
            }
        }
    }
}
@Composable
private fun ExerciseResultCard(summary: com.example.workoutbuddy.viewmodel.ExerciseResultSummary) {
    val (trendIcon, trendText, trendColor, trendBg) = when (summary.trend) {
        ExerciseTrend.UP -> Triple4(
            Icons.AutoMirrored.Filled.TrendingUp,
            "Improving",
            Warm.colors.good,
            Warm.colors.good.copy(alpha = 0.15f)
        )
        ExerciseTrend.DOWN -> Triple4(
            Icons.AutoMirrored.Filled.TrendingDown,
            "Declining",
            Warm.colors.bad,
            Warm.colors.bad.copy(alpha = 0.15f)
        )
        ExerciseTrend.FLAT -> Triple4(
            Icons.AutoMirrored.Filled.TrendingFlat,
            "Steady",
            Warm.colors.muted,
            Warm.colors.muted.copy(alpha = 0.12f)
        )
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header Row: Exercise Name & Trend Pill Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = summary.name,
                    fontWeight = FontWeight.Bold,
                    color = Warm.colors.ink,
                    fontSize = 15.sp,
                    modifier = Modifier.weight(1f, fill = false)
                )

                // Clear Trend Badge (Icon + Text)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(trendBg)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = trendIcon,
                        contentDescription = "Trend " + summary.trend.name.lowercase(),
                        tint = trendColor,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = trendText,
                        color = trendColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Divider Line
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                thickness = 1.dp
            )

            // PR Row: Personal Record Header + Prominent Highlight Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.EmojiEvents,
                        contentDescription = "Personal Record",
                        tint = Warm.colors.record,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "PERSONAL RECORD",
                        color = Warm.colors.muted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    )
                }

                // Highlighted PR Value Badge
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Warm.colors.ink.copy(alpha = 0.15f),
                    border = BorderStroke(1.dp, Warm.colors.ink.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = summary.prLabel,
                        color = Warm.colors.ink,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

private data class Triple4<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
private fun RecoveryTab(viewModel: WorkoutViewModel) {
    val recoveryByGroup by viewModel.muscleGroupRecovery.collectAsState()
    val muscleGroups = com.example.workoutbuddy.viewmodel.RECOVERY_MUSCLE_GROUPS

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(muscleGroups) { group ->
            val recoveryPct = WorkoutViewModel.currentRecoveryPct(recoveryByGroup[group])
            val barColor = when {
                recoveryPct >= 80 -> Warm.colors.good
                recoveryPct >= 40 -> Warm.colors.warning
                else -> Warm.colors.bad
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            com.example.workoutbuddy.ui.components.MuscleGroupAnatomicalIcon(
                                muscleGroup = group,
                                size = 40.dp
                            )
                            Text(
                                group.replace("_", " "),
                                fontWeight = FontWeight.Bold,
                                color = Warm.colors.ink,
                                fontSize = 15.sp
                            )
                        }
                        Text(
                            "${recoveryPct.toInt()}%",
                            fontWeight = FontWeight.Bold,
                            color = barColor,
                            fontSize = 15.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction = (recoveryPct / 100.0).toFloat().coerceIn(0f, 1f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(5.dp))
                                .background(barColor)
                        )
                    }
                }
            }
        }
    }
}
