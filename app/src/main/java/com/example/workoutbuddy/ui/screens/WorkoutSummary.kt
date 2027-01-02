package com.example.workoutbuddy.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import com.example.workoutbuddy.plan.Drain
import com.example.workoutbuddy.theme.PillShape
import com.example.workoutbuddy.ui.components.recoveryColor
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.workoutbuddy.data.SetField
import com.example.workoutbuddy.data.describeSet
import com.example.workoutbuddy.data.stepValue
import com.example.workoutbuddy.data.valuesFor
import com.example.workoutbuddy.theme.Warm
import com.example.workoutbuddy.theme.WorkoutBuddyTheme
import com.example.workoutbuddy.theme.WorkoutType
import com.example.workoutbuddy.ui.components.*
import com.example.workoutbuddy.ui.util.shareAchievementScreenshot
import com.example.workoutbuddy.viewmodel.ExerciseDetailState
import com.example.workoutbuddy.viewmodel.WorkoutDetailState
import com.example.workoutbuddy.viewmodel.WorkoutViewModel
import com.example.workoutbuddy.ui.util.LocalOpenHistory
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

// One finished workout, shown the same way right after it, for the rest of the day and in the Log.

private const val RECORDS_SHOWN = 3

internal fun plural(count: Int, one: String) = if (count == 1) "1 $one" else "$count ${one}s"

internal fun formatMinutes(seconds: Long): String = if (seconds < 60) "<1 min" else "${(seconds + 30) / 60} min"

internal fun formatDay(time: Long): String {
    val pattern = if (needsYear(time, System.currentTimeMillis())) "EEE d MMM yyyy" else "EEE d MMM"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(time))
}

/** "3 Oct", with the year when it was long ago. */
internal fun formatShortDay(time: Long, now: Long): String =
    SimpleDateFormat(if (needsYear(time, now)) "d MMM yyyy" else "d MMM", Locale.getDefault()).format(Date(time))

/** The month says enough until the same one comes round again. */
private fun needsYear(time: Long, now: Long): Boolean = now - time > 300 * 86_400_000L

private val WorkoutDetailState.type: WorkoutType? get() = WorkoutType.from(workout.category)
internal val WorkoutDetailState.name: String get() = type?.label ?: workout.category.replace("_", " ")
internal val WorkoutDetailState.size: String get() = "${formatMinutes(workout.durationInSeconds)} · ${plural(setCount, "set")}"

/** The workout just finished, until it is dismissed. Shown over whatever comes next. */
@Composable
fun FinishedWorkout(viewModel: WorkoutViewModel) {
    val finished by viewModel.workoutSummary.collectAsState()
    finished?.let { detail ->
        WorkoutDialog(detail, viewModel::dismissSummary) {
            WorkoutSummary(
                detail, title = "All done", subtitle = "${detail.name} · ${detail.size}",
                onDuration = { viewModel.updateCompletedWorkoutDuration(detail.workout.id, it) },
                countsUp = true
            ) { share ->
                Row(
                    Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SecondaryButton("Share", share, Modifier.weight(1f))
                    PrimaryButton("Done", viewModel::dismissSummary, Modifier.weight(1.2f))
                }
            }
        }
    }
}

/** A workout opened from the Log. */
@Composable
fun LoggedWorkout(detail: WorkoutDetailState, onBack: () -> Unit, onDuration: (Long) -> Unit, onDelete: () -> Unit) {
    WorkoutDialog(detail, onBack) {
        WorkoutSummary(
            detail, title = detail.name, subtitle = "${formatDay(detail.workout.date)} · ${detail.size}",
            onDuration = onDuration, onBack = onBack, onDelete = onDelete
        ) { Spacer(Modifier.navigationBarsPadding()) }
    }
}

@Composable
private fun WorkoutDialog(detail: WorkoutDetailState, onDismiss: () -> Unit, content: @Composable () -> Unit) =
    WorkoutBuddyTheme(isDark = Warm.colors.isDark, type = detail.type) { FullScreenDialog(onDismiss, onHeader = true, content = content) }

private enum class SummarySheet { MENU, DELETE, DURATION, EXERCISES }

/**
 * Header, highlights and everything that can be done with a finished workout. [below] scrolls with it,
 * [footer] stays at the bottom and gets the action that shares the workout.
 */
@Composable
fun WorkoutSummary(
    detail: WorkoutDetailState,
    title: String,
    subtitle: String,
    onDuration: (Long) -> Unit,
    onBack: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    countsUp: Boolean = false,
    below: @Composable ColumnScope.() -> Unit = {},
    footer: @Composable (share: () -> Unit) -> Unit = {}
) {
    var sheet by rememberSaveable { mutableStateOf<SummarySheet?>(null) }
    val close = { sheet = null }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    val backdrop = Warm.colors.page
    val share: () -> Unit = { scope.launch { shareAchievementScreenshot(context, layer, shareText(detail), backdrop) } }
    val sides = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(Modifier.drawWithContent {
                layer.record {
                    drawRect(backdrop)
                    this@drawWithContent.drawContent()
                }
                drawLayer(layer)
            }) {
                HillsHeader {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // The icons line up with the page edge, not with their larger touch area.
                        if (onBack != null) IconButton(onBack, Modifier.offset(x = (-12).dp)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                        Text(
                            title,
                            Modifier.weight(1f).semantics { heading() },
                            style = if (onBack == null) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineMedium
                        )
                        IconButton({ sheet = SummarySheet.MENU }, Modifier.offset(x = 12.dp)) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More")
                        }
                    }
                    Text(subtitle, style = MaterialTheme.typography.titleSmall)
                }
                Column(Modifier.then(sides).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Highlights(detail, countsUp)
                }
            }
            Column(Modifier.then(sides).padding(horizontal = 16.dp).padding(bottom = 12.dp)) {
                Row(
                    Modifier.fillMaxWidth().clickable { sheet = SummarySheet.EXERCISES }.heightIn(min = 52.dp).padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${plural(detail.exerciseDetails.size, "exercise")}, ${plural(detail.setCount, "set")}",
                        Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium
                    )
                    Text("See all ›", style = MaterialTheme.typography.titleSmall)
                }
                below()
            }
        }
        footer(share)
    }

    when (sheet) {
        SummarySheet.MENU -> MenuSheet(detail.name, close) {
            MenuRow("Share", { close(); share() })
            MenuRow("Edit duration", { sheet = SummarySheet.DURATION })
            if (onDelete != null) MenuRow("Delete workout", { sheet = SummarySheet.DELETE }, color = Warm.colors.bad)
        }
        SummarySheet.DELETE -> MenuSheet("Delete this workout?", close) {
            Text("Its sets and records are removed for good.", Modifier.padding(bottom = 16.dp), style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("Keep it", close, Modifier.weight(1f))
                SecondaryButton("Delete", { close(); onDelete?.invoke() }, Modifier.weight(1f), color = Warm.colors.bad)
            }
        }
        SummarySheet.DURATION -> EditDurationDialog(
            seconds = detail.workout.durationInSeconds.toInt(),
            onSave = { onDuration(it.toLong()); close() },
            onDismiss = close
        )
        SummarySheet.EXERCISES -> FullScreenDialog(close) { AllExercises(detail, close) }
        null -> {}
    }
}

private fun shareText(detail: WorkoutDetailState): String {
    val stats = buildList {
        add("${detail.workout.totalCalories.toInt()} kcal burned")
        if (detail.workout.totalVolumeKg > 0) add("${detail.workout.totalVolumeKg.toInt()} kg lifted")
        if (detail.records.isNotEmpty()) add("${plural(detail.records.size, "record")} broken 🏆")
    }
    return "Just crushed a workout on WorkoutBuddy: ${stats.joinToString(", ")}! 💪"
}

// --- Highlights ---

@Composable
private fun Highlights(detail: WorkoutDetailState, countsUp: Boolean) {
    if (detail.records.isNotEmpty()) RecordsCard(detail.records)
    WarmCard {
        Totals(detail, countsUp)
        // Fewer muscles fit beside each other with large text.
        val muscles = detail.muscles.take(if (LocalDensity.current.fontScale > 1.2f) 3 else 4)
        if (muscles.isEmpty()) return@WarmCard
        HorizontalDivider(Modifier.padding(vertical = 12.dp), color = Warm.colors.line)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            muscles.forEach { muscle ->
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
                    MuscleGroupAnatomicalIcon(muscle, size = 60.dp)
                    detail.drain[muscle]?.let { DrainBar(it, countsUp, Modifier.padding(top = 8.dp).widthIn(max = 84.dp)) }
                    Text(muscle, Modifier.padding(top = 5.dp), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** What is left of a muscle, with the part this workout used in stripes behind it. Empties at first when [animates]. */
@Composable
private fun DrainBar(drain: Drain, animates: Boolean, modifier: Modifier = Modifier) {
    val before = drain.beforePct.toFloat() / 100
    val after = drain.afterPct.toFloat() / 100
    val left = remember { Animatable(if (animates) before else after) }
    LaunchedEffect(after) { left.animateTo(after, tween(900, delayMillis = 350, easing = FastOutSlowInEasing)) }

    val track = Warm.colors.track
    val surface = Warm.colors.surface
    val used = Warm.colors.bad
    val color = recoveryColor(drain.afterPct.roundToInt())
    val description = "${drain.beforePct.roundToInt()}% recovered before, ${drain.afterPct.roundToInt()}% after"
    Canvas(modifier.fillMaxWidth().height(7.dp).clip(PillShape).semantics { contentDescription = description }) {
        drawRect(track)
        clipRect(right = size.width * before) {
            drawRect(lerp(used, surface, 0.55f))
            val stripe = 3.dp.toPx()
            var x = -size.height
            while (x < size.width) {
                drawLine(used, Offset(x, size.height + stripe), Offset(x + size.height / 2, -stripe), stripe)
                x += stripe * 2.2f
            }
        }
        // A thin gap keeps a red rest apart from the red stripes.
        val width = size.width * left.value
        if (left.value < before) drawRect(surface, size = Size(width + 1.5.dp.toPx(), size.height))
        drawRoundRect(color, Offset(width - size.width, 0f), size, cornerRadius = CornerRadius(size.height / 2))
    }
}

@Composable
private fun RecordsCard(records: List<Pair<String, String>>) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(Warm.colors.sun)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        CompositionLocalProvider(LocalContentColor provides Warm.colors.onSun) {
            Text("${plural(records.size, "record")} broken", style = MaterialTheme.typography.titleMedium)
            records.take(RECORDS_SHOWN).forEach { (name, result) ->
                Row(Modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(result, style = MaterialTheme.typography.titleSmall)
                }
            }
            if (records.size > RECORDS_SHOWN) Text("and ${records.size - RECORDS_SHOWN} more", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun Totals(detail: WorkoutDetailState, countsUp: Boolean) {
    val progress = remember { Animatable(if (countsUp) 0f else 1f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
    fun counted(value: Double) = String.format(Locale.getDefault(), "%,d", (value * progress.value).roundToInt())

    val workout = detail.workout
    val totals = buildList {
        if (workout.totalVolumeKg > 0) add("${counted(workout.totalVolumeKg)} kg" to "lifted")
        add("${counted(workout.totalCalories)} kcal" to "burned")
        if (workout.totalSteps > 0) add(counted(workout.totalSteps.toDouble()) to "steps")
        if (workout.strengthGain > 0.001) add("+${String.format(Locale.getDefault(), "%.1f", workout.strengthGain)}" to "strength")
        if (workout.staminaGain > 0.001) add("+${String.format(Locale.getDefault(), "%.1f", workout.staminaGain)}" to "stamina")
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val columns = if (totals.size == 4) 2 else 3
        totals.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (value, label) ->
                    Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                        Text(value, style = MaterialTheme.typography.titleLarge)
                        Text(label, style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted)
                    }
                }
                if (totals.size > columns) repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

// --- Every set ---

@Composable
private fun AllExercises(detail: WorkoutDetailState, onBack: () -> Unit) {
    Column(Modifier.safeDrawingPadding()) {
        ScreenTitle(plural(detail.exerciseDetails.size, "exercise"), onBack = onBack)
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(detail.exerciseDetails) { ExerciseSetsCard(it) }
        }
    }
}

@Composable
private fun ExerciseSetsCard(detail: ExerciseDetailState) {
    val openHistory = LocalOpenHistory.current
    WarmCard(onClick = { openHistory(detail.exercise.id) }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ExerciseThumbnail(detail.exercise.name, Modifier.size(42.dp))
            Text(detail.exercise.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Text("History ›", style = MaterialTheme.typography.labelMedium, color = Warm.colors.muted)
        }
        detail.sets.forEach { set ->
            Row(Modifier.fillMaxWidth().padding(top = 6.dp).semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Set ${set.setNumber}", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted)
                if (set.isPR) Text("Record", style = MaterialTheme.typography.labelMedium, color = Warm.colors.record)
                Text(describeSet(detail.exercise, set.valuesFor(detail.exercise)), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun EditDurationDialog(seconds: Int, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    var edited by rememberSaveable { mutableStateOf(seconds) }
    var showPad by rememberSaveable { mutableStateOf(false) }
    Dialog(onDismissRequest = onDismiss) {
        DialogPanel {
            Text("Edit duration", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(16.dp))
            NumberStepper(
                field = SetField.TIME,
                value = edited.toDouble(),
                onStep = { edited = stepValue(SetField.TIME, edited.toDouble(), it * 60.0).toInt() },
                onStepsDone = {},
                onEdit = { showPad = true }
            )
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("Cancel", onDismiss, Modifier.weight(1f))
                PrimaryButton("Save", { onSave(edited) }, Modifier.weight(1f))
            }
        }
    }
    if (showPad) {
        NumberPadSheet(
            field = SetField.TIME,
            value = edited.toDouble(),
            onDone = { edited = it.toInt(); showPad = false },
            onDismiss = { showPad = false }
        )
    }
}
