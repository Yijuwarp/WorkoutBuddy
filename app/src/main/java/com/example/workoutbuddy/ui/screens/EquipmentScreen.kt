package com.example.workoutbuddy.ui.screens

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
                            isCurrent = Equipment.parseCsv(preset.equipmentCsv) == selected,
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
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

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
