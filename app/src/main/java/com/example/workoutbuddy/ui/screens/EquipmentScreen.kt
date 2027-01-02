package com.example.workoutbuddy.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.runtime.saveable.Saver
import com.example.workoutbuddy.data.COMMON_DUMBBELLS
import com.example.workoutbuddy.data.OwnedWeights
import com.example.workoutbuddy.data.SetField
import com.example.workoutbuddy.data.formatNumber
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.workoutbuddy.data.Equipment
import com.example.workoutbuddy.data.database.EquipmentPresetEntity
import com.example.workoutbuddy.theme.PillShape
import com.example.workoutbuddy.theme.Warm
import com.example.workoutbuddy.ui.components.*
import com.example.workoutbuddy.viewmodel.WorkoutViewModel

/**
 * Fullscreen equipment management: bulk Select All / Deselect All actions for users who own
 * little to no equipment, named presets ("Home", "Gym") that snapshot the current selection for
 * one-tap re-application, and the per-item toggle list below.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EquipmentScreen(
    viewModel: WorkoutViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val profile by viewModel.userProfile.collectAsState()
    val presets by viewModel.equipmentPresets.collectAsState()
    val selected = remember(profile) {
        Equipment.parseCsv(profile?.equipmentOwned ?: Equipment.allIdsCsv)
    }
    val dumbbells = remember(profile) { OwnedWeights.parse(profile?.dumbbellWeights.orEmpty()) }
    var showDumbbells by rememberSaveable { mutableStateOf(false) }
    var showSavePresetDialog by rememberSaveable { mutableStateOf(false) }
    var presetPendingDelete by remember { mutableStateOf<EquipmentPresetEntity?>(null) }

    BackHandler(onBack = onBack)

    Column(modifier = modifier.fillMaxSize().background(Warm.colors.page)) {
        ScreenTitle(text = "Your equipment", onBack = onBack)

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            Text(
                text = "Presets",
                style = MaterialTheme.typography.labelMedium,
                color = Warm.colors.muted
            )

            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { preset ->
                    key(preset.id) {
                        PresetChip(
                            preset = preset,
                            isCurrent = Equipment.parseCsv(preset.equipmentCsv) == selected && OwnedWeights.parse(preset.dumbbellWeights) == dumbbells,
                            onApply = { viewModel.applyEquipmentPreset(preset) },
                            onLongPress = { presetPendingDelete = preset }
                        )
                    }
                }
                ChoiceChip(
                    text = "Save current",
                    selected = false,
                    onClick = { showSavePresetDialog = true },
                    modifier = Modifier.semantics { contentDescription = "Save current equipment preset" }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SecondaryButton(
                    text = "Select all",
                    onClick = { viewModel.setEquipmentOwnedSet(Equipment.entries.toSet()) },
                    modifier = Modifier.weight(1f)
                )
                SecondaryButton(
                    text = "Deselect all",
                    onClick = { viewModel.setEquipmentOwnedSet(emptySet()) },
                    modifier = Modifier.weight(1f)
                )
            }

            EquipmentPickerColumn(
                selected = selected,
                onToggle = { equipment, isOwned -> viewModel.setEquipmentOwned(equipment, isOwned) },
                modifier = Modifier.fillMaxWidth(),
                details = { equipment -> if (equipment == Equipment.DUMBBELL) DumbbellsRow(dumbbells) { showDumbbells = true } }
            )
        }
    }

    if (showDumbbells) DumbbellSheet(dumbbells, viewModel::setDumbbellWeights) { showDumbbells = false }

    if (showSavePresetDialog) {
        SavePresetDialog(
            onDismiss = { showSavePresetDialog = false },
            onSave = { name ->
                viewModel.saveEquipmentPreset(name)
                showSavePresetDialog = false
            }
        )
    }

    presetPendingDelete?.let { preset ->
        Dialog(onDismissRequest = { presetPendingDelete = null }) {
            DialogPanel(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text("Delete preset?", style = MaterialTheme.typography.titleLarge, color = Warm.colors.ink)
                Spacer(Modifier.height(8.dp))
                Text(
                    "\"${preset.name}\" will be removed. This doesn't change your currently selected equipment.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Warm.colors.muted
                )
                Spacer(Modifier.height(16.dp))
                SecondaryButton(
                    text = "Delete",
                    onClick = {
                        viewModel.deleteEquipmentPreset(preset.id)
                        presetPendingDelete = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    color = Warm.colors.bad
                )
                Spacer(Modifier.height(8.dp))
                PrimaryButton("Cancel", onClick = { presetPendingDelete = null }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun DumbbellsRow(owned: OwnedWeights, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "Pick your dumbbells", onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(start = 54.dp, bottom = 6.dp), // in line with the name above
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Weights", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Warm.colors.muted)
        Text("${owned.describe()} ›", style = MaterialTheme.typography.titleSmall)
    }
}

private val WeightsSaver = Saver<OwnedWeights, String>({ it.toCsv() }, { OwnedWeights.parse(it) })

/** Picks the dumbbells the user owns. Changes are kept right away. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DumbbellSheet(owned: OwnedWeights, onChange: (OwnedWeights) -> Unit, onDismiss: () -> Unit) {
    // Shown before they are saved, so quick taps build on each other.
    var picked by rememberSaveable(stateSaver = WeightsSaver) { mutableStateOf(owned) }
    // One that was added stays in view after it is taken off again.
    var added by rememberSaveable(stateSaver = WeightsSaver) { mutableStateOf(OwnedWeights.of(owned.kg - COMMON_DUMBBELLS.toSet())) }
    var showPad by rememberSaveable { mutableStateOf(false) }
    fun change(weights: OwnedWeights) {
        picked = weights
        onChange(weights)
    }
    MenuSheet("Which dumbbells do you have?", onDismiss) {
        Text("Suggested weights will only use these.", Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.bodyMedium)
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoiceChip("Any weight", selected = picked.isAny, onClick = { change(OwnedWeights.Any) })
            (COMMON_DUMBBELLS + added.kg).distinct().sorted().forEach { weight ->
                ChoiceChip("${formatNumber(weight)} kg", selected = weight in picked.kg, onClick = { change(picked.toggle(weight)) })
            }
            ChoiceChip("Add another", selected = false, onClick = { showPad = true })
        }
        PrimaryButton("Done", onDismiss, Modifier.fillMaxWidth().padding(vertical = 14.dp))
    }
    if (showPad) NumberPadSheet(
        SetField.WEIGHT, value = null, onDismiss = { showPad = false },
        onDone = { weight ->
            showPad = false
            if (weight > 0) {
                added = OwnedWeights.of(added.kg + weight)
                if (weight !in picked.kg) change(picked.toggle(weight))
            }
        }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PresetChip(
    preset: EquipmentPresetEntity,
    isCurrent: Boolean,
    onApply: () -> Unit,
    onLongPress: () -> Unit
) {
    // Looks like a ChoiceChip, which has no long press. Tap applies the preset; long-press is the
    // only way to delete it, so an accidental tap can't wipe out a saved setup.
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(PillShape)
            .background(if (isCurrent) Warm.colors.ink else Color.Transparent)
            .then(if (isCurrent) Modifier else Modifier.border(BorderStroke(1.5.dp, Warm.colors.outline), PillShape))
            .combinedClickable(
                onClick = onApply,
                onLongClick = onLongPress,
                onClickLabel = "Apply " + preset.name + " preset",
                onLongClickLabel = "Delete " + preset.name + " preset"
            )
            .semantics {
                role = Role.Button
                selected = isCurrent
                contentDescription = "Equipment preset: " + preset.name + ". Tap to apply, long press to delete."
            }
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            preset.name,
            style = MaterialTheme.typography.labelMedium,
            color = if (isCurrent) Warm.colors.onInk else Warm.colors.ink
        )
    }
}

@Composable
private fun SavePresetDialog(
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    Dialog(onDismissRequest = onDismiss) {
        DialogPanel(modifier = Modifier.verticalScroll(rememberScrollState())) {
            Text("Save preset", style = MaterialTheme.typography.titleLarge, color = Warm.colors.ink)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = { Text("e.g. Home, Gym") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                colors = warmTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(16.dp))
            PrimaryButton("Save", onClick = { onSave(name) }, enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            SecondaryButton("Cancel", onClick = onDismiss, modifier = Modifier.fillMaxWidth())
        }
    }
}
