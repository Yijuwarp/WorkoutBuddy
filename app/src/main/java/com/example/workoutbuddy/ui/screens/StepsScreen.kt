package com.example.workoutbuddy.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.workoutbuddy.data.database.StepDayEntity
import com.example.workoutbuddy.steps.HealthConnectStatus
import com.example.workoutbuddy.steps.MAX_DAY_STEPS
import com.example.workoutbuddy.steps.StepCalendar
import com.example.workoutbuddy.steps.StepGoal
import com.example.workoutbuddy.steps.StepSourceId
import com.example.workoutbuddy.steps.StepsState
import com.example.workoutbuddy.steps.StepsStatus
import com.example.workoutbuddy.steps.isReached
import com.example.workoutbuddy.theme.Warm
import com.example.workoutbuddy.theme.WorkoutBuddyTheme
import com.example.workoutbuddy.theme.WorkoutType
import com.example.workoutbuddy.ui.components.CountStepper
import com.example.workoutbuddy.ui.components.FullScreenDialog
import com.example.workoutbuddy.ui.components.HillsHeader
import com.example.workoutbuddy.ui.components.MenuSheet
import com.example.workoutbuddy.ui.components.PrimaryButton
import com.example.workoutbuddy.ui.components.ProgressRing
import com.example.workoutbuddy.ui.components.SecondaryButton
import com.example.workoutbuddy.ui.components.WarmCard
import com.example.workoutbuddy.ui.components.WarmProgressBar
import com.example.workoutbuddy.viewmodel.WorkoutViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private const val CORRECTION_STEP = 500

internal fun count(steps: Int) = String.format(Locale.getDefault(), "%,d", steps)

private fun dayName(day: Long, pattern: String) = SimpleDateFormat(pattern, Locale.getDefault()).format(Date(StepCalendar.startOf(day)))

private val StepDayEntity.steps: Int get() = total ?: 0
private val StepDayEntity.fraction: Float get() = if (goal > 0) steps.toFloat() / goal else 0f
private val StepDayEntity.progressText: String get() = if (isReached) "Goal reached" else "${count((goal - steps).coerceAtLeast(0))} to go"

// --- At the bottom of the Workout tab ---

/** Today's steps, or a way to turn counting on. */
@Composable
fun StepsBand(viewModel: WorkoutViewModel) {
    val state by viewModel.steps.state.collectAsState()
    var isOpen by rememberSaveable { mutableStateOf(false) }
    val setUp = rememberStepsSetup(viewModel)

    val steps = state ?: return
    when (steps.status) {
        StepsStatus.UNSUPPORTED, StepsStatus.OFF -> {}
        StepsStatus.NOT_ASKED -> Band {
            Notice("Count your steps too?", "Active days keep your stamina up.", "Turn on", setUp, onDismiss = { viewModel.turnStepsOff() })
        }
        StepsStatus.PAUSED -> Band { PausedNotice(steps, setUp) }
        StepsStatus.ON -> steps.today?.let { today -> Band(onClick = { isOpen = true }) { TodaysSteps(today) } }
    }
    if (isOpen) StepsPage(viewModel) { isOpen = false }
}

/** The Steps screen, over whatever is open. Shows nothing while steps are off. */
@Composable
fun StepsPage(viewModel: WorkoutViewModel, onBack: () -> Unit) {
    val state by viewModel.steps.state.collectAsState()
    val setUp = rememberStepsSetup(viewModel)
    val steps = state?.takeIf { it.days.isNotEmpty() } ?: return
    FullScreenDialog(onBack, onHeader = true) {
        WorkoutBuddyTheme(isDark = Warm.colors.isDark, type = WorkoutType.CARDIO) {
            StepsScreen(steps, onBack, onCorrect = viewModel::correctSteps, onFix = setUp)
        }
    }
}

@Composable
private fun Band(onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(Warm.colors.stepsBand)) {
        HorizontalDivider(thickness = 2.5.dp, color = Warm.colors.type(WorkoutType.CARDIO).fill)
        Column(
            Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClickLabel = "Show steps", onClick = onClick) else Modifier)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            content = content
        )
    }
}

@Composable
private fun TodaysSteps(today: StepDayEntity) {
    Row(Modifier.padding(bottom = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Footprints(Modifier.padding(end = 9.dp).size(22.dp))
        Text("${count(today.steps)} steps", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Text("${today.progressText} ›", style = MaterialTheme.typography.labelMedium)
    }
    WarmProgressBar(today.fraction, color = Warm.colors.good, height = 8.dp, track = Warm.colors.surface)
}

/** Two footprints, each a sole and a heel. */
@Composable
private fun Footprints(modifier: Modifier) {
    val color = LocalContentColor.current
    Canvas(modifier) {
        val u = size.minDimension / 24f
        fun print(x: Float, y: Float, width: Float, height: Float) =
            drawOval(color, Offset((x - width) * u, (y - height) * u), Size(2 * width * u, 2 * height * u))
        print(7.5f, 8f, 3.4f, 5f)
        print(7.5f, 16.5f, 2.3f, 2.5f)
        print(16.5f, 11f, 3.4f, 5f)
        print(16.5f, 19.5f, 2.3f, 2.5f)
    }
}

@Composable
private fun PausedNotice(steps: StepsState, onFix: () -> Unit) =
    if (steps.healthConnect == HealthConnectStatus.OUTDATED) Notice("Step counting is paused", "Health Connect needs an update.", "Update", onFix)
    else Notice("Step counting is paused", "Workout Buddy may no longer read your steps.", "Fix", onFix)

@Composable
private fun Notice(title: String, text: String, action: String, onAction: () -> Unit, onDismiss: (() -> Unit)? = null) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    Text(text, style = MaterialTheme.typography.bodySmall)
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (onDismiss != null) SecondaryButton("Not now", onDismiss, Modifier.weight(1f))
        PrimaryButton(action, onAction, Modifier.weight(1f))
    }
}

/** A bar for each day, green once the goal was reached. Tapping one calls [onDay]. */
@Composable
private fun WeekBars(days: List<StepDayEntity>, barHeight: Dp, onDay: (StepDayEntity) -> Unit) {
    val highest = days.maxOf { maxOf(it.steps, it.goal) }.coerceAtLeast(1)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        days.forEachIndexed { index, day ->
            val isToday = index == days.lastIndex
            val name = if (isToday) "Today" else dayName(day.day, "EEEE")
            val description = "$name, " + (day.total?.let { "${count(it)} steps" } ?: "no steps counted") + if (day.isReached) ", goal reached" else ""
            Column(
                Modifier
                    .weight(1f)
                    .clickable { onDay(day) }
                    .clearAndSetSemantics {
                        contentDescription = description
                        role = Role.Button
                        onClick("Correct") { onDay(day); true }
                    }
                    .padding(horizontal = 2.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    day.total?.let { String.format(Locale.getDefault(), "%.1fk", it / 1000f) } ?: "–",
                    style = MaterialTheme.typography.labelSmall, color = Warm.colors.muted, maxLines = 1
                )
                Box(Modifier.height(barHeight).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .fillMaxHeight((day.steps.toFloat() / highest).coerceAtLeast(0.04f))
                            .clip(RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                            .background(if (day.isReached) Warm.colors.good else Warm.colors.track)
                    )
                }
                Text(
                    if (isToday) "Today" else dayName(day.day, "EEE"),
                    Modifier.padding(top = 4.dp).wrapContentWidth(unbounded = true), // large text may be wider than the bar
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                    color = if (isToday) Warm.colors.ink else Warm.colors.muted,
                    maxLines = 1
                )
            }
        }
    }
}

// --- The Steps screen ---

@Composable
internal fun StepsScreen(steps: StepsState, onBack: () -> Unit, onCorrect: (Long, Int) -> Unit, onFix: () -> Unit) {
    val today = steps.today ?: return
    val context = LocalContext.current
    var correcting by rememberSaveable { mutableStateOf<Long?>(null) }
    var showGoal by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(Warm.colors.page).verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        HillsHeader {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // The arrow lines up with the page edge, not with its larger touch area.
                IconButton(onBack, Modifier.offset(x = (-12).dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                Text("Steps", Modifier.offset(x = (-8).dp).semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
            }
        }
        Column(Modifier.padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (steps.status == StepsStatus.PAUSED) WarmCard { PausedNotice(steps, onFix) }
            ProgressRing(today.fraction, Warm.colors.good, Warm.colors.track, Modifier.size(160.dp), stroke = 13.dp) {
                Text(count(today.steps), style = MaterialTheme.typography.headlineMedium, maxLines = 1)
                Text("of ${count(today.goal)}", style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted)
            }
            Text(
                today.progressText + if (today.staminaGiven > 0.0) ". Stamina +${today.staminaGiven}" else "",
                style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center
            )
            if (steps.isQuiet) WarmCard {
                Text("No steps have come in for a few days.", style = MaterialTheme.typography.titleMedium)
                Text("Check that your phone or watch still shares them.", style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted)
                SecondaryButton(
                    "Open settings",
                    { openStepSettings(context, if (steps.healthConnect == HealthConnectStatus.READY) StepSourceId.HEALTH_CONNECT else StepSourceId.PHONE) },
                    Modifier.fillMaxWidth().padding(top = 10.dp)
                )
            }
            WarmCard {
                Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Last 7 days", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Text("Tap a day to correct it", style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted)
                }
                WeekBars(steps.days, barHeight = 96.dp, onDay = { if (steps.status == StepsStatus.ON || steps.status == StepsStatus.PAUSED) correcting = it.day })
            }
            ValueRow("Daily goal", "${count(today.goal)} ›", onClick = { showGoal = true })
            Spacer(Modifier.height(4.dp))
        }
    }

    steps.days.find { it.day == correcting }?.let { day ->
        CorrectSheet(day, isToday = day == today, onDismiss = { correcting = null }, onSave = { change -> onCorrect(day.day, change); correcting = null })
    }
    if (showGoal) MenuSheet("Daily goal", { showGoal = false }) {
        Text(
            if (today.isOwnGoal) "About 10% above your typical day over the last two weeks. It can change a little each Monday."
            else "You start at ${count(StepGoal.STARTING)}. After a week of steps, it follows what you usually walk and can change a little each Monday.",
            Modifier.padding(bottom = 20.dp), style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun CorrectSheet(day: StepDayEntity, isToday: Boolean, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    var change by rememberSaveable { mutableIntStateOf(0) }
    MenuSheet(if (isToday) "Today" else dayName(day.day, "EEEE"), onDismiss) {
        Text(day.total?.let { "${count(it)} steps" } ?: "No steps counted", Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.bodyMedium)
        CountStepper(
            value = (if (change > 0) "+" else if (change < 0) "−" else "") + count(abs(change)),
            unit = "steps",
            decreaseDescription = "$CORRECTION_STEP fewer steps",
            increaseDescription = "$CORRECTION_STEP more steps",
            onDecrease = { change = (change - CORRECTION_STEP).coerceAtLeast(-day.steps) },
            onIncrease = { change = (change + CORRECTION_STEP).coerceAtMost(MAX_DAY_STEPS - day.steps) },
            repeatOnHold = true
        )
        Text("New total ${count(day.steps + change)}", Modifier.fillMaxWidth().padding(vertical = 12.dp), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Row(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton("Cancel", onDismiss, Modifier.weight(1f))
            PrimaryButton("Save", { onSave(change) }, Modifier.weight(1.25f), enabled = change != 0)
        }
    }
}
