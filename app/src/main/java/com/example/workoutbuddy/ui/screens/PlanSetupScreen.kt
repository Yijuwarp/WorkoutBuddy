package com.example.workoutbuddy.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.workoutbuddy.plan.PlanGoal
import com.example.workoutbuddy.plan.PlanKind
import com.example.workoutbuddy.plan.PlanSchedule
import com.example.workoutbuddy.plan.PlanSetup
import com.example.workoutbuddy.plan.PlanSplit
import com.example.workoutbuddy.theme.Warm
import com.example.workoutbuddy.theme.WorkoutType
import com.example.workoutbuddy.ui.components.*

// The questions behind a plan. Onboarding asks them among its own, everyone else gets them as
// PlanSetupScreen.

val DefaultPlanSetup = PlanSetup(PlanGoal.STRENGTH, daysPerWeek = 3)

val PlanSetupSaver: Saver<PlanSetup, Any> = listSaver(
    save = { listOf(it.goal.name, it.daysPerWeek, it.split.name, it.weeks) },
    restore = { PlanSetup(PlanGoal.valueOf(it[0] as String), it[1] as Int, PlanSplit.valueOf(it[2] as String), it[3] as Int) }
)

// --- Names ---

val PlanGoal.title: String
    get() = when (this) {
        PlanGoal.STRENGTH -> "Build strength and muscle"
        PlanGoal.LOSE_FAT -> "Lose fat"
        PlanGoal.STAMINA -> "Fitness and stamina"
    }

private val PlanGoal.summary: String
    get() = when (this) {
        PlanGoal.STRENGTH -> "Heavy main lifts, then moderate extras."
        PlanGoal.LOSE_FAT -> "Lift to keep muscle, cardio to finish."
        PlanGoal.STAMINA -> "Full body days and cardio days in turn."
    }

val PlanKind.type: WorkoutType get() = WorkoutType.entries.first { it.id == category }

/** What sets full body workouts apart. Null for the other kinds. */
val PlanKind.focus: String?
    get() = when (this) {
        PlanKind.FULL_LEGS -> "Legs focus"
        PlanKind.FULL_PUSH -> "Push focus"
        PlanKind.FULL_PULL -> "Pull focus"
        else -> null
    }

/** The workout's name in one line, such as "Full body, legs focus". */
val PlanKind.fullName: String get() = type.label + focus?.let { ", ${it.lowercase()}" }.orEmpty()

private val PlanSplit.label: String
    get() = when (this) {
        PlanSplit.RECOMMENDED -> "Fitted to your days"
        PlanSplit.PUSH_PULL_LOWER -> "Push, pull, lower"
    }

// --- Questions ---

@Composable
fun GoalStep(goal: PlanGoal, onGoalChange: (PlanGoal) -> Unit) {
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PlanGoal.entries.forEach { option ->
            val selected = option == goal
            val colors = Warm.colors
            Column(
                Modifier
                    .fillMaxWidth()
                    .cardShadow(colors, MaterialTheme.shapes.medium)
                    .clip(MaterialTheme.shapes.medium)
                    .background(if (selected) colors.ink else colors.surface)
                    .selectable(selected = selected, role = Role.RadioButton) { onGoalChange(option) }
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                val content = if (selected) colors.onInk else colors.ink
                Text(option.title, style = MaterialTheme.typography.titleMedium, color = content)
                Text(option.summary, style = MaterialTheme.typography.bodySmall, color = if (selected) content else colors.muted)
            }
        }
    }
}

@Composable
fun DaysStep(days: Int, onDaysChange: (Int) -> Unit) {
    CountStepper(
        value = "$days",
        unit = "days a week",
        decreaseDescription = "Fewer days",
        increaseDescription = "More days",
        onDecrease = { if (days > 2) onDaysChange(days - 1) },
        onIncrease = { if (days < 6) onDaysChange(days + 1) }
    )
    Text(
        "No fixed days. The next workout counts down from your last one.",
        style = MaterialTheme.typography.bodyMedium,
        color = Warm.colors.muted
    )
}

private enum class PlanChange { DAYS, LENGTH, SPLIT }

/** The plan we suggest, which can still be changed. */
@Composable
fun SuggestionStep(setup: PlanSetup, onSetupChange: (PlanSetup) -> Unit) {
    var changing by rememberSaveable { mutableStateOf<PlanChange?>(null) }
    val kinds = remember(setup) { PlanSchedule.workouts(setup).distinct() }

    Text(reasonFor(setup), style = MaterialTheme.typography.bodyMedium)
    WarmCard {
        kinds.forEach { kind ->
            Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                TypeDot(kind.type)
                Text(kind.fullName, style = MaterialTheme.typography.titleSmall)
            }
        }
        val ending = if (setup.goal == PlanGoal.LOSE_FAT) ", each with about 10 minutes of cardio at the end" else ""
        Text(
            "In turn$ending. Main lifts stay, extras vary.",
            Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.bodySmall,
            color = Warm.colors.muted
        )
    }
    Column {
        ChangeRow("Days a week", "${setup.daysPerWeek}") { changing = PlanChange.DAYS }
        ChangeRow("Length", "${setup.totalWorkouts} workouts") { changing = PlanChange.LENGTH }
        // Stamina plans always alternate full body and cardio.
        if (setup.goal != PlanGoal.STAMINA) ChangeRow("Split", setup.split.label) { changing = PlanChange.SPLIT }
    }

    val close = { changing = null }
    when (changing) {
        PlanChange.DAYS -> ChoiceSheet("Days a week", (2..6).toList(), setup.daysPerWeek, { "$it days" }, close) {
            onSetupChange(setup.copy(daysPerWeek = it))
        }
        PlanChange.LENGTH -> ChoiceSheet(
            "Length", listOf(6, 8, 12), setup.weeks, { "$it weeks, ${it * setup.daysPerWeek} workouts" }, close
        ) { onSetupChange(setup.copy(weeks = it)) }
        PlanChange.SPLIT -> ChoiceSheet("Split", PlanSplit.entries, setup.split, { it.label }, close) {
            onSetupChange(setup.copy(split = it))
        }
        null -> {}
    }
}

private fun reasonFor(setup: PlanSetup): String = when {
    setup.goal == PlanGoal.STAMINA -> "Cardio builds stamina, and full body days keep every muscle working."
    setup.split == PlanSplit.PUSH_PULL_LOWER && setup.daysPerWeek < 6 ->
        "Each workout has fewer muscles, so they get longer to recover."
    setup.daysPerWeek <= 3 -> "With few days a week, every workout covers your whole body. The focus changes each time."
    setup.daysPerWeek == 4 -> "Push, lower and pull, then a full body day, so most muscles train twice a week."
    setup.daysPerWeek == 5 -> "More days let you split muscles up while training most of them twice a week."
    else -> "Each muscle gets two main workouts a week."
}

@Composable
private fun ChangeRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Change", onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.titleSmall)
        Text("Change", Modifier.padding(start = 10.dp), style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted)
    }
    HorizontalDivider(color = Warm.colors.line)
}

@Composable
private fun <T> ChoiceSheet(title: String, options: List<T>, current: T, label: (T) -> String, onDismiss: () -> Unit, onPick: (T) -> Unit) {
    MenuSheet(title, onDismiss) {
        options.forEach { option ->
            MenuRow(label(option), onClick = { onPick(option); onDismiss() }, trailing = { if (option == current) CheckMark(true) })
        }
    }
}

@Composable
fun TypeDot(type: WorkoutType) {
    Box(Modifier.padding(end = 10.dp).size(14.dp).clip(CircleShape).background(Warm.colors.type(type).mark))
}

// --- The questions on their own ---

enum class PlanSetupStep { INTRO, GOAL, DAYS, SUGGESTION }

/**
 * Asks the questions and starts the plan. [first] is the step it opens on; going back from there
 * calls [onClose], when given. [replacesPlan] says that an unfinished plan will end.
 */
@Composable
fun PlanSetupScreen(
    initial: PlanSetup,
    first: PlanSetupStep,
    replacesPlan: Boolean,
    onStart: (PlanSetup) -> Unit,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null
) {
    var setup by rememberSaveable(stateSaver = PlanSetupSaver) { mutableStateOf(initial) }
    var step by rememberSaveable { mutableStateOf(first) }
    val back: (() -> Unit)? = if (step == first) onClose else ({ step = PlanSetupStep.entries[step.ordinal - 1] })
    BackHandler(enabled = back != null) { back?.invoke() }

    Column(modifier.fillMaxSize().background(Warm.colors.page)) {
        Column(Modifier.weight(1f).verticalScroll(key(step) { rememberScrollState() })) {
            HillsHeader {
                Text(
                    when (step) {
                        PlanSetupStep.INTRO -> "New in this update"
                        PlanSetupStep.SUGGESTION -> "We suggest"
                        else -> "Your plan"
                    },
                    style = MaterialTheme.typography.labelMedium
                )
                Text(
                    when (step) {
                        PlanSetupStep.INTRO -> "Workouts now follow a plan"
                        PlanSetupStep.GOAL -> "What's your goal?"
                        PlanSetupStep.DAYS -> "How many days a week?"
                        PlanSetupStep.SUGGESTION -> setup.goal.title
                    },
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium
                )
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (step) {
                    PlanSetupStep.INTRO -> {
                        Text(
                            "Answer two quick questions and the app lines up your next workouts, with rest between them.",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text("Your history and weights are kept.", style = MaterialTheme.typography.bodyMedium, color = Warm.colors.muted)
                    }
                    PlanSetupStep.GOAL -> GoalStep(setup.goal) { setup = setup.copy(goal = it) }
                    PlanSetupStep.DAYS -> DaysStep(setup.daysPerWeek) { setup = setup.copy(daysPerWeek = it) }
                    PlanSetupStep.SUGGESTION -> {
                        SuggestionStep(setup) { setup = it }
                        if (replacesPlan) Text(
                            "This ends your current plan. Your history and weights are kept.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Warm.colors.muted
                        )
                    }
                }
            }
        }
        Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (back != null) SecondaryButton("Back", back, Modifier.weight(1f))
            PrimaryButton(
                text = when (step) {
                    PlanSetupStep.INTRO -> "Set up my plan"
                    PlanSetupStep.SUGGESTION -> "Start this plan"
                    else -> "Next"
                },
                onClick = { if (step == PlanSetupStep.SUGGESTION) onStart(setup) else step = PlanSetupStep.entries[step.ordinal + 1] },
                modifier = Modifier.weight(1.4f)
            )
        }
    }
}
