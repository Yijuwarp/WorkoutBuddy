package com.example.workoutbuddy.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.example.workoutbuddy.data.BackupContents
import com.example.workoutbuddy.ui.components.SecondaryButton
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.workoutbuddy.data.Appearance
import com.example.workoutbuddy.data.Equipment
import com.example.workoutbuddy.data.formatNumber
import com.example.workoutbuddy.steps.HealthConnectStatus
import com.example.workoutbuddy.steps.StepsStatus
import com.example.workoutbuddy.theme.*
import com.example.workoutbuddy.ui.components.CheckMark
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
    var showAppearance by rememberSaveable { mutableStateOf(false) }
    val steps by viewModel.steps.state.collectAsState()
    val setUpSteps = rememberStepsSetup(viewModel)
    val isWorkoutStarted by viewModel.isWorkoutStarted.collectAsState()
    val importContents by viewModel.importContents.collectAsState()
    val exportFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { it?.let(viewModel::exportData) }
    val importFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(viewModel::checkImport) }

    fun openFiles(open: () -> Unit) = try {
        open()
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No app on this phone can open files.", Toast.LENGTH_SHORT).show()
    }

    // Filled in when the form is opened, and left alone after that. The profile also changes when
    // a score does, which must not overwrite what the user is typing.
    fun openPersonalDetails() {
        val p = profileState ?: return
        nickname = p.nickname
        gender = p.gender
        ageText = p.age.toString()
        heightText = formatNumber(p.height)
        weightText = formatNumber(p.weight)
        showPersonalDetails = true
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

            ScreenTitle(p.nickname)

            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                RankCard(rank, p.strengthScore, p.staminaScore)

                SettingGroup("You") {
                    SettingRow("Personal details", onClick = ::openPersonalDetails)
                    SettingRow("App permissions", onClick = { showPermissionsScreen = true }, isLast = true)
                }

                SettingGroup("Workouts") {
                    SettingRow(
                        "Workout length",
                        value = WORKOUT_LENGTH_OPTIONS.firstOrNull { it.first == p.workoutLengthMinutes }?.second ?: "45 min",
                        onClick = { showWorkoutLengthDialog = true }
                    )
                    SettingRow(
                        "Difficulty",
                        value = p.difficultyCeiling?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "Easy",
                        onClick = { showDifficultyDialog = true }
                    )
                    SettingRow(
                        "Equipment",
                        value = "${Equipment.parseCsv(p.equipmentOwned).size} of ${Equipment.entries.size}",
                        onClick = { showEquipmentScreen = true }
                    )
                    SettingRow("Exercises", onClick = { showManageExercises = true })
                    SettingRow(
                        "Rest timers",
                        value = if (p.restTimerEnabled) "On" else "Off",
                        modifier = Modifier.toggleable(
                            value = p.restTimerEnabled,
                            role = Role.Switch,
                            onValueChange = { viewModel.setRestTimerEnabled(it) }
                        ),
                        isLast = true
                    )
                }

                SettingGroup("App") {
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
                    SettingRow("Appearance", value = appearance.label, onClick = { showAppearance = true }, isLast = true)
                }

                SettingGroup("Your data") {
                    SettingRow("Export to CSV", onClick = {
                        openFiles { exportFile.launch("workout-buddy-${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.csv") }
                    })
                    SettingRow(
                        "Import from CSV",
                        onClick = {
                            if (isWorkoutStarted) Toast.makeText(context, "Finish your workout first.", Toast.LENGTH_SHORT).show()
                            // Phones don't agree on the type of a CSV file, so all files can be picked.
                            else openFiles { importFile.launch(arrayOf("*/*")) }
                        },
                        isLast = true
                    )
                }
            }
        } ?: Box(
            modifier = Modifier.fillMaxWidth().height(200.dp),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = Warm.colors.ink)
        }
    }

    importContents?.let { contents ->
        ImportDialog(
            contents,
            onConfirm = { viewModel.confirmImport { restartApp(context) } },
            onCancel = viewModel::cancelImport
        )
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

    if (showAppearance) {
        MenuSheet("Appearance", onDismiss = { showAppearance = false }) {
            Appearance.entries.forEach { option ->
                MenuRow(
                    option.label,
                    onClick = {
                        viewModel.settings.setAppearance(option)
                        showAppearance = false
                    },
                    trailing = {
                        if (option == appearance) CheckMark(checked = true, modifier = Modifier.semantics { contentDescription = "Selected" })
                    }
                )
            }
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
internal fun ImportDialog(contents: BackupContents, onConfirm: () -> Unit, onCancel: () -> Unit) {
    val workouts = if (contents.workouts == 1) "1 workout" else "${contents.workouts} workouts"
    val last = contents.lastWorkoutAt?.let { ", the last on ${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it))}" }.orEmpty()
    Dialog(onDismissRequest = onCancel) {
        DialogPanel(modifier = Modifier.verticalScroll(rememberScrollState())) {
            Text("Replace your data?", style = MaterialTheme.typography.titleLarge, color = Warm.colors.ink)
            Spacer(Modifier.height(8.dp))
            Text(
                "This file has ${contents.nickname}'s data, with $workouts$last. It replaces every workout, plan, step count and setting " +
                    "in the app. This can't be undone.",
                style = MaterialTheme.typography.bodyMedium,
                color = Warm.colors.muted
            )
            Spacer(Modifier.height(16.dp))
            PrimaryButton("Replace and restart", onClick = onConfirm, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            SecondaryButton("Cancel", onClick = onCancel, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** Starts the app from scratch, so that nothing from before an import is left in memory. */
private fun restartApp(context: Context) {
    context.packageManager.getLaunchIntentForPackage(context.packageName)?.component?.let {
        context.startActivity(Intent.makeRestartActivityTask(it))
    }
    Runtime.getRuntime().exit(0)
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
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, keyboardType = keyboardType),
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            colors = warmTextFieldColors()
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RankCard(rank: String, strengthScore: Double, staminaScore: Double) {
    WarmCard {
        // The next rank drops to a second line when large text leaves no room beside the name.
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
                RankBadge(rank, size = 44.dp)
                Text(rank, style = MaterialTheme.typography.titleLarge, color = Warm.colors.ink)
            }
            WorkoutProgressionHelper.nextRank(rank)?.let {
                Text(
                    "Next: $it",
                    modifier = Modifier.align(Alignment.CenterVertically),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Warm.colors.muted
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        WarmProgressBar(WorkoutProgressionHelper.progressThroughRank(strengthScore, staminaScore), height = 10.dp)
        Spacer(modifier = Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("Strength" to strengthScore, "Stamina" to staminaScore).forEach { (label, score) ->
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${score.toInt()}", style = MaterialTheme.typography.headlineSmall, color = Warm.colors.ink)
                    Text(label, style = MaterialTheme.typography.labelSmall, color = Warm.colors.muted)
                }
            }
        }
    }
}

/** A heading over one card of [SettingRow]s. */
@Composable
private fun SettingGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(
        title,
        modifier = Modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp).semantics { heading() },
        style = MaterialTheme.typography.labelLarge,
        color = Warm.colors.muted
    )
    WarmCard(contentPadding = PaddingValues(0.dp), content = content)
}

/** A setting with its current [value], or an arrow if it has none. Pass [onClick], or make [modifier] clickable. */
@Composable
private fun SettingRow(
    label: String,
    modifier: Modifier = Modifier,
    value: String? = null,
    onClick: (() -> Unit)? = null,
    isLast: Boolean = false
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 52.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp),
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
    if (!isLast) HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = Warm.colors.line)
}
