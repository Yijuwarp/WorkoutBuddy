package com.example.workoutbuddy.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.workoutbuddy.data.Appearance
import com.example.workoutbuddy.data.Equipment
import com.example.workoutbuddy.data.formatNumber
import com.example.workoutbuddy.steps.HealthConnectStatus
import com.example.workoutbuddy.steps.StepsStatus
import com.example.workoutbuddy.theme.*
import com.example.workoutbuddy.ui.components.ChoiceChip
import com.example.workoutbuddy.ui.components.DialogPanel
import com.example.workoutbuddy.ui.components.DifficultySlider
import com.example.workoutbuddy.ui.components.MenuRow
import com.example.workoutbuddy.ui.components.MenuSheet
import com.example.workoutbuddy.ui.components.PrimaryButton
import com.example.workoutbuddy.ui.components.RankBadge
import com.example.workoutbuddy.ui.components.ScreenTitle
import com.example.workoutbuddy.ui.components.SegmentedPills
import com.example.workoutbuddy.ui.components.WarmCard
import com.example.workoutbuddy.ui.components.WarmProgressBar
import com.example.workoutbuddy.ui.components.warmTextFieldColors
import com.example.workoutbuddy.viewmodel.WorkoutProgressionHelper
import com.example.workoutbuddy.viewmodel.WorkoutViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    viewModel: WorkoutViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val profileState by viewModel.userProfile.collectAsState()
    val appearance by viewModel.settings.appearance.collectAsState()

    // Form inputs state
    var nickname by rememberSaveable { mutableStateOf("") }
    var gender by rememberSaveable { mutableStateOf("Male") }
    var ageText by rememberSaveable { mutableStateOf("") }
    var heightText by rememberSaveable { mutableStateOf("") }
    var weightText by rememberSaveable { mutableStateOf("") }
    var showEquipmentScreen by rememberSaveable { mutableStateOf(false) }
    var showDifficultyDialog by rememberSaveable { mutableStateOf(false) }
    var showWorkoutLengthDialog by rememberSaveable { mutableStateOf(false) }
    var showManageExercises by rememberSaveable { mutableStateOf(false) }
    var showPermissionsScreen by rememberSaveable { mutableStateOf(false) }
    var showPersonalDetails by rememberSaveable { mutableStateOf(false) }
    var showSteps by rememberSaveable { mutableStateOf(false) }
    val steps by viewModel.steps.state.collectAsState()
    val setUpSteps = rememberStepsSetup(viewModel)

    // Which profile version the inputs were last filled from. Saved with the inputs, so that
    // rotating the screen doesn't overwrite edits the user hasn't saved yet.
    var syncedProfileHash by rememberSaveable { mutableStateOf<Int?>(null) }

    // Sync input states once profile is loaded
    LaunchedEffect(profileState) {
        profileState?.let { p ->
            if (syncedProfileHash == p.hashCode()) return@let
            syncedProfileHash = p.hashCode()
            nickname = p.nickname
            gender = p.gender
            ageText = p.age.toString()
            heightText = formatNumber(p.height)
            weightText = formatNumber(p.weight)
        }
    }

    if (showPermissionsScreen) {
        PermissionsScreen(
            viewModel = viewModel,
            onBack = { showPermissionsScreen = false },
            modifier = modifier
        )
        return
    }

    if (showManageExercises) {
        ManageExercisesScreen(
            viewModel = viewModel,
            onBack = { showManageExercises = false },
            modifier = modifier
        )
        return
    }

    if (showEquipmentScreen) {
        EquipmentScreen(
            viewModel = viewModel,
            onBack = { showEquipmentScreen = false },
            modifier = modifier
        )
        return
    }

    if (showPersonalDetails) {
        BackHandler { showPersonalDetails = false }
        Column(modifier = modifier.fillMaxSize().background(Warm.colors.page)) {
            ScreenTitle("Personal details", onBack = { showPersonalDetails = false })
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                FormField("Nickname", nickname, { nickname = it })

                Column {
                    FieldLabel("Gender")
                    val genders = listOf("Male", "Female", "Other")
                    SegmentedPills(
                        options = genders,
                        selectedIndex = genders.indexOf(gender),
                        onSelect = { gender = genders[it] }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    FormField("Age", ageText, { ageText = it }, Modifier.weight(1f), KeyboardType.Number)
                    FormField("Height (cm)", heightText, { heightText = it }, Modifier.weight(1f), KeyboardType.Decimal)
                    FormField("Weight (kg)", weightText, { weightText = it }, Modifier.weight(1f), KeyboardType.Decimal)
                }

                PrimaryButton(
                    text = "Save changes",
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    onClick = {
                        val ageVal = ageText.toIntOrNull()
                        val heightVal = heightText.replace(",", ".").toDoubleOrNull()
                        val weightVal = weightText.replace(",", ".").toDoubleOrNull()

                        if (nickname.isBlank()) {
                            Toast.makeText(context, "Nickname cannot be empty", Toast.LENGTH_SHORT).show()
                        } else if (ageVal == null || ageVal <= 0 || ageVal > 120) {
                            Toast.makeText(context, "Please enter a valid age", Toast.LENGTH_SHORT).show()
                        } else if (heightVal == null || heightVal <= 0.0 || heightVal > 300.0) {
                            Toast.makeText(context, "Please enter a valid height", Toast.LENGTH_SHORT).show()
                        } else if (weightVal == null || weightVal <= 0.0 || weightVal > 500.0) {
                            Toast.makeText(context, "Please enter a valid weight", Toast.LENGTH_SHORT).show()
                        } else {
                            viewModel.updateUserProfile(nickname, ageVal, heightVal, weightVal, gender)
                            Toast.makeText(context, "Profile updated successfully!", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Warm.colors.page)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 16.dp)
    ) {
        profileState?.let { p ->
            val rank = WorkoutViewModel.deriveRankTier(p.strengthScore, p.staminaScore)

            ScreenTitle(p.nickname) {
                Text(
                    rank,
                    modifier = Modifier.padding(horizontal = 8.dp),
                    style = MaterialTheme.typography.titleSmall,
                    color = Warm.colors.ink
                )
                RankBadge(rank, size = 48.dp)
            }

            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScoreCard("Strength", p.strengthScore, rank, Warm.colors.type(WorkoutType.PUSH).mark, Modifier.weight(1f))
                    ScoreCard("Stamina", p.staminaScore, rank, Warm.colors.type(WorkoutType.PULL).mark, Modifier.weight(1f))
                }

                Text(
                    "Appearance",
                    modifier = Modifier.padding(top = 20.dp, bottom = 8.dp),
                    style = MaterialTheme.typography.titleSmall,
                    color = Warm.colors.ink
                )
                SegmentedPills(
                    options = Appearance.entries.map { it.label },
                    selectedIndex = appearance.ordinal,
                    onSelect = { viewModel.settings.setAppearance(Appearance.entries[it]) }
                )

                Spacer(modifier = Modifier.height(8.dp))

                SettingRow("Personal details", onClick = { showPersonalDetails = true })
                SettingRow(
                    "Rest timers",
                    value = if (p.restTimerEnabled) "On" else "Off",
                    modifier = Modifier.toggleable(
                        value = p.restTimerEnabled,
                        role = Role.Switch,
                        onValueChange = { viewModel.setRestTimerEnabled(it) }
                    )
                )
                steps?.takeIf { it.status != StepsStatus.UNSUPPORTED }?.let {
                    val isOn = it.status == StepsStatus.ON || it.status == StepsStatus.PAUSED
                    SettingRow(
                        "Count steps",
                        value = when (it.status) {
                            StepsStatus.ON -> "On"
                            StepsStatus.PAUSED -> "Paused"
                            else -> "Off"
                        },
                        onClick = { if (isOn) showSteps = true else setUpSteps() }
                    )
                }
                SettingRow(
                    "Equipment",
                    value = "${Equipment.parseCsv(p.equipmentOwned).size} of ${Equipment.entries.size}",
                    onClick = { showEquipmentScreen = true }
                )
                SettingRow(
                    "Difficulty",
                    value = p.difficultyCeiling?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "Easy",
                    onClick = { showDifficultyDialog = true }
                )
                SettingRow(
                    "Workout length",
                    value = WORKOUT_LENGTH_OPTIONS.firstOrNull { it.first == p.workoutLengthMinutes }?.second ?: "45 min",
                    onClick = { showWorkoutLengthDialog = true }
                )
                SettingRow("Manage exercises", onClick = { showManageExercises = true })
                SettingRow("App permissions", onClick = { showPermissionsScreen = true })
            }
        } ?: Box(
            modifier = Modifier.fillMaxWidth().height(200.dp),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = Warm.colors.ink)
        }
    }

    if (showSteps) {
        MenuSheet("Count steps", onDismiss = { showSteps = false }) {
            if (steps?.status == StepsStatus.PAUSED) MenuRow("Allow steps again", { showSteps = false; setUpSteps() })
            if (steps?.isLiveMissing == true) MenuRow("Update steps as you walk", { showSteps = false; setUpSteps() })
            when (steps?.healthConnect) {
                HealthConnectStatus.NOT_INSTALLED -> MenuRow("Get Health Connect to include a watch", { openHealthConnectStore(context) })
                HealthConnectStatus.OUTDATED -> MenuRow("Update Health Connect", { openHealthConnectStore(context) })
                else -> {}
            }
            MenuRow("Turn off and keep past steps", { viewModel.turnStepsOff(); showSteps = false })
            MenuRow("Turn off and delete past steps", { viewModel.turnStepsOff(deleteDays = true); showSteps = false }, color = Warm.colors.bad)
        }
    }

    if (showWorkoutLengthDialog) {
        MenuSheet("Workout length", onDismiss = { showWorkoutLengthDialog = false }) {
            Text(
                "Your next workouts are sized to fit.",
                modifier = Modifier.padding(bottom = 12.dp),
                style = MaterialTheme.typography.bodySmall,
                color = Warm.colors.muted
            )
            FlowRow(
                modifier = Modifier.padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WORKOUT_LENGTH_OPTIONS.forEach { (minutes, label) ->
                    ChoiceChip(
                        text = label,
                        selected = profileState?.workoutLengthMinutes == minutes,
                        onClick = {
                            viewModel.setWorkoutLength(minutes)
                            showWorkoutLengthDialog = false
                        }
                    )
                }
            }
        }
    }

    if (showDifficultyDialog) {
        val currentCeiling = remember(profileState) {
            com.example.workoutbuddy.data.Difficulty.fromName(profileState?.difficultyCeiling)
                ?: com.example.workoutbuddy.data.Difficulty.EASY
        }
        var selected by rememberSaveable(profileState) { mutableStateOf(currentCeiling) }
        val entrance = remember { Animatable(0f) }
        LaunchedEffect(Unit) {
            entrance.animateTo(1f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
        }

        Dialog(onDismissRequest = { showDifficultyDialog = false }) {
            DialogPanel(
                modifier = Modifier
                    .scale(0.92f + 0.08f * entrance.value)
                    .alpha(entrance.value)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Difficulty",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge,
                        color = Warm.colors.ink
                    )
                    IconButton(onClick = { showDifficultyDialog = false }) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Warm.colors.muted)
                    }
                }
                Text(
                    "A higher level also includes everything below it.",
                    modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = Warm.colors.muted
                )
                DifficultySlider(
                    selected = selected,
                    onSelectedChange = { selected = it },
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                PrimaryButton(
                    text = "Save",
                    onClick = {
                        viewModel.setDifficultyCeiling(selected)
                        showDifficultyDialog = false
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text,
        modifier = Modifier.padding(bottom = 4.dp),
        style = MaterialTheme.typography.labelSmall,
        color = Warm.colors.muted
    )
}

@Composable
private fun FormField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text
) {
    Column(modifier = modifier) {
        FieldLabel(label)
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            colors = warmTextFieldColors()
        )
    }
}

@Composable
private fun ScoreCard(label: String, score: Double, rank: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    WarmCard(modifier = modifier) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = Warm.colors.ink)
            Text("${score.toInt()}", style = MaterialTheme.typography.titleLarge, color = Warm.colors.ink)
        }
        Spacer(modifier = Modifier.height(8.dp))
        WarmProgressBar(WorkoutProgressionHelper.progressThroughRank(rank, score), color = color)
    }
}

/** A setting with its current [value], or an arrow if it has none. Pass [onClick], or make [modifier] clickable. */
@Composable
private fun SettingRow(
    label: String,
    modifier: Modifier = Modifier,
    value: String? = null,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 52.dp)
            .padding(horizontal = 4.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = Warm.colors.ink)
        if (value != null) {
            Text(value, style = MaterialTheme.typography.bodyMedium, color = Warm.colors.muted)
        } else {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Warm.colors.muted)
        }
    }
    HorizontalDivider(color = Warm.colors.line)
}

/**
 * Rank badge, nickname, and strength/stamina scores. Shared by the Body tab's Results view and
 * onboarding so both show the same "who am I" header.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScoresCard(
    nickname: String,
    strengthScore: Double,
    staminaScore: Double,
    modifier: Modifier = Modifier
) {
    val rank = WorkoutViewModel.deriveRankTier(strengthScore, staminaScore)

    WarmCard(modifier = modifier) {
        // The scores drop to a second line when large text leaves no room beside the name.
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.align(Alignment.CenterVertically),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RankBadge(rank, size = 48.dp)
                Column(modifier = Modifier.widthIn(max = 160.dp)) {
                    Text(
                        nickname,
                        style = MaterialTheme.typography.titleMedium,
                        color = Warm.colors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(rank, style = MaterialTheme.typography.labelSmall, color = Warm.colors.muted)
                }
            }
            Row(
                modifier = Modifier.align(Alignment.CenterVertically),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                listOf("Strength" to strengthScore, "Stamina" to staminaScore).forEach { (label, score) ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${score.toInt()}", style = MaterialTheme.typography.titleLarge, color = Warm.colors.ink)
                        Text(label, style = MaterialTheme.typography.labelSmall, color = Warm.colors.muted)
                    }
                }
            }
        }
    }
}
