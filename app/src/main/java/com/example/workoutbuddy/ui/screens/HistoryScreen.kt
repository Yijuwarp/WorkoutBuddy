package com.example.workoutbuddy.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.example.workoutbuddy.data.SetField
import com.example.workoutbuddy.data.describeField
import com.example.workoutbuddy.data.describeSet
import com.example.workoutbuddy.theme.PillShape
import com.example.workoutbuddy.theme.Warm
import com.example.workoutbuddy.theme.WorkoutBuddyTheme
import com.example.workoutbuddy.theme.WorkoutType
import com.example.workoutbuddy.ui.components.ExerciseThumbnail
import com.example.workoutbuddy.ui.components.FullScreenDialog
import com.example.workoutbuddy.ui.components.HillsHeader
import com.example.workoutbuddy.ui.components.SecondaryButton
import com.example.workoutbuddy.ui.components.WarmCard
import com.example.workoutbuddy.viewmodel.ExerciseHistory
import com.example.workoutbuddy.viewmodel.HistoryWorkout
import com.example.workoutbuddy.viewmodel.WorkoutViewModel
import com.example.workoutbuddy.viewmodel.describeSets
import kotlin.math.roundToInt

private const val THREE_MONTHS_MS = 92 * 86_400_000L
private const val WORKOUTS_SHOWN = 5
/** From this many workouts without a record, the page says so. */
private const val STALLED_WORKOUTS = 3

/** How an exercise went over time, shown over whatever was open. */
@Composable
fun ExerciseHistoryPage(viewModel: WorkoutViewModel, exerciseId: Int, onBack: () -> Unit) {
    val history by produceState<ExerciseHistory?>(null, exerciseId) { value = viewModel.exerciseHistory(exerciseId) }
    history?.let {
        WorkoutBuddyTheme(isDark = Warm.colors.isDark, type = WorkoutType.from(it.exercise.category)) {
            FullScreenDialog(onBack, onHeader = true) { HistoryScreen(it, onBack) }
        }
    }
}

@Composable
internal fun HistoryScreen(history: ExerciseHistory, onBack: () -> Unit, now: Long = System.currentTimeMillis()) {
    val exercise = history.exercise
    val workouts = history.workouts
    var showAll by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(Warm.colors.page).verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        HillsHeader {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // The arrow lines up with the page edge, not with its larger touch area.
                IconButton(onBack, Modifier.offset(x = (-12).dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                Column(Modifier.weight(1f).offset(x = (-8).dp)) {
                    Text(exercise.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
                    Text(exercise.bodyPart, style = MaterialTheme.typography.labelMedium)
                }
                ExerciseThumbnail(exercise.name, Modifier.size(54.dp))
            }
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val best = history.best
            if (best == null) {
                WarmCard {
                    Text("Not done yet", style = MaterialTheme.typography.titleMedium)
                    Text("Your sets and progress show up here once you've logged it.", style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted)
                }
                return@Column
            }
            if (history.workoutsSinceRecord >= STALLED_WORKOUTS) WarmCard {
                Text("No record in your last ${history.workoutsSinceRecord} workouts", style = MaterialTheme.typography.titleMedium)
                Text("Your best is still ${describeSet(exercise, best)}.", style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted)
            }
            WarmCard {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Fact(describeSet(exercise, best).let { if (exercise.usesWeight) it.removeSuffix(" reps") else it }, "best", Modifier.weight(1.4f))
                    history.gain?.let { Fact(it, "since ${formatShortDay(workouts.first().date, now)}", Modifier.weight(1f)) }
                    Fact("${workouts.size}", if (workouts.size == 1) "workout" else "workouts", Modifier.weight(0.8f))
                }
            }
            WarmCard {
                if (workouts.size > 1) Progress(history, now) else {
                    Text("Your chart starts next time", style = MaterialTheme.typography.titleMedium)
                    Text("It needs two workouts to draw a line.", style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted)
                }
            }
            WarmCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
                val newestFirst = workouts.asReversed()
                newestFirst.take(if (showAll) workouts.size else WORKOUTS_SHOWN).forEachIndexed { index, workout ->
                    if (index > 0) HorizontalDivider(color = Warm.colors.line)
                    PastWorkout(history, workout)
                }
            }
            if (workouts.size > WORKOUTS_SHOWN) {
                SecondaryButton(if (showAll) "Show fewer" else "Show all ${workouts.size}", { showAll = !showAll }, Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun Fact(value: String, label: String, modifier: Modifier) {
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(label, style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted)
    }
}

@Composable
private fun PastWorkout(history: ExerciseHistory, workout: HistoryWorkout) {
    Column(Modifier.fillMaxWidth().padding(vertical = 11.dp).semantics(mergeDescendants = true) {}) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(formatDay(workout.date), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted)
            if (workout.isRecord) Text(
                "Record",
                Modifier.clip(PillShape).background(Warm.colors.sun).padding(horizontal = 10.dp, vertical = 1.dp),
                style = MaterialTheme.typography.labelSmall, color = Warm.colors.onSun
            )
        }
        Text(describeSets(history.exercise, workout.sets), style = MaterialTheme.typography.titleMedium)
    }
}

// --- Chart ---

@Composable
private fun Progress(history: ExerciseHistory, now: Long) {
    val recent = history.workouts.filter { it.date >= now - THREE_MONTHS_MS }
    // Nothing to choose between when one of the two would be empty or the same.
    val hasChoice = recent.size in 2 until history.workouts.size
    var wantsAll by rememberSaveable { mutableStateOf(false) }
    val shown = if (hasChoice && !wantsAll) recent else history.workouts
    var picked by rememberSaveable(shown.size) { mutableIntStateOf(shown.lastIndex) }
    val workout = shown[picked]
    val text = describeSet(history.exercise, history.chartSet(workout))
    val estimate = if (history.chartsEstimate) "Estimated max ${describeField(SetField.WEIGHT, roundToTenth(history.chartValue(workout)))}" else null

    Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(formatDay(workout.date), style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted)
                if (workout.isRecord) Text("Record", style = MaterialTheme.typography.labelMedium, color = Warm.colors.record)
            }
            estimate?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted) }
        }
        if (hasChoice) Row {
            RangeChoice("3 months", !wantsAll) { wantsAll = false }
            RangeChoice("All", wantsAll) { wantsAll = true }
        }
    }
    BestSetChart(
        shown, shown.map(history::chartValue), history.chartField, picked, { picked = it }, now,
        Modifier
            .fillMaxWidth()
            .height(176.dp)
            .semantics {
                contentDescription = "Best set of each workout"
                stateDescription = listOfNotNull(formatDay(workout.date), text, estimate, "record".takeIf { workout.isRecord }).joinToString(", ")
                progressBarRangeInfo = ProgressBarRangeInfo(picked.toFloat(), 0f..shown.lastIndex.toFloat(), (shown.size - 2).coerceAtLeast(0))
                setProgress { picked = it.roundToInt().coerceIn(shown.indices); true }
            }
    )
}

@Composable
private fun RangeChoice(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        Modifier
            .clip(PillShape)
            .background(if (selected) Warm.colors.ink else Warm.colors.surface)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        style = MaterialTheme.typography.labelMedium,
        color = if (selected) Warm.colors.onInk else Warm.colors.muted
    )
}

private fun roundToTenth(value: Double) = (value * 10).roundToInt() / 10.0

/** A line through the [values] of the workouts, with records in gold. Tap it to pick a workout. */
@Composable
private fun BestSetChart(
    workouts: List<HistoryWorkout>, values: List<Double>, field: SetField,
    picked: Int, onPick: (Int) -> Unit, now: Long, modifier: Modifier
) {
    val colors = Warm.colors
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = colors.muted)
    val lowest = values.min()
    val highest = values.max()
    val ticks = listOf(lowest, (lowest + highest) / 2, highest)
        .map { if (field == SetField.REPS || field == SetField.TIME) it.roundToInt().toDouble() else roundToTenth(it) }
        .distinct().map { it to measurer.measure(describeField(field, it), labelStyle, maxLines = 1) }
    val first = measurer.measure(formatShortDay(workouts.first().date, now), labelStyle)
    val last = measurer.measure(formatShortDay(workouts.last().date, now), labelStyle)
    val labelWidth = ticks.maxOf { it.second.size.width }
    val currentOnPick by rememberUpdatedState(onPick)

    Canvas(modifier.pointerInput(workouts, labelWidth) {
        detectTapGestures { tap ->
            val left = labelWidth + 16.dp.toPx()
            val share = (tap.x - left) / (size.width - 8.dp.toPx() - left)
            currentOnPick((share * workouts.lastIndex).roundToInt().coerceIn(workouts.indices))
        }
    }) {
        val left = labelWidth + 16.dp.toPx()
        val right = size.width - 8.dp.toPx()
        val top = 10.dp.toPx()
        val floor = size.height - first.size.height - 6.dp.toPx()
        val bottom = floor - 10.dp.toPx()
        fun x(index: Int) = left + (right - left) * index / workouts.lastIndex
        // Without any change the line runs through the middle.
        fun y(value: Double) = if (highest == lowest) (top + bottom) / 2 else bottom - ((value - lowest) / (highest - lowest)).toFloat() * (bottom - top)

        ticks.forEach { (value, label) ->
            val y = y(value.coerceIn(lowest, highest))
            drawLine(colors.line, Offset(left, y), Offset(right, y), 1.5.dp.toPx())
            drawText(label, topLeft = Offset(left - 10.dp.toPx() - label.size.width, y - label.size.height / 2))
        }
        drawText(first, topLeft = Offset(left, size.height - first.size.height))
        drawText(last, topLeft = Offset(right - last.size.width, size.height - last.size.height))

        val line = Path().apply { values.forEachIndexed { i, value -> if (i == 0) moveTo(x(i), y(value)) else lineTo(x(i), y(value)) } }
        drawPath(Path().apply { addPath(line); lineTo(right, floor); lineTo(left, floor); close() }, colors.header.copy(alpha = 0.38f))
        drawPath(line, colors.ink, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawLine(
            colors.ink, Offset(x(picked), 0f), Offset(x(picked), floor), 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()))
        )
        workouts.forEachIndexed { i, workout ->
            if (!workout.isRecord && i != picked) return@forEachIndexed
            val center = Offset(x(i), y(values[i]))
            val radius = (if (i == picked) 7 else 4.5f).toFloat().dp.toPx()
            drawCircle(if (workout.isRecord) colors.sun else colors.surface, radius, center)
            drawCircle(colors.ink, radius, center, style = Stroke(2.dp.toPx()))
        }
    }
}
