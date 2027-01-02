package com.example.workoutbuddy.ui.screens

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.workoutbuddy.data.database.PlanEntity
import com.example.workoutbuddy.data.describeSet
import com.example.workoutbuddy.data.formatNumber
import com.example.workoutbuddy.data.valuesFor
import com.example.workoutbuddy.plan.*
import com.example.workoutbuddy.steps.StepsStatus
import com.example.workoutbuddy.theme.Warm
import com.example.workoutbuddy.theme.WorkoutBuddyTheme
import com.example.workoutbuddy.theme.WorkoutType
import com.example.workoutbuddy.ui.components.*
import com.example.workoutbuddy.viewmodel.WorkoutDetailState
import com.example.workoutbuddy.viewmodel.WorkoutViewModel
import kotlinx.coroutines.delay
import kotlin.math.ceil
import kotlin.math.roundToInt

/** What the Workout tab is showing. */
enum class WorkoutPage { LOADING, SETUP, PICK, DONE_TODAY, FINISHED, WORKOUT }

/** [moreAfterWorkoutId] is the finished workout after which the user asked for another. */
fun workoutPage(state: PlanState?, isStarted: Boolean, isOpen: Boolean, isStartingPlan: Boolean, moreAfterWorkoutId: Long?): WorkoutPage = when {
    isStarted -> WorkoutPage.WORKOUT
    state == null || isStartingPlan -> WorkoutPage.LOADING
    state.plan == null -> WorkoutPage.SETUP
    state.choices == null -> WorkoutPage.FINISHED
    isOpen -> WorkoutPage.WORKOUT
    state.today != null && state.today.workout.id != moreAfterWorkoutId -> WorkoutPage.DONE_TODAY
    else -> WorkoutPage.PICK
}

/** "1d 16h", "16h" or "25 min". Rounded up, so it never says ready too early. Null when there is no wait. */
fun formatWait(millis: Long): String? {
    if (millis <= 0) return null
    val minutes = ceil(millis / 60_000.0).toLong()
    if (minutes < 60) return "$minutes min"
    val hours = ceil(minutes / 60.0).toLong()
    val days = hours / 24
    return listOfNotNull("${days}d".takeIf { days > 0 }, "${hours % 24}h".takeIf { hours % 24 > 0 }).joinToString(" ")
}

private fun extrasText(extras: Int) = if (extras > 0) " + ${plural(extras, "extra")}" else ""

private const val STEPS_EVERY_MS = 15_000L

private enum class PlanOverlay { PROGRESS, CHANGE, NEW_GOAL }

/** The Workout tab whenever no workout is open. */
@Composable
fun PlanScreen(viewModel: WorkoutViewModel, page: WorkoutPage, modifier: Modifier = Modifier) {
    val state by viewModel.planState.collectAsState()
    var overlay by rememberSaveable { mutableStateOf<PlanOverlay?>(null) }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                viewModel.refreshPlanState()
                delay(60_000)
            }
        }
    }
    val stepsState by viewModel.steps.state.collectAsState()
    val areStepsOn = stepsState?.status == StepsStatus.ON
    LaunchedEffect(lifecycle, areStepsOn, stepsState?.isLiveMissing) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {
                if (areStepsOn) viewModel.steps.watchToday()
                while (true) {
                    viewModel.refreshSteps()
                    delay(STEPS_EVERY_MS)
                }
            } finally {
                viewModel.steps.stopWatchingToday()
            }
        }
    }

    val plan = state?.plan
    val choices = state?.choices
    Column(modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) { when (page) {
            WorkoutPage.SETUP -> PlanSetupScreen(DefaultPlanSetup, PlanSetupStep.INTRO, replacesPlan = false, onStart = viewModel::startPlan)
            WorkoutPage.PICK -> if (choices != null) {
                val doneToday = state?.today != null
                BackHandler(enabled = doneToday) { viewModel.moreAfterWorkoutId.value = null }
                PickWorkout(
                    choices, state?.now ?: 0L,
                    onPlan = { overlay = PlanOverlay.PROGRESS },
                    onPick = { viewModel.openPlannedWorkout(it.workout.id) }
                )
            }
            WorkoutPage.DONE_TODAY -> state?.today?.let { today ->
                val detail by produceState<WorkoutDetailState?>(null, today) { value = viewModel.workoutDetail(today.workout.id) }
                if (choices != null) detail?.let { DoneForToday(
                    it, today.kind, choices, state?.now ?: 0L,
                    onPlan = { overlay = PlanOverlay.PROGRESS },
                    onMore = { viewModel.moreAfterWorkoutId.value = today.workout.id },
                    onExtra = { viewModel.openExtraWorkout(it.category) },
                    onDuration = { viewModel.updateCompletedWorkoutDuration(today.workout.id, it) }
                ) }
            }
            WorkoutPage.FINISHED -> if (plan != null) PlanFinished(
                rememberResults(viewModel, plan, state),
                onStart = { viewModel.startPlan(plan.toSetup()) },
                onChangeGoal = { overlay = PlanOverlay.NEW_GOAL }
            )
            WorkoutPage.LOADING, WorkoutPage.WORKOUT -> {}
        } }
        if (page == WorkoutPage.PICK || page == WorkoutPage.DONE_TODAY) StepsBand(viewModel)
    }

    if (plan == null) return
    when (overlay) {
        PlanOverlay.PROGRESS -> if (choices != null) FullScreenDialog({ overlay = null }) {
            PlanProgress(
                rememberResults(viewModel, plan, state), choices,
                onBack = { overlay = null }, onChange = { overlay = PlanOverlay.CHANGE }
            )
        }
        PlanOverlay.CHANGE, PlanOverlay.NEW_GOAL -> {
            val changing = overlay == PlanOverlay.CHANGE
            val close = { overlay = if (changing) PlanOverlay.PROGRESS else null }
            FullScreenDialog(close, onHeader = true) {
                PlanSetupScreen(
                    initial = plan.toSetup(),
                    first = PlanSetupStep.GOAL,
                    replacesPlan = choices != null,
                    onStart = { viewModel.startPlan(it); overlay = null },
                    modifier = Modifier.navigationBarsPadding(),
                    onClose = close
                )
            }
        }
        null -> {}
    }
}

// Null until loaded. Looked up again whenever the plan's state changes.
@Composable
private fun rememberResults(viewModel: WorkoutViewModel, plan: PlanEntity, state: PlanState?): PlanResults? {
    val results by produceState<PlanResults?>(null, plan.id, state) { value = viewModel.plans.results(plan.id) }
    return results
}

// --- Picking ---

@Composable
private fun PickWorkout(
    choices: PlanChoices,
    now: Long,
    onPlan: () -> Unit,
    onPick: (PlanChoice) -> Unit
) {
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Three cards fill the screen on a normal phone. Larger text makes them taller and the page scrolls.
        val cardHeight: Dp = max(112.dp, minOf(180.dp, (maxHeight - 250.dp) / 3))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            HillsHeader {
                Row(Modifier.heightIn(min = 92.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            "Workout ${choices.done + 1} of ${choices.total} ›",
                            Modifier
                                .clip(MaterialTheme.shapes.small)
                                .clickable(onClickLabel = "Show progress", onClick = onPlan)
                                .heightIn(min = 44.dp)
                                .wrapContentHeight(),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            if (choices.choices.size > 1) "Pick your next workout" else "Your next workout",
                            Modifier.semantics { heading() },
                            style = MaterialTheme.typography.headlineMedium
                        )
                    }
                    CountdownRing(choices, now)
                }
            }
            val cards: @Composable (Modifier) -> Unit = { cardModifier ->
                choices.choices.forEach { WorkoutChoiceCard(it, now, { onPick(it) }, cardModifier.heightIn(min = cardHeight)) }
            }
            if (isLandscape) {
                Row(Modifier.height(IntrinsicSize.Max).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    cards(Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { cards(Modifier) }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** Counts down to the first workout that is ready, and is gone once one is. */
@Composable
private fun CountdownRing(choices: PlanChoices, now: Long) {
    val wait = formatWait(choices.readyAt - now) ?: return
    val since = choices.lastPlannedAt
    ProgressRing(
        fraction = if (since == null || choices.readyAt <= since) 0f else (now - since).toFloat() / (choices.readyAt - since),
        color = Warm.colors.onHeader,
        track = Warm.colors.headerTrack,
        modifier = Modifier.size(104.dp).semantics(mergeDescendants = true) {},
        stroke = 9.dp
    ) {
        Text(wait, style = MaterialTheme.typography.titleLarge, maxLines = 1)
        Text("to go", style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun WorkoutChoiceCard(choice: PlanChoice, now: Long, onClick: () -> Unit, modifier: Modifier) {
    val kind = choice.workout.planKind
    val color = Warm.colors.type(kind.type)
    WarmCard(modifier, onClick, PaddingValues(0.dp)) {
        Row(
            Modifier.fillMaxWidth().background(color.fill).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(kind.fullName, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = color.onFill)
            Text(formatWait(choice.readyAt - now)?.let { "$it to go ›" } ?: "›", style = MaterialTheme.typography.labelMedium, color = color.onFill)
        }
        Spacer(Modifier.weight(1f))
        MuscleRecovery(choice.recovery, Modifier.padding(horizontal = 14.dp, vertical = 12.dp))
        Spacer(Modifier.weight(1f))
    }
}

/** A picture of each muscle with how recovered it is. The percentages only show while one still recovers. */
@Composable
private fun MuscleRecovery(recovery: Map<String, Double>, modifier: Modifier = Modifier) {
    val percents = recovery.mapValues { it.value.roundToInt() }
    val showPercent = percents.values.any { it < 100 }
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isSideBySide = percents.size < 3 && !isLandscape && LocalDensity.current.fontScale <= 1.2f
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(if (isSideBySide) 12.dp else 8.dp)) {
        percents.forEach { (muscle, percent) ->
            val status: @Composable ColumnScope.() -> Unit = {
                Text(muscle, style = if (isSideBySide) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (showPercent) Text("$percent%", style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted)
                WarmProgressBar(percent / 100f, Modifier.padding(top = 3.dp), color = recoveryColor(percent), height = 6.dp)
            }
            val cell = Modifier.weight(1f).semantics(mergeDescendants = true) {
                if (!showPercent) stateDescription = "Recovered"
            }
            if (isSideBySide) Row(cell, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MuscleGroupAnatomicalIcon(muscle, size = 64.dp)
                Column(Modifier.weight(1f), content = status)
            } else Column(cell, horizontalAlignment = Alignment.CenterHorizontally) {
                MuscleGroupAnatomicalIcon(muscle, size = 42.dp)
                status()
            }
        }
    }
}

// --- After a workout ---

private enum class MoreSheet { CHOOSE, EXTRA }

@Composable
private fun DoneForToday(
    detail: WorkoutDetailState,
    kind: PlanKind?,
    choices: PlanChoices,
    now: Long,
    onPlan: () -> Unit,
    onMore: () -> Unit,
    onExtra: (PlanKind) -> Unit,
    onDuration: (Long) -> Unit
) {
    var sheet by rememberSaveable { mutableStateOf<MoreSheet?>(null) }
    WorkoutSummary(
        detail,
        title = "${detail.name}, done",
        subtitle = listOfNotNull(kind?.focus, detail.size, "one-off extra".takeIf { kind == null }).joinToString(" · "),
        onDuration = onDuration,
        below = {
            HorizontalDivider(color = Warm.colors.line)
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f).clip(MaterialTheme.shapes.small).clickable(onClickLabel = "Show progress", onClick = onPlan).padding(2.dp)) {
                    val wait = formatWait(choices.readyAt - now)
                    Text(wait?.let { "Next workout in $it" } ?: "Next workout is ready", style = MaterialTheme.typography.titleSmall)
                    Text("${choices.done} of ${choices.total} done ›", style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted)
                }
                SecondaryButton("Do another", { sheet = MoreSheet.CHOOSE })
            }
        }
    )
    when (sheet) {
        MoreSheet.CHOOSE -> MenuSheet("Another workout", { sheet = null }) {
            MenuRow("Next from your plan", { sheet = null; onMore() })
            MenuRow("One-off extra", { sheet = MoreSheet.EXTRA })
        }
        MoreSheet.EXTRA -> MenuSheet("Choose an extra", { sheet = null }) {
            choices.extras.forEach { extra ->
                Column(Modifier.fillMaxWidth().clickable { sheet = null; onExtra(extra.kind) }.padding(vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TypeDot(extra.kind.type)
                        Text(extra.kind.type.label, style = MaterialTheme.typography.titleSmall)
                    }
                    MuscleRecovery(extra.recovery, Modifier.padding(top = 8.dp))
                }
                HorizontalDivider(color = Warm.colors.line)
            }
        }
        null -> {}
    }
}

@Composable
internal fun ValueRow(label: String, value: String, onClick: (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier.semantics(mergeDescendants = true) {})
            .heightIn(min = 50.dp)
            .padding(horizontal = 2.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, Modifier.weight(1.2f), style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.End)
    }
    HorizontalDivider(color = Warm.colors.line)
}

// --- Progress and results ---

/** "80 kg → 90 kg", with the reps when only those changed. Null before the lift was done in the plan. */
fun liftChange(lift: LiftResult): String? {
    val now = lift.now?.valuesFor(lift.exercise) ?: return null
    val start = lift.start?.valuesFor(lift.exercise) ?: now
    val startWeight = start.weight ?: 0.0
    val nowWeight = now.weight ?: 0.0
    return when {
        start == now -> describeSet(lift.exercise, now)
        startWeight != nowWeight && startWeight > 0 && nowWeight > 0 -> "${formatNumber(startWeight)} → ${formatNumber(nowWeight)} kg"
        else -> "${describeSet(lift.exercise, start)} → ${describeSet(lift.exercise, now)}"
    }
}

@Composable
private fun LiftRows(results: PlanResults) {
    results.lifts.forEach { lift -> liftChange(lift)?.let { ValueRow(lift.exercise.name, it) } }
}

@Composable
private fun PlanProgress(results: PlanResults?, choices: PlanChoices, onBack: () -> Unit, onChange: () -> Unit) {
    Column(Modifier.safeDrawingPadding()) {
        ScreenTitle(results?.let { PlanGoal.valueOf(it.plan.goal).title }.orEmpty(), onBack = onBack, backDescription = "Back to Workout")
        if (results != null) {
            val days = results.plan.daysPerWeek
            val weeks = ceil((choices.total - choices.done) / days.toDouble()).toInt()
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                Text("About ${plural(weeks, "week")} to go at $days a week", style = MaterialTheme.typography.bodyMedium, color = Warm.colors.muted)
                Row(Modifier.padding(top = 18.dp, bottom = 8.dp)) {
                    Text("${choices.done}", Modifier.alignByBaseline(), style = MaterialTheme.typography.displaySmall)
                    Text(
                        " of ${choices.total} workouts${extrasText(results.extras)}",
                        Modifier.alignByBaseline(),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                WarmProgressBar(choices.done / choices.total.toFloat(), height = 12.dp)
                Text("Main lifts since you started", Modifier.padding(top = 26.dp, bottom = 4.dp), style = MaterialTheme.typography.titleMedium)
                if (results.lifts.none { it.now != null }) {
                    Text("They show up here after your first workout.", style = MaterialTheme.typography.bodyMedium, color = Warm.colors.muted)
                }
                LiftRows(results)
            }
        } else Spacer(Modifier.weight(1f))
        SecondaryButton("Change plan", onChange, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp))
    }
}

@Composable
private fun PlanFinished(results: PlanResults?, onStart: () -> Unit, onChangeGoal: () -> Unit) {
    if (results == null) return
    val plan = results.plan
    val goal = PlanGoal.valueOf(plan.goal).title
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            HillsHeader {
                Text("Plan finished!", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
                Spacer(Modifier.height(6.dp))
                Text(plural(results.workoutsDone, "workout") + extrasText(results.extras), style = MaterialTheme.typography.titleMedium)
                Text(goal, style = MaterialTheme.typography.bodyMedium)
            }
            Column(Modifier.padding(horizontal = 20.dp)) {
                Text("What changed", style = MaterialTheme.typography.titleMedium)
                LiftRows(results)
                ValueRow("Strength score", "${plan.startStrengthScore.toInt()} → ${results.strengthScore.toInt()}")
                ValueRow("Stamina score", "${plan.startStaminaScore.toInt()} → ${results.staminaScore.toInt()}")
                WarmCard(Modifier.padding(vertical = 16.dp)) {
                    Text("Next: $goal", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${plan.totalWorkouts} workouts, ${plan.daysPerWeek} days a week. Same main lifts from your new weights, with new extras.",
                        Modifier.padding(top = 2.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = Warm.colors.muted
                    )
                }
            }
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("Change the goal", onChangeGoal, Modifier.weight(1f).fillMaxHeight())
            PrimaryButton("Start this plan", onStart, Modifier.weight(1.1f).fillMaxHeight())
        }
    }
}

/** Gives the plan's screens their colours: quiet ones, or those of the workout just done. */
@Composable
fun WorkoutTabTheme(page: WorkoutPage, openType: WorkoutType?, doneType: WorkoutType?, content: @Composable () -> Unit) {
    val type = when (page) {
        WorkoutPage.WORKOUT -> openType
        WorkoutPage.DONE_TODAY -> doneType
        else -> null
    }
    WorkoutBuddyTheme(isDark = Warm.colors.isDark, type = type, plainHeader = type == null, content = content)
}
