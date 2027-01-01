package com.example.workoutbuddy.ui.screens

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.workoutbuddy.audio.AppSound
import com.example.workoutbuddy.audio.Haptics
import com.example.workoutbuddy.data.*
import com.example.workoutbuddy.data.database.ExerciseEntity
import com.example.workoutbuddy.theme.*
import com.example.workoutbuddy.ui.components.*
import com.example.workoutbuddy.ui.util.LocalSoundPlayer
import com.example.workoutbuddy.ui.util.shareAchievementScreenshot
import com.example.workoutbuddy.viewmodel.ActiveExerciseState
import com.example.workoutbuddy.viewmodel.RecordBrokenState
import com.example.workoutbuddy.viewmodel.WorkoutSummaryState
import com.example.workoutbuddy.viewmodel.WorkoutViewModel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun WorkoutScreen(
    viewModel: WorkoutViewModel,
    modifier: Modifier = Modifier
) {
    val activeWorkout by viewModel.activeWorkout.collectAsState()
    val isStarted by viewModel.isWorkoutStarted.collectAsState()
    val durationSec by viewModel.workoutDuration.collectAsState()
    val exercises by viewModel.activeExerciseStates.collectAsState()
    val recordBrokenCelebration by viewModel.recordBrokenCelebration.collectAsState()
    val displayedCalories by viewModel.displayedCalories.collectAsState()
    val performanceScore by viewModel.performanceScore.collectAsState()
    val userProfileForEquipment by viewModel.userProfile.collectAsState()
    val ownedEquipment = remember(userProfileForEquipment) {
        Equipment.parseCsv(userProfileForEquipment?.equipmentOwned ?: Equipment.allIdsCsv)
    }
    val planState by viewModel.planState.collectAsState()
    // Null for a one-off extra.
    val planKind = planState?.openKind
    val readyAt = planState?.choices?.choices?.find { it.workout.id == activeWorkout?.planWorkoutId }?.readyAt ?: 0L
    BackHandler(enabled = !isStarted) { viewModel.closeWorkout() }

    val exerciseUsageStats by viewModel.exerciseUsageStats.collectAsState()

    // Countdown and Cooldown states
    val cooldownExercise by viewModel.cooldownExerciseName.collectAsState()
    val cooldownRemaining by viewModel.cooldownRemaining.collectAsState()
    val cooldownTotal by viewModel.cooldownDuration.collectAsState()

    val restTimes by viewModel.restTimes.collectAsState()

    val countdownExercise by viewModel.countdownExerciseName.collectAsState()
    val countdownRemaining by viewModel.countdownRemaining.collectAsState()
    val countdownTotal by viewModel.countdownDuration.collectAsState()
    val isCountdownActive by viewModel.isCountdownActive.collectAsState()
    val isCountdownPaused by viewModel.isCountdownPaused.collectAsState()
    val walk by viewModel.walks.walk.collectAsState()
    val startTimer = rememberStartTimer(viewModel)
    val allExercises by viewModel.allExercises.collectAsState()
    val exercisePreferences by viewModel.exercisePreferences.collectAsState()

    var showAddExerciseDialog by rememberSaveable { mutableStateOf(false) }
    var showReplaceDialogForExerciseId by rememberSaveable { mutableStateOf<Int?>(null) }
    var selectedExerciseId by rememberSaveable { mutableStateOf<Int?>(null) }
    var showRestModal by rememberSaveable { mutableStateOf(false) }
    var showCountdownModal by rememberSaveable { mutableStateOf(false) }
    var showIncompleteWarning by rememberSaveable { mutableStateOf(false) }

    // First-open coach-mark tour state
    var tourStep by rememberSaveable { mutableStateOf(0) }
    var backBounds by remember { mutableStateOf<Rect?>(null) }
    var refreshButtonBounds by remember { mutableStateOf<Rect?>(null) }
    val showTour = userProfileForEquipment?.hasSeenWorkoutTour == false && activeWorkout != null && !isStarted

    // These effects also run when the screen is recreated (e.g. on rotation). Remember which
    // timer state was last handled, so a timer the user minimized doesn't pop back open.
    var handledCooldownExercise by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(cooldownExercise) {
        if (cooldownExercise != handledCooldownExercise) {
            handledCooldownExercise = cooldownExercise
            showRestModal = cooldownExercise != null
        }
    }

    var handledCountdownActive by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(isCountdownActive) {
        if (isCountdownActive != handledCountdownActive) {
            handledCountdownActive = isCountdownActive
            showCountdownModal = isCountdownActive
        }
    }

    val selectedExerciseState = remember(selectedExerciseId, exercises) {
        exercises.find { it.exercise.id == selectedExerciseId }
    }
    // Removing an exercise's last set takes the exercise, and with it this screen, away.
    var wasExerciseOpen by remember { mutableStateOf(false) }
    LaunchedEffect(selectedExerciseState == null) {
        val isOpen = selectedExerciseState != null
        if (wasExerciseOpen && !isOpen) selectedExerciseId?.let {
            viewModel.onExerciseScreenClosed(it)
            selectedExerciseId = null
        }
        wasExerciseOpen = isOpen
    }

    // Root of this screen's own coordinate space - anchor bounds are captured in window
    // coordinates, but the overlay is laid out relative to this Box (which may itself be
    // offset from the window origin by Scaffold/status-bar padding), so anchors must be
    // translated into this Box's local space before being used to position the highlight.
    var screenRootBounds by remember { mutableStateOf<Rect?>(null) }

    val timerBanner: @Composable () -> Unit = {
        val bannerModifier = Modifier.padding(bottom = 10.dp)
        countdownExercise?.takeIf { isCountdownActive && !showCountdownModal }?.let {
            TimerBanner(it, countdownRemaining, "Done", { viewModel.completeCountdownEarly() }, { showCountdownModal = true }, bannerModifier)
        }
        walk?.takeIf { it.isDone && !it.isCheckOpen }?.let {
            TimerBanner("${it.exerciseName} not logged", it.seconds ?: 0, "Check", { viewModel.walks.openCheck(true) }, { viewModel.walks.openCheck(true) }, bannerModifier)
        }
        cooldownExercise?.takeIf { !showRestModal }?.let {
            TimerBanner("Rest · $it", cooldownRemaining, "Skip", { viewModel.skipCooldown() }, { showRestModal = true }, bannerModifier)
        }
    }

    WavyFloatingNumbersContainer(viewModel = viewModel) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .onGloballyPositioned { screenRootBounds = it.boundsInWindow() }
        ) {
        val isPaused by viewModel.isTimerPaused.collectAsState()
        val title: @Composable (Modifier) -> Unit = { titleModifier ->
            WorkoutTitle(
                type = WorkoutType.from(activeWorkout?.category),
                canChange = !isStarted,
                backDescription = if (planKind != null) "Pick another workout" else "Back",
                onBack = { viewModel.closeWorkout() },
                onShuffle = { viewModel.shuffleActiveWorkout() },
                clock = { WorkoutClock(durationSec, isStarted, isPaused, onToggle = { viewModel.toggleWorkoutTimer() }) },
                backModifier = Modifier.onGloballyPositioned { backBounds = it.boundsInWindow() },
                shuffleModifier = Modifier.onGloballyPositioned { refreshButtonBounds = it.boundsInWindow() },
                modifier = titleModifier
            )
        }
        val performance: @Composable (Boolean) -> Unit = { stacked ->
            if (!isStarted) Column {
                planKind?.focus?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
                Text(if (planKind != null) "Tap an exercise to see why." else "One-off extra", style = MaterialTheme.typography.bodyMedium)
            } else {
                val sets = exercises.flatMap { it.sets }
                PerformanceSummary(
                    score = performanceScore,
                    burnedCalories = displayedCalories,
                    completedSets = sets.count { it.isCompleted },
                    totalSets = sets.size,
                    stacked = stacked
                )
            }
        }
        val exerciseList: LazyListScope.() -> Unit = {
            if (exercises.isEmpty() && activeWorkout == null) {
                item {
                    Box(Modifier.fillMaxWidth().padding(vertical = 60.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Warm.colors.ink)
                    }
                }
            } else {
                if (exercises.isEmpty()) item {
                    Text(
                        "No exercises in this workout.",
                        Modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 40.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Warm.colors.muted,
                        textAlign = TextAlign.Center
                    )
                }
                items(exercises, key = { it.exercise.id }) { exerciseState ->
                    val id = exerciseState.exercise.id
                    Box(Modifier.padding(horizontal = 16.dp)) {
                        ExerciseListItem(
                            exerciseState = exerciseState,
                            isPreview = !isStarted,
                            isPlanned = planKind != null,
                            onReplaceExercise = { showReplaceDialogForExerciseId = id },
                            onRemoveExercise = { viewModel.removeExerciseFromWorkout(id) },
                            onClick = {
                                viewModel.onExerciseScreenOpened()
                                selectedExerciseId = id
                            },
                            currentFrequency = exercisePreferences[id],
                            onSetFrequency = { viewModel.setExerciseFrequency(id, it) }
                        )
                    }
                }
                item {
                    SecondaryButton(
                        text = "Add exercise",
                        onClick = { showAddExerciseDialog = true },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                        icon = Icons.Default.Add
                    )
                }
            }
        }
        val bottomBar: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                if (selectedExerciseId == null) timerBanner()
                WorkoutButtons(
                    isStarted = isStarted,
                    isPaused = isPaused,
                    startText = if (readyAt > (planState?.now ?: 0L)) "Start early" else "Start workout",
                    onStart = { viewModel.startWorkout() },
                    onResume = { viewModel.toggleWorkoutTimer() },
                    onComplete = {
                        if (exercises.any { state -> state.sets.any { !it.isCompleted } }) showIncompleteWarning = true
                        else viewModel.completeWorkout()
                    }
                )
            }
        }
        val listState = rememberLazyListState()
        if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            Row(Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .weight(0.4f)
                        .fillMaxHeight()
                        .background(Warm.colors.header)
                        .verticalScroll(rememberScrollState())
                        .statusBarsPadding()
                        .padding(16.dp)
                ) {
                    title(Modifier)
                    Spacer(Modifier.height(12.dp))
                    CompositionLocalProvider(LocalContentColor provides Warm.colors.onHeader) { performance(true) }
                }
                Column(Modifier.weight(0.6f).statusBarsPadding()) {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        state = listState,
                        contentPadding = PaddingValues(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        content = exerciseList
                    )
                    bottomBar()
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                // Stays in place while the rest of the header scrolls away under it.
                title(Modifier.background(Warm.colors.header).statusBarsPadding().padding(start = 20.dp, end = 16.dp, top = 10.dp, bottom = 10.dp))
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    state = listState,
                    contentPadding = PaddingValues(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item { HillsHeader(behindStatusBar = false) { performance(false) } }
                    exerciseList()
                }
                bottomBar()
            }
        }

        // The exercise screen. Must stay ahead of the other dialogs: when the activity is recreated
        // they stack in this order, and the timers and Replace picker have to end up on top of it.
        selectedExerciseState?.let { exerciseState ->
            val exercise = exerciseState.exercise
            val close = {
                viewModel.onExerciseScreenClosed(exercise.id)
                selectedExerciseId = null
            }
            ExerciseDetailScreen(
                exerciseState = exerciseState,
                isWorkoutStarted = isStarted,
                isPlanned = planKind != null,
                actions = remember(viewModel, exercise) { viewModel.setActionsFor(exercise, startTimer) },
                restSeconds = remember(restTimes, exercise) { viewModel.restSecondsFor(exercise) }
                    .takeIf { userProfileForEquipment?.restTimerEnabled != false },
                onAdjustRest = { viewModel.adjustRestTime(exercise, it) },
                stepFor = { field ->
                    val default = if (field == SetField.TIME && exercise.type == "HOLD") HOLD_TIME_STEP else field.defaultStep
                    viewModel.settings.stepFor(exercise.id, field, default)
                },
                onStepChange = { field, step -> viewModel.settings.setStep(exercise.id, field, step) },
                onDismissRequest = close,
                onReplaceExercise = { showReplaceDialogForExerciseId = exercise.id },
                onRemoveExercise = {
                    viewModel.removeExerciseFromWorkout(exercise.id)
                    close()
                },
                onStartWorkout = { viewModel.startWorkout() },
                banner = timerBanner
            )
        }

        cooldownExercise?.takeIf { showRestModal }?.let { name ->
            RestTimerScreen(
                exerciseName = name,
                remainingSeconds = cooldownRemaining,
                totalDuration = cooldownTotal,
                next = nextUp(exercises, name),
                onAdjust = { viewModel.adjustRunningRest(it) },
                onSkip = { viewModel.skipCooldown() },
                onMinimize = { showRestModal = false }
            )
        }

        if (showIncompleteWarning) {
            Dialog(onDismissRequest = { showIncompleteWarning = false }) {
                DialogPanel {
                    Text("Unfinished sets", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "You still have unfinished sets. Complete the workout anyway?",
                        Modifier.padding(top = 8.dp, bottom = 18.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    PrimaryButton("Keep going", { showIncompleteWarning = false }, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(10.dp))
                    SecondaryButton(
                        "Complete anyway",
                        { showIncompleteWarning = false; viewModel.completeWorkout() },
                        Modifier.fillMaxWidth()
                    )
                }
            }
        }

        countdownExercise?.takeIf { isCountdownActive && showCountdownModal }?.let { name ->
            CountdownTimerScreen(
                exerciseName = name,
                remainingSeconds = countdownRemaining,
                totalDuration = countdownTotal,
                isPaused = isCountdownPaused,
                next = nextUp(exercises, name, skipSets = 1),
                onTapTimer = { viewModel.toggleCountdownPause() },
                onDone = { viewModel.completeCountdownEarly() },
                onCancel = { viewModel.cancelCountdown() },
                onMinimize = { showCountdownModal = false },
                numbers = { WalkNumbers(walk) }
            )
        }

        walk?.takeIf { it.isDone && it.isCheckOpen }?.let { CheckWalkScreen(it, viewModel.walks, onLog = viewModel::logWalk) }

        // Celebratory Record Broken Dialog — deferred until the user closes the exercise
        // screen and returns to the main workout screen, rather than popping up over it.
        if (selectedExerciseId == null) {
            recordBrokenCelebration?.let { record ->
                RecordBrokenDialog(record, onDismiss = { viewModel.dismissRecordCelebration() })
            }
        }

        // Add Exercise Dialog
        if (showAddExerciseDialog) {
            ExercisePickerDialog(
                title = "Add exercise",
                exercises = allExercises.filter { ex ->
                    // Exclude exercises already in active workout
                    exercises.none { it.exercise.id == ex.id }
                },
                onDismiss = { showAddExerciseDialog = false },
                onExerciseSelected = { exercise ->
                    viewModel.addExerciseToWorkout(exercise.id)
                    showAddExerciseDialog = false
                },
                onCreateExercise = { name, type, bodyPart, impactLevel, usesWeight ->
                    val cat = activeWorkout?.category ?: "FULL_BODY"
                    viewModel.createAndAddExerciseToWorkout(name, type, bodyPart, impactLevel, cat, usesWeight)
                    showAddExerciseDialog = false
                },
                takenNames = remember(allExercises) { allExercises.map { it.name.lowercase() }.toSet() },
                ownedEquipment = ownedEquipment,
                usageStats = exerciseUsageStats
            )
        }

        // Replace Exercise Dialog
        showReplaceDialogForExerciseId?.let { oldId ->
            val replacedBodyPart = exercises.find { it.exercise.id == oldId }?.exercise?.bodyPart
            val availableExercises = allExercises.filter { ex ->
                exercises.none { it.exercise.id == ex.id }
            }
            // Mirror the dialog's default AVAILABLE equipment filter so we don't open the
            // Muscle Group tab when every exercise in that group requires unowned equipment.
            val hasSameMuscleGroup = replacedBodyPart != null &&
                availableExercises.any { ex ->
                    ex.bodyPart == replacedBodyPart &&
                    Equipment.parseCsv(ex.equipment).let { req ->
                        req.isEmpty() || req.all { it in ownedEquipment }
                    }
                }
            ExercisePickerDialog(
                title = "Replace exercise",
                exercises = availableExercises,
                onDismiss = { showReplaceDialogForExerciseId = null },
                onExerciseSelected = { newExercise ->
                    viewModel.replaceExerciseInWorkout(oldId, newExercise.id)
                    viewModel.onExerciseScreenClosed(oldId)
                    showReplaceDialogForExerciseId = null
                    selectedExerciseId = null
                },
                ownedEquipment = ownedEquipment,
                usageStats = exerciseUsageStats,
                initialTab = if (hasSameMuscleGroup) 1 else 0,
                initialMuscleGroup = if (hasSameMuscleGroup) replacedBodyPart else null
            )
        }

        // First-open coach-mark tour, shown once until completed/skipped
        if (showTour) {
            WorkoutTourOverlay(
                step = tourStep,
                backBounds = relativeTo(backBounds, screenRootBounds),
                refreshBounds = relativeTo(refreshButtonBounds, screenRootBounds),
                onNext = {
                    if (tourStep < LAST_TOUR_STEP) {
                        tourStep += 1
                    } else {
                        viewModel.markWorkoutTourSeen()
                    }
                },
                onSkip = { viewModel.markWorkoutTourSeen() }
            )
        }
    }
}
}

// Translates a window-space anchor rect into the coordinate space of the screen's own root
// Box, since the overlay is laid out relative to that root (which is itself offset from the
// window origin by Scaffold/status-bar/IME padding).
private fun relativeTo(anchor: Rect?, root: Rect?): Rect? {
    if (anchor == null || root == null) return null
    return Rect(
        left = anchor.left - root.left,
        top = anchor.top - root.top,
        right = anchor.right - root.left,
        bottom = anchor.bottom - root.top
    )
}

private const val LAST_TOUR_STEP = 2

@Composable
private fun WorkoutTourOverlay(
    step: Int,
    backBounds: Rect?,
    refreshBounds: Rect?,
    onNext: () -> Unit,
    onSkip: () -> Unit
) {
    val density = LocalDensity.current
    val anchor = when (step) {
        0 -> backBounds
        1 -> refreshBounds
        else -> null
    }
    val message = when (step) {
        0 -> "Want another workout? Go back and pick one."
        1 -> "Don't like this set? Refresh for a new one."
        else -> "That's it. Start the workout when you're ready."
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.65f))
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() }
                ) { /* swallow taps behind the tour */ }
        )

        if (anchor != null) {
            Box(
                modifier = Modifier
                    .offset(
                        x = with(density) { anchor.left.toDp() } - 6.dp,
                        y = with(density) { anchor.top.toDp() } - 6.dp
                    )
                    .size(
                        width = with(density) { anchor.width.toDp() } + 12.dp,
                        height = with(density) { anchor.height.toDp() } + 12.dp
                    )
                    .border(3.dp, Warm.colors.sun, MaterialTheme.shapes.medium)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (anchor != null) Modifier.padding(top = with(density) { anchor.bottom.toDp() } + 16.dp)
                    else Modifier
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (anchor == null) Arrangement.Center else Arrangement.Top
        ) {
            DialogPanel(
                modifier = Modifier.padding(horizontal = 24.dp).widthIn(max = 340.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(message, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (step < LAST_TOUR_STEP) SecondaryButton("Skip", onSkip, Modifier.weight(1f))
                    PrimaryButton(if (step < LAST_TOUR_STEP) "Next" else "Got it", onNext, Modifier.weight(1f))
                }
            }
        }
    }
}

private const val HOLD_TIME_STEP = 5.0

private fun WorkoutViewModel.setActionsFor(exercise: ExerciseEntity, onStartTimer: (ExerciseEntity, Long, Int) -> Unit) = object : SetActions {
    override fun save(setId: Long, values: SetValues) =
        with(values) { updateSetValues(setId, weight, reps, time, distance, incline) }

    override fun setCompleted(setId: Long, completed: Boolean, values: SetValues) =
        with(values) { toggleSetCompletion(setId, completed, weight, reps, time, distance, incline) }

    override fun startTimer(setId: Long, seconds: Int) = onStartTimer(exercise, setId, seconds)
    override fun add() = addSetToExercise(exercise.id)
    override fun remove(setId: Long) = removeSetFromExercise(setId, exercise.id)
}

/** The next set to do after a timer for [exerciseName]. A running timer's own set is skipped with [skipSets]. */
private fun nextUp(exercises: List<ActiveExerciseState>, exerciseName: String, skipSets: Int = 0): NextUp? {
    val index = exercises.indexOfFirst { it.exercise.name == exerciseName }
    val same = exercises.getOrNull(index)
    same?.sets?.filterNot { it.isCompleted }?.getOrNull(skipSets)?.let { set ->
        return NextUp(exerciseName, "Set ${set.setNumber} · ${describeSet(same.exercise, set.valuesFor(same.exercise))}")
    }
    val next = (exercises.drop(index + 1) + exercises.take(index.coerceAtLeast(0))).find { state -> state.sets.any { !it.isCompleted } } ?: return null
    return NextUp(next.exercise.name, describePlan(next.exercise, next.sets))
}

@Composable
private fun WorkoutTitle(
    type: WorkoutType?,
    canChange: Boolean,
    backDescription: String,
    onBack: () -> Unit,
    onShuffle: () -> Unit,
    clock: @Composable () -> Unit,
    backModifier: Modifier,
    shuffleModifier: Modifier,
    modifier: Modifier = Modifier
) {
    val content = Warm.colors.onHeader
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            if (canChange) {
                IconButton(onClick = onBack, modifier = backModifier.offset(x = (-12).dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = backDescription, tint = content)
                }
            }
            if (type != null) {
                Text(
                    text = type.label,
                    modifier = Modifier.offset(x = if (canChange) (-8).dp else 0.dp).weight(1f, fill = false).semantics { heading() },
                    style = if (type.label.length > 6) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineLarge,
                    color = content
                )
                if (canChange) {
                    IconButton(onClick = onShuffle, modifier = shuffleModifier) {
                        Icon(Icons.Default.Refresh, contentDescription = "Shuffle workout", tint = content)
                    }
                }
            }
        }
        if (!canChange) clock()
    }
}

/** Workout time. Tap it to pause or resume. */
@Composable
private fun WorkoutClock(seconds: Long, isStarted: Boolean, isPaused: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(PillShape)
            .background(Warm.colors.headerChip)
            .clickable(enabled = isStarted, onClick = onToggle)
            .heightIn(min = 44.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isStarted) {
            Icon(
                imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                contentDescription = if (isPaused) "Resume workout" else "Pause workout",
                modifier = Modifier.padding(end = 4.dp).size(20.dp),
                tint = Warm.colors.onHeader
            )
        }
        Text(formatTime(seconds.toInt()), style = MaterialTheme.typography.titleLarge, color = Warm.colors.onHeader, maxLines = 1)
    }
}

@Composable
private fun WorkoutButtons(
    isStarted: Boolean,
    isPaused: Boolean,
    startText: String,
    onStart: () -> Unit,
    onResume: () -> Unit,
    onComplete: () -> Unit
) {
    val soundPlayer = LocalSoundPlayer.current
    when {
        !isStarted -> PrimaryButton(startText, { soundPlayer.play(AppSound.WHOOSH); onStart() }, Modifier.fillMaxWidth())
        isPaused -> Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("Complete", onComplete, Modifier.weight(1f).fillMaxHeight())
            PrimaryButton("Continue workout", onResume, Modifier.weight(1.4f).fillMaxHeight())
        }
        else -> PrimaryButton("Complete workout", onComplete, Modifier.fillMaxWidth())
    }
}

/** Shown once the user is back on the workout screen, so it never covers the set being logged. */
@Composable
private fun RecordBrokenDialog(record: RecordBrokenState, onDismiss: () -> Unit) {
    val soundPlayer = LocalSoundPlayer.current
    val context = LocalContext.current
    val shareLayer = rememberGraphicsLayer()
    val shareScope = rememberCoroutineScope()
    val backdrop = Warm.colors.page
    // Once the user shares, the share sheet covers the app, so don't close underneath it.
    var heldForShare by rememberSaveable(record.exerciseName) { mutableStateOf(false) }
    // Keyed on the exercise only: correcting the set's numbers must not replay the celebration.
    LaunchedEffect(record.exerciseName) {
        soundPlayer.play(AppSound.CHIME)
        Haptics.celebrate(context)
        // Closes by itself so it never holds up a workout.
        kotlinx.coroutines.delay(3000)
        if (!heldForShare) onDismiss()
    }
    Dialog(onDismissRequest = onDismiss) {
        DialogPanel(
            modifier = Modifier.drawWithContent {
                shareLayer.record { this@drawWithContent.drawContent() }
                drawLayer(shareLayer)
            },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Record broken!", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Text(record.exerciseName, style = MaterialTheme.typography.bodyLarge, color = Warm.colors.muted, textAlign = TextAlign.Center)
            Row(Modifier.fillMaxWidth().padding(vertical = 18.dp)) {
                RecordValue("Previous", record.oldRecord, Warm.colors.ink, Modifier.weight(1f))
                RecordValue("New best", record.newRecord, Warm.colors.record, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton(
                    text = "Share",
                    onClick = {
                        heldForShare = true
                        shareScope.launch {
                            shareAchievementScreenshot(
                                context,
                                shareLayer,
                                "New record on ${record.exerciseName}: ${record.newRecord} (up from ${record.oldRecord})! 🏆",
                                backdrop
                            )
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                PrimaryButton("Keep going", onDismiss, Modifier.weight(1.2f))
            }
        }
    }
}

@Composable
private fun RecordValue(label: String, value: String, color: Color, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted)
        Text(value, style = MaterialTheme.typography.titleLarge, color = color, textAlign = TextAlign.Center)
    }
}

// --- Workout summary ---

/** The finished workout's summary, until it is dismissed. Shown over whatever comes next. */
@Composable
fun WorkoutSummary(viewModel: WorkoutViewModel) {
    val summary by viewModel.workoutSummary.collectAsState()
    summary?.let { finished ->
        WorkoutBuddyTheme(isDark = Warm.colors.isDark, type = WorkoutType.from(finished.category)) {
            WorkoutSummaryScreen(
                summary = finished,
                onDismiss = { viewModel.dismissSummary() },
                onUpdateDuration = { viewModel.updateCompletedWorkoutDuration(finished.workoutId, it) }
            )
        }
    }
}

@Composable
private fun WorkoutSummaryScreen(summary: WorkoutSummaryState, onDismiss: () -> Unit, onUpdateDuration: (Long) -> Unit) {
    var showEditDuration by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val shareLayer = rememberGraphicsLayer()
    val shareScope = rememberCoroutineScope()
    val backdrop = Warm.colors.page

    FullScreenDialog(onDismissRequest = onDismiss, onHeader = true) {
        Column(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .drawWithContent {
                        shareLayer.record {
                            drawRect(backdrop)
                            this@drawWithContent.drawContent()
                        }
                        drawLayer(shareLayer)
                    }
            ) {
                HillsHeader {
                    Text("All done", style = MaterialTheme.typography.headlineLarge)
                    WorkoutType.from(summary.category)?.let { Text("${it.label} workout", style = MaterialTheme.typography.bodyLarge) }
                }
                Column(
                    Modifier.padding(horizontal = 20.dp, vertical = 8.dp).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SummaryStats(summary, onEditDuration = { showEditDuration = true })
                    if (summary.records.isNotEmpty()) {
                        val count = summary.records.size
                        RecordBand(if (count == 1) "1 record broken" else "$count records broken")
                        summary.records.forEach { (name, result) ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                                Text(result, style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    }
                }
            }
            Row(
                Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SecondaryButton(
                    text = "Share",
                    onClick = {
                        shareScope.launch {
                            val stats = buildList {
                                add("${summary.totalCalories.toInt()} kcal burned")
                                if (summary.totalVolumeKg > 0) add("${summary.totalVolumeKg.toInt()} kg lifted")
                                if (summary.records.isNotEmpty()) add("${summary.records.size} record${if (summary.records.size > 1) "s" else ""} broken 🏆")
                            }
                            shareAchievementScreenshot(
                                context,
                                shareLayer,
                                "Just crushed a workout on WorkoutBuddy: ${stats.joinToString(", ")}! 💪",
                                backdrop
                            )
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                PrimaryButton("Done", onDismiss, Modifier.weight(1.2f))
            }
        }
    }

    if (showEditDuration) {
        EditDurationDialog(
            seconds = summary.durationInSeconds.toInt(),
            onSave = { onUpdateDuration(it.toLong()); showEditDuration = false },
            onDismiss = { showEditDuration = false }
        )
    }
}

@Composable
private fun SummaryStats(summary: WorkoutSummaryState, onEditDuration: () -> Unit) {
    // Counts up once when the screen opens.
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
    fun counted(value: Double) = String.format("%,d", (value * progress.value).roundToInt())

    val stats = buildList {
        if (summary.totalVolumeKg > 0) add("${counted(summary.totalVolumeKg)} kg" to "lifted")
        add("${counted(summary.totalCalories)} kcal" to "burned")
        if (summary.totalSteps > 0) add(counted(summary.totalSteps.toDouble()) to "steps")
        if (summary.strengthScoreDelta > 0.001) add("+${String.format("%.1f", summary.strengthScoreDelta)}" to "strength")
        if (summary.staminaScoreDelta > 0.001) add("+${String.format("%.1f", summary.staminaScoreDelta)}" to "stamina")
    }
    val cells: List<@Composable (Modifier) -> Unit> =
        listOf<@Composable (Modifier) -> Unit>({ StatCard(formatTime(summary.durationInSeconds.toInt()), "duration", it, onEditDuration) }) +
            stats.map { (value, label) -> { modifier -> StatCard(value, label, modifier) } }
    cells.chunked(2).forEach { row ->
        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { cell -> cell(Modifier.weight(1f).fillMaxHeight()) }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun StatCard(value: String, label: String, modifier: Modifier, onEdit: (() -> Unit)? = null) {
    WarmCard(modifier, onClick = onEdit) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(value, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            if (onEdit != null) Icon(Icons.Default.Edit, contentDescription = "Edit duration", Modifier.size(18.dp), tint = Warm.colors.muted)
        }
        Text(label, style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted)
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
