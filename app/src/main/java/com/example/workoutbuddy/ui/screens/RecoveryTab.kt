package com.example.workoutbuddy.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.workoutbuddy.plan.MuscleStatus
import com.example.workoutbuddy.plan.MuscleTraining
import com.example.workoutbuddy.plan.Recovery
import com.example.workoutbuddy.steps.StepCalendar
import com.example.workoutbuddy.theme.Warm
import com.example.workoutbuddy.theme.WorkoutType
import com.example.workoutbuddy.ui.components.ContentSheet
import com.example.workoutbuddy.ui.components.MuscleGroupAnatomicalIcon
import com.example.workoutbuddy.ui.components.READY_PERCENT
import com.example.workoutbuddy.ui.components.WarmCard
import com.example.workoutbuddy.ui.components.WarmProgressBar
import com.example.workoutbuddy.ui.components.recoveryColor
import com.example.workoutbuddy.viewmodel.RECOVERY_MUSCLE_GROUPS
import com.example.workoutbuddy.viewmodel.WorkoutViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private const val LEFT_OUT_SHOWN = 2
private const val EVENING_HOUR = 17
private const val NEVER_TRAINED = "Not trained yet"

/** Every muscle with how recovered it is, the most tired first. A tap tells why. */
@Composable
internal fun RecoveryTab(viewModel: WorkoutViewModel) {
    val overview = viewModel.recoveryOverview.collectAsState().value ?: return
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val now = System.currentTimeMillis()
    val percents = RECOVERY_MUSCLE_GROUPS.associateWith {
        WorkoutViewModel.currentRecoveryPct(overview.muscles[it]?.fatigue, now).roundToInt()
    }
    val (ready, tired) = RECOVERY_MUSCLE_GROUPS.partition { percents.getValue(it) >= READY_PERCENT }
    val columns = if (LocalDensity.current.fontScale > 1.3f) 1 else 2

    LazyColumn(Modifier.fillMaxSize(), contentPadding = ListPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items((tired.sortedBy { percents.getValue(it) } + ready).chunked(columns)) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { muscle ->
                    MuscleCard(muscle, percents.getValue(muscle), overview.muscles[muscle], now, Modifier.weight(1f)) { open = muscle }
                }
            }
        }
        items(overview.leftOut.take(LEFT_OUT_SHOWN)) { muscle ->
            WarmCard(Modifier.semantics(mergeDescendants = true) {}, onClick = { open = muscle }) {
                MuscleHeader(muscle, 42.dp, leftOutTitle(muscle), lastTrained(overview.muscles[muscle], now)?.let { "Last trained $it" } ?: NEVER_TRAINED)
            }
        }
    }

    open?.let { MuscleSheet(it, percents.getValue(it), overview.muscles[it], now) { open = null } }
}

@Composable
private fun MuscleCard(muscle: String, percent: Int, status: MuscleStatus?, now: Long, modifier: Modifier, onClick: () -> Unit) {
    WarmCard(modifier.semantics(mergeDescendants = true) {}, onClick, PaddingValues(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            MuscleGroupAnatomicalIcon(muscle, size = 42.dp)
            Column(Modifier.weight(1f)) {
                Text(muscle, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                RecoveryBar(percent, Modifier.padding(top = 4.dp, bottom = 3.dp), 6.dp)
                // Empty for a tired muscle, where the bar says enough, so that all cards are as tall.
                Text(
                    if (percent >= READY_PERCENT) cardText(lastTrained(status, now)) else "",
                    style = MaterialTheme.typography.labelSmall, color = Warm.colors.muted, maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun RecoveryBar(percent: Int, modifier: Modifier = Modifier, height: Dp) {
    WarmProgressBar(percent / 100f, modifier.semantics { contentDescription = "$percent% recovered" }, recoveryColor(percent), height)
}

@Composable
private fun MuscleHeader(muscle: String, iconSize: Dp, title: String, detail: String, trailing: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        MuscleGroupAnatomicalIcon(muscle, size = iconSize)
        Column(Modifier.weight(1f)) {
            Text(title, style = if (iconSize > 50.dp) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted)
        }
        trailing?.let { Text(it, style = MaterialTheme.typography.titleLarge) }
    }
}

/** When the muscle is ready, and which exercises tired it. */
@Composable
private fun MuscleSheet(muscle: String, percent: Int, status: MuscleStatus?, now: Long, onDismiss: () -> Unit) {
    val tired = status != null && percent < READY_PERCENT
    ContentSheet(onDismiss) {
        MuscleHeader(
            muscle, 60.dp, muscle,
            if (tired) readyText(Recovery.readyAt(status!!.fatigue), now) else "Ready to train",
            "$percent%".takeIf { tired }
        )
        RecoveryBar(percent, Modifier.padding(top = 14.dp, bottom = 6.dp), 8.dp)
        if (tired) status!!.causes.forEach { training ->
            Text(
                causeTitle(training, now),
                Modifier.padding(top = 12.dp, bottom = 2.dp).semantics { heading() },
                style = MaterialTheme.typography.titleSmall
            )
            training.sets.entries.forEachIndexed { index, (name, count) ->
                if (index > 0) HorizontalDivider(color = Warm.colors.line)
                SheetRow(name, plural(count, "set"))
            }
        } else SheetRow("Last trained", lastTrained(status, now)?.replaceFirstChar { it.uppercase() } ?: NEVER_TRAINED)
    }
}

@Composable
private fun SheetRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = Warm.colors.muted)
    }
}

private fun cardText(trained: String?) = when {
    trained == null -> NEVER_TRAINED
    trained.endsWith("ago") -> trained
    else -> "Trained $trained"
}

private fun leftOutTitle(muscle: String) = "$muscle ${if (muscle.endsWith("s")) "are" else "is"} being left out"

private fun format(time: Long, pattern: String) = SimpleDateFormat(pattern, Locale.getDefault()).format(Date(time))

private fun daysBetween(from: Long, to: Long) = StepCalendar.dayOf(to) - StepCalendar.dayOf(from)

/** "today", "yesterday" or "5 days ago". Null for a muscle that was never trained. */
private fun lastTrained(status: MuscleStatus?, now: Long): String? =
    status?.let {
        when (val days = daysBetween(it.fatigue.lastUpdatedAt, now)) {
            0L -> "today"
            1L -> "yesterday"
            else -> "$days days ago"
        }
    }

internal fun readyText(readyAt: Long, now: Long): String = "Ready " + when (daysBetween(now, readyAt)) {
    0L -> if (Calendar.getInstance().apply { timeInMillis = readyAt }.get(Calendar.HOUR_OF_DAY) >= EVENING_HOUR) "tonight" else "later today"
    1L -> "tomorrow"
    else -> format(readyAt, "EEEE")
}

internal fun causeTitle(training: MuscleTraining, now: Long): String {
    val day = when (daysBetween(training.at, now)) {
        0L -> "today"
        1L -> "yesterday"
        else -> format(training.at, "EEEE")
    }
    val name = WorkoutType.from(training.category)?.label?.lowercase()
    return "From $day\u2019s ${listOfNotNull(name, "workout").joinToString(" ")}"
}
