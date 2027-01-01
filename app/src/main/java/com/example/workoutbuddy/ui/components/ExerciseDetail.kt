package com.example.workoutbuddy.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.workoutbuddy.audio.AppSound
import com.example.workoutbuddy.ui.util.LocalSoundPlayer
import com.example.workoutbuddy.data.Equipment
import com.example.workoutbuddy.data.database.ExerciseEntity
import com.example.workoutbuddy.data.database.ExerciseUsageStat
import com.example.workoutbuddy.theme.*
import com.example.workoutbuddy.viewmodel.ActiveExerciseState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseDetailBottomSheet(
    exerciseState: ActiveExerciseState,
    isWorkoutStarted: Boolean,
    cooldownExerciseName: String?,
    cooldownRemaining: Int,
    cooldownDuration: Int,
    isRestTimerExpanded: Boolean,
    restSeconds: Int?, // null when rest timers are turned off
    onAdjustRest: (Int) -> Unit,
    onSkipCooldown: () -> Unit,
    onShowRestTimer: () -> Unit,
    countdownExerciseName: String? = null,
    countdownRemaining: Int = 0,
    countdownDuration: Int = 0,
    isCountdownExpanded: Boolean = true,
    onShowCountdownTimer: () -> Unit = {},
    onCompleteCountdownEarly: () -> Unit = {},
    onDismissRequest: () -> Unit,
    onSetValuesChanged: (Long, Double?, Int?, Int?, Double?, Double?) -> Unit,
    onSetCompleteToggled: (Long, Boolean, Double?, Int?, Int?, Double?, Double?) -> Unit,
    onStartCountdown: (Long, String, Int) -> Unit,
    onAddSet: () -> Unit,
    onRemoveSet: (Long) -> Unit,
    onReplaceExercise: () -> Unit,
    onRemoveExercise: () -> Unit,
    onStartWorkout: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showHowToSheet by rememberSaveable { mutableStateOf(false) }
    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current

    // If the user is mid-typing in a set's input (e.g. queuing up the next set's weight while
    // resting) when a timer completes elsewhere, a still-focused field can cause the keyboard
    // to pop back open on the resulting recomposition. Defocus/hide whenever either timer
    // transitions to "finished" so that can't happen, not just when a button is tapped.
    LaunchedEffect(cooldownExerciseName) {
        if (cooldownExerciseName == null) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }
    LaunchedEffect(countdownExerciseName) {
        if (countdownExerciseName == null) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }

    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val isLandscape = configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
      Surface(
          modifier = Modifier.fillMaxSize(),
          color = MaterialTheme.colorScheme.background
      ) {
      Box(
          modifier = Modifier
              .fillMaxSize()
              .systemBarsPadding()
              .imePadding()
      ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            // Exercise Header Bar with Back Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val soundPlayer = LocalSoundPlayer.current
                    IconButton(
                        onClick = {
                            soundPlayer.play(AppSound.POP)
                            onDismissRequest()
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Workout",
                            tint = Warm.colors.ink
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    ExerciseThumbnail(
                        exerciseName = exerciseState.exercise.name,
                        modifier = Modifier.size(38.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.clickable { showHowToSheet = true }) {
                        Text(
                            text = exerciseState.exercise.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Warm.colors.ink,
                            maxLines = 1
                        )
                        Text(
                            text = "${exerciseState.exercise.bodyPart} • ${exerciseState.exercise.type}",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = Warm.colors.ink
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End
                ) {
                    // How-To button
                    OutlinedButton(
                        onClick = { showHowToSheet = true },
                        shape = MaterialTheme.shapes.extraSmall,
                        border = BorderStroke(1.dp, Warm.colors.ink),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = "How To",
                            tint = Warm.colors.ink,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "How-To",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Warm.colors.ink
                        )
                    }

                    if (isWorkoutStarted) {
                        var showMenu by remember { mutableStateOf(false) }

                        Box {
                            IconButton(
                                onClick = { showMenu = true },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "Exercise Options",
                                    tint = Warm.colors.ink,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Replace Exercise") },
                                    onClick = {
                                        showMenu = false
                                        onReplaceExercise()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Remove Exercise", color = Warm.colors.bad) },
                                    onClick = {
                                        showMenu = false
                                        onRemoveExercise()
                                    }
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

            Spacer(modifier = Modifier.height(8.dp))

            // TOP Pane: LAST and BEST Records
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .background(Warm.colors.tint)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = exerciseState.prevLiftText, // Formatted as "LAST X rep Y weight"
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = Warm.colors.ink
                )
                Text(
                    text = exerciseState.bestLiftText, // Formatted as "BEST X rep N weight"
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = Warm.colors.record
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Header for Inputs List
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("#", modifier = Modifier.width(48.dp), style = MaterialTheme.typography.bodyMedium, color = Warm.colors.muted, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    when (exerciseState.exercise.type) {
                        "LIFT" -> {
                            if (!exerciseState.exercise.usesWeight) {
                                Text("Reps", modifier = Modifier.width(180.dp), style = MaterialTheme.typography.bodyMedium, color = Warm.colors.muted, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            } else {
                                Text("Reps", modifier = Modifier.width(80.dp), style = MaterialTheme.typography.bodyMedium, color = Warm.colors.muted, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                                Spacer(modifier = Modifier.width(20.dp))
                                Text("Weight (kg)", modifier = Modifier.width(88.dp), style = MaterialTheme.typography.bodyMedium, color = Warm.colors.muted, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            }
                        }
                        "CARDIO" -> {
                            val isTimeOnly = com.example.workoutbuddy.viewmodel.WorkoutPerformanceCalculator.isTimeOnlyCardio(exerciseState.exercise.name, exerciseState.exercise.category)
                            val isIncline = !isTimeOnly && (exerciseState.exercise.name.contains("Walking", ignoreCase = true) ||
                                            exerciseState.exercise.name.contains("Running", ignoreCase = true) ||
                                            exerciseState.exercise.name.contains("Cycling", ignoreCase = true))
                            if (isTimeOnly) {
                                Text("Time", modifier = Modifier.width(180.dp), style = MaterialTheme.typography.bodyMedium, color = Warm.colors.muted, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            } else if (isIncline) {
                                Text("Time", modifier = Modifier.width(80.dp), style = MaterialTheme.typography.bodyMedium, color = Warm.colors.muted, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Dist (km)", modifier = Modifier.width(64.dp), style = MaterialTheme.typography.bodyMedium, color = Warm.colors.muted, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Incl (%)", modifier = Modifier.width(64.dp), style = MaterialTheme.typography.bodyMedium, color = Warm.colors.muted, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            } else {
                                Text("Time", modifier = Modifier.width(100.dp), style = MaterialTheme.typography.bodyMedium, color = Warm.colors.muted, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Distance (km)", modifier = Modifier.width(72.dp), style = MaterialTheme.typography.bodyMedium, color = Warm.colors.muted, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            }
                        }
                        "HOLD" -> {
                            Text("Time", modifier = Modifier.width(100.dp), style = MaterialTheme.typography.bodyMedium, color = Warm.colors.muted, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        }
                    }
                }
                Text("Done", modifier = Modifier.width(48.dp), style = MaterialTheme.typography.bodyMedium, color = Warm.colors.muted, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

            Spacer(modifier = Modifier.height(4.dp))

            // Set List
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(exerciseState.sets, key = { it.id }) { set ->
                    val soundPlayer = LocalSoundPlayer.current
                    val dismissState = rememberSwipeToDismissBoxState(
                        confirmValueChange = { dismissValue ->
                            if (dismissValue == SwipeToDismissBoxValue.EndToStart) {
                                soundPlayer.play(AppSound.WHOOSH)
                                onRemoveSet(set.id)
                                true
                            } else {
                                false
                            }
                        }
                    )

                    SwipeToDismissBox(
                        modifier = Modifier.animateItem(),
                        state = dismissState,
                        enableDismissFromStartToEnd = false,
                        backgroundContent = {
                            Box(modifier = Modifier.fillMaxSize())
                        }
                    ) {
                        SetRowItem(
                            set = set,
                            type = exerciseState.exercise.type,
                            exerciseName = exerciseState.exercise.name,
                            isWorkoutStarted = isWorkoutStarted,
                            onStartCountdown = onStartCountdown,
                            onValuesChanged = { w, r, t, d, inc ->
                                onSetValuesChanged(set.id, w, r, t, d, inc)
                            },
                            onCompleteToggled = { complete, w, r, t, d, inc ->
                                 if (complete) {
                                     focusManager.clearFocus(force = true)
                                keyboardController?.hide()
                                 }
                                 onSetCompleteToggled(set.id, complete, w, r, t, d, inc)
                            },
                            category = exerciseState.exercise.category,
                            usesWeight = exerciseState.exercise.usesWeight
                        )
                    }
                }

                if (isWorkoutStarted) {
                    item {
                        val soundPlayer = LocalSoundPlayer.current
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            TextButton(
                                onClick = {
                                    soundPlayer.play(AppSound.POP)
                                    onAddSet()
                                },
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = Warm.colors.ink)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Add Set", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Warm.colors.ink)
                            }
                        }
                    }
                }

                if (restSeconds != null) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Rest between sets",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = Warm.colors.muted
                            )
                            RestTimeStepper(seconds = restSeconds, onAdjust = onAdjustRest)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Sticky Log Buttons or Starter Reminder
            if (isWorkoutStarted) {
                val allCompleted = exerciseState.sets.isNotEmpty() && exerciseState.sets.all { it.isCompleted }
                if (allCompleted) {
                    Button(
                        onClick = onDismissRequest,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Warm.colors.ink),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Text("Done", fontWeight = FontWeight.Bold, color = Warm.colors.onInk)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Log All Sets button
                        Button(
                            onClick = {
                                focusManager.clearFocus(force = true)
                                keyboardController?.hide()
                                exerciseState.sets.forEach { set ->
                                    if (!set.isCompleted) {
                                        onSetCompleteToggled(set.id, true, null, null, null, null, null)
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f).height(48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Warm.colors.track),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Text("Log All Sets", fontWeight = FontWeight.Bold, color = Warm.colors.onInk)
                        }

                        // Log Set button (or Start Timer if timer is available)
                        val nextSet = exerciseState.sets.firstOrNull { !it.isCompleted }
                        val hasTimer = exerciseState.exercise.type == "CARDIO" || exerciseState.exercise.type == "HOLD"
                        Button(
                            onClick = {
                                focusManager.clearFocus(force = true)
                                keyboardController?.hide()
                                if (nextSet != null) {
                                    if (hasTimer) {
                                        val seconds = nextSet.time ?: nextSet.recommendedTime ?: 60
                                        onStartCountdown(nextSet.id, exerciseState.exercise.name, seconds)
                                    } else {
                                        onSetCompleteToggled(nextSet.id, true, null, null, null, null, null)
                                    }
                                }
                            },
                            modifier = Modifier.weight(1.2f).height(48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Warm.colors.ink),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            val text = if (hasTimer) "Start Timer" else "Log Set"
                            Text(text, fontWeight = FontWeight.Bold, color = Warm.colors.onInk)
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Start the workout to log your sets",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = Warm.colors.warning,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                    )
                    Button(
                        onClick = {
                            onStartWorkout?.invoke()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .height(56.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Warm.colors.good),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Text("Start Workout", fontWeight = FontWeight.Bold, color = Warm.colors.onInk, fontSize = 16.sp)
                    }
                }
            }
        }

        // Float Cooldown/Countdown Timer Banners
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (countdownExerciseName != null && !isCountdownExpanded) {
                Box(modifier = Modifier.clickable { onShowCountdownTimer() }) {
                    CountdownBanner(
                        exerciseName = countdownExerciseName,
                        remainingSeconds = countdownRemaining,
                        totalDuration = countdownDuration,
                        onDone = onCompleteCountdownEarly
                    )
                }
            }
            if (cooldownExerciseName != null && !isRestTimerExpanded) {
                Box(modifier = Modifier.clickable { onShowRestTimer() }) {
                    CooldownBanner(
                        exerciseName = cooldownExerciseName,
                        remainingSeconds = cooldownRemaining,
                        totalDuration = cooldownDuration,
                        onSkip = onSkipCooldown
                    )
                }
            }
        }
      }
      }
    }

    // How-To Sheet
    if (showHowToSheet) {
        ExerciseHowToSheet(
            exercise = exerciseState.exercise,
            onDismiss = { showHowToSheet = false }
        )
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseHowToSheet(
    exercise: ExerciseEntity,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val howToSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = howToSheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Warm.colors.track) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExerciseThumbnail(
                    exerciseName = exercise.name,
                    modifier = Modifier.size(100.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = exercise.name,
                        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold),
                        color = Warm.colors.ink
                    )
                    Text(
                        text = "${exercise.bodyPart} • ${exercise.type}",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = Warm.colors.ink
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Description
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Warm.colors.tint),
                shape = MaterialTheme.shapes.small
            ) {
                Text(
                    text = exercise.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Warm.colors.ink,
                    modifier = Modifier.padding(14.dp),
                    lineHeight = 22.sp
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Step-by-step instructions
            Text(
                text = "Step-by-Step Instructions",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = Warm.colors.ink,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            val steps = exercise.howToSteps.split("\n").filter { it.isNotBlank() }
            steps.forEachIndexed { index, step ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Warm.colors.ink),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${index + 1}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Warm.colors.onInk
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = step.trim(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Warm.colors.ink,
                        modifier = Modifier.weight(1f).padding(top = 3.dp),
                        lineHeight = 22.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // YouTube linkout button
            if (exercise.youtubeUrl.isNotBlank()) {
                Button(
                    onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(exercise.youtubeUrl))
                        context.startActivity(intent)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Warm.colors.ink),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = Warm.colors.onInk,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Watch on YouTube",
                        fontWeight = FontWeight.Bold,
                        color = Warm.colors.onInk,
                        fontSize = 15.sp
                    )
                }
            }
        }
    }
}

