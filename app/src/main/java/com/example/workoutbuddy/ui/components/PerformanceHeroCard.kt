package com.example.workoutbuddy.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.example.workoutbuddy.theme.Warm

// Callout label for a 0-100 performance score.
fun performanceCallout(score: Int): String = when {
    score <= 50 -> "OK"
    score <= 75 -> "Good"
    score <= 90 -> "Great"
    else -> "Amazing!"
}

/**
 * Performance score ring with calories and sets beside it, drawn on the workout header.
 * [score] is null until the first set is completed. [stacked] puts the numbers under the ring.
 */
@Composable
fun PerformanceSummary(
    score: Int?,
    burnedCalories: Double,
    completedSets: Int,
    totalSets: Int,
    modifier: Modifier = Modifier,
    stacked: Boolean = false
) {
    if (stacked) {
        Column(modifier) {
            PerformanceScoreRing(score, Modifier.size(128.dp))
            Spacer(Modifier.height(12.dp))
            Text("${burnedCalories.toInt()} kcal · $completedSets/$totalSets sets", style = MaterialTheme.typography.titleSmall)
        }
    } else Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        PerformanceScoreRing(score, Modifier.size(128.dp))
        Spacer(Modifier.width(20.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            HeaderStat("${burnedCalories.toInt()}", "kcal")
            HeaderStat("$completedSets/$totalSets", "sets")
        }
    }
}

@Composable
private fun HeaderStat(value: String, unit: String) {
    Row {
        Text(value, Modifier.alignByBaseline(), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.width(5.dp))
        Text(unit, Modifier.alignByBaseline(), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun PerformanceScoreRing(score: Int?, modifier: Modifier = Modifier) {
    val fraction by animateFloatAsState(
        targetValue = (score ?: 0) / 100f,
        animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing),
        label = "performanceRing"
    )
    val callout = score?.let { performanceCallout(it) } ?: "Not started"
    ProgressRing(
        fraction = fraction,
        color = Warm.colors.onHeader,
        track = Warm.colors.headerTrack,
        modifier = modifier.clearAndSetSemantics {
            contentDescription = "Performance score: ${score ?: callout}" + if (score != null) ", $callout" else ""
        }
    ) {
        Text(score?.toString() ?: "–", style = MaterialTheme.typography.displaySmall)
        Text(callout, style = MaterialTheme.typography.labelSmall)
    }
}
