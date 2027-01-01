package com.example.workoutbuddy.viewmodel

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.workoutbuddy.R
import com.example.workoutbuddy.audio.AppSound
import com.example.workoutbuddy.audio.Haptics
import com.example.workoutbuddy.audio.SoundPlayer
import com.example.workoutbuddy.data.WorkoutRepository
import com.example.workoutbuddy.data.database.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Calendar

private const val PERFORMANCE_MULTIPLIER = 1.5

// Performance Score bands: a set is "on par" when actual output lands within ±5% of the
// expectation set by the user's strength/stamina scores (worth 70 points); beating the
// expectation by 20%+ earns the full 100 for that set, with linear scaling in between.
private const val ON_PAR_RATIO_LOW = 0.95
private const val ON_PAR_RATIO_HIGH = 1.05
private const val EXCEED_FULL_RATIO = 1.20
private const val ON_PAR_SCORE = 70.0

// Strength score gains are driven solely by genuine PRs on LIFT exercises, scaled by
// how much the new PR beats the previous best by (in calculateSetPerformance units).
private const val STRENGTH_PR_GAIN_FACTOR = 0.15
private const val MAX_STRENGTH_GAIN_PER_PR = 15.0

// Per-workout caps: regular (PR-driven) strength/stamina gains are capped at 3 per workout,
// plus up to +1 bonus each if the workout hits "high intensity" performance/calories at
// completion — so the absolute max either stat can move in a single workout is 4.
private const val MAX_REGULAR_GAIN_PER_WORKOUT = 3.0
private const val HIGH_INTENSITY_BONUS = 1.0
private const val HIGH_INTENSITY_RATIO_THRESHOLD = 0.65

// New-workout exercise selection: how many non-cardio exercises to pick, and how many
// of them may share the same bodyPart before the rest of the pool is preferred instead.
private const val MAIN_EXERCISES_PER_WORKOUT = 4
private const val MAX_EXERCISES_PER_BODY_PART = 2

// Workout length -> (main exercise count, cardio finisher count). 45 min is the default
// and matches the original fixed behavior (4 + 1 cardio); short workouts drop the cardio
// finisher entirely, longer ones add main exercises (full-body moves fill out the pool).
private fun workoutSizing(lengthMinutes: Int): Pair<Int, Int> = WorkoutProgressionHelper.workoutSizing(lengthMinutes)
private fun cardioWorkoutSizing(lengthMinutes: Int): Pair<Int, Int> = WorkoutProgressionHelper.cardioWorkoutSizing(lengthMinutes)
fun isTimeOnlyCardio(name: String, category: String? = null): Boolean = WorkoutPerformanceCalculator.isTimeOnlyCardio(name, category)
private fun muscleGroupsForBodyPart(bodyPart: String): List<String> = WorkoutPerformanceCalculator.muscleGroupsForBodyPart(bodyPart)
class WorkoutViewModel(
    application: Application,
    private val repository: WorkoutRepository
) : AndroidViewModel(application) {

    val soundPlayer = SoundPlayer(application)

    val isExerciseScreenOpen = MutableStateFlow(false)

    // Active Workout State
    val activeWorkout = MutableStateFlow<WorkoutEntity?>(null)
    val isWorkoutStarted = MutableStateFlow(false)
    val isTimerPaused = MutableStateFlow(false)
    val workoutDuration = MutableStateFlow(0L)
    val activeExerciseStates = MutableStateFlow<List<ActiveExerciseState>>(emptyList())

    // User Profile Flow
    private val _userProfile = MutableStateFlow<UserProfileEntity?>(null)
    val userProfile: StateFlow<UserProfileEntity?> = _userProfile.asStateFlow()
    val isProfileLoaded = MutableStateFlow(false)

    // Displayed/Animated Dial Values
    val displayedIntensity = MutableStateFlow(0.0)
    val displayedCalories = MutableStateFlow(0.0)

    // Performance Score (0-100): how the user is doing against the expectations implied by
    // their strength/stamina scores (each set's recommended values). Per completed set:
    // sub-par scales toward 0, on-par (within ±5% of expected) is 50, and exceeding
    // expectations scales up to 100 — so a perfect 100 requires beating expectations on
    // every set. Null until at least one set has been completed.
    val performanceScore: StateFlow<Int?> = combine(activeExerciseStates, userProfile) { states, profile ->
        val bodyWeight = profile?.weight ?: 70.0
        val setScores = states.flatMap { state ->
            state.sets.filter { it.isCompleted }.map { set ->
                scoreCompletedSetAgainstExpectation(set, state.exercise, bodyWeight)
            }
        }
        if (setScores.isEmpty()) null else setScores.average().let { Math.round(it).toInt() }.coerceIn(0, 100)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private fun scoreCompletedSetAgainstExpectation(
        set: WorkoutSetEntity,
        exercise: ExerciseEntity,
        bodyWeight: Double
    ): Double = WorkoutPerformanceCalculator.scoreCompletedSetAgainstExpectation(set, exercise, bodyWeight)



    fun onExerciseScreenOpened() {
        isExerciseScreenOpen.value = true
    }

    // Floating Numbers State
    val floatingNumbers = MutableStateFlow<List<FloatingNumber>>(emptyList())
    private val newlyCompletedSetIds = mutableSetOf<Long>()
    val recordBrokenCelebration = MutableStateFlow<RecordBrokenState?>(null)

    // Caches the pre-session "old record" text per (workoutId:exerciseId) the first time a PR
    // is broken during this exercise's session, so that breaking the record again with an even
    // better set later in the same session ratchets the celebration's "new record" up against
    // the original baseline, instead of chaining off the intermediate PR and firing repeatedly.
    private val celebrationBaselineForExercise = mutableMapOf<String, String>()

    // Exercise completion order (exerciseId -> order index, lower = completed earlier)
    private val exerciseCompletionOrder = MutableStateFlow<Map<Int, Int>>(emptyMap())

    // Timers State
    private var timerJob: Job? = null
    private var cooldownJob: Job? = null
    val cooldownRemaining = MutableStateFlow(0) // seconds remaining
    val cooldownDuration = MutableStateFlow(0) // total cooldown time
    val cooldownExerciseName = MutableStateFlow<String?>(null)

    // Cardio/Hold Countdown Timer State
    val countdownRemaining = MutableStateFlow(0)
    val countdownDuration = MutableStateFlow(0)
    val countdownExerciseName = MutableStateFlow<String?>(null)
    val isCountdownActive = MutableStateFlow(false)
    val isCountdownPaused = MutableStateFlow(false)
    val countdownSetId = MutableStateFlow<Long?>(null)
    private var countdownJob: Job? = null

    // History and Selection State
    val allCompletedWorkouts = repository.getAllCompletedWorkouts().stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val allExercises = repository.getAllExercises().stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val exerciseUsageStats = MutableStateFlow<Map<Int, ExerciseUsageStat>>(emptyMap())

    // Per-exercise frequency tags (exerciseId -> Frequency). Absent entry = neutral.
    val exercisePreferences = repository.getAllPreferences()
        .map { list -> list.associate { it.exerciseId to com.example.workoutbuddy.data.Frequency.fromName(it.frequency) } }
        .map { it.filterValues { freq -> freq != null }.mapValues { (_, freq) -> freq!! } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    // Raw per-muscle-group fatigue rows (muscleGroup -> entity); the Body tab's Recovery view
    // computes the live, decayed percentage from these at render time.
    val muscleGroupRecovery = repository.getAllRecoveryFlow()
        .map { list -> list.associateBy { it.muscleGroup } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    // Body tab "Results" list: only exercises logged at least once, refreshed on demand
    // when the Body screen is opened rather than continuously observed.
    val exerciseResultSummaries = MutableStateFlow<List<ExerciseResultSummary>>(emptyList())

    fun refreshExerciseResultSummaries() {
        viewModelScope.launch {
            val loggedIds = repository.getLoggedExerciseIds()
            val summaries = loggedIds.mapNotNull { exerciseId ->
                val exercise = repository.getExerciseById(exerciseId) ?: return@mapNotNull null
                val sets = repository.getCompletedSetsForExerciseOrdered(exerciseId)
                if (sets.isEmpty()) return@mapNotNull null

                // Determine best set per session according to exercise type priorities:
                // LIFT: Primary = Weight, Secondary = Reps
                // CARDIO: Primary = Distance, Secondary = Time
                // HOLDS / OTHER: Primary = Duration (Time), Secondary = Weight
                val setComparator = when (exercise.type) {
                    "LIFT" -> liftComparator(exercise)
                    "CARDIO" -> compareBy<WorkoutSetEntity> { it.distance ?: 0.0 }.thenBy { it.time ?: 0 }
                    else -> compareBy<WorkoutSetEntity> { it.time ?: 0 }.thenBy { it.weight ?: 0.0 }
                }

                val bestSetPerSession = sets.groupBy { it.workoutId }
                    .mapNotNull { (_, sessionSets) -> sessionSets.maxWithOrNull(setComparator) }

                val bestOverall = sets.maxWithOrNull(setComparator)
                val prLabel = when (exercise.type) {
                    "LIFT" -> {
                        val w = bestOverall?.weight ?: 0.0
                        val r = bestOverall?.reps ?: 0
                        if (w == 0.0 || !exercise.usesWeight) "$r reps" else "${formatDecimal(w)} kg x $r"
                    }
                    "CARDIO" -> {
                        if ((bestOverall?.distance ?: 0.0) > 0.0) "${formatDecimal(bestOverall?.distance ?: 0.0)} km"
                        else formatTime(bestOverall?.time ?: 0)
                    }
                    else -> formatTime(bestOverall?.time ?: 0)
                }

                val recent = bestSetPerSession.takeLast(3)
                val trend = if (recent.size < 2) {
                    ExerciseTrend.FLAT
                } else {
                    val comp = setComparator.compare(recent.last(), recent.first())
                    when {
                        comp > 0 -> ExerciseTrend.UP
                        comp < 0 -> ExerciseTrend.DOWN
                        else -> ExerciseTrend.FLAT
                    }
                }

                ExerciseResultSummary(exerciseId, exercise.name, prLabel, trend)
            }
            exerciseResultSummaries.value = summaries
        }
    }

    // Bodyweight lifts rank on reps alone; weighted ones on weight, then reps.
    private fun liftComparator(exercise: ExerciseEntity): Comparator<WorkoutSetEntity> =
        if (exercise.usesWeight) compareBy<WorkoutSetEntity> { it.weight ?: 0.0 }.thenBy { it.reps ?: 0 }
        else compareBy { it.reps ?: 0 }

    private fun liftLabel(exercise: ExerciseEntity, set: WorkoutSetEntity): String =
        if (exercise.usesWeight) "${formatDecimal(set.weight ?: 0.0)} kg x ${set.reps ?: 0}" else "${set.reps ?: 0} reps"

    private fun refreshExerciseUsageStats() {
        viewModelScope.launch {
            exerciseUsageStats.value = repository.getExerciseUsageStats().associateBy { it.exerciseId }
        }
    }
    val selectedDate = MutableStateFlow<Long?>(null) // date timestamp
    val workoutsForSelectedDate = MutableStateFlow<List<WorkoutEntity>>(emptyList())
    val selectedWorkoutDetail = MutableStateFlow<WorkoutDetailState?>(null)

    // Completion Dialog Summary
    val workoutSummary = MutableStateFlow<WorkoutSummaryState?>(null)

    init {
        viewModelScope.launch {
            repository.getUserProfileFlow().collect { profile ->
                _userProfile.value = profile
                isProfileLoaded.value = true
            }
        }
        viewModelScope.launch {
            repository.seedDatabaseIfEmpty()
            evaluateScoreDecay()
            loadOrGenerateActiveWorkout()
        }
        refreshExerciseUsageStats()
        
        // Listen for selected date changes to update history list
        viewModelScope.launch {
            selectedDate.collect { timestamp ->
                updateWorkoutsForSelectedDate(timestamp)
            }
        }
    }

    // --- Active Workout Logic ---

    fun loadOrGenerateActiveWorkout(forceCategory: String? = null) {
        viewModelScope.launch {
            var draft = repository.getActiveWorkoutDraft()
            
            // If user forces a category, delete current draft and start fresh
            if (forceCategory != null && draft != null && draft.category != forceCategory) {
                repository.deleteWorkout(draft.id)
                draft = null
            }

            if (draft != null) {
                activeWorkout.value = draft
                displayedIntensity.value = draft.intensityScore
                displayedCalories.value = draft.totalCalories
                workoutDuration.value = draft.durationInSeconds
                isTimerPaused.value = false
                isWorkoutStarted.value = draft.isStarted
                if (draft.isStarted) {
                    startWorkoutTimer()
                }
                loadExerciseStatesForWorkout(draft.id)
            } else {
                // Generate next workout
                val nextCategory = forceCategory ?: determineNextCategory()
                val profile = repository.getUserProfile()
                val startingStrength = profile?.strengthScore ?: 100.0
                val startingStamina = profile?.staminaScore ?: 100.0
                val newDraft = repository.createActiveWorkoutDraft(nextCategory, startingStrength, startingStamina)
                generateExercisesForWorkout(newDraft.id, nextCategory)
                
                activeWorkout.value = newDraft
                displayedIntensity.value = newDraft.intensityScore
                displayedCalories.value = newDraft.totalCalories
                workoutDuration.value = 0L
                isWorkoutStarted.value = false
                isTimerPaused.value = false
                loadExerciseStatesForWorkout(newDraft.id)
            }
        }
    }

    // Applies any score decay due since it was last checked. An unstarted draft was planned around
    // the old scores, so its targets are recalculated too (keeping the same exercises).
    private suspend fun evaluateScoreDecay() {
        val profile = repository.getUserProfile() ?: return
        val updated = WorkoutProgressionHelper.applyScoreDecay(profile, System.currentTimeMillis())
        if (updated == profile) return
        repository.saveUserProfile(updated)
        if (updated.strengthScore == profile.strengthScore && updated.staminaScore == profile.staminaScore) return

        val draft = repository.getActiveWorkoutDraft() ?: return
        if (draft.isStarted) return
        val updatedDraft = draft.copy(
            startingStrengthScore = updated.strengthScore,
            startingStaminaScore = updated.staminaScore
        )
        repository.updateWorkout(updatedDraft)
        for ((exerciseId, sets) in repository.getSetsForWorkout(draft.id).groupBy { it.exerciseId }) {
            val exercise = repository.getExerciseById(exerciseId) ?: continue
            val rec = recommendationFor(exercise, updated)
            sets.forEach { repository.updateWorkoutSet(it.withRecommendation(rec)) }
        }
        if (activeWorkout.value?.id == draft.id) {
            activeWorkout.value = updatedDraft
            loadExerciseStatesForWorkout(draft.id)
        }
    }

    private suspend fun recommendationFor(exercise: ExerciseEntity, profile: UserProfileEntity?): SetRecommendation {
        val lastSets = repository.getPreviousWorkoutSetsForExercise(exercise.id).filter { it.isCompleted }
        val lastWorkout = lastSets.firstOrNull()?.let { repository.getWorkoutById(it.workoutId) }
        return WorkoutProgressionHelper.recommendSet(
            exercise = exercise,
            lastCompletedSets = lastSets,
            lastStrengthScore = lastWorkout?.startingStrengthScore,
            lastStaminaScore = lastWorkout?.startingStaminaScore,
            strengthScore = profile?.strengthScore ?: 100.0,
            staminaScore = profile?.staminaScore ?: 100.0,
            bodyWeight = profile?.weight ?: 75.0
        )
    }

    private fun WorkoutSetEntity.withRecommendation(rec: SetRecommendation) = copy(
        recommendedWeight = rec.weight,
        recommendedReps = rec.reps,
        recommendedTime = rec.time,
        recommendedDistance = rec.distance
    )

    private suspend fun determineNextCategory(): String {
        val last5 = repository.getLast5CompletedWorkouts()
        if (last5.isEmpty()) return "PUSH"
        
        return when (last5.first().category) {
            "PUSH" -> "PULL"
            "PULL" -> "LOWER_BODY"
            "LOWER_BODY" -> "PUSH"
            else -> "PUSH"
        }
    }

    // The exercises a day of this category can draw from: main pool to cardio pool.
    private suspend fun exercisePoolsFor(category: String): Pair<List<ExerciseEntity>, List<ExerciseEntity>> {
        val allExs = repository.getAllExercises().filter { it.isNotEmpty() }.first()
        val isCardioDay = category == "CARDIO"
        val categoryExercises = if (isCardioDay) {
            // Cardio day: actual cardio exercises take the hero cardio slots; full-body moves
            // (burpees, jumping jacks, mountain climbers, deadlifts, ...) fill the rest.
            allExs.filter { it.category == "FULL_BODY" || it.bodyPart.contains("Full Body", ignoreCase = true) }
        } else {
            // Full Body exercises are valid on any day (they also serve as the filler pool
            // that lets longer workouts reach their exercise count).
            (repository.getExercisesByCategory(category) +
                allExs.filter { it.category == "FULL_BODY" || it.bodyPart.contains("Full Body", ignoreCase = true) })
                .distinctBy { it.id }
                .filter { it.type != "CARDIO" || category == "FULL_BODY" }
        }
        val cardioExercises = if (isCardioDay) {
            allExs.filter { it.category == "CARDIO" && it.type == "CARDIO" }
        } else {
            allExs.filter { it.category == "CARDIO" || (it.type == "CARDIO" && it.category != "FULL_BODY") }
        }
        return categoryExercises to cardioExercises
    }

    private suspend fun generateExercisesForWorkout(workoutId: Long, category: String) {
        // Fetch user profile for adaptive weight recommendations, and to know what equipment
        // is available so generation never picks an exercise the user has no way to do.
        val profile = repository.getUserProfile()
        val ownedEquipment = com.example.workoutbuddy.data.Equipment.parseCsv(
            profile?.equipmentOwned ?: com.example.workoutbuddy.data.Equipment.allIdsCsv
        )
        // Ceiling is set at profile creation (proxied from gym experience) or by migration, so
        // this should always resolve - MEDIUM is just a defensive fallback if it's ever unset.
        val difficultyCeiling = com.example.workoutbuddy.data.Difficulty.fromName(profile?.difficultyCeiling)
            ?: com.example.workoutbuddy.data.Difficulty.MEDIUM
        val preferences = repository.getAllPreferencesOnce()
            .associate { it.exerciseId to com.example.workoutbuddy.data.Frequency.fromName(it.frequency) }
            .filterValues { it != null }
            .mapValues { it.value!! }

        // Selection (gates + Always/Often/Less/Never weighting, applied identically to the
        // main category pool and the cardio pool) lives in selectWorkoutExercises - kept as a
        // pure function so it's unit-testable without Room/coroutines.
        val isCardioDay = category == "CARDIO"
        val lengthMinutes = profile?.workoutLengthMinutes ?: 45
        val (mainCount, cardioCount) = if (isCardioDay) {
            cardioWorkoutSizing(lengthMinutes)
        } else {
            workoutSizing(lengthMinutes)
        }
        val (categoryExercises, cardioExercises) = exercisePoolsFor(category)

        val exerciseIdsToUse = selectWorkoutExercises(
            categoryPool = categoryExercises,
            cardioPool = cardioExercises,
            ownedEquipment = ownedEquipment,
            difficultyCeiling = difficultyCeiling,
            preferences = preferences,
            count = mainCount,
            maxPerBodyPart = if (isCardioDay) Int.MAX_VALUE else MAX_EXERCISES_PER_BODY_PART,
            cardioCount = cardioCount
        ).toMutableList()

        val setsToInsert = mutableListOf<WorkoutSetEntity>()
        for (exerciseId in exerciseIdsToUse) {
            val exercise = repository.getExerciseById(exerciseId) ?: continue
            val rec = recommendationFor(exercise, profile)
            val targetSets = if (exercise.type == "CARDIO") 1 else 3
            for (setNum in 1..targetSets) {
                setsToInsert.add(
                    WorkoutSetEntity(workoutId = workoutId, exerciseId = exerciseId, setNumber = setNum).withRecommendation(rec)
                )
            }
        }
        repository.insertWorkoutSets(setsToInsert)
    }

    private suspend fun loadExerciseStatesForWorkout(workoutId: Long) {
        val sets = repository.getSetsForWorkout(workoutId)
        val exerciseIds = sets.map { it.exerciseId }.distinct()
        
        val states = mutableListOf<ActiveExerciseState>()
        for (exerciseId in exerciseIds) {
            val exercise = repository.getExerciseById(exerciseId) ?: continue
            val exerciseSets = sets.filter { it.exerciseId == exerciseId }
            
            // Best lift representation
            val bestSet = repository.getBestLiftSet(exercise)
            val bestDistanceSet = repository.getBestDistanceSetForExercise(exerciseId)
            val bestTimeSet = repository.getBestTimeSetForExercise(exerciseId)
            
            val bestText = when (exercise.type) {
                "LIFT" -> {
                    if (bestSet != null) {
                        val reps = bestSet.reps ?: 0
                        val weight = bestSet.weight ?: 0.0
                        if (weight == 0.0 || !exercise.usesWeight) "BEST ${reps} reps" else "BEST ${reps}x${formatDecimal(weight)}kg"
                    } else {
                        "BEST None"
                    }
                }
                "CARDIO" -> {
                    if (isTimeOnlyCardio(exercise.name, exercise.category)) {
                        if (bestTimeSet != null) {
                            "BEST ${formatTime(bestTimeSet.time ?: 0)}"
                        } else {
                            "BEST None"
                        }
                    } else {
                        if (bestDistanceSet != null) {
                            val dist = bestDistanceSet.distance ?: 0.0
                            val incl = (bestDistanceSet.inclinePct ?: 0.0).toInt()
                            "BEST ${formatDecimal(dist)}km at $incl%"
                        } else {
                            "BEST None"
                        }
                    }
                }
                "HOLD" -> {
                    if (bestTimeSet != null) {
                        "BEST ${formatTime(bestTimeSet.time ?: 0)}"
                    } else {
                        "BEST None"
                    }
                }
                else -> ""
            }

            // Previous lift representation
            val prevSets = repository.getPreviousWorkoutSetsForExercise(exerciseId)
            val lastCompletedSet = prevSets.filter { it.isCompleted }.maxByOrNull { 
                if (exercise.isBodyweightLift) (it.reps ?: 0).toDouble()
                else if (exercise.type == "LIFT") it.weight ?: 0.0
                else if (exercise.type == "CARDIO") it.distance ?: 0.0 
                else (it.time ?: 0).toDouble()
            } ?: prevSets.firstOrNull()

            val prevText = if (lastCompletedSet != null) {
                when (exercise.type) {
                    "LIFT" -> {
                        val reps = lastCompletedSet.reps ?: lastCompletedSet.recommendedReps ?: 0
                        val weight = lastCompletedSet.weight ?: lastCompletedSet.recommendedWeight ?: 0.0
                        if (weight == 0.0 || !exercise.usesWeight) "LAST ${reps} reps" else "LAST ${reps}x${formatDecimal(weight)}kg"
                    }
                    "CARDIO" -> {
                        val time = lastCompletedSet.time ?: lastCompletedSet.recommendedTime ?: 0
                        val dist = lastCompletedSet.distance ?: lastCompletedSet.recommendedDistance ?: 0.0
                        val incl = (lastCompletedSet.inclinePct ?: 0.0).toInt()
                        if (isTimeOnlyCardio(exercise.name, exercise.category)) {
                            "LAST ${formatTime(time)}"
                        } else {
                            "LAST ${formatDecimal(dist)}km at $incl%"
                        }
                    }
                    "HOLD" -> {
                        val time = lastCompletedSet.time ?: lastCompletedSet.recommendedTime ?: 0
                        "LAST ${formatTime(time)}"
                    }
                    else -> ""
                }
            } else {
                "LAST None"
            }

            states.add(
                ActiveExerciseState(
                    exercise = exercise,
                    sets = exerciseSets,
                    bestLiftText = bestText,
                    prevLiftText = prevText
                )
            )
        }

        // Sort: completed exercises (in completion order) first, then uncompleted in original order
        val completionOrder = exerciseCompletionOrder.value
        val sorted = states.sortedWith(Comparator { a, b ->
            val aCompleted = a.sets.isNotEmpty() && a.sets.all { it.isCompleted }
            val bCompleted = b.sets.isNotEmpty() && b.sets.all { it.isCompleted }
            when {
                aCompleted && bCompleted -> {
                    val aOrder = completionOrder[a.exercise.id] ?: Int.MAX_VALUE
                    val bOrder = completionOrder[b.exercise.id] ?: Int.MAX_VALUE
                    aOrder.compareTo(bOrder)
                }
                aCompleted -> -1
                bCompleted -> 1
                else -> 0
            }
        })
        activeExerciseStates.value = sorted
    }

    // --- Workout Ticker Timer ---

    fun startWorkout() {
        isWorkoutStarted.value = true
        isTimerPaused.value = false
        startWorkoutTimer()
        activeWorkout.value?.let {
            viewModelScope.launch {
                val updated = it.copy(isStarted = true)
                repository.updateWorkout(updated)
                activeWorkout.value = updated
            }
        }
    }

    fun toggleWorkoutTimer() {
        if (!isWorkoutStarted.value) return
        if (isTimerPaused.value) {
            isTimerPaused.value = false
            startWorkoutTimer()
        } else {
            isTimerPaused.value = true
            timerJob?.cancel()
            timerJob = null
        }
    }

    private fun startWorkoutTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive) {
                delay(1000)
                workoutDuration.value += 1
                // Periodically save duration in draft
                activeWorkout.value?.let {
                    repository.updateWorkout(it.copy(durationInSeconds = workoutDuration.value))
                }
            }
        }
    }

    // --- Logging & Set Updates ---

    // Typing in a set, logging it and finishing the workout each read, change and save the same
    // rows. They run one at a time so none of them overwrites another with stale values.
    private val setEdits = Mutex()

    private fun launchSetEdit(block: suspend () -> Unit) {
        viewModelScope.launch { setEdits.withLock { block() } }
    }

    fun updateSetValues(
        setId: Long,
        weight: Double?,
        reps: Int?,
        time: Int?,
        distance: Double?,
        inclinePct: Double? = null
    ) {
        launchSetEdit {
            val states = activeExerciseStates.value
            for (state in states) {
                val match = state.sets.find { it.id == setId }
                if (match != null) {
                    // Also clears weights left on sets planned before the exercise became reps-only.
                    val loggedWeight = if (state.exercise.isBodyweightLift) 0.0 else weight
                    val updatedSet = match.copy(
                        weight = loggedWeight,
                        reps = reps,
                        time = time,
                        distance = distance,
                        inclinePct = inclinePct
                    )
                    repository.updateWorkoutSet(updatedSet)

                    // Cascade values to subsequent sets that haven't been completed yet —
                    // completed sets reflect what the user actually did and shouldn't be overwritten.
                    val setsToUpdate = state.sets.filter { s ->
                        s.setNumber > match.setNumber && !s.isCompleted
                    }
                    for (cascadeSet in setsToUpdate) {
                        repository.updateWorkoutSet(cascadeSet.copy(
                            weight = loggedWeight,
                            reps = reps,
                            time = time,
                            distance = distance,
                            inclinePct = inclinePct
                        ))
                    }

                    val activeId = activeWorkout.value?.id ?: return@launchSetEdit
                    reevaluatePRsForExercise(activeId, match.exerciseId)
                    loadExerciseStatesForWorkout(activeId)
                    recalculateActiveWorkoutIntensity()
                    break
                }
            }
        }
    }

    fun toggleSetCompletion(
        setId: Long,
        isCompleted: Boolean,
        weight: Double? = null,
        reps: Int? = null,
        time: Int? = null,
        distance: Double? = null,
        inclinePct: Double? = null
    ) {
        launchSetEdit {
            val activeId = activeWorkout.value?.id ?: return@launchSetEdit
            val states = activeExerciseStates.value
            
            for (state in states) {
                val match = state.sets.find { it.id == setId }
                if (match != null) {
                    if (isCompleted) {
                        newlyCompletedSetIds.add(setId)
                        soundPlayer.play(AppSound.TICK)
                        Haptics.tick(getApplication())
                    } else {
                        newlyCompletedSetIds.remove(setId)
                    }

                    var finalWeight = if (state.exercise.isBodyweightLift) 0.0 else weight ?: match.weight
                    var finalReps = reps ?: match.reps
                    var finalTime = time ?: match.time
                    var finalDistance = distance ?: match.distance
                    val finalIncline = inclinePct ?: match.inclinePct

                    if (isCompleted) {
                        if (finalWeight == null) finalWeight = match.recommendedWeight
                        if (finalReps == null) finalReps = match.recommendedReps
                        if (finalTime == null) finalTime = match.recommendedTime
                        if (finalDistance == null) finalDistance = match.recommendedDistance
                    }

                    val updatedSet = match.copy(
                        isCompleted = isCompleted, 
                        weight = finalWeight,
                        reps = finalReps,
                        time = finalTime,
                        distance = finalDistance,
                        inclinePct = finalIncline
                    )
                    repository.updateWorkoutSet(updatedSet)

                    if (isCompleted) {
                        val subsequentSets = repository.getSetsForWorkout(activeId)
                            .filter { it.exerciseId == match.exerciseId && it.setNumber > match.setNumber && !it.isCompleted }
                        for (s in subsequentSets) {
                            var changed = false
                            var newRecWeight = s.recommendedWeight
                            var newWeight = s.weight
                            var newRecReps = s.recommendedReps
                            var newReps = s.reps
                            var newRecTime = s.recommendedTime
                            var newTime = s.time
                            var newRecDistance = s.recommendedDistance
                            var newDistance = s.distance

                            if (finalWeight != null && finalWeight > (s.weight ?: s.recommendedWeight ?: 0.0)) {
                                newRecWeight = finalWeight
                                newWeight = finalWeight
                                changed = true
                            }
                            if (finalReps != null && finalReps > (s.reps ?: s.recommendedReps ?: 0)) {
                                newRecReps = finalReps
                                newReps = finalReps
                                changed = true
                            }
                            if (finalTime != null && finalTime > (s.time ?: s.recommendedTime ?: 0)) {
                                newRecTime = finalTime
                                newTime = finalTime
                                changed = true
                            }
                            if (finalDistance != null && finalDistance > (s.distance ?: s.recommendedDistance ?: 0.0)) {
                                newRecDistance = finalDistance
                                newDistance = finalDistance
                                changed = true
                            }

                            if (changed) {
                                repository.updateWorkoutSet(s.copy(
                                    recommendedWeight = newRecWeight,
                                    weight = newWeight,
                                    recommendedReps = newRecReps,
                                    reps = newReps,
                                    recommendedTime = newRecTime,
                                    time = newTime,
                                    recommendedDistance = newRecDistance,
                                    distance = newDistance
                                ))
                            }
                        }
                    }

                    // Snapshot the pre-existing best set BEFORE reevaluation overwrites it,
                    // so we can measure the PR margin (how much this set beat the old best by).
                    val pastBestSetForScoring = if (state.exercise.type == "LIFT") {
                        repository.getBestLiftSet(state.exercise)
                    } else null

                    reevaluatePRsForExercise(activeId, match.exerciseId)
                    if (isCompleted) {
                        applyFatigue(match, state.exercise)
                    }
                    loadExerciseStatesForWorkout(activeId)

                    var exerciseCompletedNow = false
                    var exerciseIntensityPoints = 0

                    // Track exercise completion order for sorting
                    if (isCompleted) {
                        val wasCompletedBefore = state.sets.isNotEmpty() && state.sets.all { it.isCompleted }
                        val setsAfterUpdate = repository.getSetsForWorkout(activeId)
                            .filter { it.exerciseId == state.exercise.id }
                        val allSetsCompleted = setsAfterUpdate.isNotEmpty() && setsAfterUpdate.all { it.isCompleted }
                        
                        if (allSetsCompleted) {
                            val currentOrder = exerciseCompletionOrder.value.toMutableMap()
                            if (!currentOrder.containsKey(state.exercise.id)) {
                                currentOrder[state.exercise.id] = currentOrder.size
                                exerciseCompletionOrder.value = currentOrder
                            }
                            
                            if (!wasCompletedBefore) {
                                exerciseCompletedNow = true
                                val profile = repository.getUserProfile()
                                val userBodyWeight = profile?.weight ?: 70.0
                                val totalExerciseSO = setsAfterUpdate.sumOf { set ->
                                    calculateSetPerformance(
                                        exerciseName = state.exercise.name,
                                        weight = set.weight,
                                        reps = set.reps,
                                        time = set.time,
                                        distance = set.distance,
                                        exerciseType = state.exercise.type,
                                        userBodyWeight = userBodyWeight,
                                        inclinePct = set.inclinePct
                                    )
                                }
                                exerciseIntensityPoints = Math.round(totalExerciseSO).toInt()
                            }
                        }

                        // Update global Strength Score and Stamina Score of user
                        val profile = repository.getUserProfile()
                        if (profile != null) {
                            val perf = calculateSetPerformance(
                                exerciseName = state.exercise.name,
                                weight = finalWeight,
                                reps = finalReps,
                                time = finalTime,
                                distance = finalDistance,
                                exerciseType = state.exercise.type,
                                userBodyWeight = profile.weight,
                                inclinePct = finalIncline
                            )
                            val oldStr = profile.strengthScore
                            val oldStamina = profile.staminaScore

                            // Cap regular (non-bonus) gains at 3 per workout — the bonus point
                            // for hitting high intensity is applied separately at completion.
                            val startingStrength = activeWorkout.value?.startingStrengthScore ?: oldStr
                            val startingStamina = activeWorkout.value?.startingStaminaScore ?: oldStamina
                            val maxStrengthThisWorkout = startingStrength + MAX_REGULAR_GAIN_PER_WORKOUT
                            val maxStaminaThisWorkout = startingStamina + MAX_REGULAR_GAIN_PER_WORKOUT

                            // Strength is a genuine reflection of lifting ability: it only moves
                            // when a LIFT set sets a new PR for that exercise, scaled by how much
                            // the new PR beats the previous best by. Non-PR lifts, cardio, and
                            // holds never touch strength.
                            val updatedSetIsPR = repository.getSetsForWorkout(activeId)
                                .firstOrNull { it.id == setId }?.isPR == true

                            val newStr = if (state.exercise.type == "LIFT" && updatedSetIsPR) {
                                val pastBestPerf = pastBestSetForScoring?.let { past ->
                                    calculateSetPerformance(
                                        exerciseName = state.exercise.name,
                                        weight = if (state.exercise.usesWeight) past.weight else 0.0,
                                        reps = past.reps,
                                        time = past.time,
                                        distance = past.distance,
                                        exerciseType = state.exercise.type,
                                        userBodyWeight = profile.weight,
                                        inclinePct = past.inclinePct
                                    )
                                } ?: 0.0
                                val prMargin = (perf - pastBestPerf).coerceAtLeast(0.0)
                                val gain = (STRENGTH_PR_GAIN_FACTOR * prMargin).coerceAtMost(MAX_STRENGTH_GAIN_PER_PR)
                                (oldStr + gain).coerceAtMost(maxStrengthThisWorkout)
                            } else {
                                oldStr
                            }

                            // Stamina is earned through cardio and holds (both endurance-based);
                            // lift sets only nudge it negligibly.
                            val newStamina = (if (state.exercise.type == "CARDIO" || state.exercise.type == "HOLD") {
                                if (perf > oldStamina) oldStamina + 0.02 * (perf - oldStamina) + 1.0 else oldStamina + 1.0
                            } else {
                                if (perf > oldStamina) oldStamina + 0.001 * (perf - oldStamina) + 0.1 else oldStamina + 0.1
                            }).coerceAtMost(maxStaminaThisWorkout)

                            repository.saveUserProfile(
                                profile.copy(
                                    strengthScore = newStr.coerceIn(30.0, 999.0),
                                    staminaScore = newStamina.coerceIn(30.0, 999.0)
                                )
                            )
                        }
                    } else {
                        // Un-completing: remove from order map
                        val currentOrder = exerciseCompletionOrder.value.toMutableMap()
                        currentOrder.remove(state.exercise.id)
                        exerciseCompletionOrder.value = currentOrder
                    }

                    // Trigger Cooldown Timer if set is marked complete
                    if (isCompleted) {
                        triggerCooldown(state.exercise)
                    }
                    recalculateActiveWorkoutIntensity()
                    break
                }
            }
        }
    }

    private fun recalculateActiveWorkoutIntensity() {
        val activeId = activeWorkout.value?.id ?: return
        viewModelScope.launch {
            val profile = repository.getUserProfile()
            val userBodyWeight = profile?.weight ?: 70.0
            updateWorkoutIntensity(activeId, userBodyWeight)
        }
    }

    private suspend fun updateWorkoutIntensity(workoutId: Long, userBodyWeight: Double) {
        val workout = repository.getWorkoutById(workoutId) ?: return
        val sets = repository.getSetsForWorkout(workoutId)
        val exerciseIds = sets.map { it.exerciseId }.distinct()
        var totalIntensity = 0.0
        var totalCalories = 0.0
        for (exerciseId in exerciseIds) {
            val exercise = repository.getExerciseById(exerciseId) ?: continue
            val exerciseSets = sets.filter { it.exerciseId == exerciseId && it.isCompleted }
            for (set in exerciseSets) {
                val performance = calculateSetPerformance(
                    exerciseName = exercise.name,
                    weight = set.weight,
                    reps = set.reps,
                    time = set.time,
                    distance = set.distance,
                    exerciseType = exercise.type,
                    userBodyWeight = userBodyWeight,
                    inclinePct = set.inclinePct
                )
                totalIntensity += performance

                // Calorie calculation
                when (exercise.type) {
                    "LIFT" -> {
                        val w = set.weight ?: 0.0
                        val r = set.reps ?: 0
                        totalCalories += if (w == 0.0) {
                            (r * 0.2) + 3.0
                        } else {
                            (w * r * 0.05) + 3.0
                        }
                    }
                    "CARDIO" -> {
                        val durationMin = (set.time ?: 0) / 60.0
                        val distance = set.distance ?: 0.0
                        totalCalories += when {
                            exercise.name.contains("Running", ignoreCase = true) -> 75.0 * distance * (1.0 + (set.inclinePct ?: 0.0) * 0.10)
                            exercise.name.contains("Walking", ignoreCase = true) -> 40.0 * distance * (1.0 + (set.inclinePct ?: 0.0) * 0.12)
                            exercise.name.contains("Cycling", ignoreCase = true) -> 30.0 * distance * (1.0 + (set.inclinePct ?: 0.0) * 0.08)
                            exercise.name.contains("Elliptical", ignoreCase = true) -> 7.0 * durationMin
                            else -> exercise.calorieBurnRate * durationMin
                        }
                    }
                    "HOLD" -> {
                        val durationSec = set.time ?: 0
                        totalCalories += durationSec * 0.15
                    }
                }
            }
        }
        val updatedWorkout = workout.copy(
            intensityScore = totalIntensity,
            totalCalories = totalCalories
        )
        repository.updateWorkout(updatedWorkout)
        
        // Update activeWorkout flow if applicable
        activeWorkout.value?.let {
            if (it.id == workoutId) {
                activeWorkout.value = updatedWorkout
            }
        }

        if (!isExerciseScreenOpen.value) {
            displayedIntensity.value = totalIntensity
            displayedCalories.value = totalCalories
        }
    }

    // --- Cooldown Timer ---

    private fun startCooldownJob() {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            while (cooldownRemaining.value > 0) {
                delay(1000)
                cooldownRemaining.value -= 1
                if (cooldownRemaining.value in 1..3) {
                    soundPlayer.play(AppSound.TICK)
                }
            }
            playBeep(isRestTimer = true)
            cooldownExerciseName.value = null
        }
    }

    private fun triggerCooldown(exercise: ExerciseEntity) {
        if (_userProfile.value?.restTimerEnabled == false) return
        val duration = when (exercise.impactLevel) {
            "HEAVY" -> 180 // 3 min
            "HIGH" -> 120 // 2 min
            "MEDIUM" -> 60 // 1 min
            "LOW" -> 30  // 30 sec
            else -> 60
        }
        
        cooldownExerciseName.value = exercise.name
        cooldownDuration.value = duration
        cooldownRemaining.value = duration
        startCooldownJob()
    }

    fun skipCooldown() {
        cooldownJob?.cancel()
        cooldownRemaining.value = 0
        cooldownExerciseName.value = null
    }

    // --- Cardio/Hold Countdown Timer ---

    private fun startCountdownJob() {
        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            while (countdownRemaining.value > 0) {
                delay(1000)
                if (!isCountdownPaused.value) {
                    countdownRemaining.value -= 1
                    if (countdownRemaining.value in 1..3) {
                        soundPlayer.play(AppSound.TICK)
                    }
                }
            }
            onCountdownComplete()
        }
    }

    fun startCountdown(setId: Long, exerciseName: String, durationSeconds: Int) {
        countdownSetId.value = setId
        countdownExerciseName.value = exerciseName
        countdownDuration.value = durationSeconds
        countdownRemaining.value = durationSeconds
        isCountdownActive.value = true
        isCountdownPaused.value = false
        startCountdownJob()
    }

    private fun onCountdownComplete() {
        playBeep(isRestTimer = false)
        isCountdownActive.value = false
        countdownExerciseName.value = null
        val setId = countdownSetId.value
        countdownSetId.value = null
        isCountdownPaused.value = false
        
        if (setId != null) {
            toggleSetCompletion(setId, true)
        }
    }

    fun toggleCountdownPause() {
        isCountdownPaused.value = !isCountdownPaused.value
    }

    fun completeCountdownEarly() {
        val setId = countdownSetId.value
        val planned = countdownDuration.value
        val elapsed = planned - countdownRemaining.value
        
        countdownJob?.cancel()
        isCountdownActive.value = false
        countdownExerciseName.value = null
        countdownSetId.value = null
        isCountdownPaused.value = false
        
        if (setId != null && elapsed > 0) {
            val set = activeExerciseStates.value.flatMap { it.sets }.find { it.id == setId }
            // Only part of the planned time was done, so credit the same share of the suggested
            // distance. A distance the user typed in themselves is kept as is.
            val distance = set?.distance?.takeIf { it != set.recommendedDistance } ?: set?.recommendedDistance?.let {
                Math.round(it * elapsed / planned * 100) / 100.0
            }
            toggleSetCompletion(setId, true, time = elapsed, distance = distance)
        }
    }

    // Stops every workout-related timer (rest/cooldown, exercise countdown, and the overall
    // workout duration ticker) so nothing keeps running in the background once a workout ends.
    private fun stopAllWorkoutTimers() {
        cooldownJob?.cancel()
        cooldownRemaining.value = 0
        cooldownExerciseName.value = null

        countdownJob?.cancel()
        isCountdownActive.value = false
        countdownExerciseName.value = null
        countdownSetId.value = null
        isCountdownPaused.value = false

        timerJob?.cancel()
    }

    fun cancelCountdown() {
        countdownJob?.cancel()
        isCountdownActive.value = false
        countdownExerciseName.value = null
        countdownSetId.value = null
        isCountdownPaused.value = false
    }

    // --- Audio Player ---

    private fun playBeep(isRestTimer: Boolean) {
        Haptics.success(getApplication())
        soundPlayer.play(if (isRestTimer) AppSound.REST_TIMER_END else AppSound.TIMER_END)
    }

    override fun onCleared() {
        super.onCleared()
        soundPlayer.release()
    }

    // --- Completing Workout ---

    fun completeWorkout() {
        stopAllWorkoutTimers()
        launchSetEdit {
            val workout = activeWorkout.value ?: return@launchSetEdit
            val states = activeExerciseStates.value
            val allSets = states.flatMap { it.sets }
            val completedSets = allSets.filter { it.isCompleted }

            if (completedSets.isNotEmpty()) {
                soundPlayer.play(AppSound.SUCCESS_DING)
                Haptics.success(getApplication())
            }

            if (completedSets.isEmpty()) {
                // If nothing completed, just delete/discard draft
                repository.deleteWorkout(workout.id)
                activeWorkout.value = null
                isWorkoutStarted.value = false
                loadOrGenerateActiveWorkout()
                return@launchSetEdit
            }

            // Calculations
            var totalCalories = 0.0
            var totalSteps = 0
            var prCount = 0
            var totalVolumeKg = 0.0

            for (state in states) {
                val exercise = state.exercise
                val exerciseSets = state.sets.filter { it.isCompleted }
                
                for (set in exerciseSets) {
                    if (set.isPR) prCount++

                    // Calorie calculations
                    when (exercise.type) {
                        "LIFT" -> {
                            val w = if (exercise.usesWeight) set.weight ?: 0.0 else 0.0
                            val r = set.reps ?: 0
                            totalVolumeKg += w * r
                            totalCalories += if (w == 0.0) {
                                (r * 0.2) + 3.0
                            } else {
                                (w * r * 0.05) + 3.0
                            }
                        }
                        "CARDIO" -> {
                            val durationMin = (set.time ?: 0) / 60.0
                            val distance = set.distance ?: 0.0
                            totalCalories += when {
                                exercise.name.contains("Running", ignoreCase = true) -> 75.0 * distance * (1.0 + (set.inclinePct ?: 0.0) * 0.10)
                                exercise.name.contains("Walking", ignoreCase = true)  -> 40.0 * distance * (1.0 + (set.inclinePct ?: 0.0) * 0.12)
                                exercise.name.contains("Cycling", ignoreCase = true)  -> 30.0 * distance * (1.0 + (set.inclinePct ?: 0.0) * 0.08)
                                exercise.name.contains("Elliptical", ignoreCase = true) -> 7.0 * durationMin
                                else -> exercise.calorieBurnRate * durationMin
                            }

                            // Steps calculations
                            totalSteps += when {
                                exercise.name.contains("Running", ignoreCase = true) -> (distance * 1250).toInt()
                                exercise.name.contains("Walking", ignoreCase = true) -> (distance * 1300).toInt()
                                exercise.name.contains("Elliptical", ignoreCase = true) -> ((set.time ?: 0) * 2.0).toInt()
                                else -> 0
                            }
                        }
                        "HOLD" -> {
                            val durationSec = set.time ?: 0
                            totalCalories += durationSec * 0.15 // 9 kcal per min
                        }
                    }
                }
            }
            // Stop timers
            timerJob?.cancel()
            cooldownJob?.cancel()
            cooldownExerciseName.value = null

            // Delete all uncompleted sets for this workout from the database
            allSets.filter { !it.isCompleted }.forEach {
                repository.deleteWorkoutSet(it.id)
            }

            // High-intensity bonus: +1 to the relevant stat if this workout hit "high" on the
            // performance dial (-> strength) or the calorie-burn dial (-> stamina), using the
            // same ratio-to-target and HIGH threshold as the dials shown on this screen.
            val totalSetsCount = allSets.size.coerceAtLeast(1)
            val targetPerformanceScore = workout.startingStrengthScore * totalSetsCount
            val targetCalories = totalSetsCount * 20.0 + 100.0
            val performanceRatio = if (targetPerformanceScore > 0.0) workout.intensityScore / targetPerformanceScore else 0.0
            val caloriesRatio = if (targetCalories > 0.0) totalCalories / targetCalories else 0.0
            val hitHighPerformance = performanceRatio >= HIGH_INTENSITY_RATIO_THRESHOLD
            val hitHighCalories = caloriesRatio >= HIGH_INTENSITY_RATIO_THRESHOLD

            // Finishing a workout restarts the decay clock for whichever scores it trained.
            val trainedTypes = states.filter { s -> s.sets.any { it.isCompleted } }.map { it.exercise.type }.toSet()
            val completedAt = System.currentTimeMillis()
            var profileBeforeCompletion = repository.getUserProfile()?.let { p ->
                p.copy(
                    lastStrengthActivityAt = if ("LIFT" in trainedTypes) completedAt else p.lastStrengthActivityAt,
                    lastStaminaActivityAt = if ("CARDIO" in trainedTypes || "HOLD" in trainedTypes) completedAt else p.lastStaminaActivityAt
                ).also { repository.saveUserProfile(it) }
            }
            if (profileBeforeCompletion != null && (hitHighPerformance || hitHighCalories)) {
                val bonusedProfile = profileBeforeCompletion.copy(
                    strengthScore = if (hitHighPerformance) (profileBeforeCompletion.strengthScore + HIGH_INTENSITY_BONUS).coerceIn(30.0, 999.0) else profileBeforeCompletion.strengthScore,
                    staminaScore = if (hitHighCalories) (profileBeforeCompletion.staminaScore + HIGH_INTENSITY_BONUS).coerceIn(30.0, 999.0) else profileBeforeCompletion.staminaScore
                )
                repository.saveUserProfile(bonusedProfile)
                profileBeforeCompletion = bonusedProfile
            }

            // Capture strength and stamina delta before/after (now includes the bonus, if any)
            val currentStrength = profileBeforeCompletion?.strengthScore ?: 0.0
            val currentStamina = profileBeforeCompletion?.staminaScore ?: 0.0
            val strengthDelta = (currentStrength - workout.startingStrengthScore).coerceAtLeast(0.0)
            val staminaDelta = (currentStamina - workout.startingStaminaScore).coerceAtLeast(0.0)

            val finalWorkout = workout.copy(
                isCompleted = true,
                totalCalories = totalCalories,
                totalSteps = totalSteps,
                prCount = prCount,
                durationInSeconds = workoutDuration.value,
                totalVolumeKg = totalVolumeKg,
                date = System.currentTimeMillis(), // save completion date
                strengthGain = strengthDelta,
                staminaGain = staminaDelta
            )
            repository.updateWorkout(finalWorkout)

            // Trigger summary overlay
            workoutSummary.value = WorkoutSummaryState(
                workoutId = finalWorkout.id,
                category = finalWorkout.category,
                totalCalories = totalCalories,
                totalSteps = totalSteps,
                prCount = prCount,
                durationInSeconds = workoutDuration.value,
                totalVolumeKg = totalVolumeKg,
                strengthScoreDelta = strengthDelta,
                staminaScoreDelta = staminaDelta
            )

            // Clear state and prep next
            activeWorkout.value = null
            isWorkoutStarted.value = false
            isTimerPaused.value = false
            workoutDuration.value = 0L
            activeExerciseStates.value = emptyList()
            exerciseCompletionOrder.value = emptyMap()

            loadOrGenerateActiveWorkout()
            refreshExerciseUsageStats()
        }
    }

    fun updateCompletedWorkoutDuration(workoutId: Long, durationSeconds: Long) {
        viewModelScope.launch {
            val workout = repository.getWorkoutById(workoutId)
            if (workout != null) {
                val updated = workout.copy(durationInSeconds = durationSeconds)
                repository.updateWorkout(updated)
                // Refresh summary state if currently displayed
                workoutSummary.value?.let { currentSummary ->
                    if (currentSummary.workoutId == workoutId) {
                        workoutSummary.value = currentSummary.copy(durationInSeconds = durationSeconds)
                    }
                }
            }
        }
    }

    fun dismissSummary() {
        workoutSummary.value = null
    }

    // --- Workout Log / History Logic ---

    private fun updateWorkoutsForSelectedDate(timestamp: Long?) {
        viewModelScope.launch {
            if (timestamp == null) {
                workoutsForSelectedDate.value = emptyList()
                return@launch
            }
            
            // Get range for start and end of that date
            val calendar = Calendar.getInstance()
            calendar.timeInMillis = timestamp
            calendar.set(Calendar.HOUR_OF_DAY, 0)
            calendar.set(Calendar.MINUTE, 0)
            calendar.set(Calendar.SECOND, 0)
            calendar.set(Calendar.MILLISECOND, 0)
            val startOfDay = calendar.timeInMillis
            
            calendar.set(Calendar.HOUR_OF_DAY, 23)
            calendar.set(Calendar.MINUTE, 59)
            calendar.set(Calendar.SECOND, 59)
            calendar.set(Calendar.MILLISECOND, 999)
            val endOfDay = calendar.timeInMillis
            
            val workouts = repository.getCompletedWorkoutsForDate(startOfDay, endOfDay)
            workoutsForSelectedDate.value = workouts
        }
    }

    fun loadWorkoutDetail(workoutId: Long) {
        viewModelScope.launch {
            val workout = repository.getAllCompletedWorkouts().first().find { it.id == workoutId } ?: return@launch
            val sets = repository.getSetsForWorkout(workoutId)
            
            val detailsList = mutableListOf<ExerciseDetailState>()
            val exerciseIds = sets.map { it.exerciseId }.distinct()
            for (exerciseId in exerciseIds) {
                val exercise = repository.getExerciseById(exerciseId) ?: continue
                val exerciseSets = sets.filter { it.exerciseId == exerciseId }
                detailsList.add(ExerciseDetailState(exercise, exerciseSets))
            }
            
            // Calculate muscle group impacts
            val muscleImpacts = mutableMapOf<String, Double>()
            for (detail in detailsList) {
                val exercise = detail.exercise
                val completedCount = detail.sets.filter { it.isCompleted }.size.toDouble()
                if (completedCount == 0.0) continue
                
                // Primary muscle group gets 1.0 points per set, secondary groups get fractional
                val bodyPart = exercise.bodyPart
                muscleImpacts[bodyPart] = (muscleImpacts[bodyPart] ?: 0.0) + (completedCount * 1.0)
                
                // Add secondary targets based on standard splits
                when (exercise.name) {
                    "Barbell Bench Press", "Dumbbell Bench Press" -> {
                        muscleImpacts["Triceps"] = (muscleImpacts["Triceps"] ?: 0.0) + (completedCount * 0.5)
                        muscleImpacts["Shoulders"] = (muscleImpacts["Shoulders"] ?: 0.0) + (completedCount * 0.3)
                    }
                    "Barbell Overhead Press", "Dumbbell Shoulder Press" -> {
                        muscleImpacts["Triceps"] = (muscleImpacts["Triceps"] ?: 0.0) + (completedCount * 0.4)
                        muscleImpacts["Core"] = (muscleImpacts["Core"] ?: 0.0) + (completedCount * 0.2)
                    }
                    "Barbell Deadlift" -> {
                        muscleImpacts["Legs"] = (muscleImpacts["Legs"] ?: 0.0) + (completedCount * 0.8) // hamstrings
                        muscleImpacts["Core"] = (muscleImpacts["Core"] ?: 0.0) + (completedCount * 0.3)
                    }
                    "Barbell Row", "Dumbbell Row" -> {
                        muscleImpacts["Arms"] = (muscleImpacts["Arms"] ?: 0.0) + (completedCount * 0.5) // biceps
                    }
                    "Pull-ups", "Chin-ups" -> {
                        muscleImpacts["Arms"] = (muscleImpacts["Arms"] ?: 0.0) + (completedCount * 0.6) // biceps
                    }
                    else -> {
                        // Catches all squat variants (the seeded name is "Barbell Back Squat",
                        // not "Barbell Squat" - exact-match would silently never fire).
                        if (exercise.name.contains("Squat", ignoreCase = true)) {
                            muscleImpacts["Core"] = (muscleImpacts["Core"] ?: 0.0) + (completedCount * 0.3)
                        }
                        if (exercise.name == "Running" || exercise.name == "Walking" || exercise.name == "Cycling") {
                            muscleImpacts["Cardio"] = (muscleImpacts["Cardio"] ?: 0.0) + (completedCount * 1.0)
                        }
                    }
                }
            }

            selectedWorkoutDetail.value = WorkoutDetailState(
                workout = workout,
                exerciseDetails = detailsList,
                muscleImpacts = muscleImpacts.toList().sortedByDescending { it.second }
            )
        }
    }

    fun closeWorkoutDetail() {
        selectedWorkoutDetail.value = null
    }

    fun deleteCompletedWorkout(workoutId: Long) {
        viewModelScope.launch {
            val workout = repository.getWorkoutById(workoutId)
            if (workout != null) {
                val profile = repository.getUserProfile()
                if (profile != null) {
                    val reversedStrength = (profile.strengthScore - workout.strengthGain).coerceAtLeast(30.0)
                    val reversedStamina = (profile.staminaScore - workout.staminaGain).coerceAtLeast(30.0)
                    repository.saveUserProfile(
                        profile.copy(
                            strengthScore = reversedStrength,
                            staminaScore = reversedStamina
                        )
                    )
                }
            }
            repository.deleteWorkoutSetsForWorkout(workoutId)
            repository.deleteWorkout(workoutId)
            selectedWorkoutDetail.value = null
            
            // Refresh list of completed workouts / selected date
            selectedDate.value?.let {
                updateWorkoutsForSelectedDate(it)
            }
        }
    }

    // --- Dynamic Workout Sets & Exercises ---

    fun addSetToExercise(exerciseId: Int) {
        viewModelScope.launch {
            val activeId = activeWorkout.value?.id ?: return@launch
            val sets = repository.getSetsForWorkout(activeId).filter { it.exerciseId == exerciseId }
            val nextSetNum = (sets.maxOfOrNull { it.setNumber } ?: 0) + 1
            
            // Try to copy recommendation from the last set, or use defaults
            val lastSet = sets.lastOrNull()
            val exercise = repository.getExerciseById(exerciseId) ?: return@launch
            val profile = repository.getUserProfile()

            val rec = lastSet?.let {
                SetRecommendation(it.recommendedWeight, it.recommendedReps, it.recommendedTime, it.recommendedDistance)
            } ?: recommendationFor(exercise, profile)
            val newSet = WorkoutSetEntity(workoutId = activeId, exerciseId = exerciseId, setNumber = nextSetNum)
                .withRecommendation(rec)

            repository.insertWorkoutSet(newSet)
            loadExerciseStatesForWorkout(activeId)
        }
    }

    fun removeLastSetFromExercise(exerciseId: Int) {
        viewModelScope.launch {
            val activeId = activeWorkout.value?.id ?: return@launch
            val sets = repository.getSetsForWorkout(activeId).filter { it.exerciseId == exerciseId }
            if (sets.isEmpty()) return@launch
            
            // Find set with max setNumber
            val setToDelete = sets.maxByOrNull { it.setNumber } ?: return@launch
            repository.deleteWorkoutSet(setToDelete.id)
            
            // Re-order remaining sets just in case
            val remainingSets = repository.getSetsForWorkout(activeId)
                .filter { it.exerciseId == exerciseId }
                .sortedBy { it.setNumber }
            
            remainingSets.forEachIndexed { index, set ->
                val updated = set.copy(setNumber = index + 1)
                repository.updateWorkoutSet(updated)
            }
            
            loadExerciseStatesForWorkout(activeId)
        }
    }

    fun removeSetFromExercise(setId: Long, exerciseId: Int) {
        viewModelScope.launch {
            val activeId = activeWorkout.value?.id ?: return@launch
            repository.deleteWorkoutSet(setId)
            
            // Re-order remaining sets
            val remainingSets = repository.getSetsForWorkout(activeId)
                .filter { it.exerciseId == exerciseId }
                .sortedBy { it.setNumber }
            
            remainingSets.forEachIndexed { index, set ->
                val updated = set.copy(setNumber = index + 1)
                repository.updateWorkoutSet(updated)
            }
            
            loadExerciseStatesForWorkout(activeId)
        }
    }

    fun addExerciseToWorkout(exerciseId: Int) {
        viewModelScope.launch {
            val activeId = activeWorkout.value?.id ?: return@launch
            
            // Check if already exists in active workout
            val existingSets = repository.getSetsForWorkout(activeId)
            if (existingSets.any { it.exerciseId == exerciseId }) return@launch // Already exists
            
            val exercise = repository.getExerciseById(exerciseId) ?: return@launch
            val rec = recommendationFor(exercise, repository.getUserProfile())
            val targetSets = if (exercise.type == "CARDIO") 1 else 3
            val setsToInsert = (1..targetSets).map { setNum ->
                WorkoutSetEntity(workoutId = activeId, exerciseId = exerciseId, setNumber = setNum).withRecommendation(rec)
            }
            repository.insertWorkoutSets(setsToInsert)
            loadExerciseStatesForWorkout(activeId)
        }
    }

    fun removeExerciseFromWorkout(exerciseId: Int) {
        viewModelScope.launch {
            val activeId = activeWorkout.value?.id ?: return@launch
            val sets = repository.getSetsForWorkout(activeId).filter { it.exerciseId == exerciseId }
            sets.forEach { set ->
                repository.deleteWorkoutSet(set.id)
            }
            loadExerciseStatesForWorkout(activeId)
        }
    }

    fun replaceExerciseInWorkout(oldExerciseId: Int, newExerciseId: Int) {
        viewModelScope.launch {
            val activeId = activeWorkout.value?.id ?: return@launch
            val newExercise = repository.getExerciseById(newExerciseId) ?: return@launch
            
            // Check if new exercise is already in the workout (can't replace with one that's already there)
            val existingSets = repository.getSetsForWorkout(activeId)
            if (existingSets.any { it.exerciseId == newExerciseId }) return@launch
            
            val sets = existingSets.filter { it.exerciseId == oldExerciseId }
            if (sets.isEmpty()) return@launch
            
            // Delete old sets
            sets.forEach { repository.deleteWorkoutSet(it.id) }
            
            // Insert new sets with same size
            val rec = recommendationFor(newExercise, repository.getUserProfile())
            val setsToInsert = sets.indices.map { index ->
                WorkoutSetEntity(workoutId = activeId, exerciseId = newExerciseId, setNumber = index + 1).withRecommendation(rec)
            }
            repository.insertWorkoutSets(setsToInsert)
            loadExerciseStatesForWorkout(activeId)
        }
    }

    fun createAndAddExerciseToWorkout(
        name: String,
        type: String,
        bodyPart: String,
        impactLevel: String,
        category: String,
        usesWeight: Boolean
    ) {
        viewModelScope.launch {
            val newExercise = ExerciseEntity(
                name = name,
                type = type,
                bodyPart = bodyPart,
                impactLevel = impactLevel,
                category = category,
                calorieBurnRate = when (type) {
                    "LIFT" -> 3.0
                    "CARDIO" -> 8.0
                    "HOLD" -> 4.0
                    else -> 5.0
                },
                description = "Custom exercise",
                howToSteps = "Perform exercise.",
                usesWeight = usesWeight,
                id = 0
            )
            val exerciseId = repository.insertExercise(newExercise).toInt()
            addExerciseToWorkout(exerciseId)
        }
    }

    // Single funnel for every "record broken" celebration regardless of exercise type. Only
    // shows the popup once per workout+exercise: if set 2 and set 3 both beat the historical
    // PR again, later calls just ratchet the celebrationBaselineForExercise entry's implicit
    // "already celebrated" status without re-popping the dialog or re-playing the chime
    // (sound/haptics are triggered from the UI when the dialog actually becomes visible, not
    // here, since the dialog itself is deferred until the user leaves the exercise screen).
    private fun celebrateRecordBroken(workoutId: Long, exerciseId: Int, exerciseName: String, freshOldRecord: String, newRecord: String) {
        val key = "$workoutId:$exerciseId"
        val alreadyCelebrated = key in celebrationBaselineForExercise
        val oldRecord = celebrationBaselineForExercise.getOrPut(key) { freshOldRecord }
        if (!alreadyCelebrated) {
            recordBrokenCelebration.value = RecordBrokenState(exerciseName, oldRecord, newRecord)
        } else {
            // The record improved again before the pending celebration was shown/dismissed
            // (e.g. the set was completed at its recommended value, then the user edited in
            // the real distance/weight). Refresh the displayed value in place — the dialog
            // is not re-popped once dismissed, and the baseline old record stays fixed.
            recordBrokenCelebration.value?.let { pending ->
                if (pending.exerciseName == exerciseName) {
                    recordBrokenCelebration.value = pending.copy(newRecord = newRecord)
                }
            }
        }
    }

    /**
     * Bumps fatigue for every individual muscle a set's exercise.bodyPart maps to.
     * Decays existing fatigue by elapsed time, then adds a dynamic bump scaled by how hard
     * the set was relative to the user's strength (LIFT/HOLD) or stamina (CARDIO) score.
     * A set performed exactly at the user's score level adds WorkoutProgressionHelper.BASE_FATIGUE_BUMP (25%).
     * The intensity multiplier is clamped to [WorkoutProgressionHelper.FATIGUE_INTENSITY_MIN, WorkoutProgressionHelper.FATIGUE_INTENSITY_MAX].
     */
    private suspend fun applyFatigue(set: WorkoutSetEntity, exercise: ExerciseEntity) {
        val now = System.currentTimeMillis()
        val profile = repository.getUserProfile()
        val relevantScore = if (exercise.type == "CARDIO") {
            profile?.staminaScore ?: 100.0
        } else {
            profile?.strengthScore ?: 100.0
        }
        val perf = calculateSetPerformance(
            exerciseName = exercise.name,
            weight = set.weight,
            reps = set.reps,
            time = set.time,
            distance = set.distance,
            exerciseType = exercise.type,
            userBodyWeight = profile?.weight ?: 70.0,
            inclinePct = set.inclinePct
        )
        val intensityMultiplier = (perf / relevantScore)
            .coerceIn(WorkoutProgressionHelper.FATIGUE_INTENSITY_MIN, WorkoutProgressionHelper.FATIGUE_INTENSITY_MAX)
        val fatigueBump = WorkoutProgressionHelper.BASE_FATIGUE_BUMP * intensityMultiplier

        for (muscle in muscleGroupsForBodyPart(exercise.bodyPart)) {
            val existing = repository.getRecovery(muscle)
            val decayed = if (existing == null) {
                0.0
            } else {
                val elapsedDays = (now - existing.lastUpdatedAt) / WorkoutProgressionHelper.MS_PER_DAY
                (existing.fatiguePct - WorkoutProgressionHelper.RECOVERY_PCT_PER_DAY * elapsedDays).coerceAtLeast(0.0)
            }
            val newFatigue = (decayed + fatigueBump).coerceAtMost(100.0)
            repository.upsertRecovery(MuscleGroupRecoveryEntity(muscle, newFatigue, now))
        }
    }

    private suspend fun reevaluatePRsForExercise(workoutId: Long, exerciseId: Int) {
        val exercise = repository.getExerciseById(exerciseId) ?: return
        val sets = repository.getSetsForWorkout(workoutId).filter { it.exerciseId == exerciseId }
        val completedSets = sets.filter { it.isCompleted }
        
        when (exercise.type) {
            "LIFT" -> {
                val currentBestSet = completedSets.maxWithOrNull(liftComparator(exercise))
                val pastBestSet = repository.getBestLiftSet(exercise)
                val hasNewPR = if (currentBestSet == null || pastBestSet == null) {
                    // No prior history for this exercise: nothing to break yet.
                    false
                } else {
                    liftComparator(exercise).compare(currentBestSet, pastBestSet) > 0
                }
                
                // No !isPR guard here: a set edited after it was already flagged as the PR
                // (e.g. completed at its recommended value, then corrected) must still reach
                // celebrateRecordBroken so the pending dialog shows the corrected value.
                // Repeat-pop protection lives in celebrateRecordBroken's per-workout latch.
                if (hasNewPR && currentBestSet != null && pastBestSet != null) {
                    val freshOldRec = liftLabel(exercise, pastBestSet)
                    val newRec = liftLabel(exercise, currentBestSet)
                    celebrateRecordBroken(workoutId, exerciseId, exercise.name, freshOldRec, newRec)
                }

                val prSet = if (hasNewPR) currentBestSet else null
                sets.forEach { set ->
                    val shouldBePR = prSet != null && set.id == prSet.id
                    if (set.isPR != shouldBePR) {
                        repository.updateWorkoutSet(set.copy(isPR = shouldBePR))
                    }
                }
            }
            "CARDIO" -> {
                if (isTimeOnlyCardio(exercise.name, exercise.category)) {
                    val maxTime = completedSets.mapNotNull { it.time }.maxOrNull() ?: 0
                    val pastBestTime = repository.getBestTimeForExercise(exerciseId) ?: 0
                    // No prior history (pastBestTime == 0) means nothing to break yet.
                    val hasNewPR = pastBestTime > 0 && maxTime > pastBestTime

                    val isBrokenRecord = hasNewPR
                    val firstPRSet = if (hasNewPR) completedSets.firstOrNull { it.time == maxTime } else null

                    if (isBrokenRecord && firstPRSet != null) {
                        val freshOldRec = formatTime(pastBestTime)
                        val newRec = formatTime(maxTime)
                        celebrateRecordBroken(workoutId, exerciseId, exercise.name, freshOldRec, newRec)
                    }

                    sets.forEach { set ->
                        val shouldBePR = firstPRSet != null && set.id == firstPRSet.id
                        if (set.isPR != shouldBePR) {
                            repository.updateWorkoutSet(set.copy(isPR = shouldBePR))
                        }
                    }
                } else {
                    // Tie-break order (distance DESC, incline DESC, time ASC i.e. faster wins)
                    // matches getBestDistanceSetForExercise's SQL ORDER BY exactly, so the
                    // "best" set picked here and the historical "best" fetched from the DB
                    // agree on what counts as better when distance+incline tie.
                    val currentBestSet = completedSets.maxWithOrNull(
                        compareBy<WorkoutSetEntity> { it.distance ?: 0.0 }
                            .thenBy { it.inclinePct ?: 0.0 }
                            .thenBy { -(it.time ?: Int.MAX_VALUE) }
                    )
                    val pastBestSet = repository.getBestDistanceSetForExercise(exerciseId)
                    val hasNewPR = if (currentBestSet == null || pastBestSet == null) {
                        // No prior history for this exercise: nothing to break yet.
                        false
                    } else {
                        val currentDist = currentBestSet.distance ?: 0.0
                        val pastDist = pastBestSet.distance ?: 0.0
                        val currentIncl = currentBestSet.inclinePct ?: 0.0
                        val pastIncl = pastBestSet.inclinePct ?: 0.0
                        val currentTime = currentBestSet.time ?: Int.MAX_VALUE
                        val pastTime = pastBestSet.time ?: Int.MAX_VALUE
                        currentDist > pastDist ||
                            (currentDist == pastDist && currentIncl > pastIncl) ||
                            (currentDist == pastDist && currentIncl == pastIncl && currentTime < pastTime)
                    }

                    // No !isPR guard — see the LIFT branch note; the celebrate latch dedupes.
                    if (hasNewPR && currentBestSet != null && pastBestSet != null) {
                        val oldIncl = if ((pastBestSet.inclinePct ?: 0.0) > 0.0) " at ${formatDecimal(pastBestSet.inclinePct ?: 0.0)}%" else ""
                        val newIncl = if ((currentBestSet.inclinePct ?: 0.0) > 0.0) " at ${formatDecimal(currentBestSet.inclinePct ?: 0.0)}%" else ""
                        val freshOldRec = "${formatDecimal(pastBestSet.distance ?: 0.0)} km$oldIncl"
                        val newRec = "${formatDecimal(currentBestSet.distance ?: 0.0)} km$newIncl"
                        celebrateRecordBroken(workoutId, exerciseId, exercise.name, freshOldRec, newRec)
                    }

                    val prSet = if (hasNewPR) currentBestSet else null
                    sets.forEach { set ->
                        val shouldBePR = prSet != null && set.id == prSet.id
                        if (set.isPR != shouldBePR) {
                            repository.updateWorkoutSet(set.copy(isPR = shouldBePR))
                        }
                    }
                }
            }
            "HOLD" -> {
                val maxTime = completedSets.mapNotNull { it.time }.maxOrNull() ?: 0
                val pastBestTime = repository.getBestTimeForExercise(exerciseId) ?: 0
                // No prior history (pastBestTime == 0) means nothing to break yet.
                val hasNewPR = pastBestTime > 0 && maxTime > pastBestTime

                val isBrokenRecord = hasNewPR
                val firstPRSet = if (hasNewPR) completedSets.firstOrNull { it.time == maxTime } else null
                
                if (isBrokenRecord && firstPRSet != null) {
                    val freshOldRec = formatTime(pastBestTime)
                    val newRec = formatTime(maxTime)
                    celebrateRecordBroken(workoutId, exerciseId, exercise.name, freshOldRec, newRec)
                }

                sets.forEach { set ->
                    val shouldBePR = firstPRSet != null && set.id == firstPRSet.id
                    if (set.isPR != shouldBePR) {
                        repository.updateWorkoutSet(set.copy(isPR = shouldBePR))
                    }
                }
            }
        }
    }

    // --- Helpers ---

    private fun formatDecimal(value: Double): String {
        return if (value % 1.0 == 0.0) {
            value.toInt().toString()
        } else {
            String.format("%.1f", value)
        }
    }

    private fun formatTime(seconds: Int): String {
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (h > 0) {
            String.format("%d:%02d:%02d", h, m, s)
        } else {
            String.format("%d:%02d", m, s)
        }
    }

    // --- User Profile & Strength Logic ---

    companion object {
        fun currentRecoveryPct(entity: MuscleGroupRecoveryEntity?, now: Long = System.currentTimeMillis()): Double =
            WorkoutProgressionHelper.currentRecoveryPct(entity, now)

        fun deriveRankTier(strengthScore: Double, staminaScore: Double): String =
            WorkoutProgressionHelper.deriveRankTier(strengthScore, staminaScore)

        fun rankBadgeRes(tier: String): Int =
            WorkoutProgressionHelper.rankBadgeRes(tier)

        fun calculateInitialStrengthScore(age: Int, height: Double, weight: Double, gender: String, gymExperience: String): Double =
            WorkoutProgressionHelper.calculateInitialStrengthScore(age, height, weight, gender, gymExperience)

        fun calculateInitialStaminaScore(age: Int, height: Double, weight: Double, gender: String, gymExperience: String): Double =
            WorkoutProgressionHelper.calculateInitialStaminaScore(age, height, weight, gender, gymExperience)
    }

    fun saveUserProfile(
        nickname: String,
        age: Int,
        height: Double,
        weight: Double,
        gender: String,
        gymExperience: String,
        equipmentOwned: Set<com.example.workoutbuddy.data.Equipment> = com.example.workoutbuddy.data.Equipment.entries.toSet(),
        workoutLengthMinutes: Int = 45
    ) {
        viewModelScope.launch {
            val initialStrength = calculateInitialStrengthScore(age, height, weight, gender, gymExperience)
            val initialStamina = calculateInitialStaminaScore(age, height, weight, gender, gymExperience)

            val now = System.currentTimeMillis()
            val profile = UserProfileEntity(
                nickname = nickname,
                age = age,
                height = height,
                weight = weight,
                gender = gender,
                strengthScore = initialStrength,
                staminaScore = initialStamina,
                gymExperience = gymExperience,
                equipmentOwned = equipmentOwned.joinToString(",") { it.id },
                // Onboarding doesn't ask for a difficulty ceiling directly anymore - it's
                // proxied from gym experience so new users start at a sensible default and can
                // still change it later from Profile settings.
                difficultyCeiling = com.example.workoutbuddy.data.difficultyFromGymExperience(gymExperience).name,
                workoutLengthMinutes = workoutLengthMinutes,
                lastStrengthActivityAt = now,
                lastStaminaActivityAt = now,
                lastStrengthDecayAt = now,
                lastStaminaDecayAt = now
            )
            repository.saveUserProfile(profile)

            // Update active draft workout if exists to match user starting scores & regenerate recommended sets
            val draft = activeWorkout.value
            if (draft != null && !draft.isCompleted) {
                val updatedDraft = draft.copy(
                    startingStrengthScore = initialStrength,
                    startingStaminaScore = profile.staminaScore
                )
                repository.updateWorkout(updatedDraft)
                activeWorkout.value = updatedDraft
                
                repository.deleteWorkoutSetsForWorkout(draft.id)
                generateExercisesForWorkout(draft.id, draft.category)
                loadExerciseStatesForWorkout(draft.id)
            }
        }
    }

    // Tags (or clears, when freq == null) an exercise's frequency preference. Applies silently/
    // instantly to future generations - no animation, unlike the one-time first-launch overlay.
    fun setExerciseFrequency(exerciseId: Int, freq: com.example.workoutbuddy.data.Frequency?) {
        viewModelScope.launch {
            if (freq == null) {
                repository.deletePreference(exerciseId)
            } else {
                repository.upsertPreference(ExercisePreferenceEntity(exerciseId, freq.name))
            }

            if (freq == com.example.workoutbuddy.data.Frequency.NEVER) {
                replaceIfInActiveWorkout(exerciseId)
            } else if (freq == com.example.workoutbuddy.data.Frequency.ALWAYS) {
                addToUnstartedDraft(exerciseId)
            }
        }
    }

    // When an exercise is tagged Always, re-plan today's unstarted workout to include it, as long
    // as it suits the day and the user has the equipment. Otherwise today's plan is left alone.
    private suspend fun addToUnstartedDraft(exerciseId: Int) {
        val draft = activeWorkout.value ?: return
        if (repository.getSetsForWorkout(draft.id).any { it.exerciseId == exerciseId }) return
        val exercise = repository.getExerciseById(exerciseId) ?: return
        val owned = com.example.workoutbuddy.data.Equipment.parseCsv(
            repository.getUserProfile()?.equipmentOwned ?: com.example.workoutbuddy.data.Equipment.allIdsCsv
        )
        val (mainPool, cardioPool) = exercisePoolsFor(draft.category)
        if (isExerciseAvailable(exercise, owned) && (mainPool + cardioPool).any { it.id == exerciseId }) {
            regenerateActiveDraftIfSafe()
        }
    }

    // When an exercise is tagged Never while it's part of the current draft/active workout, swap
    // it out immediately for a random eligible exercise sharing the same bodyPart - same gates
    // (equipment, difficulty ceiling, Never) as normal generation, just a single random pick
    // instead of the full weighted selection. If no candidate qualifies, the exercise is simply
    // left in place rather than leaving the workout short a slot.
    private suspend fun replaceIfInActiveWorkout(exerciseId: Int) {
        val activeId = activeWorkout.value?.id ?: return
        val existingSets = repository.getSetsForWorkout(activeId)
        if (existingSets.none { it.exerciseId == exerciseId }) return

        val oldExercise = repository.getExerciseById(exerciseId) ?: return
        val profile = repository.getUserProfile()
        val ownedEquipment = com.example.workoutbuddy.data.Equipment.parseCsv(
            profile?.equipmentOwned ?: com.example.workoutbuddy.data.Equipment.allIdsCsv
        )
        val difficultyCeiling = com.example.workoutbuddy.data.Difficulty.fromName(profile?.difficultyCeiling)
            ?: com.example.workoutbuddy.data.Difficulty.MEDIUM
        val preferences = repository.getAllPreferencesOnce()
            .mapNotNull { pref -> com.example.workoutbuddy.data.Frequency.fromName(pref.frequency)?.let { pref.exerciseId to it } }
            .toMap()
        val existingExerciseIds = existingSets.map { it.exerciseId }.toSet()

        val candidates = repository.getAllExercises().first()
            .filter { it.bodyPart == oldExercise.bodyPart && it.id !in existingExerciseIds }
            .filter { isExerciseAvailable(it, ownedEquipment) }
            .filter { (com.example.workoutbuddy.data.Difficulty.fromName(it.difficulty) ?: com.example.workoutbuddy.data.Difficulty.MEDIUM).tier <= difficultyCeiling.tier }
            .filter { preferences[it.id] != com.example.workoutbuddy.data.Frequency.NEVER }

        val replacement = candidates.randomOrNull() ?: return
        replaceExerciseInWorkout(exerciseId, replacement.id)
    }

    // Changes the difficulty ceiling from Profile settings. Regenerates the active draft so it
    // reflects the new ceiling immediately rather than waiting for the next workout.
    fun setDifficultyCeiling(difficulty: com.example.workoutbuddy.data.Difficulty) {
        viewModelScope.launch {
            val profile = repository.getUserProfile() ?: return@launch
            repository.saveUserProfile(profile.copy(difficultyCeiling = difficulty.name))
            _userProfile.value = repository.getUserProfile()
            regenerateActiveDraftIfSafe()
        }
    }

    // Changes the target workout length from Profile settings (or onboarding). Regenerates the
    // active draft so the new exercise count applies immediately.
    fun setWorkoutLength(minutes: Int) {
        viewModelScope.launch {
            val profile = repository.getUserProfile() ?: return@launch
            repository.saveUserProfile(profile.copy(workoutLengthMinutes = minutes))
            _userProfile.value = repository.getUserProfile()
            regenerateActiveDraftIfSafe()
        }
    }

    // Re-rolls exercise selection for the current draft workout - used whenever a setting that
    // feeds into selection (equipment, difficulty) changes, and by the manual shuffle action.
    // Skipped if the draft is already started or completed, since wiping its sets at that point
    // would discard logged progress rather than just reshuffling an unstarted plan.
    private suspend fun regenerateActiveDraftIfSafe() {
        val draft = activeWorkout.value ?: return
        if (draft.isCompleted || draft.isStarted) return
        repository.deleteWorkoutSetsForWorkout(draft.id)
        generateExercisesForWorkout(draft.id, draft.category)
        loadExerciseStatesForWorkout(draft.id)
    }

    // Manual "shuffle" action next to the workout type selector - re-rolls the current draft's
    // exercises without changing any setting.
    fun shuffleActiveWorkout() {
        viewModelScope.launch {
            regenerateActiveDraftIfSafe()
        }
    }

    fun updateUserProfile(nickname: String, age: Int, height: Double, weight: Double, gender: String) {
        viewModelScope.launch {
            val currentProfile = repository.getUserProfile() ?: return@launch

            // Delegate to the same formulas used at onboarding (and its preview) so this
            // never drifts out of sync with them. Gym experience doesn't change here, so
            // it's held fixed on both sides of the delta — only the edited fields move it.
            val oldBaselineStrength = calculateInitialStrengthScore(currentProfile.age, currentProfile.height, currentProfile.weight, currentProfile.gender, currentProfile.gymExperience)
            val newBaselineStrength = calculateInitialStrengthScore(age, height, weight, gender, currentProfile.gymExperience)
            val newStrength = (currentProfile.strengthScore + (newBaselineStrength - oldBaselineStrength)).coerceIn(30.0, 999.0)

            val oldBaselineStamina = calculateInitialStaminaScore(currentProfile.age, currentProfile.height, currentProfile.weight, currentProfile.gender, currentProfile.gymExperience)
            val newBaselineStamina = calculateInitialStaminaScore(age, height, weight, gender, currentProfile.gymExperience)
            val newStamina = (currentProfile.staminaScore + (newBaselineStamina - oldBaselineStamina)).coerceIn(30.0, 999.0)

            // copy() so settings that aren't on this form (equipment, difficulty, ...) survive.
            val updatedProfile = currentProfile.copy(
                nickname = nickname,
                age = age,
                height = height,
                weight = weight,
                gender = gender,
                strengthScore = newStrength,
                staminaScore = newStamina
            )
            repository.saveUserProfile(updatedProfile)
        }
    }

    fun setRestTimerEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val currentProfile = repository.getUserProfile() ?: return@launch
            val updatedProfile = currentProfile.copy(restTimerEnabled = enabled)
            repository.saveUserProfile(updatedProfile)
        }
    }

    fun markWorkoutTourSeen() {
        viewModelScope.launch {
            val currentProfile = repository.getUserProfile() ?: return@launch
            val updatedProfile = currentProfile.copy(hasSeenWorkoutTour = true)
            repository.saveUserProfile(updatedProfile)
        }
    }

    fun setEquipmentOwned(equipment: com.example.workoutbuddy.data.Equipment, owned: Boolean) {
        viewModelScope.launch {
            val currentProfile = repository.getUserProfile() ?: return@launch
            val current = com.example.workoutbuddy.data.Equipment.parseCsv(currentProfile.equipmentOwned).toMutableSet()
            if (owned) current.add(equipment) else current.remove(equipment)
            val updatedProfile = currentProfile.copy(equipmentOwned = current.joinToString(",") { it.id })
            repository.saveUserProfile(updatedProfile)
            regenerateActiveDraftIfSafe()
        }
    }

    fun setAllEquipmentOwned() {
        viewModelScope.launch {
            val currentProfile = repository.getUserProfile() ?: return@launch
            repository.saveUserProfile(currentProfile.copy(equipmentOwned = com.example.workoutbuddy.data.Equipment.allIdsCsv))
        }
    }

    // Bulk replace, used by "Select All" / "Deselect All" and applying a saved preset, rather
    // than toggling each piece of equipment individually.
    fun setEquipmentOwnedSet(equipment: Set<com.example.workoutbuddy.data.Equipment>) {
        viewModelScope.launch {
            val currentProfile = repository.getUserProfile() ?: return@launch
            repository.saveUserProfile(currentProfile.copy(equipmentOwned = equipment.joinToString(",") { it.id }))
            regenerateActiveDraftIfSafe()
        }
    }

    val equipmentPresets = repository.getAllEquipmentPresets().stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    // Snapshots the currently-owned equipment under a user-given name (e.g. "Home", "Gym") so
    // it can be re-applied in one tap later instead of re-toggling each piece by hand.
    fun saveEquipmentPreset(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val currentProfile = repository.getUserProfile() ?: return@launch
            repository.insertEquipmentPreset(
                EquipmentPresetEntity(name = name.trim(), equipmentCsv = currentProfile.equipmentOwned)
            )
        }
    }

    fun applyEquipmentPreset(preset: EquipmentPresetEntity) {
        setEquipmentOwnedSet(com.example.workoutbuddy.data.Equipment.parseCsv(preset.equipmentCsv))
    }

    fun deleteEquipmentPreset(id: Int) {
        viewModelScope.launch {
            repository.deleteEquipmentPreset(id)
        }
    }

    // --- Intensity Calculations ---

    fun calculateSetPerformance(
        exerciseName: String,
        weight: Double?,
        reps: Int?,
        time: Int?,
        distance: Double?,
        exerciseType: String,
        userBodyWeight: Double,
        inclinePct: Double? = null
    ): Double = WorkoutPerformanceCalculator.calculateSetPerformance(
        exerciseName, weight, reps, time, distance, exerciseType, userBodyWeight, inclinePct
    )

    fun triggerFloatingNumber(text: String, colorType: String = "purple") {
        val list = floatingNumbers.value.toMutableList()
        val id = System.currentTimeMillis() + (0..1000).random()
        list.add(FloatingNumber(id = id, text = text, colorType = colorType))
        floatingNumbers.value = list

        // Auto remove after 4 seconds (matches slowed animation)
        viewModelScope.launch {
            delay(4000)
            dismissFloatingNumber(id)
        }
    }

    fun dismissFloatingNumber(id: Long) {
        val list = floatingNumbers.value.toMutableList()
        list.removeAll { it.id == id }
        floatingNumbers.value = list
    }

    fun calculateSetCalories(set: WorkoutSetEntity, exercise: ExerciseEntity): Double =
        WorkoutPerformanceCalculator.calculateSetCalories(set, exercise)

    fun onExerciseScreenClosed(exerciseId: Int) {
        isExerciseScreenOpen.value = false
        activeWorkout.value?.let {
            displayedIntensity.value = it.intensityScore
            displayedCalories.value = it.totalCalories
        }
        newlyCompletedSetIds.clear()
    }

    fun dismissRecordCelebration() {
        recordBrokenCelebration.value = null
    }

    // --- Background/Foreground Timer Management & Alarms ---
    private var backgroundTimestamp: Long = 0L

    fun onAppBackgrounded() {
        backgroundTimestamp = System.currentTimeMillis()
        
        // Cooldown timer active -> Schedule alarm
        if (cooldownRemaining.value > 0 && cooldownExerciseName.value != null) {
            scheduleNotification(
                title = "Rest Complete!",
                message = "Time for your next set of ${cooldownExerciseName.value}!",
                delaySeconds = cooldownRemaining.value,
                isRest = true
            )
        }
        
        // Countdown timer active and not paused -> Schedule alarm
        if (isCountdownActive.value && !isCountdownPaused.value && countdownRemaining.value > 0) {
            scheduleNotification(
                title = "Timer Complete!",
                message = "${countdownExerciseName.value ?: "Cardio"} set complete!",
                delaySeconds = countdownRemaining.value,
                isRest = false
            )
        }

        // Cancel running jobs to prevent duplicate ticking/drifts when backgrounded
        timerJob?.cancel()
        timerJob = null
        cooldownJob?.cancel()
        cooldownJob = null
        countdownJob?.cancel()
        countdownJob = null
    }

    fun onAppForegrounded() {
        if (backgroundTimestamp == 0L) return
        val elapsedMs = System.currentTimeMillis() - backgroundTimestamp
        val elapsedSeconds = elapsedMs / 1000
        backgroundTimestamp = 0L

        // Cancel alarms & remove visual notifications
        cancelNotification(isRest = true)
        cancelNotification(isRest = false)

        viewModelScope.launch { evaluateScoreDecay() }

        // Catch up workout duration
        if (isWorkoutStarted.value && !isTimerPaused.value) {
            workoutDuration.value += elapsedSeconds
            activeWorkout.value?.let {
                viewModelScope.launch {
                    repository.updateWorkout(it.copy(durationInSeconds = workoutDuration.value))
                }
            }
            startWorkoutTimer()
        }

        // Catch up cooldown timer
        if (cooldownRemaining.value > 0 && cooldownExerciseName.value != null) {
            val remaining = (cooldownRemaining.value - elapsedSeconds).toInt()
            if (remaining > 0) {
                cooldownRemaining.value = remaining
                startCooldownJob()
            } else {
                cooldownRemaining.value = 0
                cooldownExerciseName.value = null
                playBeep(isRestTimer = true)
            }
        }

        // Catch up countdown timer
        if (isCountdownActive.value && countdownRemaining.value > 0) {
            if (!isCountdownPaused.value) {
                val remaining = (countdownRemaining.value - elapsedSeconds).toInt()
                if (remaining > 0) {
                    countdownRemaining.value = remaining
                    startCountdownJob()
                } else {
                    countdownRemaining.value = 0
                    onCountdownComplete()
                }
            }
        }
    }

    private fun scheduleNotification(title: String, message: String, delaySeconds: Int, isRest: Boolean) {
        if (delaySeconds <= 0) return
        val context = getApplication<Application>()
        val intent = Intent(context, com.example.workoutbuddy.TimerExpiredReceiver::class.java).apply {
            putExtra("title", title)
            putExtra("message", message)
            putExtra("isRest", isRest)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            if (isRest) 1001 else 1002,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerTime = System.currentTimeMillis() + delaySeconds * 1000

        try {
            val canScheduleExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else {
                true
            }
            if (canScheduleExact) {
                // setAlarmClock is the one exact alarm Doze never defers or rate-limits, so
                // back-to-back rest timers still fire on time with the screen off.
                val showIntent = PendingIntent.getActivity(
                    context,
                    0,
                    Intent(context, com.example.workoutbuddy.MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerTime, showIntent), pendingIntent)
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
                } else {
                    alarmManager.set(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
                }
            }
        } catch (e: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
            } else {
                alarmManager.set(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
            }
        }
    }

    private fun cancelNotification(isRest: Boolean) {
        val context = getApplication<Application>()
        val intent = Intent(context, com.example.workoutbuddy.TimerExpiredReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            if (isRest) 1001 else 1002,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(pendingIntent)

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        notificationManager.cancel(if (isRest) 1001 else 1002)
    }
}

data class FloatingNumber(
    val id: Long,
    val text: String,
    val colorType: String = "purple",
    val timestamp: Long = System.currentTimeMillis()
)

data class RecordBrokenState(
    val exerciseName: String,
    val oldRecord: String,
    val newRecord: String
)

enum class ExerciseTrend { UP, FLAT, DOWN }

// Body tab "Results" row: an exercise the user has logged at least once, with its current
// PR and a trend across the last few sessions.
data class ExerciseResultSummary(
    val exerciseId: Int,
    val name: String,
    val prLabel: String,
    val trend: ExerciseTrend
)

// State classes

data class ActiveExerciseState(
    val exercise: ExerciseEntity,
    val sets: List<WorkoutSetEntity>,
    val bestLiftText: String,
    val prevLiftText: String
)

data class WorkoutSummaryState(
    val workoutId: Long,
    val category: String,
    val totalCalories: Double,
    val totalSteps: Int,
    val prCount: Int,
    val durationInSeconds: Long,
    val totalVolumeKg: Double = 0.0,
    val strengthScoreDelta: Double = 0.0,
    val staminaScoreDelta: Double = 0.0
)

data class ExerciseDetailState(
    val exercise: ExerciseEntity,
    val sets: List<WorkoutSetEntity>
)

data class WorkoutDetailState(
    val workout: WorkoutEntity,
    val exerciseDetails: List<ExerciseDetailState>,
    val muscleImpacts: List<Pair<String, Double>> // body part to load score
)
