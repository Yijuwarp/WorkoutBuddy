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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.workoutbuddy.data.Equipment
import com.example.workoutbuddy.theme.Warm
import com.example.workoutbuddy.ui.components.*
import com.example.workoutbuddy.viewmodel.WorkoutViewModel
import kotlinx.coroutines.launch

private const val STEP_COUNT = 7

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
    var plan by rememberSaveable(stateSaver = PlanSetupSaver) { mutableStateOf(DefaultPlanSetup) }

    // Keep height/weight defaults matched to gender until the user adjusts either, so switching
    // gender doesn't silently keep stale defaults.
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
        2 -> "About you"
        3 -> "Your training"
        4 -> "What equipment do you have?"
        5 -> "Your goal"
        6 -> "App permissions"
        else -> "We suggest"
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
                if (step > 1) {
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
                        text = "Start this plan",
                        onClick = {
                            viewModel.saveUserProfile(nickname.ifBlank { "Buddy" }, age, height, weight, gender, gymExperience, equipmentOwned, workoutLength, plan)
                        },
                        modifier = Modifier.weight(1.25f)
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
                            2 -> AboutYouStep(
                                gender = gender,
                                onGenderSelect = { gender = it },
                                age = age,
                                onAgeChange = { age = it },
                                height = height,
                                onHeightChange = { height = it; heightWeightTouched = true },
                                weight = weight,
                                onWeightChange = { weight = it; heightWeightTouched = true }
                            )
                            3 -> TrainingStep(
                                experience = gymExperience,
                                onExperienceChange = { gymExperience = it },
                                selectedMinutes = workoutLength,
                                onMinutesSelect = { workoutLength = it }
                            )
                            4 -> EquipmentStep(
                                selected = equipmentOwned,
                                onToggle = { equipment, owned ->
                                    equipmentOwned = if (owned) equipmentOwned + equipment else equipmentOwned - equipment
                                },
                                onSelectAll = { equipmentOwned = Equipment.entries.toSet() },
                                onDeselectAll = { equipmentOwned = emptySet() }
                            )
                            5 -> {
                                GoalStep(plan.goal) { plan = plan.copy(goal = it) }
                                SectionHeading("Days a week")
                                DaysStep(plan.daysPerWeek) { plan = plan.copy(daysPerWeek = it) }
                            }
                            6 -> PermissionsStep(viewModel)
                            STEP_COUNT -> {
                                Text(plan.goal.title, style = MaterialTheme.typography.titleLarge)
                                SuggestionStep(plan) { plan = it }
                            }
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
private fun SectionHeading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = Warm.colors.ink,
        modifier = Modifier.padding(top = 4.dp).semantics { heading() }
    )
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
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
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
private fun AboutYouStep(
    gender: String,
    onGenderSelect: (String) -> Unit,
    age: Int,
    onAgeChange: (Int) -> Unit,
    height: Double,
    onHeightChange: (Double) -> Unit,
    weight: Double,
    onWeightChange: (Double) -> Unit
) {
    val genders = listOf("Male", "Female", "Other")

    HelperText("Sets your starting weights.")
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Gender", style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted)
        SegmentedPills(
            options = genders,
            selectedIndex = genders.indexOf(gender),
            onSelect = { onGenderSelect(genders[it]) }
        )
    }
    NumberCard(
        label = "Age",
        value = "$age",
        unit = "years",
        onDecrease = { onAgeChange((age - 1).coerceAtLeast(10)) },
        onIncrease = { onAgeChange((age + 1).coerceAtMost(100)) }
    )
    NumberCard(
        label = "Height",
        value = "${height.toInt()}",
        unit = "cm",
        onDecrease = { onHeightChange((height - 1).coerceAtLeast(100.0)) },
        onIncrease = { onHeightChange((height + 1).coerceAtMost(230.0)) }
    )
    NumberCard(
        label = "Weight",
        value = if (weight % 1.0 == 0.0) "${weight.toInt()}" else String.format("%.1f", weight),
        unit = "kg",
        onDecrease = { onWeightChange((weight - 0.5).coerceAtLeast(30.0)) },
        onIncrease = { onWeightChange((weight + 0.5).coerceAtMost(180.0)) }
    )
}

/** A compact card for one number, with buttons to step it. */
@Composable
private fun NumberCard(
    label: String,
    value: String,
    unit: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit
) {
    WarmCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Text(label, style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted)
                // No line limit, so that large fonts wrap the unit instead of clipping it.
                Text("$value $unit", style = MaterialTheme.typography.headlineMedium, color = Warm.colors.ink)
            }
            RoundButton("−", "Decrease $label", repeatOnHold = true, onDecrease, size = 52.dp)
            RoundButton("+", "Increase $label", repeatOnHold = true, onIncrease, size = 52.dp)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrainingStep(
    experience: String,
    onExperienceChange: (String) -> Unit,
    selectedMinutes: Int,
    onMinutesSelect: (Int) -> Unit
) {
    val levels = listOf("Beginner", "Intermediate", "Expert")

    SectionHeading("Gym experience")
    SegmentedPills(
        options = levels,
        selectedIndex = levels.indexOf(experience),
        onSelect = { onExperienceChange(levels[it]) }
    )
    HelperText(
        when (experience) {
            "Beginner" -> "Just starting out. Learning correct form and building a solid workout routine."
            "Intermediate" -> "Familiar with lifts. Training consistently and looking to scale up intensity."
            else -> "Highly experienced. Maximising strength score and optimising recovery targets."
        }
    )
    SectionHeading("Workout length")
    FlowRow(
        modifier = Modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        WORKOUT_LENGTH_OPTIONS.forEach { (minutes, label) ->
            ChoiceChip(text = label, selected = selectedMinutes == minutes, onClick = { onMinutesSelect(minutes) })
        }
    }
    HelperText("You can change this any time in your profile.")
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
private fun PermissionsStep(viewModel: WorkoutViewModel) {
    val context = LocalContext.current

    val lifecycleOwner = LocalLifecycleOwner.current

    var isNotificationGranted by remember { mutableStateOf(checkNotificationPermission(context)) }
    var isBatteryUnrestricted by remember { mutableStateOf(checkBatteryOptimization(context)) }
    var isExactAlarmGranted by remember { mutableStateOf(checkExactAlarmPermission(context)) }

    val steps by viewModel.steps.state.collectAsState()
    val setUpSteps = rememberStepsSetup(viewModel)

    // Chain step: 0 = idle, 1 = processing notification, 2 = processing battery, 3 = processing alarm, 4 = done.
    // Steps come last and ask their own questions.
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
            chainStep in 1..3 -> {
                chainStep = 4
                if (steps.isGranted == false) setUpSteps()
            }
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
        // Coming back from the question resumes this screen, which moves the chain on.
        isNotificationGranted = granted
    }

    val allGranted = isNotificationGranted && isBatteryUnrestricted && isExactAlarmGranted && steps.isGranted != false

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
        onAlarmClick = requestAlarm,
        isStepsGranted = steps.isGranted,
        onStepsClick = setUpSteps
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
