package com.example.workoutbuddy.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.workoutbuddy.audio.AppSound
import com.example.workoutbuddy.steps.HealthConnectStatus
import com.example.workoutbuddy.steps.StepSourceId
import com.example.workoutbuddy.steps.StepsState
import com.example.workoutbuddy.steps.StepsStatus
import com.example.workoutbuddy.theme.Warm
import com.example.workoutbuddy.ui.components.ScreenTitle
import com.example.workoutbuddy.ui.util.LocalSoundPlayer
import com.example.workoutbuddy.viewmodel.WorkoutViewModel

@Composable
fun PermissionsScreen(
    viewModel: WorkoutViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val soundPlayer = LocalSoundPlayer.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Permission status states
    var isNotificationGranted by remember { mutableStateOf(checkNotificationPermission(context)) }
    var isBatteryUnrestricted by remember { mutableStateOf(checkBatteryOptimization(context)) }
    var isExactAlarmGranted by remember { mutableStateOf(checkExactAlarmPermission(context)) }

    // Refresh permissions whenever the user returns to this screen (e.g. from System Settings)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isNotificationGranted = checkNotificationPermission(context)
                isBatteryUnrestricted = checkBatteryOptimization(context)
                isExactAlarmGranted = checkExactAlarmPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val steps by viewModel.steps.state.collectAsState()
    val setUpSteps = rememberStepsSetup(viewModel)

    // Launcher for Notification Permission
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        isNotificationGranted = granted || checkNotificationPermission(context)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Warm.colors.page)
            .verticalScroll(rememberScrollState())
    ) {
        ScreenTitle(
            text = "App permissions",
            onBack = {
                soundPlayer.play(AppSound.POP)
                onBack()
            }
        )
        Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 32.dp)) {
            Text(
                text = "These keep rest timers and reminders reliable.",
                style = MaterialTheme.typography.bodyMedium,
                color = Warm.colors.muted,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            PermissionList(
                isNotificationGranted = isNotificationGranted,
                isBatteryUnrestricted = isBatteryUnrestricted,
                isExactAlarmGranted = isExactAlarmGranted,
                onNotificationClick = {
                    soundPlayer.play(AppSound.BUTTON_TAP)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        openAppSettings(context)
                    }
                },
                onBatteryClick = {
                    soundPlayer.play(AppSound.BUTTON_TAP)
                    openBatterySettings(context)
                },
                onAlarmClick = {
                    soundPlayer.play(AppSound.BUTTON_TAP)
                    openAlarmSettings(context)
                },
                grantedClickable = true,
                isStepsGranted = steps.isGranted,
                onStepsClick = {
                    soundPlayer.play(AppSound.BUTTON_TAP)
                    if (steps.isGranted == true) openStepSettings(context, if (steps?.healthConnect == HealthConnectStatus.READY) StepSourceId.HEALTH_CONNECT else StepSourceId.PHONE)
                    else setUpSteps()
                }
            )
        }
    }
}

/**
 * The permissions the app asks for, shared by this screen and onboarding.
 * With [grantedClickable] a granted row can still be tapped, to get to its system setting.
 * [isStepsGranted] is null on a phone that can't count steps, which has no row for them.
 */
@Composable
internal fun PermissionList(
    isNotificationGranted: Boolean,
    isBatteryUnrestricted: Boolean,
    isExactAlarmGranted: Boolean,
    onNotificationClick: () -> Unit,
    onBatteryClick: () -> Unit,
    onAlarmClick: () -> Unit,
    grantedClickable: Boolean = false,
    isStepsGranted: Boolean? = null,
    onStepsClick: () -> Unit = {}
) {
    Column {
        PermissionRow("Notifications", "Reminders and rest alerts", isNotificationGranted, grantedClickable, onNotificationClick)
        PermissionRow("Unrestricted battery", "Keeps timers running", isBatteryUnrestricted, grantedClickable, onBatteryClick)
        PermissionRow("Alarms & reminders", "Exact rest timers", isExactAlarmGranted, grantedClickable, onAlarmClick)
        if (isStepsGranted != null) PermissionRow("Steps", "Daily steps and goal, optional", isStepsGranted, grantedClickable, onStepsClick)
    }
}

@Composable
private fun PermissionRow(
    title: String,
    description: String,
    isGranted: Boolean,
    grantedClickable: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                enabled = !isGranted || grantedClickable,
                onClickLabel = if (isGranted) "Open settings" else "Grant",
                role = Role.Button,
                onClick = onClick
            )
            .heightIn(min = 60.dp)
            .padding(horizontal = 2.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Warm.colors.ink)
            Text(description, style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted)
        }
        Text(
            text = if (isGranted) "Granted" else "Grant",
            style = MaterialTheme.typography.titleSmall,
            color = if (isGranted) Warm.colors.good else Warm.colors.ink
        )
    }
    HorizontalDivider(color = Warm.colors.line)
}

/** Whether steps can be read, or null on a phone that can't count them. */
internal val StepsState?.isGranted: Boolean?
    get() = if (this == null || status == StepsStatus.UNSUPPORTED) null else status == StepsStatus.ON

// Helper Functions to check Android permissions
internal fun checkNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
}

internal fun checkBatteryOptimization(context: Context): Boolean {
    val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    return powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: true
}

internal fun checkExactAlarmPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? android.app.AlarmManager
        alarmManager?.canScheduleExactAlarms() ?: true
    } else {
        true
    }
}

private fun openAppSettings(context: Context) {
    try {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        context.startActivity(intent)
    } catch (_: Exception) {}
}

private fun openBatterySettings(context: Context) {
    try {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        openAppSettings(context)
    }
}

private fun openAlarmSettings(context: Context) {
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
            }
            context.startActivity(intent)
        } else {
            openAppSettings(context)
        }
    } catch (_: Exception) {
        openAppSettings(context)
    }
}
