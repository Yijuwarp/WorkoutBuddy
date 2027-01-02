package com.example.workoutbuddy.ui.screens

import com.example.workoutbuddy.data.AppSettings
import com.example.workoutbuddy.steps.StepManager
import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.workoutbuddy.steps.AskHealthConnect
import com.example.workoutbuddy.steps.HealthConnectStatus
import com.example.workoutbuddy.steps.HealthConnectSteps
import com.example.workoutbuddy.steps.StepSourceId
import com.example.workoutbuddy.ui.components.MenuSheet
import com.example.workoutbuddy.ui.components.PrimaryButton
import com.example.workoutbuddy.viewmodel.WorkoutViewModel
import kotlinx.coroutines.launch

/** Android stops showing a permission question after it was refused this often in a row. */
private const val REFUSALS_BEFORE_SETTINGS = 2

/**
 * Turns step counting on, asking for whatever this phone still needs. Also puts right counting
 * that is paused. The returned function starts it; the rest happens by itself.
 */
@Composable
fun rememberStepsSetup(viewModel: WorkoutViewModel): () -> Unit =
    rememberStepsSetup(viewModel.steps, viewModel.settings, onAllowed = viewModel::turnStepsOn, onRefused = viewModel::stepsRefused)

/** [onRefused] is called when nothing may be read, and [onAllowed] otherwise. */
@Composable
fun rememberStepsSetup(steps: StepManager, settings: AppSettings, onAllowed: () -> Unit, onRefused: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sources = steps.sources
    // Kept while another screen is in front, which Android may use to recreate this one.
    var sheetFor by rememberSaveable { mutableStateOf<StepSourceId?>(null) }
    var inSettingsFor by rememberSaveable { mutableStateOf<StepSourceId?>(null) }

    // Each answer leads to the next question, and the last one decides. One permission is enough.
    lateinit var answered: suspend (StepSourceId, Boolean) -> Unit
    val askHealthConnect = rememberLauncherForActivityResult(AskHealthConnect()) { scope.launch { answered(StepSourceId.HEALTH_CONNECT, true) } }
    val askPhone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { scope.launch { answered(StepSourceId.PHONE, true) } }

    suspend fun askNext(after: StepSourceId?) {
        val next = steps.missing().firstOrNull { after == null || it > after }
        when {
            next == null -> {
                if (sources.allowed().isNotEmpty()) onAllowed()
                else {
                    onRefused()
                    Toast.makeText(context, "Steps are off. You can turn them on in Profile.", Toast.LENGTH_LONG).show()
                }
            }
            settings.stepRefusals(next.name) >= REFUSALS_BEFORE_SETTINGS -> sheetFor = next
            next == StepSourceId.HEALTH_CONNECT -> askHealthConnect.launch(Unit)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> askPhone.launch(Manifest.permission.ACTIVITY_RECOGNITION)
        }
    }
    answered = { source, wasAsked ->
        // The first walk then doesn't ask for the sensor again.
        if (source == StepSourceId.PHONE) settings.wasAskedForLiveSteps = true
        if (source !in steps.missing()) settings.setStepRefusals(source.name, 0)
        else if (wasAsked) settings.setStepRefusals(source.name, settings.stepRefusals(source.name) + 1)
        askNext(source)
    }

    val backFromSettings by rememberUpdatedState {
        inSettingsFor?.let { source ->
            inSettingsFor = null
            scope.launch { answered(source, false) }
        }
        Unit
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) backFromSettings() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    sheetFor?.let { source ->
        MenuSheet("Allow steps in settings", onDismiss = { sheetFor = null; scope.launch { askNext(source) } }) {
            Text(
                if (source == StepSourceId.HEALTH_CONNECT) "Android no longer asks for this here. In Health Connect, open App permissions, then Workout Buddy, and allow Steps."
                else "Android no longer asks for this here. Open Permissions, then Physical activity, and choose Allow.",
                style = MaterialTheme.typography.bodyMedium
            )
            PrimaryButton(
                "Open settings",
                { sheetFor = null; inSettingsFor = source; openStepSettings(context, source) },
                Modifier.fillMaxWidth().padding(vertical = 16.dp)
            )
        }
    }

    return {
        scope.launch {
            if (sources.device.healthConnect == HealthConnectStatus.OUTDATED && sources.missing().isEmpty() && sources.allowed().isEmpty()) openHealthConnectStore(context)
            else askNext(null)
        }
    }
}

/** Opens where the permission for [source] can be changed. */
internal fun openStepSettings(context: Context, source: StepSourceId) = context.open(
    if (source == StepSourceId.HEALTH_CONNECT) HealthConnectSteps.settingsIntent()
    else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
)

internal fun openHealthConnectStore(context: Context) = context.open(HealthConnectSteps.storeIntent())

private fun Context.open(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        tellNotOpened()
    } catch (_: SecurityException) {
        tellNotOpened()
    }
}

private fun Context.tellNotOpened() = Toast.makeText(this, "This couldn't be opened on your phone.", Toast.LENGTH_SHORT).show()
