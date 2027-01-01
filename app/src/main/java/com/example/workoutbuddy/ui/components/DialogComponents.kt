package com.example.workoutbuddy.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.workoutbuddy.audio.AppSound
import com.example.workoutbuddy.ui.util.LocalSoundPlayer
import com.example.workoutbuddy.data.Equipment
import com.example.workoutbuddy.data.database.ExerciseEntity
import com.example.workoutbuddy.data.database.ExerciseUsageStat
import com.example.workoutbuddy.theme.*
import com.example.workoutbuddy.viewmodel.ActiveExerciseState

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
        modifier = modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = when (hiddenByFilter) {
                0 -> "No exercises found"
                1 -> "1 match is hidden by your equipment filter"
                else -> "$hiddenByFilter matches are hidden by your equipment filter"
            },
            color = Warm.colors.muted,
            textAlign = TextAlign.Center
        )
        if (hiddenByFilter > 0) {
            TextButton(onClick = onShowAll) {
                Text("Show all", color = Warm.colors.ink, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun ExercisePickerDialog(
    title: String,
    exercises: List<ExerciseEntity>,
    onDismiss: () -> Unit,
    onExerciseSelected: (ExerciseEntity) -> Unit,
    onCreateExercise: ((String, String, String, String, Boolean) -> Unit)? = null,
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

    var showSortFilterMenu by remember { mutableStateOf(false) }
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

    val searchMatches = remember(searchQuery, exercises) {
        exercises.filter { it.name.contains(searchQuery, ignoreCase = true) || it.bodyPart.contains(searchQuery, ignoreCase = true) }
    }
    val filteredExercises = remember(searchMatches, sortMode, equipmentFilter) {
        sortExercises(searchMatches.filter { passesEquipmentFilter(it) })
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        androidx.activity.compose.BackHandler(
            enabled = isCreating || (activeTab == 1 && selectedMuscleGroup != null)
        ) {
            if (isCreating) {
                isCreating = false
            } else if (activeTab == 1 && selectedMuscleGroup != null) {
                selectedMuscleGroup = null
            }
        }
 
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(20.dp)
            ) {
                // Top App Bar
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isCreating) {
                        IconButton(onClick = { isCreating = false }) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Warm.colors.ink)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                    } else if (activeTab == 1 && selectedMuscleGroup != null) {
                        IconButton(onClick = { selectedMuscleGroup = null }) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Warm.colors.ink)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    
                    val displayTitle = if (isCreating) {
                        "Create Custom Exercise"
                    } else if (activeTab == 1 && selectedMuscleGroup != null) {
                        selectedMuscleGroup!!
                    } else {
                        title
                    }
                    
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = Warm.colors.ink,
                        modifier = Modifier.weight(1f)
                    )
                    
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Warm.colors.muted)
                    }
                }
 
                if (isCreating) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        OutlinedTextField(
                            value = newName,
                            onValueChange = { newName = it },
                            label = { Text("Exercise Name") },
                            placeholder = { Text("e.g. Bench Press") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
 
                        Text(
                            text = "Exercise Type",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = Warm.colors.ink
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("LIFT", "CARDIO", "HOLD").forEach { type ->
                                val selected = newType == type
                                FilterChip(
                                    selected = selected,
                                    onClick = { newType = type },
                                    label = { Text(type) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Warm.colors.ink,
                                        selectedLabelColor = Warm.colors.onInk
                                    )
                                )
                            }
                        }
 
                        if (newType == "LIFT") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Uses weights",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Warm.colors.ink
                                )
                                Switch(checked = newUsesWeight, onCheckedChange = { newUsesWeight = it })
                            }
                        }

                        // Body part picker trigger
                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = selectedBodyParts.sorted().joinToString(", "),
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Body Part(s) Impacted") },
                                placeholder = { Text("Select body parts...") },
                                trailingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = "Open selector"
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .clickable { showBodyPartPicker = true }
                            )
                        }
 
                        Text(
                            text = "Impact Level / Cooldown Rest",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = Warm.colors.ink
                        )
                        // Four chips don't fit on one line of a phone.
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("LOW", "MEDIUM", "HIGH", "HEAVY").forEach { level ->
                                val selected = newImpact == level
                                val durationText = when (level) {
                                    "LOW" -> "30s"
                                    "MEDIUM" -> "60s"
                                    "HIGH" -> "120s"
                                    "HEAVY" -> "180s"
                                    else -> ""
                                }
                                FilterChip(
                                    selected = selected,
                                    onClick = { newImpact = level },
                                    label = { Text("$level ($durationText)") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Warm.colors.ink,
                                        selectedLabelColor = Warm.colors.onInk
                                    )
                                )
                            }
                        }
                    }
 
                    Spacer(modifier = Modifier.height(16.dp))
 
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                if (newName.isNotBlank() && selectedBodyParts.isNotEmpty() && onCreateExercise != null) {
                                    onCreateExercise(newName, newType, selectedBodyParts.joinToString(", "), newImpact, newType == "LIFT" && newUsesWeight)
                                }
                            },
                            enabled = newName.isNotBlank() && selectedBodyParts.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = Warm.colors.ink),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Text("Create & Add", color = Warm.colors.onInk, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    // Tabs
                    TabRow(
                        selectedTabIndex = activeTab,
                        containerColor = Color.Transparent,
                        contentColor = Warm.colors.ink,
                        modifier = Modifier.padding(bottom = 12.dp)
                    ) {
                        Tab(
                            selected = activeTab == 0,
                            onClick = { activeTab = 0 },
                            text = { Text("All", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
                        )
                        Tab(
                            selected = activeTab == 1,
                            onClick = { activeTab = 1 },
                            text = { Text("Muscle Group", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
                        )
                    }
 
                    if (activeTab == 0) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                modifier = Modifier.weight(1f),
                                placeholder = { Text("Search exercises...") },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                singleLine = true
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Box {
                                IconButton(
                                    onClick = { showSortFilterMenu = true },
                                    modifier = Modifier
                                        .clip(MaterialTheme.shapes.medium)
                                        .border(1.dp, Warm.colors.track, MaterialTheme.shapes.medium)
                                ) {
                                    Icon(Icons.Default.FilterList, contentDescription = "Sort and filter", tint = Warm.colors.ink)
                                }
                                DropdownMenu(
                                    expanded = showSortFilterMenu,
                                    onDismissRequest = { showSortFilterMenu = false }
                                ) {
                                    Text(
                                        "Sort by",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = Warm.colors.muted,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                                    )
                                    ExerciseSortMode.entries.forEach { mode ->
                                        DropdownMenuItem(
                                            text = {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    if (sortMode == mode) {
                                                        Icon(Icons.Default.Check, contentDescription = null, tint = Warm.colors.ink, modifier = Modifier.size(18.dp))
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                    } else {
                                                        Spacer(modifier = Modifier.width(26.dp))
                                                    }
                                                    Text(mode.label)
                                                }
                                            },
                                            onClick = { sortMode = mode }
                                        )
                                    }
                                    HorizontalDivider(color = Warm.colors.track.copy(alpha = 0.5f))
                                    Text(
                                        "Equipment",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = Warm.colors.muted,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                                    )
                                    EquipmentFilterMode.entries.forEach { mode ->
                                        DropdownMenuItem(
                                            text = {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    if (equipmentFilter == mode) {
                                                        Icon(Icons.Default.Check, contentDescription = null, tint = Warm.colors.ink, modifier = Modifier.size(18.dp))
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                    } else {
                                                        Spacer(modifier = Modifier.width(26.dp))
                                                    }
                                                    Text(mode.label)
                                                }
                                            },
                                            onClick = { equipmentFilter = mode }
                                        )
                                    }
                                }
                            }
                        }

                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (filteredExercises.isEmpty()) {
                                item {
                                    NoExercisesNotice(searchMatches.size, onShowAll = { equipmentFilter = EquipmentFilterMode.ALL })
                                }
                            }
                            items(filteredExercises) { exercise ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MaterialTheme.shapes.extraSmall)
                                        .clickable { onExerciseSelected(exercise) }
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        ExerciseThumbnail(
                                            exerciseName = exercise.name,
                                            modifier = Modifier.size(40.dp)
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text(
                                                text = exercise.name,
                                                fontWeight = FontWeight.Bold,
                                                color = Warm.colors.ink
                                            )
                                            Text(
                                                text = "${exercise.bodyPart} • ${exercise.type}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = Warm.colors.ink
                                            )
                                            val logCount = usageStats[exercise.id]?.logCount ?: 0
                                            Text(
                                                text = if (logCount > 0) "Logged ${logCount}x" else "Not logged yet",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Warm.colors.muted
                                            )
                                        }
                                    }
                                    Icon(
                                        Icons.Default.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = Warm.colors.ink
                                    )
                                }
                                HorizontalDivider(color = Warm.colors.track.copy(alpha = 0.5f))
                            }
                        }
                    } else {
                        // Muscle Group Tab
                        if (selectedMuscleGroup == null) {
                            // Ordered anatomically (upper body top-down, then lower body,
                            // then the catch-alls) so related muscles sit next to each other.
                            val muscleGroups = listOf(
                                "Chest", "Shoulders", "Traps", "Back", "Lats",
                                "Biceps", "Triceps", "Core",
                                "Glutes", "Quads", "Hamstrings", "Calves",
                                "Full Body", "Cardio"
                            )
                            LazyColumn(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(muscleGroups) { muscle ->
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { selectedMuscleGroup = muscle },
                                        shape = MaterialTheme.shapes.small,
                                        colors = CardDefaults.cardColors(containerColor = Warm.colors.tint.copy(alpha = 0.5f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                MuscleGroupAnatomicalIcon(muscleGroup = muscle, size = 44.dp)
                                                Text(
                                                    text = muscle,
                                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                                    color = Warm.colors.ink
                                                )
                                            }
                                            Icon(
                                                imageVector = Icons.Default.KeyboardArrowRight,
                                                contentDescription = null,
                                                tint = Warm.colors.ink
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            val muscleFilteredExercises = remember(searchQuery, exercises, selectedMuscleGroup, sortMode, equipmentFilter) {
                                sortExercises(
                                    exercises.filter {
                                        (it.bodyPart.contains(selectedMuscleGroup!!, ignoreCase = true)) &&
                                        (searchQuery.isBlank() || it.name.contains(searchQuery, ignoreCase = true)) &&
                                        passesEquipmentFilter(it)
                                    }
                                )
                            }
 
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    modifier = Modifier.weight(1f),
                                    placeholder = { Text("Search in $selectedMuscleGroup...") },
                                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                    singleLine = true
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Box {
                                    IconButton(
                                        onClick = { showSortFilterMenu = true },
                                        modifier = Modifier
                                            .clip(MaterialTheme.shapes.medium)
                                            .border(1.dp, Warm.colors.track, MaterialTheme.shapes.medium)
                                    ) {
                                        Icon(Icons.Default.FilterList, contentDescription = "Sort and filter", tint = Warm.colors.ink)
                                    }
                                    DropdownMenu(
                                        expanded = showSortFilterMenu,
                                        onDismissRequest = { showSortFilterMenu = false }
                                    ) {
                                        Text(
                                            "Sort by",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = Warm.colors.muted,
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                                        )
                                        ExerciseSortMode.entries.forEach { mode ->
                                            DropdownMenuItem(
                                                text = {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        if (sortMode == mode) {
                                                            Icon(Icons.Default.Check, contentDescription = null, tint = Warm.colors.ink, modifier = Modifier.size(18.dp))
                                                            Spacer(modifier = Modifier.width(8.dp))
                                                        } else {
                                                            Spacer(modifier = Modifier.width(26.dp))
                                                        }
                                                        Text(mode.label)
                                                    }
                                                },
                                                onClick = { sortMode = mode }
                                            )
                                        }
                                        HorizontalDivider(color = Warm.colors.track.copy(alpha = 0.5f))
                                        Text(
                                            "Equipment",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = Warm.colors.muted,
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                                        )
                                        EquipmentFilterMode.entries.forEach { mode ->
                                            DropdownMenuItem(
                                                text = {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        if (equipmentFilter == mode) {
                                                            Icon(Icons.Default.Check, contentDescription = null, tint = Warm.colors.ink, modifier = Modifier.size(18.dp))
                                                            Spacer(modifier = Modifier.width(8.dp))
                                                        } else {
                                                            Spacer(modifier = Modifier.width(26.dp))
                                                        }
                                                        Text(mode.label)
                                                    }
                                                },
                                                onClick = { equipmentFilter = mode }
                                            )
                                        }
                                    }
                                }
                            }

                            LazyColumn(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(muscleFilteredExercises) { exercise ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(MaterialTheme.shapes.extraSmall)
                                            .clickable { onExerciseSelected(exercise) }
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            ExerciseThumbnail(
                                                exerciseName = exercise.name,
                                                modifier = Modifier.size(40.dp)
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column {
                                                Text(
                                                    text = exercise.name,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Warm.colors.ink
                                                )
                                                Text(
                                                    text = "${exercise.bodyPart} • ${exercise.type}",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = Warm.colors.ink
                                                )
                                                val logCount = usageStats[exercise.id]?.logCount ?: 0
                                                Text(
                                                    text = if (logCount > 0) "Logged ${logCount}x" else "Not logged yet",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = Warm.colors.muted
                                                )
                                            }
                                        }
                                        Icon(
                                            Icons.Default.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = Warm.colors.ink
                                        )
                                    }
                                    HorizontalDivider(color = Warm.colors.track.copy(alpha = 0.5f))
                                }
                            }
                        }
                    }
 
                    Spacer(modifier = Modifier.height(8.dp))
 
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text("Cancel", color = Warm.colors.muted)
                        }
 
                        if (onCreateExercise != null) {
                            TextButton(onClick = { isCreating = true }) {
                                Text("Create", color = Warm.colors.ink, fontWeight = FontWeight.Bold)
                            }
                        }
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.5f))
                .clickable { onDismissRequest() },
            contentAlignment = Alignment.BottomCenter
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(16.dp)
                    .clickable(enabled = false) { /* stop propagation */ },
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Select Body Parts",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = Warm.colors.ink,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )
 
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp)
                    ) {
                        items(bodyPartsList.size) { index ->
                            val part = bodyPartsList[index]
                            val isSelected = tempSelected.contains(part)
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .clickable {
                                        tempSelected = if (isSelected) {
                                            tempSelected - part
                                        } else {
                                            tempSelected + part
                                        }
                                    },
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) Warm.colors.tint else Color.Transparent
                                ),
                                border = BorderStroke(
                                    1.5.dp,
                                    if (isSelected) Warm.colors.ink else Warm.colors.track
                                )
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 8.dp)
                                ) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { checked ->
                                            tempSelected = if (checked == true) {
                                                tempSelected + part
                                            } else {
                                                tempSelected - part
                                            }
                                        },
                                        colors = CheckboxDefaults.colors(checkedColor = Warm.colors.ink)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = part,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (isSelected) Warm.colors.ink else Warm.colors.ink
                                    )
                                }
                            }
                        }
                    }
 
                    Spacer(modifier = Modifier.height(20.dp))
 
                    Button(
                        onClick = { onApply(tempSelected) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Warm.colors.ink),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Text("Apply", color = Warm.colors.onInk, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }
            }
        }
    }
}

