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
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.workoutbuddy.audio.AppSound
import com.example.workoutbuddy.data.Equipment
import com.example.workoutbuddy.theme.Warm
import com.example.workoutbuddy.ui.components.*
import com.example.workoutbuddy.ui.util.LocalSoundPlayer
import com.example.workoutbuddy.viewmodel.WorkoutViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val STEP_COUNT = 9

// Workout length choices shared by onboarding and Profile settings.
val WORKOUT_LENGTH_OPTIONS = listOf(
    15 to "15 min",
    30 to "30 min",
    45 to "45 min",
    60 to "1 hour",
    90 to "1.5 hours"
)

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
    var equipmentOwned by rememberSaveable { mutableStateOf(Equipment.entries.toSet()) }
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

    BackHandler(enabled = step > 1) { step-- }

    val title = when (step) {
        1 -> "Welcome!"
        2 -> "What's your gender?"
        3 -> "How old are you?"
        4 -> "Your body"
        5 -> "Your gym experience?"
        6 -> "How long should workouts be?"
        7 -> "What equipment do you have?"
        8 -> "App permissions"
        else -> "Your fitness profile"
    }
    val nextEnabled = when (step) {
        1 -> nickname.isNotBlank()
        2 -> gender.isNotEmpty()
        else -> true
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Warm.colors.page)
            .navigationBarsPadding()
            .imePadding()
    ) {
        // The buttons stay at the bottom of the screen, except on short ones (a phone on its side),
        // where they scroll with the content.
        val buttonsPinned = maxHeight >= 480.dp
        val minContentHeight = if (buttonsPinned) 0.dp else maxHeight
        val buttons = @Composable {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (step in 2 until STEP_COUNT) {
                    SecondaryButton(text = "Back", onClick = { step-- }, modifier = Modifier.weight(1f))
                }
                if (step < STEP_COUNT) {
                    PrimaryButton(
                        text = "Next",
                        onClick = { if (nextEnabled) step++ },
                        enabled = nextEnabled,
                        modifier = Modifier.weight(1.25f)
                    )
                } else {
                    PrimaryButton(
                        text = "Continue to app",
                        onClick = {
                            viewModel.saveUserProfile(nickname.ifBlank { "Buddy" }, age, height, weight, gender, gymExperience, equipmentOwned, workoutLength)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        // Each step starts at the top.
        val scrollState = key(step) { rememberScrollState() }
        Column(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(scrollState)
                    .heightIn(min = minContentHeight)
            ) {
                HillsHeader {
                    Text("Step $step of $STEP_COUNT", style = MaterialTheme.typography.labelMedium)
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.semantics { heading() }
                    )
                }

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
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        when (currentStep) {
                            1 -> NicknameStep(nickname = nickname, onNicknameChange = { nickname = it })
                            2 -> GenderStep(gender = gender, onGenderSelect = { gender = it })
                            3 -> AgeStep(age = age, onAgeChange = { age = it })
                            4 -> BodyStep(
                                height = height,
                                onHeightChange = { height = it; heightWeightTouched = true },
                                weight = weight,
                                onWeightChange = { weight = it; heightWeightTouched = true }
                            )
                            5 -> GymExperienceStep(experience = gymExperience, onExperienceChange = { gymExperience = it })
                            6 -> WorkoutLengthStep(selectedMinutes = workoutLength, onSelect = { workoutLength = it })
                            7 -> EquipmentStep(
                                selected = equipmentOwned,
                                onToggle = { equipment, owned ->
                                    equipmentOwned = if (owned) equipmentOwned + equipment else equipmentOwned - equipment
                                },
                                onSelectAll = { equipmentOwned = Equipment.entries.toSet() },
                                onDeselectAll = { equipmentOwned = emptySet() }
                            )
                            8 -> PermissionsStep()
                            STEP_COUNT -> ReadyStep(
                                gender = gender,
                                age = age,
                                height = height,
                                weight = weight,
                                gymExperience = gymExperience
                            )
                        }
                    }
                }

                if (!buttonsPinned) {
                    Spacer(modifier = Modifier.weight(1f))
                    buttons()
                }
            }
            if (buttonsPinned) buttons()
        }
    }
}

@Composable
private fun HelperText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = Warm.colors.muted)
}

@Composable
private fun NicknameStep(
    nickname: String,
    onNicknameChange: (String) -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    HelperText("Let's personalise your experience. What should we call you?")
    OutlinedTextField(
        value = nickname,
        onValueChange = onNicknameChange,
        placeholder = { Text("Enter your nickname...") },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge,
        colors = warmTextFieldColors(),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
    )
}

@Composable
private fun GenderStep(
    gender: String,
    onGenderSelect: (String) -> Unit
) {
    HelperText("This helps us tune your starting strength and stamina.")
    Column(modifier = Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Male", "Female", "Other").forEach { option ->
            OptionRow(text = option, selected = gender == option, onClick = { onGenderSelect(option) })
        }
    }
}

@Composable
private fun AgeStep(
    age: Int,
    onAgeChange: (Int) -> Unit
) {
    val soundPlayer = LocalSoundPlayer.current
    HelperText("Age affects fitness and recovery estimates.")
    NumberStepper(
        value = "$age",
        unit = "years old",
        decreaseDescription = "Decrease Age",
        increaseDescription = "Increase Age",
        onDecrease = {
            if (age > 10) {
                soundPlayer.play(AppSound.BUTTON_TAP)
                onAgeChange(age - 1)
            }
        },
        onIncrease = {
            if (age < 100) {
                soundPlayer.play(AppSound.BUTTON_TAP)
                onAgeChange(age + 1)
            }
        }
    )
}

@Composable
private fun BodyStep(
    height: Double,
    onHeightChange: (Double) -> Unit,
    weight: Double,
    onWeightChange: (Double) -> Unit
) {
    HelperText("These help us estimate your starting weights.")
    MetricPicker(
        label = "Height",
        value = "${height.toInt()}",
        unit = "cm",
        number = height,
        range = 100.0..230.0,
        step = 1.0,
        onChange = onHeightChange
    )
    MetricPicker(
        label = "Weight",
        value = String.format("%.1f", weight),
        unit = "kg",
        number = weight,
        range = 30.0..180.0,
        step = 0.1,
        onChange = onWeightChange
    )
}

/** A number that can be stepped with the buttons (hold to repeat) or dragged on the slider. */
@Composable
private fun MetricPicker(
    label: String,
    value: String,
    unit: String,
    number: Double,
    range: ClosedFloatingPointRange<Double>,
    step: Double,
    onChange: (Double) -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = Warm.colors.ink)
        NumberStepper(
            value = value,
            unit = unit,
            decreaseDescription = "Decrease $label",
            increaseDescription = "Increase $label",
            onDecrease = { onChange((number - step).coerceAtLeast(range.start)) },
            onIncrease = { onChange((number + step).coerceAtMost(range.endInclusive)) },
            repeatOnHold = true
        )
        WarmSlider(
            value = number.toFloat(),
            onValueChange = { onChange(it.toDouble()) },
            valueRange = range.start.toFloat()..range.endInclusive.toFloat(),
            modifier = Modifier.semantics { contentDescription = label }
        )
    }
}

@Composable
private fun NumberStepper(
    value: String,
    unit: String,
    decreaseDescription: String,
    increaseDescription: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    repeatOnHold: Boolean = false
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RoundButton("−", decreaseDescription, repeatOnHold, onDecrease)
        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.displayMedium, color = Warm.colors.ink, maxLines = 1)
            Text(unit, style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted, textAlign = TextAlign.Center)
        }
        RoundButton("+", increaseDescription, repeatOnHold, onIncrease)
    }
}

@Composable
private fun RoundButton(
    symbol: String,
    description: String,
    repeatOnHold: Boolean,
    onClick: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var pressed by remember { mutableStateOf(false) }
    val currentOnClick by rememberUpdatedState(onClick)
    val press = Modifier.pointerInput(repeatOnHold) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            pressed = true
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
                pressed = false
            }
        }
    }
    Box(
        modifier = Modifier
            .size(60.dp)
            .cardShadow(Warm.colors, CircleShape)
            .clip(CircleShape)
            .background(if (pressed) Warm.colors.tint else Warm.colors.surface)
            .then(if (repeatOnHold) press else Modifier.clickable(onClick = onClick))
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick { currentOnClick(); true }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(symbol, style = MaterialTheme.typography.headlineSmall, color = Warm.colors.ink)
    }
}

@Composable
private fun GymExperienceStep(
    experience: String,
    onExperienceChange: (String) -> Unit
) {
    val levels = listOf("Beginner", "Intermediate", "Expert")
    SnapNotchSlider(
        labels = levels,
        selectedIndex = levels.indexOf(experience).coerceAtLeast(0),
        onIndexChange = { onExperienceChange(levels[it]) },
        modifier = Modifier.padding(top = 8.dp)
    )
    WarmCard {
        Text(
            text = when (experience) {
                "Beginner" -> "Just starting out. Learning correct form and building a solid workout routine."
                "Intermediate" -> "Familiar with lifts. Training consistently and looking to scale up intensity."
                else -> "Highly experienced. Maximising strength score and optimising recovery targets."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = Warm.colors.ink
        )
    }
}

@Composable
private fun WorkoutLengthStep(
    selectedMinutes: Int,
    onSelect: (Int) -> Unit
) {
    HelperText("We'll size your workouts to fit. You can change this any time in your profile.")
    Column(modifier = Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        WORKOUT_LENGTH_OPTIONS.forEach { (minutes, label) ->
            OptionRow(
                text = label,
                selected = selectedMinutes == minutes,
                onClick = { onSelect(minutes) },
                note = if (minutes == 45) "Recommended" else null
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EquipmentStep(
    selected: Set<Equipment>,
    onToggle: (Equipment, Boolean) -> Unit,
    onSelectAll: () -> Unit,
    onDeselectAll: () -> Unit
) {
    HelperText("We'll only suggest exercises you can do. Everything is on by default.")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ChoiceChip(text = "Select all", selected = false, onClick = onSelectAll)
        ChoiceChip(text = "Deselect all", selected = false, onClick = onDeselectAll)
    }
    EquipmentPickerColumn(selected = selected, onToggle = onToggle)
}

@Composable
private fun PermissionsStep() {
    val context = LocalContext.current

    val lifecycleOwner = LocalLifecycleOwner.current

    var isNotificationGranted by remember { mutableStateOf(checkNotificationPermission(context)) }
    var isBatteryUnrestricted by remember { mutableStateOf(checkBatteryOptimization(context)) }
    var isExactAlarmGranted by remember { mutableStateOf(checkExactAlarmPermission(context)) }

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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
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
        // Move on to the next permission that is still missing. Battery follows notifications,
        // and alarms follow battery.
        when {
            chainStep == 1 && !checkBatteryOptimization(context) -> {
                chainStep = 2
                requestBattery()
            }
            chainStep in 1..2 && !checkExactAlarmPermission(context) -> {
                chainStep = 3
                requestAlarm()
            }
            chainStep in 1..3 -> chainStep = 4
        }
    }

    // Refresh permission statuses live on RESUME and advance chain step
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isNotificationGranted = checkNotificationPermission(context)
                isBatteryUnrestricted = checkBatteryOptimization(context)
                isExactAlarmGranted = checkExactAlarmPermission(context)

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

    HelperText("These keep rest timers and reminders reliable.")
    PermissionList(
        isNotificationGranted = isNotificationGranted,
        isBatteryUnrestricted = isBatteryUnrestricted,
        isExactAlarmGranted = isExactAlarmGranted,
        onNotificationClick = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        },
        onBatteryClick = requestBattery,
        onAlarmClick = requestAlarm
    )
    if (!allGranted) {
        SecondaryButton(
            text = "Grant all permissions",
            onClick = {
                chainStep = 1
                if (!isNotificationGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    runNextChainStep()
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ReadyStep(
    gender: String,
    age: Int,
    height: Double,
    weight: Double,
    gymExperience: String
) {
    val strengthScore = remember(age, height, weight, gender, gymExperience) {
        WorkoutViewModel.calculateInitialStrengthScore(age, height, weight, gender, gymExperience)
    }
    val staminaScore = remember(age, height, weight, gender, gymExperience) {
        WorkoutViewModel.calculateInitialStaminaScore(age, height, weight, gender, gymExperience)
    }

    HelperText("Your starting scores are ready.")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ScoreCard("Strength", strengthScore, Modifier.weight(1f))
        ScoreCard("Stamina", staminaScore, Modifier.weight(1f))
    }
    Column {
        DetailRow("Gender", gender.ifBlank { "Male" })
        DetailRow("Age", "$age")
        DetailRow("Height", "${height.toInt()} cm")
        DetailRow("Weight", "${String.format("%.1f", weight)} kg")
        DetailRow("Level", gymExperience)
    }
}

@Composable
private fun ScoreCard(label: String, score: Double, modifier: Modifier = Modifier) {
    WarmCard(modifier = modifier) {
        Text("${score.toInt()}", style = MaterialTheme.typography.displaySmall, color = Warm.colors.ink)
        Text(label, style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted)
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 2.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = Warm.colors.ink)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = Warm.colors.muted)
    }
    HorizontalDivider(color = Warm.colors.line)
}
