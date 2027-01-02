package com.example.workoutbuddy.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.workoutbuddy.data.Equipment
import com.example.workoutbuddy.data.database.ExerciseEntity
import com.example.workoutbuddy.data.database.ExerciseUsageStat
import com.example.workoutbuddy.theme.Warm

enum class ExerciseSortMode(val label: String) {
    ALPHABETICAL("Alphabetical"),
    MOST_LOGGED("Most logged"),
    RECENT("Recent")
}

enum class EquipmentFilterMode(val label: String) {
    ALL("All"),
    AVAILABLE("Available"),
    BODYWEIGHT("Bodyweight")
}

/** Shown in place of an empty exercise list, so a filter never looks like missing exercises. */
@Composable
fun NoExercisesNotice(hiddenByFilter: Int, onShowAll: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = when (hiddenByFilter) {
                0 -> "No exercises found"
                1 -> "1 match is hidden by your equipment filter"
                else -> "$hiddenByFilter matches are hidden by your equipment filter"
            },
            style = MaterialTheme.typography.titleMedium,
            color = Warm.colors.ink,
            textAlign = TextAlign.Center
        )
        if (hiddenByFilter > 0) {
            Spacer(Modifier.height(16.dp))
            SecondaryButton("Show all", onShowAll, Modifier.fillMaxWidth())
        }
    }
}

/** Search box, equipment filter chips and the sort menu shown above an exercise list. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExerciseSearchAndFilters(
    searchQuery: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    sortMode: ExerciseSortMode,
    onSortChange: (ExerciseSortMode) -> Unit,
    equipmentFilter: EquipmentFilterMode,
    onEquipmentFilterChange: (EquipmentFilterMode) -> Unit,
    modifier: Modifier = Modifier
) {
    var showSortMenu by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(placeholder) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            colors = warmTextFieldColors()
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(EquipmentFilterMode.AVAILABLE, EquipmentFilterMode.ALL, EquipmentFilterMode.BODYWEIGHT).forEach { mode ->
                    ChoiceChip(mode.label, selected = equipmentFilter == mode, onClick = { onEquipmentFilterChange(mode) })
                }
            }
            Box {
                IconButton(onClick = { showSortMenu = true }) {
                    Icon(Icons.Default.FilterList, contentDescription = "Sort and filter", tint = Warm.colors.ink)
                }
                DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                    Text(
                        "Sort by",
                        style = MaterialTheme.typography.labelSmall,
                        color = Warm.colors.muted,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                    ExerciseSortMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = { Text(mode.label) },
                            leadingIcon = {
                                if (sortMode == mode) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = Warm.colors.ink)
                                }
                            },
                            onClick = {
                                onSortChange(mode)
                                showSortMenu = false
                            }
                        )
                    }
                }
            }
        }
    }
}

/** Body part names are stored in title case; this is how they read on screen. */
internal fun muscleGroupLabel(muscle: String) = if (muscle == "Full Body") "Full body" else muscle

/** One column when the text is very large, so long names don't break mid-word. */
@Composable
internal fun muscleGroupColumns() = if (LocalDensity.current.fontScale > 1.3f) 1 else 2

/** A row of the muscle group grid. */
@Composable
internal fun MuscleGroupRow(muscles: List<String>, columns: Int, onSelect: (String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        muscles.forEach { muscle ->
            WarmCard(
                modifier = Modifier.weight(1f),
                onClick = { onSelect(muscle) },
                contentPadding = PaddingValues(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MuscleGroupAnatomicalIcon(muscleGroup = muscle)
                    Text(muscleGroupLabel(muscle), style = MaterialTheme.typography.titleSmall, color = Warm.colors.ink)
                }
            }
        }
        repeat(columns - muscles.size) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
private fun ExerciseRow(exercise: ExerciseEntity, logCount: Int, onClick: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExerciseThumbnail(exerciseName = exercise.name, modifier = Modifier.size(44.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(exercise.name, style = MaterialTheme.typography.titleSmall, color = Warm.colors.ink)
                Text(
                    text = exercise.bodyPart + " · " + if (logCount > 0) "logged $logCount×" else "not logged yet",
                    style = MaterialTheme.typography.labelSmall,
                    color = Warm.colors.muted
                )
            }
        }
        HorizontalDivider(color = Warm.colors.line)
    }
}

@Composable
fun ExercisePickerDialog(
    title: String,
    exercises: List<ExerciseEntity>,
    onDismiss: () -> Unit,
    onExerciseSelected: (ExerciseEntity) -> Unit,
    onCreateExercise: ((String, String, String, String, Boolean) -> Unit)? = null,
    /** Names a new exercise can't have, in lower case. */
    takenNames: Set<String> = emptySet(),
    ownedEquipment: Set<Equipment> = Equipment.entries.toSet(),
    usageStats: Map<Int, ExerciseUsageStat> = emptyMap(),
    initialTab: Int = 0,
    initialMuscleGroup: String? = null
) {
    var isCreating by rememberSaveable { mutableStateOf(false) }
    var newName by rememberSaveable { mutableStateOf("") }
    var newType by rememberSaveable { mutableStateOf("LIFT") }
    var newUsesWeight by rememberSaveable { mutableStateOf(true) }
    var selectedBodyParts by rememberSaveable { mutableStateOf(emptySet<String>()) }
    var newImpact by rememberSaveable { mutableStateOf("MEDIUM") }

    var searchQuery by rememberSaveable { mutableStateOf("") }

    // Tab state: 0 = All, 1 = Muscle Group. Replace opens this scoped to the exercise being
    // replaced (initialTab=1, initialMuscleGroup=its bodyPart); the user can still switch tabs
    // or back out to the muscle-group list to pick a different group, since these are just the
    // starting values, not a lock-in.
    var activeTab by rememberSaveable { mutableStateOf(initialTab) }
    var selectedMuscleGroup by rememberSaveable { mutableStateOf(initialMuscleGroup) }
    var showBodyPartPicker by rememberSaveable { mutableStateOf(false) }

    var sortMode by rememberSaveable { mutableStateOf(ExerciseSortMode.ALPHABETICAL) }
    var equipmentFilter by rememberSaveable { mutableStateOf(EquipmentFilterMode.AVAILABLE) }

    fun passesEquipmentFilter(exercise: ExerciseEntity): Boolean {
        return when (equipmentFilter) {
            EquipmentFilterMode.ALL -> true
            EquipmentFilterMode.BODYWEIGHT -> exercise.equipment.isBlank()
            EquipmentFilterMode.AVAILABLE -> {
                val required = Equipment.parseCsv(exercise.equipment)
                required.isEmpty() || required.all { it in ownedEquipment }
            }
        }
    }

    fun sortExercises(list: List<ExerciseEntity>): List<ExerciseEntity> {
        return when (sortMode) {
            ExerciseSortMode.ALPHABETICAL -> list.sortedBy { it.name }
            ExerciseSortMode.MOST_LOGGED -> list.sortedByDescending { usageStats[it.id]?.logCount ?: 0 }
            ExerciseSortMode.RECENT -> list.sortedByDescending { usageStats[it.id]?.lastUsedDate ?: 0L }
        }
    }

    val query = searchQuery.trim() // keyboards add a space after a suggested word
    val searchMatches = remember(query, exercises) {
        exercises.filter { it.name.contains(query, ignoreCase = true) || it.bodyPart.contains(query, ignoreCase = true) }
    }
    val filteredExercises = remember(searchMatches, sortMode, equipmentFilter, usageStats, ownedEquipment) {
        sortExercises(searchMatches.filter { passesEquipmentFilter(it) })
    }

    // Ordered anatomically (upper body top-down, then lower body, then the catch-alls)
    // so related muscles sit next to each other.
    val muscleGroups = listOf(
        "Chest", "Shoulders", "Traps", "Back", "Lats",
        "Biceps", "Triceps", "Core",
        "Glutes", "Quads", "Hamstrings", "Calves",
        "Full Body", "Cardio"
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = false
        )
    ) {
        SystemBarIcons()
        val drilledGroup = selectedMuscleGroup.takeIf { activeTab == 1 }

        BackHandler(enabled = isCreating || drilledGroup != null) {
            if (isCreating) isCreating = false else selectedMuscleGroup = null
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Warm.colors.page
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                ScreenTitle(
                    text = when {
                        isCreating -> "Create exercise"
                        drilledGroup != null -> muscleGroupLabel(drilledGroup)
                        else -> title
                    },
                    onBack = when {
                        isCreating -> ({ isCreating = false })
                        drilledGroup != null -> ({ selectedMuscleGroup = null })
                        else -> null
                    },
                    trailing = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Warm.colors.muted)
                        }
                    }
                )

                if (isCreating) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isNameTaken = newName.trim().lowercase() in takenNames
                        FieldLabel("Name")
                        OutlinedTextField(
                            value = newName,
                            onValueChange = { newName = it },
                            placeholder = { Text("e.g. Bench Press") },
                            isError = isNameTaken,
                            supportingText = if (isNameTaken) ({ Text("You already have an exercise with this name.") }) else null,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = MaterialTheme.shapes.small,
                            colors = warmTextFieldColors()
                        )

                        FieldLabel("Type")
                        val types = listOf("LIFT" to "Lift", "CARDIO" to "Cardio", "HOLD" to "Hold")
                        SegmentedPills(
                            options = types.map { it.second },
                            selectedIndex = types.indexOfFirst { it.first == newType },
                            onSelect = { newType = types[it].first }
                        )

                        if (newType == "LIFT") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .toggleable(value = newUsesWeight, role = Role.Switch, onValueChange = { newUsesWeight = it })
                                    .heightIn(min = 48.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Uses weights",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Warm.colors.ink,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(checked = newUsesWeight, onCheckedChange = null, colors = warmSwitchColors())
                            }
                            HorizontalDivider(color = Warm.colors.line)
                        }

                        FieldLabel("Body parts")
                        // A read-only field with a transparent layer on top that opens the picker.
                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = selectedBodyParts.sorted().joinToString(", ") { muscleGroupLabel(it) },
                                onValueChange = {},
                                readOnly = true,
                                placeholder = { Text("Select body parts") },
                                trailingIcon = {
                                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Open selector")
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.small,
                                colors = warmTextFieldColors()
                            )
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .clickable(onClickLabel = "Select body parts") { showBodyPartPicker = true }
                            )
                        }

                        FieldLabel("Impact and rest")
                        // Four chips don't fit on one line of a phone.
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("LOW" to "Low 30s", "MEDIUM" to "Medium 60s", "HIGH" to "High 120s", "HEAVY" to "Heavy 180s")
                                .forEach { (level, label) ->
                                    ChoiceChip(label, selected = newImpact == level, onClick = { newImpact = level })
                                }
                        }
                        Spacer(Modifier.height(8.dp))
                    }

                    PrimaryButton(
                        text = "Create and add",
                        onClick = {
                            if (onCreateExercise != null) {
                                onCreateExercise(newName.trim(), newType, selectedBodyParts.joinToString(", "), newImpact, newType == "LIFT" && newUsesWeight)
                            }
                        },
                        enabled = newName.isNotBlank() && newName.trim().lowercase() !in takenNames && selectedBodyParts.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)
                    )
                } else {
                    // Everything above the list scrolls with it, which leaves room in landscape.
                    // Keyed so that moving between the grid and a list starts at the top.
                    key(activeTab, drilledGroup) {
                        val columns = muscleGroupColumns()
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp)
                        ) {
                            if (drilledGroup == null) {
                                item(key = "tabs") {
                                    SegmentedPills(
                                        options = listOf("All", "Muscle group"),
                                        selectedIndex = activeTab,
                                        onSelect = { activeTab = it },
                                        modifier = Modifier.padding(bottom = 10.dp)
                                    )
                                }
                            }
                            if (activeTab == 1 && drilledGroup == null) {
                                items(muscleGroups.chunked(columns)) { row ->
                                    MuscleGroupRow(row, columns, onSelect = { selectedMuscleGroup = it })
                                }
                            } else {
                                val matches = if (drilledGroup == null) searchMatches else exercises.filter {
                                    it.bodyPart.contains(drilledGroup, ignoreCase = true) &&
                                        it.name.contains(query, ignoreCase = true)
                                }
                                val shown = if (drilledGroup == null) filteredExercises
                                    else sortExercises(matches.filter { passesEquipmentFilter(it) })

                                item(key = "search") {
                                    ExerciseSearchAndFilters(
                                        searchQuery = searchQuery,
                                        onQueryChange = { searchQuery = it },
                                        placeholder = if (drilledGroup == null) "Search exercises..."
                                            else "Search in ${muscleGroupLabel(drilledGroup)}...",
                                        sortMode = sortMode,
                                        onSortChange = { sortMode = it },
                                        equipmentFilter = equipmentFilter,
                                        onEquipmentFilterChange = { equipmentFilter = it }
                                    )
                                }
                                if (shown.isEmpty()) {
                                    item(key = "none") {
                                        NoExercisesNotice(
                                            hiddenByFilter = matches.size,
                                            onShowAll = { equipmentFilter = EquipmentFilterMode.ALL }
                                        )
                                    }
                                }
                                items(shown, key = { it.id }) { exercise ->
                                    ExerciseRow(
                                        exercise = exercise,
                                        logCount = usageStats[exercise.id]?.logCount ?: 0,
                                        onClick = { onExerciseSelected(exercise) }
                                    )
                                }
                            }
                        }
                    }

                    if (onCreateExercise != null) {
                        SecondaryButton(
                            text = "Create your own",
                            onClick = { isCreating = true },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }
    }

    if (showBodyPartPicker) {
        BodyPartPickerDialog(
            selectedParts = selectedBodyParts,
            onDismissRequest = { showBodyPartPicker = false },
            onApply = { parts ->
                selectedBodyParts = parts
                showBodyPartPicker = false
            }
        )
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = Warm.colors.muted,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@Composable
fun BodyPartPickerDialog(
    selectedParts: Set<String>,
    onDismissRequest: () -> Unit,
    onApply: (Set<String>) -> Unit
) {
    var tempSelected by rememberSaveable(selectedParts) { mutableStateOf(selectedParts) }
    val bodyPartsList = listOf("Chest", "Back", "Shoulders", "Biceps", "Triceps", "Quads", "Hamstrings", "Core", "Glutes", "Calves", "Cardio", "Full Body")

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        DialogPanel(modifier = Modifier.padding(16.dp).widthIn(max = 480.dp)) {
            Text(
                text = "Body parts",
                style = MaterialTheme.typography.titleLarge,
                color = Warm.colors.ink,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            val columns = muscleGroupColumns()
            Column(modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                bodyPartsList.chunked(columns).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        row.forEach { part ->
                            val isSelected = part in tempSelected
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .toggleable(value = isSelected, role = Role.Checkbox) { checked ->
                                        tempSelected = if (checked) tempSelected + part else tempSelected - part
                                    }
                                    .heightIn(min = 44.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = muscleGroupLabel(part),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Warm.colors.ink,
                                    modifier = Modifier.weight(1f)
                                )
                                CheckMark(checked = isSelected)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            PrimaryButton("Apply", onClick = { onApply(tempSelected) }, modifier = Modifier.fillMaxWidth())
        }
    }
}
