package com.example.workoutbuddy.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.workoutbuddy.data.SetField
import com.example.workoutbuddy.data.database.ExerciseEntity
import com.example.workoutbuddy.data.formatNumber
import com.example.workoutbuddy.data.stepValue
import com.example.workoutbuddy.steps.MAX_DAY_STEPS
import com.example.workoutbuddy.steps.Walk
import com.example.workoutbuddy.steps.WalkTracker
import com.example.workoutbuddy.theme.Warm
import com.example.workoutbuddy.ui.components.CountStepper
import com.example.workoutbuddy.ui.components.FullScreenDialog
import com.example.workoutbuddy.ui.components.HillsHeader
import com.example.workoutbuddy.ui.components.MenuSheet
import com.example.workoutbuddy.ui.components.NumberPadSheet
import com.example.workoutbuddy.ui.components.NumberStepper
import com.example.workoutbuddy.ui.components.PrimaryButton
import com.example.workoutbuddy.ui.components.SecondaryButton
import com.example.workoutbuddy.ui.components.WarmCard
import com.example.workoutbuddy.viewmodel.WorkoutViewModel

private const val STEPS_CHANGE = 100
private const val WALK_TIME_CHANGE = 30.0

/** Live steps and distance under the timer. Nothing when steps aren't counted live. */
@Composable
fun WalkNumbers(walk: Walk?) {
    val steps = walk?.steps ?: return
    Row(Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
        WalkNumber(count(steps), "steps", Modifier.weight(1f))
        val isOwn = walk.ownDistance != null
        WalkNumber("${formatNumber(walk.ownDistance ?: walk.estimatedDistance ?: 0.0)} km", if (isOwn) "planned" else "estimated", Modifier.weight(1f))
    }
}

@Composable
private fun WalkNumber(value: String, label: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineMedium, maxLines = 1)
        Text(label, style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted)
    }
}

/** The numbers of a finished walk or run, to correct before it is logged. */
@Composable
fun CheckWalkScreen(walk: Walk, tracker: WalkTracker, onLog: () -> Unit) {
    var padField by rememberSaveable { mutableStateOf<SetField?>(null) }
    fun set(field: SetField, value: Double) = if (field == SetField.TIME) tracker.setSeconds(value.toInt()) else tracker.setDistance(value)
    fun valueOf(field: SetField) = if (field == SetField.TIME) walk.seconds?.toDouble() else walk.distance

    FullScreenDialog({ tracker.openCheck(false) }, onHeader = true) {
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                HillsHeader {
                    Text(walk.exerciseName, style = MaterialTheme.typography.headlineLarge)
                    Text("Check the numbers", style = MaterialTheme.typography.bodyMedium)
                }
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val stepper: @Composable (SetField, Double) -> Unit = { field, change ->
                        NumberStepper(field, valueOf(field), { set(field, stepValue(field, valueOf(field), it * change)) }, {}, { padField = field })
                    }
                    WarmCard { stepper(SetField.TIME, WALK_TIME_CHANGE) }
                    WarmCard {
                        val steps = walk.steps ?: 0
                        CountStepper(
                            value = count(steps), unit = "steps",
                            decreaseDescription = "$STEPS_CHANGE fewer steps", increaseDescription = "$STEPS_CHANGE more steps",
                            onDecrease = { tracker.setSteps((steps - STEPS_CHANGE).coerceAtLeast(0)) },
                            onIncrease = { tracker.setSteps((steps + STEPS_CHANGE).coerceAtMost(MAX_DAY_STEPS)) },
                            repeatOnHold = true
                        )
                    }
                    WarmCard {
                        stepper(SetField.DISTANCE, SetField.DISTANCE.defaultStep)
                        if (walk.ownDistance == null && walk.estimatedDistance != null) Text(
                            "Estimated from your steps", Modifier.fillMaxWidth().padding(top = 4.dp),
                            style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted, textAlign = TextAlign.Center
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
            Row(
                Modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SecondaryButton("Don't log", { tracker.clear() }, Modifier.weight(1f))
                PrimaryButton("Log it", onLog, Modifier.weight(1.2f))
            }
        }
        padField?.let { field ->
            NumberPadSheet(field, valueOf(field), onDone = { set(field, it); padField = null }, onDismiss = { padField = null })
        }
    }
}

/**
 * Starts a set's timer. Before the first walk or run on a phone that needs it, this explains and
 * asks for live counting. The timer starts whatever the answer is.
 */
@Composable
fun rememberStartTimer(viewModel: WorkoutViewModel): (ExerciseEntity, Long, Int) -> Unit {
    // Kept as set, seconds and name while Android's question is in front.
    var waiting by rememberSaveable { mutableStateOf<Triple<Long, Int, String>?>(null) }
    var isAsking by rememberSaveable { mutableStateOf(false) }
    fun start() {
        viewModel.settings.wasAskedForLiveSteps = true
        isAsking = false
        waiting?.let { (setId, seconds, name) -> viewModel.startCountdown(setId, name, seconds) }
        waiting = null
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { start() }

    if (waiting != null && !isAsking) MenuSheet("Count steps while you move?", onDismiss = ::start) {
        Text("To show them live, Android will ask about physical activity.", style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton("Not now", ::start, Modifier.weight(1f))
            PrimaryButton("Continue", {
                isAsking = true
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ask.launch(Manifest.permission.ACTIVITY_RECOGNITION) else start()
            }, Modifier.weight(1f))
        }
    }
    return { exercise, setId, seconds ->
        if (viewModel.shouldAskForLiveSteps(exercise)) waiting = Triple(setId, seconds, exercise.name)
        else viewModel.startCountdown(setId, exercise.name, seconds)
    }
}
