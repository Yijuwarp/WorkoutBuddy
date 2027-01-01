package com.example.workoutbuddy.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.Layout
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.example.workoutbuddy.audio.AppSound
import com.example.workoutbuddy.theme.*
import com.example.workoutbuddy.ui.util.LocalSoundPlayer
import com.example.workoutbuddy.ui.util.pressScale
import com.example.workoutbuddy.viewmodel.WorkoutViewModel
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import kotlin.math.roundToInt
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext

@OptIn(ExperimentalAnimationApi::class, ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    viewModel: WorkoutViewModel,
    modifier: Modifier = Modifier
) {
    var step by rememberSaveable { mutableStateOf(1) }

    // User Form State
    var nickname by rememberSaveable { mutableStateOf("") }
    // Empty until the user picks — gender is required and Next is gated on it.
    var gender by rememberSaveable { mutableStateOf("") }
    var age by rememberSaveable { mutableStateOf(35) }
    var height by rememberSaveable { mutableStateOf(178.0) }
    var weight by rememberSaveable { mutableStateOf(78.0) }
    var heightWeightTouched by rememberSaveable { mutableStateOf(false) }
    var gymExperience by rememberSaveable { mutableStateOf("Beginner") }
    var equipmentOwned by rememberSaveable { mutableStateOf(com.example.workoutbuddy.data.Equipment.entries.toSet()) }
    var workoutLength by rememberSaveable { mutableStateOf(45) }

    // Keep height/weight defaults matched to gender until the user manually adjusts either
    // slider, so switching gender on the previous step doesn't silently keep stale defaults.
    LaunchedEffect(gender) {
        if (!heightWeightTouched) {
            when (gender) {
                "Male" -> { height = 178.0; weight = 78.0 }
                "Female" -> { height = 170.0; weight = 70.0 }
            }
        }
    }

    val gradientBg = Brush.verticalGradient(
        colors = listOf(
            Warm.colors.page,
            Warm.colors.tint,
            Warm.colors.page
        )
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(gradientBg)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        val isKeyboardOpen = androidx.compose.foundation.layout.WindowInsets.isImeVisible
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // App Header Branding
            if (!isKeyboardOpen) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(bottom = 16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Warm.colors.ink),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.FitnessCenter, contentDescription = null, tint = Warm.colors.onInk, modifier = Modifier.size(20.dp))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Workout Buddy",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            color = Warm.colors.onInk,
                            letterSpacing = 1.sp
                        )
                    )
                }
            }

            // Glassmorphic Card Container
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Warm.colors.ink.copy(alpha = 0.15f), MaterialTheme.shapes.extraLarge),
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = Warm.colors.ink.copy(alpha = 0.05f))
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Step Indicator (1 to 5)
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                    ) {
                        for (i in 1..9) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (step >= i) Warm.colors.ink else Warm.colors.ink.copy(alpha = 0.2f))
                            )
                            if (i < 9) {
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                        }
                    }

                    // Content based on Step
                    AnimatedContent(
                        targetState = step,
                        modifier = Modifier.fillMaxWidth(),
                        transitionSpec = {
                            if (targetState > initialState) {
                                slideInHorizontally { width -> width } + fadeIn() togetherWith
                                        slideOutHorizontally { width -> -width } + fadeOut()
                            } else {
                                slideInHorizontally { width -> -width } + fadeIn() togetherWith
                                        slideOutHorizontally { width -> width } + fadeOut()
                            }.using(SizeTransform(clip = false))
                        },
                        label = "OnboardingSteps"
                    ) { currentStep ->
                        when (currentStep) {
                            1 -> OnboardingStep1(
                                nickname = nickname,
                                onNicknameChange = { nickname = it }
                            )
                            2 -> OnboardingGenderStep(
                                gender = gender,
                                onGenderSelect = { gender = it }
                            )
                            3 -> OnboardingStep2(
                                age = age,
                                onAgeChange = { age = it }
                            )
                            4 -> OnboardingStep3(
                                height = height,
                                onHeightChange = { height = it; heightWeightTouched = true },
                                weight = weight,
                                onWeightChange = { weight = it; heightWeightTouched = true }
                            )
                            5 -> OnboardingGymExperienceStep(
                                experience = gymExperience,
                                onExperienceChange = { gymExperience = it }
                            )
                            6 -> OnboardingWorkoutLengthStep(
                                selectedMinutes = workoutLength,
                                onSelect = { workoutLength = it }
                            )
                            7 -> OnboardingEquipmentStep(
                                selected = equipmentOwned,
                                onToggle = { equipment, owned ->
                                    equipmentOwned = if (owned) equipmentOwned + equipment else equipmentOwned - equipment
                                },
                                onSelectAll = { equipmentOwned = com.example.workoutbuddy.data.Equipment.entries.toSet() },
                                onDeselectAll = { equipmentOwned = emptySet() },
                                onSkip = { step++ }
                            )
                            8 -> OnboardingPermissionsStep(
                                onDone = { step++ }
                            )
                            9 -> OnboardingStep5(
                                nickname = nickname,
                                gender = gender,
                                age = age,
                                height = height,
                                weight = weight,
                                gymExperience = gymExperience,
                                onComplete = {
                                    viewModel.saveUserProfile(nickname.ifBlank { "Buddy" }, age, height, weight, gender, gymExperience, equipmentOwned, workoutLength)
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Action buttons
                    val nextButtonContent: @Composable RowScope.() -> Unit = {
                        Text("Next", fontWeight = FontWeight.Bold, color = Warm.colors.onInk)
                    }
                    val nextEnabled = when (step) {
                        1 -> nickname.isNotBlank()
                        2 -> gender.isNotEmpty()
                        else -> true
                    }
                    val onNextClick: () -> Unit = {
                        if (nextEnabled) {
                            step++
                        }
                    }
                    val nextColors = ButtonDefaults.buttonColors(
                        containerColor = Warm.colors.ink,
                        disabledContainerColor = Warm.colors.ink.copy(alpha = 0.1f)
                    )

                    if (step == 1) {
                        // Only the Next button exists on this step - render it directly with
                        // fillMaxWidth() instead of inside a weighted Row, since that's a single
                        // unambiguous width source with no sibling/arrangement interaction.
                        if (step < 8) {
                            Button(
                                onClick = onNextClick,
                                enabled = nextEnabled,
                                colors = nextColors,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                content = nextButtonContent
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { step-- },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Warm.colors.onInk),
                                border = BorderStroke(1.dp, Warm.colors.ink.copy(alpha = 0.3f)),
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Back", fontWeight = FontWeight.Bold)
                            }

                            if (step < 8) {
                                Button(
                                    onClick = onNextClick,
                                    enabled = nextEnabled,
                                    colors = nextColors,
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(start = 12.dp)
                                        .height(48.dp),
                                    content = nextButtonContent
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// Workout length choices shared by onboarding and Profile settings.
val WORKOUT_LENGTH_OPTIONS = listOf(
    15 to "15 min",
    30 to "30 min",
    45 to "45 min",
    60 to "1 hour",
    90 to "1.5 hours"
)

@Composable
fun OnboardingWorkoutLengthStep(
    selectedMinutes: Int,
    onSelect: (Int) -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "How long should workouts be?",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, color = Warm.colors.onInk),
            textAlign = TextAlign.Center
        )
        Text(
            text = "We'll size your auto-generated workouts to fit. You can change this anytime in your profile.",
            style = MaterialTheme.typography.bodyMedium.copy(color = Warm.colors.ink.copy(alpha = 0.7f)),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 12.dp)
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            WORKOUT_LENGTH_OPTIONS.forEach { (minutes, label) ->
                val isSelected = selectedMinutes == minutes
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clickable { onSelect(minutes) },
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.5.dp, if (isSelected) Warm.colors.ink else Warm.colors.ink.copy(alpha = 0.2f)),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) Warm.colors.tint else Color.Transparent
                    )
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) Warm.colors.ink else Warm.colors.onInk,
                            fontSize = 15.sp
                        )
                        if (minutes == 45) {
                            Text(
                                text = "Recommended",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Warm.colors.ink else Warm.colors.ink.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun OnboardingPermissionsStep(onDone: () -> Unit) {
    val context = LocalContext.current

    // Exact-alarm ("Alarms & reminders") access is the last screen in the sequence. On
    // Android 12+ it's a special access the user toggles in settings; if it's already
    // granted (Android 12 auto-grants it) this is skipped entirely.
    val requestExactAlarmsThenFinish: () -> Unit = {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
            if (!alarmManager.canScheduleExactAlarms()) {
                try {
                    context.startActivity(
                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                            data = Uri.parse("package:${context.packageName}")
                        }
                    )
                } catch (_: Exception) {
                    // Some OEMs don't ship this settings screen; don't block onboarding on it.
                }
            }
        }
        onDone()
    }

    // Battery-optimization exemption is the second popup in the sequence; it fires after
    // the notification permission dialog resolves (or immediately if that isn't needed).
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current

    var isNotificationGranted by remember {
        mutableStateOf(
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
            } else true
        )
    }

    var isBatteryUnrestricted by remember {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        mutableStateOf(powerManager.isIgnoringBatteryOptimizations(context.packageName))
    }

    var isExactAlarmGranted by remember {
        mutableStateOf(
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? android.app.AlarmManager
                alarmManager?.canScheduleExactAlarms() ?: true
            } else true
        )
    }

    // Chain step: 0 = idle, 1 = processing notification, 2 = processing battery, 3 = processing alarm, 4 = done
    var chainStep by remember { mutableStateOf(0) }

    val requestBattery: () -> Unit = {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        if (!powerManager.isIgnoringBatteryOptimizations(context.packageName)) {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = Uri.parse("package:${context.packageName}")
                    }
                )
            } catch (_: Exception) {}
        }
    }

    val requestAlarm: () -> Unit = {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                        data = Uri.parse("package:${context.packageName}")
                    }
                )
            } catch (_: Exception) {}
        }
    }

    val runNextChainStep: () -> Unit = {
        when (chainStep) {
            1 -> {
                // Notifications step just completed -> Move to Battery
                val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                val batteryOk = powerManager.isIgnoringBatteryOptimizations(context.packageName)
                if (!batteryOk) {
                    chainStep = 2
                    requestBattery()
                } else {
                    // Battery already granted -> Move to Alarm
                    val alarmOk = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? android.app.AlarmManager
                        alarmManager?.canScheduleExactAlarms() ?: true
                    } else true
                    if (!alarmOk) {
                        chainStep = 3
                        requestAlarm()
                    } else {
                        chainStep = 4
                    }
                }
            }
            2 -> {
                // Battery step just completed -> Move to Alarm
                val alarmOk = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? android.app.AlarmManager
                    alarmManager?.canScheduleExactAlarms() ?: true
                } else true
                if (!alarmOk) {
                    chainStep = 3
                    requestAlarm()
                } else {
                    chainStep = 4
                }
            }
            3 -> {
                // Alarm step just completed -> Done
                chainStep = 4
            }
        }
    }

    // Refresh permission statuses live on RESUME and advance chain step
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    isNotificationGranted = context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
                }
                val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                isBatteryUnrestricted = powerManager.isIgnoringBatteryOptimizations(context.packageName)
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? android.app.AlarmManager
                    isExactAlarmGranted = alarmManager?.canScheduleExactAlarms() ?: true
                }

                if (chainStep in 1..3) {
                    runNextChainStep()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        isNotificationGranted = granted
        if (chainStep == 1) {
            runNextChainStep()
        }
    }

    val allGranted = isNotificationGranted && isBatteryUnrestricted && isExactAlarmGranted

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "App Permissions",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, color = Warm.colors.onInk),
            textAlign = TextAlign.Center
        )
        Text(
            text = "Grant permissions below to enable reliable workout reminders and rest-timer alerts:",
            style = MaterialTheme.typography.bodyMedium.copy(color = Warm.colors.ink.copy(alpha = 0.7f)),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 12.dp)
        )

        PermissionRow(
            icon = Icons.Default.Notifications,
            title = "Notifications",
            description = "Daily workout reminders and rest-timer alerts.",
            isGranted = isNotificationGranted,
            onGrantClick = {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    notificationLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        )
        Spacer(modifier = Modifier.height(12.dp))
        PermissionRow(
            icon = Icons.Default.BatteryChargingFull,
            title = "Unrestricted battery",
            description = "Prevents system background killer from stopping active rest timers.",
            isGranted = isBatteryUnrestricted,
            onGrantClick = requestBattery
        )
        Spacer(modifier = Modifier.height(12.dp))
        PermissionRow(
            icon = Icons.Default.Alarm,
            title = "Alarms & reminders",
            description = "Guarantees rest timers fire precisely to the exact second.",
            isGranted = isExactAlarmGranted,
            onGrantClick = requestAlarm
        )

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = {
                if (allGranted) {
                    onDone()
                } else {
                    chainStep = 1
                    if (!isNotificationGranted && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                        notificationLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        runNextChainStep()
                    }
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = if (allGranted) Warm.colors.good else Warm.colors.ink),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            val buttonText = if (allGranted) "Continue to App" else "Grant All Permissions"
            Text(buttonText, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Warm.colors.onInk)
        }

        TextButton(onClick = onDone, modifier = Modifier.padding(top = 8.dp)) {
            Text("Skip for now", color = Warm.colors.ink.copy(alpha = 0.6f), fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PermissionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
    isGranted: Boolean,
    onGrantClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(Warm.colors.ink.copy(alpha = 0.06f))
            .clickable(enabled = !isGranted) { onGrantClick() }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(if (isGranted) Warm.colors.good.copy(alpha = 0.2f) else Warm.colors.ink.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isGranted) Warm.colors.good else Warm.colors.ink,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = Warm.colors.onInk)
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall.copy(color = Warm.colors.ink.copy(alpha = 0.7f)),
                    fontSize = 12.sp
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        if (isGranted) {
            Surface(
                shape = MaterialTheme.shapes.extraSmall,
                color = Warm.colors.good.copy(alpha = 0.2f),
                border = BorderStroke(1.dp, Warm.colors.good.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = Warm.colors.good,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Granted",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Warm.colors.good
                    )
                }
            }
        } else {
            OutlinedButton(
                onClick = onGrantClick,
                shape = MaterialTheme.shapes.extraSmall,
                border = BorderStroke(1.dp, Warm.colors.ink),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.height(32.dp)
            ) {
                Text("Grant", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Warm.colors.ink)
            }
        }
    }
}

@Composable
fun OnboardingEquipmentStep(
    selected: Set<com.example.workoutbuddy.data.Equipment>,
    onToggle: (com.example.workoutbuddy.data.Equipment, Boolean) -> Unit,
    onSelectAll: () -> Unit,
    onDeselectAll: () -> Unit,
    onSkip: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "What equipment do you have?",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, color = Warm.colors.onInk),
            textAlign = TextAlign.Center
        )
        Text(
            text = "We'll only recommend exercises you can actually do. Everything is on by default.",
            style = MaterialTheme.typography.bodyMedium.copy(color = Warm.colors.ink.copy(alpha = 0.7f)),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 12.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onSelectAll,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Warm.colors.onInk),
                border = BorderStroke(1.dp, Warm.colors.ink.copy(alpha = 0.3f))
            ) {
                Text("Select All", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
            OutlinedButton(
                onClick = onDeselectAll,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Warm.colors.onInk),
                border = BorderStroke(1.dp, Warm.colors.ink.copy(alpha = 0.3f))
            ) {
                Text("Deselect All", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Card(
            modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = Warm.colors.ink.copy(alpha = 0.05f))
        ) {
            com.example.workoutbuddy.ui.components.EquipmentPickerColumn(
                selected = selected,
                onToggle = onToggle,
                modifier = Modifier.padding(horizontal = 12.dp).verticalScroll(rememberScrollState()),
                textColor = Warm.colors.onInk
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        TextButton(onClick = onSkip) {
            Text("Skip for now", color = Warm.colors.ink.copy(alpha = 0.6f), fontWeight = FontWeight.Bold)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingGymExperienceStep(
    experience: String,
    onExperienceChange: (String) -> Unit
) {
    val levels = listOf("Beginner", "Intermediate", "Expert")
    val snapValues = listOf(0.02f, 0.50f, 0.98f)
    val currentIndex = levels.indexOf(experience).coerceAtLeast(0)
    val sliderValue = snapValues[currentIndex]

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "What's your gym experience?",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, color = Warm.colors.onInk),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Custom Slider with manual track drawing for 2%, 50%, 98% notches
        Slider(
            value = sliderValue,
            onValueChange = { newValue ->
                val nearestIndex = snapValues.minByOrNull { kotlin.math.abs(it - newValue) }
                    ?.let { snapValues.indexOf(it) } ?: 0
                onExperienceChange(levels[nearestIndex])
            },
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
                thumbColor = Warm.colors.ink
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            track = { sliderState ->
                val activeColor = Warm.colors.ink
                val inactiveColor = Warm.colors.ink.copy(alpha = 0.1f)
                val notchColor = Warm.colors.ink.copy(alpha = 0.8f)
                val passedNotchColor = Warm.colors.onInk

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                ) {
                    val trackHeight = 6.dp.toPx()
                    val centerY = size.height / 2f
                    val trackWidth = size.width

                    // 1. Draw Inactive Track
                    drawRoundRect(
                        color = inactiveColor,
                        topLeft = Offset(0f, centerY - trackHeight / 2f),
                        size = Size(trackWidth, trackHeight),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(trackHeight / 2f)
                    )

                    // 2. Draw Active Track up to current value
                    val activeWidth = trackWidth * sliderValue
                    drawRoundRect(
                        color = activeColor,
                        topLeft = Offset(0f, centerY - trackHeight / 2f),
                        size = Size(activeWidth, trackHeight),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(trackHeight / 2f)
                    )

                    // 3. Draw notches at 2%, 50%, 98%
                    snapValues.forEach { fraction ->
                        val notchX = trackWidth * fraction
                        drawCircle(
                            color = if (sliderValue >= fraction) passedNotchColor else notchColor,
                            radius = 3.dp.toPx(),
                            center = Offset(notchX, centerY)
                        )
                    }
                }
            }
        )

        // Custom Layout to align text labels centered on 2%, 50%, 98% notches
        Layout(
            content = {
                levels.forEachIndexed { idx, level ->
                    Text(
                        text = level,
                        color = if (idx == currentIndex) Warm.colors.ink else Warm.colors.ink.copy(alpha = 0.4f),
                        fontWeight = if (idx == currentIndex) FontWeight.Bold else FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) { measurables, constraints ->
            val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
            val trackWidth = constraints.maxWidth

            layout(trackWidth, placeables.maxOfOrNull { it.height } ?: 0) {
                placeables.forEachIndexed { idx, placeable ->
                    val fraction = snapValues[idx]
                    val notchX = trackWidth * fraction
                    // Center the text horizontally on the notch
                    val x = (notchX - placeable.width / 2f)
                        .coerceIn(0f, trackWidth.toFloat() - placeable.width)
                    placeable.placeRelative(x.toInt(), 0)
                }
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        // Card displaying the selected level description
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, Warm.colors.ink.copy(alpha = 0.1f), MaterialTheme.shapes.large),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = Warm.colors.ink.copy(alpha = 0.03f))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = when (experience) {
                        "Beginner" -> Icons.Default.FitnessCenter
                        "Intermediate" -> Icons.Default.TrendingUp
                        else -> Icons.Default.EmojiEvents
                    },
                    contentDescription = null,
                    tint = Warm.colors.ink,
                    modifier = Modifier.size(36.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = when (experience) {
                        "Beginner" -> "Just starting out. Learning correct form and building a solid workout routine."
                        "Intermediate" -> "Familiar with lifts. Consistently training and looking to scale up intensity."
                        else -> "Highly experienced. Maximizing strength score and optimizing recovery targets."
                    },
                    color = Warm.colors.ink.copy(alpha = 0.8f),
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 20.sp
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingStep1(
    nickname: String,
    onNicknameChange: (String) -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "Welcome!",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, color = Warm.colors.onInk),
            textAlign = TextAlign.Center
        )
        Text(
            text = "Let's personalize your experience. What should we call you?",
            style = MaterialTheme.typography.bodyMedium.copy(color = Warm.colors.ink.copy(alpha = 0.7f)),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 12.dp)
        )

        OutlinedTextField(
            value = nickname,
            onValueChange = onNicknameChange,
            placeholder = { Text("Enter your nickname...", color = Warm.colors.ink.copy(alpha = 0.4f)) },
            singleLine = true,
            textStyle = TextStyle(color = Warm.colors.onInk, fontWeight = FontWeight.Bold, fontSize = 16.sp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Warm.colors.ink,
                unfocusedBorderColor = Warm.colors.ink.copy(alpha = 0.2f),
                cursorColor = Warm.colors.ink
            ),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingGenderStep(
    gender: String,
    onGenderSelect: (String) -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "What's your gender?",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, color = Warm.colors.onInk),
            textAlign = TextAlign.Center
        )
        Text(
            text = "This helps us tune baseline strength and stamina estimates.",
            style = MaterialTheme.typography.bodyMedium.copy(color = Warm.colors.ink.copy(alpha = 0.7f)),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 12.dp)
        )

        Spacer(modifier = Modifier.height(8.dp))

        val isKeyboardOpen = androidx.compose.foundation.layout.WindowInsets.isImeVisible
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            listOf("Male", "Female", "Other").forEach { option ->
                val isSelected = gender == option
                val border = BorderStroke(
                    1.5.dp,
                    if (isSelected) Warm.colors.ink else Warm.colors.ink.copy(alpha = 0.1f)
                )
                val bg = if (isSelected) Warm.colors.ink.copy(alpha = 0.15f) else Warm.colors.ink.copy(alpha = 0.02f)

                Card(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onGenderSelect(option) },
                    shape = MaterialTheme.shapes.large,
                    border = border,
                    colors = CardDefaults.cardColors(containerColor = bg)
                ) {
                    if (isKeyboardOpen) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = option.uppercase(),
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Warm.colors.onInk else Warm.colors.ink.copy(alpha = 0.6f),
                                fontSize = 13.sp
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = when (option) {
                                    "Male" -> Icons.Default.Male
                                    "Female" -> Icons.Default.Female
                                    else -> Icons.Default.Transgender
                                },
                                contentDescription = null,
                                tint = if (isSelected) Warm.colors.ink else Warm.colors.ink.copy(alpha = 0.6f),
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = option.uppercase(),
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Warm.colors.onInk else Warm.colors.ink.copy(alpha = 0.6f),
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun OnboardingStep2(
    age: Int,
    onAgeChange: (Int) -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "How old are you?",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, color = Warm.colors.onInk)
        )
        Text(
            text = "Age affects baseline cardiorespiratory and muscular recovery capabilities.",
            style = MaterialTheme.typography.bodyMedium.copy(color = Warm.colors.ink.copy(alpha = 0.7f)),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 12.dp)
        )

        Spacer(modifier = Modifier.height(16.dp))

        val soundPlayer = LocalSoundPlayer.current
        val decrementInteractionSource = remember { MutableInteractionSource() }
        val incrementInteractionSource = remember { MutableInteractionSource() }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            IconButton(
                onClick = {
                    if (age > 10) {
                        soundPlayer.play(AppSound.BUTTON_TAP)
                        onAgeChange(age - 1)
                    }
                },
                interactionSource = decrementInteractionSource,
                modifier = Modifier
                    .size(48.dp)
                    .pressScale(decrementInteractionSource)
                    .clip(CircleShape)
                    .background(Warm.colors.ink.copy(alpha = 0.05f))
            ) {
                Icon(Icons.Default.Remove, contentDescription = "Decrease Age", tint = Warm.colors.onInk)
            }

            val ageScale = remember { Animatable(1f) }
            LaunchedEffect(age) {
                ageScale.snapTo(0.85f)
                ageScale.animateTo(1f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
            }
            Text(
                text = "$age",
                fontSize = 64.sp,
                fontWeight = FontWeight.Bold,
                color = Warm.colors.onInk,
                modifier = Modifier
                    .padding(horizontal = 32.dp)
                    .scale(ageScale.value)
            )

            IconButton(
                onClick = {
                    if (age < 100) {
                        soundPlayer.play(AppSound.BUTTON_TAP)
                        onAgeChange(age + 1)
                    }
                },
                interactionSource = incrementInteractionSource,
                modifier = Modifier
                    .size(48.dp)
                    .pressScale(incrementInteractionSource)
                    .clip(CircleShape)
                    .background(Warm.colors.ink.copy(alpha = 0.05f))
            ) {
                Icon(Icons.Default.Add, contentDescription = "Increase Age", tint = Warm.colors.onInk)
            }
        }

        Text(
            text = "years old",
            style = MaterialTheme.typography.bodyMedium.copy(color = Warm.colors.ink.copy(alpha = 0.5f), fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingStep3(
    height: Double,
    onHeightChange: (Double) -> Unit,
    weight: Double,
    onWeightChange: (Double) -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "Physical Metrics",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, color = Warm.colors.onInk)
        )
        Text(
            text = "Height and weight help us approximate muscle mass and absolute lift ratios.",
            style = MaterialTheme.typography.bodyMedium.copy(color = Warm.colors.ink.copy(alpha = 0.7f)),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 12.dp)
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Height selector
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Height", color = Warm.colors.ink.copy(alpha = 0.6f), fontWeight = FontWeight.Bold)
                Text("${height.toInt()} cm", color = Warm.colors.onInk, fontWeight = FontWeight.Bold)
            }
            val heightInteractionSource = remember { MutableInteractionSource() }
            val heightDragging by heightInteractionSource.collectIsDraggedAsState()
            val heightThumbScale by animateFloatAsState(if (heightDragging) 1.3f else 1f, label = "heightThumbScale")
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                MetricStepButton("−") { onHeightChange((height - 1.0).coerceAtLeast(100.0)) }
                Slider(
                    value = height.toFloat(),
                    onValueChange = { onHeightChange(it.toDouble()) },
                    valueRange = 100f..230f,
                    interactionSource = heightInteractionSource,
                    thumb = {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .scale(heightThumbScale)
                                .clip(CircleShape)
                                .background(Warm.colors.ink)
                        )
                    },
                    colors = SliderDefaults.colors(
                        activeTrackColor = Warm.colors.ink,
                        inactiveTrackColor = Warm.colors.ink.copy(alpha = 0.1f),
                        thumbColor = Warm.colors.ink
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp)
                )
                MetricStepButton("+") { onHeightChange((height + 1.0).coerceAtMost(230.0)) }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Weight selector
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Weight", color = Warm.colors.ink.copy(alpha = 0.6f), fontWeight = FontWeight.Bold)
                Text("${String.format("%.1f", weight)} kg", color = Warm.colors.onInk, fontWeight = FontWeight.Bold)
            }
            val weightInteractionSource = remember { MutableInteractionSource() }
            val weightDragging by weightInteractionSource.collectIsDraggedAsState()
            val weightThumbScale by animateFloatAsState(if (weightDragging) 1.3f else 1f, label = "weightThumbScale")
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                MetricStepButton("−") { onWeightChange((weight - 0.1).coerceAtLeast(30.0)) }
                Slider(
                    value = weight.toFloat(),
                    onValueChange = { onWeightChange(it.toDouble()) },
                    valueRange = 30f..180f,
                    interactionSource = weightInteractionSource,
                    thumb = {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .scale(weightThumbScale)
                                .clip(CircleShape)
                                .background(Warm.colors.ink)
                        )
                    },
                    colors = SliderDefaults.colors(
                        activeTrackColor = Warm.colors.ink,
                        inactiveTrackColor = Warm.colors.ink.copy(alpha = 0.1f),
                        thumbColor = Warm.colors.ink
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp)
                )
                MetricStepButton("+") { onWeightChange((weight + 0.1).coerceAtMost(180.0)) }
            }
        }
    }
}

@Composable
private fun MetricStepButton(label: String, onClick: () -> Unit) {
    val scope = rememberCoroutineScope()
    val pressed = remember { mutableStateOf(false) }
    val currentOnClick by rememberUpdatedState(onClick)
    val offsetY by animateDpAsState(if (pressed.value) 1.dp else 0.dp, label = "btn3dOffset")
    val shadowAlpha by animateFloatAsState(if (pressed.value) 0.1f else 0.35f, label = "btn3dShadow")
    Box(contentAlignment = Alignment.Center) {
        // shadow layer
        Box(
            modifier = Modifier
                .size(28.dp)
                .offset(y = if (pressed.value) 1.dp else 3.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = shadowAlpha))
        )
        // face layer
        Box(
            modifier = Modifier
                .size(28.dp)
                .offset(y = offsetY)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Warm.colors.ink.copy(alpha = 0.32f),
                            Warm.colors.ink.copy(alpha = 0.08f)
                        )
                    )
                )
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        pressed.value = true
                        currentOnClick()
                        val job = scope.launch {
                            delay(350L)
                            while (isActive) {
                                currentOnClick()
                                delay(80L)
                            }
                        }
                        try {
                            do {
                                val event = awaitPointerEvent()
                            } while (event.changes.any { it.pressed })
                        } finally {
                            job.cancel()
                            pressed.value = false
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Text(label, color = Warm.colors.onInk, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingStep5(
    nickname: String,
    gender: String,
    age: Int,
    height: Double,
    weight: Double,
    gymExperience: String,
    onComplete: () -> Unit
) {
    val strengthScore = remember(age, height, weight, gender, gymExperience) {
        WorkoutViewModel.calculateInitialStrengthScore(age, height, weight, gender, gymExperience)
    }
    val staminaScore = remember(age, height, weight, gender, gymExperience) {
        WorkoutViewModel.calculateInitialStaminaScore(age, height, weight, gender, gymExperience)
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "Your Fitness Profile",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, color = Warm.colors.onInk),
            textAlign = TextAlign.Center
        )
        Text(
            text = "Your personalized profile and starting scores are ready!",
            style = MaterialTheme.typography.bodyMedium.copy(color = Warm.colors.ink.copy(alpha = 0.7f)),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 8.dp)
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Hero Glass Profile Header Card (identical to ProfileScreen)
        ProfileScoresCard(
            nickname = nickname.ifBlank { "Athlete" },
            strengthScore = strengthScore,
            staminaScore = staminaScore,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(10.dp))

        // User Parameters Glass Summary Grid
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = Warm.colors.ink.copy(alpha = 0.05f)),
            border = BorderStroke(1.dp, Warm.colors.ink.copy(alpha = 0.12f))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Profile Parameters",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = Warm.colors.ink.copy(alpha = 0.7f)
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ParamChip(icon = Icons.Default.Person, label = "Gender", value = gender.ifBlank { "Male" })
                    ParamChip(icon = Icons.Default.Cake, label = "Age", value = "$age yrs")
                    ParamChip(icon = Icons.Default.Height, label = "Height", value = "${height.toInt()} cm")
                    ParamChip(icon = Icons.Default.MonitorWeight, label = "Weight", value = "${String.format("%.1f", weight)} kg")
                    ParamChip(icon = Icons.Default.FitnessCenter, label = "Level", value = gymExperience)
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = onComplete,
            colors = ButtonDefaults.buttonColors(containerColor = Warm.colors.ink),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Text("Continue to App", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Warm.colors.onInk)
        }
    }
}

@Composable
private fun ParamChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = Warm.colors.ink.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, Warm.colors.ink.copy(alpha = 0.15f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Warm.colors.ink,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "$label: ",
                fontSize = 12.sp,
                color = Warm.colors.ink.copy(alpha = 0.6f)
            )
            Text(
                text = value,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = Warm.colors.onInk
            )
        }
    }
}
