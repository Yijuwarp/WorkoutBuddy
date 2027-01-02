package com.example.workoutbuddy.ui.components

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.Configuration
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.example.workoutbuddy.audio.AppSound
import com.example.workoutbuddy.data.OwnedWeights
import com.example.workoutbuddy.data.SetField
import com.example.workoutbuddy.data.SetValues
import com.example.workoutbuddy.data.compareSets
import com.example.workoutbuddy.data.database.ExerciseEntity
import com.example.workoutbuddy.data.database.WorkoutSetEntity
import com.example.workoutbuddy.data.describeField
import com.example.workoutbuddy.data.describeSet
import com.example.workoutbuddy.data.setFields
import com.example.workoutbuddy.data.stepValue
import com.example.workoutbuddy.data.valuesFor
import com.example.workoutbuddy.theme.Warm
import com.example.workoutbuddy.ui.util.LocalOpenHistory
import com.example.workoutbuddy.ui.util.LocalSoundPlayer
import com.example.workoutbuddy.viewmodel.ActiveExerciseState

/** What the exercise screen can do with the sets it shows. */
interface SetActions {
    fun save(setId: Long, values: SetValues)
    fun setCompleted(setId: Long, completed: Boolean, values: SetValues)
    fun startTimer(setId: Long, seconds: Int)
    fun add()
    fun remove(setId: Long)
}

/**
 * Full screen for logging the sets of one exercise. The set being logged is the first one that
 * isn't done, unless the user taps another to change it.
 * [restSeconds] is null when rest timers are turned off. [banner] shows a minimised timer.
 */
@Composable
fun ExerciseDetailScreen(
    exerciseState: ActiveExerciseState,
    isWorkoutStarted: Boolean,
    isPlanned: Boolean,
    actions: SetActions,
    restSeconds: Int?,
    onAdjustRest: (Int) -> Unit,
    stepFor: (SetField) -> Double,
    onStepChange: (SetField, Double) -> Unit,
    ownedWeights: OwnedWeights,
    onDismissRequest: () -> Unit,
    onReplaceExercise: () -> Unit,
    onRemoveExercise: () -> Unit,
    onStartWorkout: () -> Unit,
    banner: @Composable () -> Unit = {}
) {
    val exercise = exerciseState.exercise
    val sets = exerciseState.sets
    val fields = exercise.setFields
    var showHowTo by rememberSaveable { mutableStateOf(false) }
    var showOptions by rememberSaveable { mutableStateOf(false) }
    var padField by rememberSaveable { mutableStateOf<SetField?>(null) }
    var pickedSetId by rememberSaveable { mutableStateOf<Long?>(null) }

    val current = if (!isWorkoutStarted) null else sets.find { it.id == pickedSetId } ?: sets.firstOrNull { !it.isCompleted }
    // Shown instead of the saved numbers until they catch up, so quick taps never jump back.
    var draft by remember(current?.id) { mutableStateOf<SetValues?>(null) }
    val saved = current?.valuesFor(exercise)
    LaunchedEffect(saved) { if (draft == saved) draft = null }
    val values = draft ?: saved ?: SetValues()
    // With dumbbells, plus and minus go to the next one the user owns.
    fun stepped(field: SetField, value: Double?, direction: Int): Double {
        if (field != SetField.WEIGHT || ownedWeights.isAny) return stepValue(field, value, direction * stepFor(field))
        val now = value ?: 0.0
        return (if (direction > 0) ownedWeights.above(now) else ownedWeights.below(now)) ?: now
    }
    fun save(setId: Long) { draft?.let { actions.save(setId, it) } }

    val steppers: @Composable (WorkoutSetEntity) -> Unit = { set ->
        fields.forEach { field ->
            NumberStepper(
                field = field,
                value = values[field],
                onStep = { direction ->
                    val now = draft ?: saved ?: SetValues()
                    draft = now.with(field, stepped(field, now[field], direction))
                },
                onStepsDone = { save(set.id) },
                onEdit = { padField = field },
                modifier = Modifier.padding(bottom = 10.dp)
            )
        }
        if (!set.isCompleted && beatsRecord(exerciseState, set, values)) RecordBand("New record if you log this")
    }
    val setList: LazyListScope.() -> Unit = {
        items(sets, key = { it.id }) { set ->
            val isCurrent = set.id == current?.id
            val setValues = if (isCurrent) values else set.valuesFor(exercise)
            SetRow(
                set = set,
                texts = fields.map { describeField(it, setValues[it]) },
                isCurrent = isCurrent,
                isEnabled = isWorkoutStarted,
                onClick = { pickedSetId = set.id },
                onCompletedChange = { completed ->
                    actions.setCompleted(set.id, completed, setValues)
                    pickedSetId = null
                },
                onRemove = { actions.remove(set.id) },
                modifier = Modifier.animateItem().padding(bottom = 8.dp)
            )
        }
        item { SetListFooter(isWorkoutStarted, restSeconds, onAdjustRest, actions::add) }
    }
    val buttons: @Composable () -> Unit = {
        banner()
        LogButtons(
            isWorkoutStarted = isWorkoutStarted,
            current = current,
            isTimed = exercise.type != "LIFT",
            canStartTimer = (values.time ?: 0) > 0,
            onStartWorkout = onStartWorkout,
            onLogAll = {
                current?.let { save(it.id) }
                // The saved numbers are read when each set is logged, after the save above.
                sets.filterNot { it.isCompleted }.forEach { actions.setCompleted(it.id, true, SetValues()) }
                pickedSetId = null
            },
            onLog = { set ->
                actions.setCompleted(set.id, true, values)
                pickedSetId = null
            },
            onStartTimer = { set ->
                save(set.id)
                actions.startTimer(set.id, values.time ?: 0)
                pickedSetId = null
            },
            onUpdate = { set ->
                save(set.id)
                pickedSetId = null
            },
            onDone = onDismissRequest
        )
    }
    val title: @Composable () -> Unit = {
        ExerciseTitle(exerciseState, isWorkoutStarted, isPlanned, onDismissRequest, onHowTo = { showHowTo = true }, onOptions = { showOptions = true })
    }
    val setCount: @Composable (WorkoutSetEntity) -> Unit = { set ->
        Text(
            text = "Set ${sets.indexOf(set) + 1} of ${sets.size}",
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
            style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center
        )
    }

    FullScreenDialog(onDismissRequest = onDismissRequest) {
        if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            Row(Modifier.safeDrawingPadding().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 12.dp)) {
                    title()
                    current?.let { setCount(it); steppers(it) }
                }
                Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
                    LazyColumn(Modifier.weight(1f), content = setList)
                    buttons()
                }
            }
        } else {
            Column(Modifier.safeDrawingPadding()) {
                title()
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 12.dp)
                ) {
                    if (current != null) item(key = "steppers") {
                        Column(Modifier.padding(bottom = 14.dp)) { setCount(current); steppers(current) }
                    }
                    setList()
                }
                Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 12.dp)) { buttons() }
            }
        }
    }

    if (showHowTo) ExerciseHowToSheet(exercise, onDismiss = { showHowTo = false })
    if (showOptions) ExerciseOptionsSheet(exercise.name, { showOptions = false }, onReplaceExercise, onRemoveExercise)
    val field = padField
    if (field != null && current != null) {
        var step by remember(field) { mutableStateOf(stepFor(field)) }
        NumberPadSheet(
            field = field,
            value = values[field],
            onDone = { typed ->
                draft = (draft ?: saved ?: SetValues()).with(field, typed)
                save(current.id)
                padField = null
            },
            onDismiss = { padField = null },
            last = exerciseState.last?.get(field),
            best = exerciseState.best?.get(field),
            step = step.takeIf { field != SetField.WEIGHT || ownedWeights.isAny },
            onStepChange = { step = it; onStepChange(field, it) }
        )
    }
}

/** Whether logging these numbers would beat every earlier workout and the other sets of this one. */
private fun beatsRecord(state: ActiveExerciseState, set: WorkoutSetEntity, values: SetValues): Boolean {
    val best = state.best ?: return false
    val doneToday = state.sets.filter { it.isCompleted && it.id != set.id }.map { it.valuesFor(state.exercise) }
    return (doneToday + best).all { compareSets(state.exercise, values, it) > 0 }
}

@Composable
private fun ExerciseTitle(
    state: ActiveExerciseState,
    isWorkoutStarted: Boolean,
    isPlanned: Boolean,
    onBack: () -> Unit,
    onHowTo: () -> Unit,
    onOptions: () -> Unit
) {
    val soundPlayer = LocalSoundPlayer.current
    val last = state.last?.let { " · last ${describeSet(state.exercise, it)}" } ?: ""
    ScreenTitle(
        text = state.exercise.name,
        onBack = { soundPlayer.play(AppSound.POP); onBack() },
        backDescription = "Back to Workout"
    ) {
        if (isWorkoutStarted) {
            IconButton(onClick = onOptions) {
                Icon(Icons.Default.MoreVert, contentDescription = "Exercise Options", tint = Warm.colors.ink)
            }
        }
    }
    Row(Modifier.padding(start = 20.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        val openHistory = LocalOpenHistory.current
        Text(
            text = state.exercise.bodyPart + last + if (state.last != null) " ›" else "",
            modifier = Modifier
                .weight(1f)
                .then(if (state.last != null) Modifier.clickable(onClickLabel = "Show history") { openHistory(state.exercise.id) } else Modifier)
                .padding(vertical = 12.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = Warm.colors.muted
        )
        TextButton(onClick = onHowTo) {
            Text("How-to", style = MaterialTheme.typography.labelLarge, color = Warm.colors.ink, maxLines = 1)
        }
    }
    // Once sets are being logged, the numbers need the room.
    state.target?.takeIf { state.sets.none { it.isCompleted } }?.let { target ->
        val role = if (isPlanned) "${state.role}. " else ""
        Text(
            role + target.note.why,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

/** One set. Tap it to change its numbers, tap the check mark to log it, swipe it away to delete it. */
@Composable
private fun SetRow(
    set: WorkoutSetEntity,
    texts: List<String>,
    isCurrent: Boolean,
    isEnabled: Boolean,
    onClick: () -> Unit,
    onCompletedChange: (Boolean) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val soundPlayer = LocalSoundPlayer.current
    val colors = Warm.colors
    val shape = MaterialTheme.shapes.medium
    val remove = { soundPlayer.play(AppSound.WHOOSH); onRemove() }
    val dismissState = rememberSwipeToDismissBoxState()
    SwipeToDismissBox(
        modifier = modifier,
        state = dismissState,
        enableDismissFromStartToEnd = false,
        onDismiss = { remove() },
        backgroundContent = {
            if (dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart) {
                Box(Modifier.fillMaxSize().padding(end = 18.dp), contentAlignment = Alignment.CenterEnd) {
                    Icon(Icons.Default.Delete, contentDescription = null, tint = colors.bad)
                }
            }
        }
    ) {
        val background by animateColorAsState(if (set.isPR) colors.sun else colors.surface, label = "setRow")
        val content = if (set.isPR) colors.onSun else colors.ink
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .cardShadow(colors, shape)
                .clip(shape)
                .background(background)
                .then(if (isCurrent) Modifier.border(2.dp, colors.ink, shape) else Modifier)
                .clickable(enabled = isEnabled, onClickLabel = "Change", onClick = onClick)
                .semantics {
                    selected = isCurrent
                    customActions = listOf(CustomAccessibilityAction("Delete set") { remove(); true })
                }
                .heightIn(min = 52.dp)
                .padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Set ${set.setNumber}",
                Modifier.padding(end = 14.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = if (set.isPR) content else colors.muted
            )
            texts.forEach { Text(it, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = content) }
            if (set.isPR) Icon(Icons.Default.Star, contentDescription = "Record", Modifier.size(20.dp), tint = content)
            if (isEnabled) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .toggleable(set.isCompleted, role = Role.Checkbox, onValueChange = onCompletedChange)
                        .semantics { contentDescription = "Set ${set.setNumber} done" },
                    contentAlignment = Alignment.Center
                ) { CheckMark(set.isCompleted) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetListFooter(isWorkoutStarted: Boolean, restSeconds: Int?, onAdjustRest: (Int) -> Unit, onAddSet: () -> Unit) {
    val soundPlayer = LocalSoundPlayer.current
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        if (isWorkoutStarted) {
            TextButton(onClick = { soundPlayer.play(AppSound.POP); onAddSet() }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Icon(Icons.Default.Add, contentDescription = null, Modifier.size(18.dp), tint = Warm.colors.ink)
                Spacer(Modifier.width(4.dp))
                Text("Add set", style = MaterialTheme.typography.labelMedium, color = Warm.colors.ink)
            }
        }
        if (restSeconds != null) RestTimeStepper(restSeconds, onAdjustRest)
    }
}

@Composable
private fun LogButtons(
    isWorkoutStarted: Boolean,
    current: WorkoutSetEntity?,
    isTimed: Boolean,
    canStartTimer: Boolean,
    onStartWorkout: () -> Unit,
    onLogAll: () -> Unit,
    onLog: (WorkoutSetEntity) -> Unit,
    onStartTimer: (WorkoutSetEntity) -> Unit,
    onUpdate: (WorkoutSetEntity) -> Unit,
    onDone: () -> Unit
) {
    when {
        !isWorkoutStarted -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "Start the workout to log your sets",
                Modifier.padding(bottom = 10.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = Warm.colors.muted
            )
            PrimaryButton("Start workout", onStartWorkout, Modifier.fillMaxWidth())
        }
        current == null -> PrimaryButton("Done", onDone, Modifier.fillMaxWidth())
        current.isCompleted -> PrimaryButton("Update set ${current.setNumber}", { onUpdate(current) }, Modifier.fillMaxWidth())
        else -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("Log all sets", onLogAll, Modifier.weight(1f))
            if (isTimed) PrimaryButton("Start timer", { onStartTimer(current) }, Modifier.weight(1.2f), enabled = canStartTimer)
            else PrimaryButton("Log set", { onLog(current) }, Modifier.weight(1.2f))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseHowToSheet(exercise: ExerciseEntity, onDismiss: () -> Unit) {
    val context = LocalContext.current
    MenuSheet(exercise.name, onDismiss) {
        Text(exercise.bodyPart, style = MaterialTheme.typography.bodyMedium, color = Warm.colors.muted)
        ExerciseIllustration(exercise.name, Modifier.padding(top = 14.dp).widthIn(max = 480.dp).fillMaxWidth())
        Text(exercise.description, Modifier.padding(vertical = 14.dp), style = MaterialTheme.typography.bodyMedium)
        exercise.howToSteps.split("\n").filter { it.isNotBlank() }.forEachIndexed { index, step ->
            HorizontalDivider(color = Warm.colors.line)
            Row(Modifier.padding(vertical = 12.dp)) {
                Text("${index + 1}", Modifier.width(30.dp), style = MaterialTheme.typography.titleLarge)
                Text(step.trim(), Modifier.weight(1f).padding(top = 2.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (exercise.youtubeUrl.isNotBlank()) {
            SecondaryButton(
                text = "Watch on YouTube",
                onClick = {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, exercise.youtubeUrl.toUri()))
                    } catch (_: ActivityNotFoundException) {
                        Toast.makeText(context, "No app on this phone can open the video.", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                icon = Icons.Default.PlayArrow
            )
        }
    }
}
