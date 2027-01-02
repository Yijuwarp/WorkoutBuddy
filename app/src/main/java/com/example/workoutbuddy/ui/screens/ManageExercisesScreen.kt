package com.example.workoutbuddy.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.example.workoutbuddy.data.Equipment
import com.example.workoutbuddy.data.Frequency
import com.example.workoutbuddy.data.database.ExerciseEntity
import com.example.workoutbuddy.theme.Warm
import com.example.workoutbuddy.ui.components.*
import com.example.workoutbuddy.ui.util.LocalOpenHistory
import com.example.workoutbuddy.viewmodel.WorkoutViewModel

private val MUSCLE_GROUPS = listOf(
    "Chest", "Back", "Shoulders", "Biceps", "Triceps", "Quads", "Hamstrings", "Core", "Glutes", "Calves", "Cardio", "Full Body"
)

/**
 * Lists the entire exercise library so users can tune frequency preferences for exercises they
 * haven't necessarily encountered yet in a generated workout. Mirrors the All / Muscle Group +
 * search browsing structure from the Add/Replace Exercise picker, but tapping a row opens its
 * frequency choices instead of selecting it. Equipment-locked exercises are still shown
 * (greyed out) and still taggable, so a preference set now survives the user later adding that
 * equipment, rather than starting untagged.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageExercisesScreen(
    viewModel: WorkoutViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val allExercises by viewModel.allExercises.collectAsState()
    val preferences by viewModel.exercisePreferences.collectAsState()
    val profile by viewModel.userProfile.collectAsState()
    val usageStats by viewModel.exerciseUsageStats.collectAsState()
    val ownedEquipment = remember(profile) {
        Equipment.parseCsv(profile?.equipmentOwned ?: Equipment.allIdsCsv)
    }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var activeTab by rememberSaveable { mutableStateOf(0) } // 0 = All, 1 = Muscle Group
    var selectedMuscleGroup by rememberSaveable { mutableStateOf<String?>(null) }
    var sortMode by rememberSaveable { mutableStateOf(ExerciseSortMode.ALPHABETICAL) }
    var equipmentFilter by rememberSaveable { mutableStateOf(EquipmentFilterMode.AVAILABLE) }
    var sheetExerciseId by rememberSaveable { mutableStateOf<Int?>(null) }

    fun passesEquipmentFilter(exercise: ExerciseEntity): Boolean {
        return when (equipmentFilter) {
            EquipmentFilterMode.ALL -> true
            EquipmentFilterMode.BODYWEIGHT -> exercise.equipment.isBlank()
            EquipmentFilterMode.AVAILABLE -> {
                val required = Equipment.parseCsv(exercise.equipment)
                // Keep "Always" picks in view so the reason they're blocked can be seen.
                required.all { it in ownedEquipment } || preferences[exercise.id] == Frequency.ALWAYS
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

    val drilledGroup = selectedMuscleGroup.takeIf { activeTab == 1 }
    val goBack = { if (drilledGroup != null) selectedMuscleGroup = null else onBack() }
    BackHandler(onBack = goBack)

    Column(modifier = modifier.fillMaxSize().background(Warm.colors.page)) {
        ScreenTitle(
            text = drilledGroup?.let { muscleGroupLabel(it) } ?: "Manage exercises",
            onBack = goBack
        )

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
                    items(MUSCLE_GROUPS.chunked(columns)) { row ->
                        MuscleGroupRow(row, columns, onSelect = { selectedMuscleGroup = it })
                    }
                } else {
                    val query = searchQuery.trim() // keyboards add a space after a suggested word
                    val matches = allExercises.filter {
                        if (drilledGroup == null) {
                            it.name.contains(query, ignoreCase = true) || it.bodyPart.contains(query, ignoreCase = true)
                        } else {
                            it.bodyPart.contains(drilledGroup, ignoreCase = true) &&
                                it.name.contains(query, ignoreCase = true)
                        }
                    }
                    val filtered = sortExercises(matches.filter { passesEquipmentFilter(it) })

                    item(key = "search") {
                        ExerciseSearchAndFilters(
                            searchQuery = searchQuery,
                            onQueryChange = { searchQuery = it },
                            placeholder = if (drilledGroup == null) "Search exercises..."
                                else "Search in ${muscleGroupLabel(drilledGroup)}...",
                            sortMode = sortMode,
                            onSortChange = { sortMode = it },
                            equipmentFilter = equipmentFilter,
                            onEquipmentFilterChange = { equipmentFilter = it },
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
                    if (filtered.isEmpty()) {
                        item(key = "none") {
                            NoExercisesNotice(
                                hiddenByFilter = matches.size - filtered.size,
                                onShowAll = { equipmentFilter = EquipmentFilterMode.ALL }
                            )
                        }
                    }
                    itemsIndexed(filtered, key = { _, exercise -> exercise.id }) { index, exercise ->
                        ManageExerciseRow(
                            exercise = exercise,
                            missingEquipment = Equipment.parseCsv(exercise.equipment) - ownedEquipment,
                            currentFrequency = preferences[exercise.id],
                            isFirst = index == 0,
                            isLast = index == filtered.lastIndex,
                            onClick = { sheetExerciseId = exercise.id }
                        )
                    }
                }
            }
        }
    }

    allExercises.find { it.id == sheetExerciseId }?.let { exercise ->
        FrequencySheet(
            exerciseName = exercise.name,
            current = preferences[exercise.id],
            onPick = { viewModel.setExerciseFrequency(exercise.id, it) },
            onDismiss = { sheetExerciseId = null }
        )
    }
}

@Composable
private fun ManageExerciseRow(
    exercise: ExerciseEntity,
    missingEquipment: Set<Equipment>,
    currentFrequency: Frequency?,
    isFirst: Boolean,
    isLast: Boolean,
    onClick: () -> Unit
) {
    val isAvailable = missingEquipment.isEmpty()
    // "Always" can't include an exercise the user has no equipment for, so say what's blocking it.
    val isBlockedAlways = !isAvailable && currentFrequency == Frequency.ALWAYS
    // The rows are separate list items that together look like one card.
    val square = CornerSize(0.dp)
    var shape = MaterialTheme.shapes.medium
    if (!isFirst) shape = shape.copy(topStart = square, topEnd = square)
    if (!isLast) shape = shape.copy(bottomStart = square, bottomEnd = square)
    val openHistory = LocalOpenHistory.current
    Column(Modifier.fillMaxWidth().clip(shape).background(Warm.colors.surface)) {
        Row(
            modifier = Modifier
                .alpha(if (isAvailable || isBlockedAlways) 1f else 0.5f)
                .heightIn(min = 64.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                Modifier
                    .weight(1f)
                    .clickable(onClickLabel = "Show history") { openHistory(exercise.id) }
                    .padding(start = 14.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExerciseThumbnail(exerciseName = exercise.name, modifier = Modifier.size(42.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(exercise.name, style = MaterialTheme.typography.titleSmall, color = Warm.colors.ink)
                    Text(
                        text = when {
                            isBlockedAlways -> "Won't appear yet: tick ${missingEquipment.joinToString(" and ") { it.displayName }} in your equipment"
                            !isAvailable -> "Needs ${missingEquipment.joinToString(" and ") { it.displayName }}"
                            else -> exercise.bodyPart
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isBlockedAlways) Warm.colors.record else Warm.colors.muted
                    )
                }
            }
            Text(
                "${currentFrequency.label} ›",
                Modifier.clickable(onClickLabel = "Change how often it is picked", onClick = onClick).padding(horizontal = 14.dp, vertical = 22.dp),
                style = MaterialTheme.typography.labelMedium,
                color = if (currentFrequency == null) Warm.colors.muted else Warm.colors.ink
            )
        }
        if (!isLast) HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = Warm.colors.line)
    }
}
