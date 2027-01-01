package com.example.workoutbuddy.viewmodel

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.workoutbuddy.audio.AppSound
import com.example.workoutbuddy.audio.Haptics
import com.example.workoutbuddy.audio.SoundPlayer
import com.example.workoutbuddy.WorkoutApplication
import com.example.workoutbuddy.data.AppSettings
import com.example.workoutbuddy.data.MAX_REST_SECONDS
import com.example.workoutbuddy.data.MIN_REST_SECONDS
import com.example.workoutbuddy.data.SetField
import com.example.workoutbuddy.data.SetValues
import com.example.workoutbuddy.data.WorkoutRepository
import com.example.workoutbuddy.data.database.*
import com.example.workoutbuddy.data.defaultRestSeconds
import com.example.workoutbuddy.data.StepsChoice
import com.example.workoutbuddy.steps.LiveSteps
import com.example.workoutbuddy.steps.SensorLiveSteps
import com.example.workoutbuddy.steps.Walk
import com.example.workoutbuddy.steps.WalkTracker
import com.example.workoutbuddy.steps.strideMeters
import com.example.workoutbuddy.steps.StepAwards
import com.example.workoutbuddy.steps.StepManager
import com.example.workoutbuddy.steps.StepSources
import com.example.workoutbuddy.steps.StepsStatus
import com.example.workoutbuddy.steps.stepSources
import com.example.workoutbuddy.plan.MuscleFatigue
import com.example.workoutbuddy.plan.PlanManager
import com.example.workoutbuddy.plan.PlanExercises
import com.example.workoutbuddy.plan.PlanSetup
import com.example.workoutbuddy.plan.PlanState
import com.example.workoutbuddy.plan.Recovery
import com.example.workoutbuddy.plan.TargetNote
import com.example.workoutbuddy.plan.planKind
import com.example.workoutbuddy.plan.targetNote
import com.example.workoutbuddy.data.describeSet
import com.example.workoutbuddy.data.formatNumber
import com.example.workoutbuddy.data.formatTime
import com.example.workoutbuddy.data.setFields
import com.example.workoutbuddy.data.valuesFor
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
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
private const val CARDIO_FINISHER_SECONDS = 600

private const val MAX_STEPS_WAIT_MS = 3_000L

// Workout length -> (main exercise count, cardio finisher count). 45 min is the default
// and matches the original fixed behavior (4 + 1 cardio); short workouts drop the cardio
// finisher entirely, longer ones add main exercises (full-body moves fill out the pool).
private fun workoutSizing(lengthMinutes: Int): Pair<Int, Int> = WorkoutProgressionHelper.workoutSizing(lengthMinutes)
private fun cardioWorkoutSizing(lengthMinutes: Int): Pair<Int, Int> = WorkoutProgressionHelper.cardioWorkoutSizing(lengthMinutes)
fun isTimeOnlyCardio(name: String, category: String? = null): Boolean = WorkoutPerformanceCalculator.isTimeOnlyCardio(name, category)
class WorkoutViewModel(
    application: Application,
    private val repository: WorkoutRepository,
    stepSources: StepSources = stepSources(application),
    private val liveSteps: LiveSteps = SensorLiveSteps(application),
    // Its own, because a walk can be timed meanwhile.
    todaySteps: LiveSteps = SensorLiveSteps(application)
) : AndroidViewModel(application) {

    val soundPlayer = SoundPlayer(application)

    /** The user's workout plan. Without one, workouts simply take turns. */
    val plans = PlanManager(repository)

    /** What the Workout tab shows about the plan. Null until loaded. */
    val planState = MutableStateFlow<PlanState?>(null)

    /** True while a new plan is being made, so the old state isn't shown in between. */
    val isStartingPlan = MutableStateFlow(false)

    /** Whether the user opened a workout from the plan, rather than looking at what to pick. */
    val isWorkoutOpen = MutableStateFlow(false)

    /** The finished workout after which the user asked for another one the same day. */
    val moreAfterWorkoutId = MutableStateFlow<Long?>(null)

    val settings = (application as? WorkoutApplication)?.settings ?: AppSettings(application)

    /** The user's daily steps. They raise stamina, and nothing else. */
    val steps = StepManager(repository, settings, stepSources, todaySteps)

    /** The walk or run being timed, when its steps are counted. */
    val walks = WalkTracker(viewModelScope, settings, steps, liveSteps)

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
    private var cooldownExercise: ExerciseEntity? = null

    // Rest times the user chose (exerciseId -> seconds). Absent entry = the exercise's default.
    val restTimes = MutableStateFlow<Map<Int, Int>>(emptyMap())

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

    // How tired each muscle was when last trained; the Body tab's Recovery view computes the live
    // percentage from these at render time.
    val muscleGroupRecovery = repository.getLoggedSetsSinceFlow(Recovery.historyStart(System.currentTimeMillis()))
        .map { Recovery.fatigueByMuscle(it) }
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
                        if (w == 0.0 || !exercise.usesWeight) "$r reps" else "${formatNumber(w)} kg × $r"
                    }
                    "CARDIO" -> {
                        if ((bestOverall?.distance ?: 0.0) > 0.0) "${formatNumber(bestOverall?.distance ?: 0.0)} km"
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
        if (exercise.usesWeight) "${formatNumber(set.weight ?: 0.0)} kg × ${set.reps ?: 0}" else "${set.reps ?: 0} reps"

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

    // --- Active Workout Logic ---

    // Opening, replacing and planning a workout each look for the current draft first. They run one
    // at a time so two quick taps can't leave two drafts behind.
    private val draftChanges = Mutex()

    private fun launchDraftChange(block: suspend () -> Unit) {
        viewModelScope.launch { draftChanges.withLock { block() } }
    }

    /**
     * Loads the workout being planned or done. Without one it prepares the next from the user's
     * plan, or nothing when there is no active plan.
     */
    fun loadOrGenerateActiveWorkout() = launchDraftChange {
        val draft = repository.getActiveWorkoutDraft()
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
            if (draft.isStarted) resumeWalk()
        } else {
            plans.next()?.let { createDraft(it.planKind.category, it.id) }
        }
    }

    /** Opens one of the plan's workouts. Does nothing while a workout is in progress. */
    fun openPlannedWorkout(planWorkoutId: Long) = launchDraftChange {
        val planned = plans.workout(planWorkoutId)?.takeIf { it.completedWorkoutId == null } ?: return@launchDraftChange
        openWorkout(planned.planKind.category, planned.id)
    }

    /** Opens a one-off workout that doesn't use up a planned one. Does nothing while a workout is in progress. */
    fun openExtraWorkout(category: String) = launchDraftChange { openWorkout(category, null) }

    private suspend fun openWorkout(category: String, planWorkoutId: Long?) {
        val draft = repository.getActiveWorkoutDraft()
        if (draft?.isStarted == true) return
        if (draft == null || draft.category != category || draft.planWorkoutId != planWorkoutId) {
            draft?.let { setAside(it) }
            createDraft(category, planWorkoutId)
        } else if (refreshTargets(draft, repository.getUserProfile())) {
            // It was prepared a while ago, and time off since then lowers its targets.
            loadExerciseStatesForWorkout(draft.id)
        }
        updatePlanState()
        isWorkoutOpen.value = true
    }

    /** Back from an opened workout to picking one. */
    fun closeWorkout() {
        isWorkoutOpen.value = false
    }

    private val planStateUpdates = Mutex()

    // One at a time, so an older answer can't replace a newer one.
    private suspend fun updatePlanState() = planStateUpdates.withLock { planState.value = plans.state() }

    /** Brings the countdown and recovery up to the current time. */
    fun refreshPlanState() {
        viewModelScope.launch { updatePlanState() }
    }

    /** Starts a new plan in place of the current one. Does nothing while a workout is in progress. */
    fun startPlan(setup: PlanSetup) {
        viewModelScope.launch { makePlan(setup) }
    }

    private suspend fun makePlan(setup: PlanSetup) {
        isStartingPlan.value = true
        try {
            draftChanges.withLock { plans.start(setup) } ?: return
            isWorkoutOpen.value = false
            loadOrGenerateActiveWorkout()
            updatePlanState()
        } finally {
            isStartingPlan.value = false
        }
    }

    private suspend fun setAside(draft: WorkoutEntity) {
        plans.rememberExercises(draft)
        repository.deleteWorkout(draft.id)
    }

    private suspend fun createDraft(category: String, planWorkoutId: Long?) {
        val profile = repository.getUserProfile()
        val newDraft = repository.createActiveWorkoutDraft(
            category, profile?.strengthScore ?: 100.0, profile?.staminaScore ?: 100.0, planWorkoutId
        )
        generateExercisesForWorkout(newDraft)

        activeWorkout.value = newDraft
        displayedIntensity.value = newDraft.intensityScore
        displayedCalories.value = newDraft.totalCalories
        workoutDuration.value = 0L
        isWorkoutStarted.value = false
        isTimerPaused.value = false
        loadExerciseStatesForWorkout(newDraft.id)
    }

    private val scoreUpdates = Mutex()

    // Applies what daily steps earned and any score decay due since it was last checked. Steps come
    // first: a day that reached the goal holds the decay back, also if the app wasn't opened then.
    // An unstarted draft was planned around the old scores, so its targets are recalculated too
    // (keeping the same exercises).
    private suspend fun updateScores() = scoreUpdates.withLock {
        withTimeoutOrNull(MAX_STEPS_WAIT_MS) { steps.refresh() } // the workout waits for this
        val profile = repository.getUserProfile() ?: return@withLock
        val now = System.currentTimeMillis()
        // During a workout the goal waits, or it would count as part of what the workout earned.
        val awards = if (repository.getActiveWorkoutDraft()?.isStarted == true) StepAwards(profile, emptyList()) else steps.awards(profile, now)
        val updated = WorkoutProgressionHelper.applyScoreDecay(awards.profile, now)
        if (updated != profile) repository.saveUserProfile(updated)
        steps.markAwarded(awards.days, now)
        if (updated.strengthScore == profile.strengthScore && updated.staminaScore == profile.staminaScore) return@withLock

        val draft = repository.getActiveWorkoutDraft() ?: return@withLock
        if (draft.isStarted) return@withLock
        val updatedDraft = draft.copy(
            startingStrengthScore = updated.strengthScore,
            startingStaminaScore = updated.staminaScore
        )
        repository.updateWorkout(updatedDraft)
        refreshTargets(updatedDraft, updated)
        if (activeWorkout.value?.id == draft.id) {
            activeWorkout.value = updatedDraft
            loadExerciseStatesForWorkout(draft.id)
        }
    }

    // --- Steps ---

    /** Reads the latest steps. */
    fun refreshSteps() {
        viewModelScope.launch { updateScores() }
    }

    fun turnStepsOn() {
        viewModelScope.launch {
            steps.turnOn()
            updateScores()
        }
    }

    /** Nothing may be read. Someone who had steps on keeps them, paused. */
    fun stepsRefused() {
        if (steps.state.value?.status != StepsStatus.PAUSED) turnStepsOff()
    }

    fun turnStepsOff(deleteDays: Boolean = false) {
        viewModelScope.launch { steps.turnOff(deleteDays) }
    }

    fun correctSteps(day: Long, change: Int) {
        viewModelScope.launch {
            steps.correct(day, change)
            updateScores()
        }
    }

    /** Works out the targets of an unstarted workout again. True when any of them changed. */
    private suspend fun refreshTargets(draft: WorkoutEntity, profile: UserProfileEntity?): Boolean {
        var changed = false
        for ((exerciseId, sets) in repository.getSetsForWorkout(draft.id).groupBy { it.exerciseId }) {
            val exercise = repository.getExerciseById(exerciseId) ?: continue
            val target = recommendationFor(exercise, profile)
            sets.filter { it.withRecommendation(target) != it }.forEach {
                repository.updateWorkoutSet(it.withRecommendation(target))
                changed = true
            }
        }
        return changed
    }

    private suspend fun recommendationFor(exercise: ExerciseEntity, profile: UserProfileEntity?): SetRecommendation {
        val sessions = repository.getRecentSessions(exercise.id)
        val lastWorkout = sessions.firstOrNull()?.let { repository.getWorkoutById(it.first().workoutId) }
        val isMainLift = plans.isMainLift(exercise.id)
        val target = WorkoutProgressionHelper.recommendSet(
            exercise = exercise,
            recentSessions = sessions,
            lastStrengthScore = lastWorkout?.startingStrengthScore,
            lastStaminaScore = lastWorkout?.startingStaminaScore,
            strengthScore = profile?.strengthScore ?: 100.0,
            staminaScore = profile?.staminaScore ?: 100.0,
            bodyWeight = profile?.weight ?: 75.0,
            isMainLift = isMainLift
        )
        // In a planned lifting workout, cardio is a short finish rather than a session of its own.
        val draft = repository.getActiveWorkoutDraft()
        val isFinisher = exercise.type == "CARDIO" && draft?.planWorkoutId != null && draft.category != "CARDIO"
        if (draft != null) {
            targetNotes[draft.id to exercise.id] = ExerciseTarget(isMainLift, targetNote(exercise, target, isMainLift, isFinisher))
        }
        return if (isFinisher) WorkoutProgressionHelper.shortenCardio(target, CARDIO_FINISHER_SECONDS) else target
    }

    // Why each target in the current workout is what it is, by workout and exercise. Worked out with
    // the target, or again when the app was restarted since.
    private val targetNotes = mutableMapOf<Pair<Long, Int>, ExerciseTarget>()

    private suspend fun targetFor(workoutId: Long, exercise: ExerciseEntity): ExerciseTarget? {
        val key = workoutId to exercise.id
        if (key !in targetNotes) recommendationFor(exercise, repository.getUserProfile())
        return targetNotes[key]
    }

    private fun WorkoutSetEntity.withRecommendation(rec: SetRecommendation) = copy(
        recommendedWeight = rec.weight,
        recommendedReps = rec.reps,
        recommendedTime = rec.time,
        recommendedDistance = rec.distance
    )

    private suspend fun generateExercisesForWorkout(workout: WorkoutEntity) {
        val profile = repository.getUserProfile()
        val planned = workout.planWorkoutId?.let { plans.workout(it) }
        val exerciseIdsToUse = if (planned != null) plans.exercisesFor(planned) else {
            val isCardioDay = workout.category == "CARDIO"
            val lengthMinutes = profile?.workoutLengthMinutes ?: 45
            val (mainCount, cardioCount) =
                if (isCardioDay) cardioWorkoutSizing(lengthMinutes) else workoutSizing(lengthMinutes)
            val (mainPool, cardioPool) = exercisePools(workout.category, repository.getAllExercises().first { it.isNotEmpty() })
            selectWorkoutExercises(
                categoryPool = mainPool,
                cardioPool = cardioPool,
                rules = repository.getSelectionRules(),
                count = mainCount,
                maxPerBodyPart = if (isCardioDay) Int.MAX_VALUE else MAX_EXERCISES_PER_BODY_PART,
                cardioCount = cardioCount
            )
        }

        val setsToInsert = mutableListOf<WorkoutSetEntity>()
        for (exerciseId in exerciseIdsToUse) {
            val exercise = repository.getExerciseById(exerciseId) ?: continue
            val rec = recommendationFor(exercise, profile)
            for (setNum in 1..defaultSetCount(exercise)) {
                setsToInsert.add(
                    WorkoutSetEntity(workoutId = workout.id, exerciseId = exerciseId, setNumber = setNum).withRecommendation(rec)
                )
            }
        }
        repository.insertWorkoutSets(setsToInsert)
    }

    // One at a time, so that a load which started earlier can't bring back what a later one left out.
    private val stateLoads = Mutex()

    private suspend fun loadExerciseStatesForWorkout(workoutId: Long) = stateLoads.withLock {
        val sets = repository.getSetsForWorkout(workoutId)
        val exerciseIds = sets.map { it.exerciseId }.distinct()
        
        val states = mutableListOf<ActiveExerciseState>()
        for (exerciseId in exerciseIds) {
            val exercise = repository.getExerciseById(exerciseId) ?: continue
            val exerciseSets = sets.filter { it.exerciseId == exerciseId }
            
            // Best set from earlier workouts
            val bestSet = repository.getBestLiftSet(exercise)
            val bestDistanceSet = repository.getBestDistanceSetForExercise(exerciseId)
            val bestTimeSet = repository.getBestTimeSetForExercise(exerciseId)
            
            val best = when {
                exercise.type == "LIFT" -> bestSet
                SetField.DISTANCE in exercise.setFields -> bestDistanceSet
                else -> bestTimeSet
            }

            // Best set of the latest workout
            val prevSets = repository.getPreviousWorkoutSetsForExercise(exerciseId)
            val lastCompletedSet = prevSets.filter { it.isCompleted }.maxByOrNull { 
                if (exercise.isBodyweightLift) (it.reps ?: 0).toDouble()
                else if (exercise.type == "LIFT") it.weight ?: 0.0
                else if (exercise.type == "CARDIO") it.distance ?: 0.0 
                else (it.time ?: 0).toDouble()
            } ?: prevSets.firstOrNull()

            states.add(
                ActiveExerciseState(
                    exercise = exercise,
                    sets = exerciseSets,
                    best = best?.valuesFor(exercise),
                    last = lastCompletedSet?.valuesFor(exercise),
                    target = targetFor(workoutId, exercise)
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
                // Counts from now for recovery; the draft may have been planned days ago.
                val updated = it.copy(isStarted = true, date = System.currentTimeMillis())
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
        inclinePct: Double? = null,
        walk: Walk? = null
    ) {
        // Logged by hand, so the timer must not log it again.
        if (isCompleted && walk == null && (walks.walk.value?.setId == setId || countdownSetId.value == setId)) cancelCountdown()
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
                        inclinePct = finalIncline,
                        // Nothing counted is the same as not known, and the steps are estimated.
                        steps = if (walk != null) walk.steps?.takeIf { it > 0 } else match.steps,
                        walkStartedAt = if (walk != null) walk.startedAt else match.walkStartedAt,
                        walkEndedAt = if (walk != null) walk.endedAt else match.walkEndedAt
                    )
                    repository.updateWorkoutSet(updatedSet)
                    if (walk != null) refreshSteps()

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

                            val updated = profile.copy(
                                strengthScore = newStr.coerceIn(30.0, 999.0),
                                staminaScore = newStamina.coerceIn(30.0, 999.0)
                            )
                            repository.saveUserProfile(updated)
                            scoreGains[setId] = (updated.strengthScore - oldStr) to (updated.staminaScore - oldStamina)
                        }
                    } else {
                        undoScoreGain(setId)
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

    // What each set logged in this workout added to the strength and stamina scores, so that
    // unticking or removing it takes that back.
    private val scoreGains = mutableMapOf<Long, Pair<Double, Double>>()

    private suspend fun undoScoreGain(setId: Long) {
        val (strength, stamina) = scoreGains.remove(setId) ?: return
        val profile = repository.getUserProfile() ?: return
        repository.saveUserProfile(
            profile.copy(
                strengthScore = (profile.strengthScore - strength).coerceAtLeast(30.0),
                staminaScore = (profile.staminaScore - stamina).coerceAtLeast(30.0)
            )
        )
    }

    // A workout's gains are measured from the scores it started with, and limited to a few points.
    // When a score changes for another reason, those have to move along. Call from a set edit.
    private suspend fun shiftStartingScores(strength: Double, stamina: Double) {
        val workout = activeWorkout.value ?: return
        val shifted = workout.copy(
            startingStrengthScore = workout.startingStrengthScore + strength,
            startingStaminaScore = workout.startingStaminaScore + stamina
        )
        activeWorkout.value = shifted
        repository.updateWorkout(shifted)
    }

    private suspend fun recalculateActiveWorkoutIntensity() {
        val activeId = activeWorkout.value?.id ?: return
        updateWorkoutIntensity(activeId, repository.getUserProfile()?.weight ?: 70.0)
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
        val duration = restSecondsFor(exercise)
        cooldownExercise = exercise
        cooldownExerciseName.value = exercise.name
        cooldownDuration.value = duration
        cooldownRemaining.value = duration
        startCooldownJob()
    }

    fun restSecondsFor(exercise: ExerciseEntity): Int =
        restTimes.value[exercise.id] ?: defaultRestSeconds(exercise.impactLevel)

    /** Changes and remembers an exercise's rest time, adjusting its rest timer if one is running. */
    fun adjustRestTime(exercise: ExerciseEntity, deltaSeconds: Int) {
        val old = restSecondsFor(exercise)
        val new = (old + deltaSeconds).coerceIn(MIN_REST_SECONDS, MAX_REST_SECONDS)
        if (new == old) return
        restTimes.value = restTimes.value + (exercise.id to new)
        launchSetEdit { repository.setRestTime(exercise.id, new.takeIf { it != defaultRestSeconds(exercise.impactLevel) }) }

        if (cooldownExerciseName.value != null && cooldownExercise?.id == exercise.id) {
            val remaining = cooldownRemaining.value + (new - old)
            cooldownDuration.value = new
            if (remaining > 0) cooldownRemaining.value = remaining else skipCooldown()
        }
    }

    /** Same, for whichever exercise the running rest timer belongs to. */
    fun adjustRunningRest(deltaSeconds: Int) {
        cooldownExercise?.let { adjustRestTime(it, deltaSeconds) }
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
        if (reopenWalkCheck()) return
        walks.clear()
        val state = activeExerciseStates.value.find { state -> state.sets.any { it.id == setId } }
        val stride = state?.let { strideFor(it.exercise) }
        if (stride != null && durationSeconds > 0) {
            val set = state.sets.first { it.id == setId }
            walks.start(setId, state.exercise, stride, durationSeconds, set.distance?.takeIf { it != set.recommendedDistance })
        }
        countdownSetId.value = setId
        countdownExerciseName.value = exerciseName
        countdownDuration.value = durationSeconds
        countdownRemaining.value = durationSeconds
        isCountdownActive.value = true
        isCountdownPaused.value = false
        startCountdownJob()
    }

    private fun strideFor(exercise: ExerciseEntity): Double? =
        if (steps.state.value?.status == StepsStatus.ON) exercise.strideMeters(userProfile.value?.height ?: 178.0) else null

    /** Whether to explain and ask for live counting before this timer starts. */
    fun shouldAskForLiveSteps(exercise: ExerciseEntity): Boolean = strideFor(exercise) != null && walks.shouldAskForLiveSteps

    /** A finished walk has to be logged or dropped before going on. True when there is one. */
    private fun reopenWalkCheck(): Boolean {
        if (walks.walk.value?.isDone != true) return false
        walks.openCheck(true)
        return true
    }

    fun logWalk() {
        val walk = walks.walk.value ?: return
        walks.clear()
        toggleSetCompletion(walk.setId, true, time = walk.seconds, distance = walk.distance, walk = walk)
    }

    /** Goes on with a walk that was being timed when Android closed the app. */
    private suspend fun resumeWalk() {
        if (walks.walk.value != null) return
        val exercises = activeExerciseStates.value.flatMap { state -> state.sets.filterNot { it.isCompleted }.map { it.id to state.exercise } }.toMap()
        val walk = walks.restore(exercises::get, repository.getUserProfile()?.height ?: 178.0) ?: return
        val seconds = walk.seconds
        val now = System.currentTimeMillis()
        val left = walk.plannedSeconds - (walk.walkedMillis(now) / 1000).toInt()
        when {
            seconds != null -> walks.finish(seconds, walk.plainDistance, walk.endedAt ?: now)
            left <= 0 -> walks.finish(walk.plannedSeconds, plannedDistance(walk.setId, 1.0), walk.plannedEnd() ?: now)
            else -> {
                cancelNotification(isRest = false)
                countdownSetId.value = walk.setId
                countdownExerciseName.value = walk.exerciseName
                countdownDuration.value = walk.plannedSeconds
                countdownRemaining.value = left
                isCountdownPaused.value = walk.isPaused
                isCountdownActive.value = true
                startCountdownJob()
            }
        }
    }

    /** The distance to log for [share] of the planned time. One the user typed in themselves is kept as is. */
    private fun plannedDistance(setId: Long?, share: Double): Double? {
        val set = activeExerciseStates.value.flatMap { it.sets }.find { it.id == setId }
        return set?.distance?.takeIf { it != set.recommendedDistance } ?: set?.recommendedDistance?.let { Math.round(it * share * 100) / 100.0 }
    }

    private fun onCountdownComplete(endedAt: Long = System.currentTimeMillis()) {
        playBeep(isRestTimer = false)
        isCountdownActive.value = false
        countdownExerciseName.value = null
        val setId = countdownSetId.value
        countdownSetId.value = null
        isCountdownPaused.value = false
        
        if (walks.walk.value != null) {
            walks.finish(countdownDuration.value, plannedDistance(setId, 1.0), endedAt)
        } else if (setId != null) {
            toggleSetCompletion(setId, true)
        }
    }

    fun toggleCountdownPause() {
        isCountdownPaused.value = !isCountdownPaused.value
        walks.setPaused(isCountdownPaused.value)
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
        
        if (setId == null || elapsed <= 0) {
            walks.clear()
            return
        }
        // Only part of the planned time was done, so credit the same share of the suggested distance.
        val distance = plannedDistance(setId, elapsed.toDouble() / planned)
        if (walks.walk.value != null) walks.finish(elapsed, distance)
        else toggleSetCompletion(setId, true, time = elapsed, distance = distance)
    }

    // Stops every workout-related timer (rest/cooldown, exercise countdown, and the overall
    // workout duration ticker) so nothing keeps running in the background once a workout ends.
    private fun stopAllWorkoutTimers() {
        walks.clear()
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
        walks.clear()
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
        liveSteps.stop()
        soundPlayer.release()
    }

    // --- Completing Workout ---

    fun completeWorkout() {
        if (reopenWalkCheck()) return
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
                isWorkoutOpen.value = false
                loadOrGenerateActiveWorkout()
                return@launchSetEdit
            }

            // Calculations
            var totalCalories = 0.0
            var totalSteps = 0
            val records = mutableListOf<Pair<String, String>>()
            var totalVolumeKg = 0.0

            for (state in states) {
                val exercise = state.exercise
                val exerciseSets = state.sets.filter { it.isCompleted }
                
                for (set in exerciseSets) {
                    if (set.isPR) records += exercise.name to describeSet(exercise, set.valuesFor(exercise))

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
                            totalSteps += set.steps ?: when {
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
            recordBrokenCelebration.value = null // the summary lists every record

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
                prCount = records.size,
                durationInSeconds = workoutDuration.value,
                totalVolumeKg = totalVolumeKg,
                date = System.currentTimeMillis(), // save completion date
                strengthGain = strengthDelta,
                staminaGain = staminaDelta,
                planId = plans.activePlan()?.id
            )
            repository.updateWorkout(finalWorkout)
            plans.onWorkoutCompleted(finalWorkout)

            // Trigger summary overlay
            workoutSummary.value = WorkoutSummaryState(
                workoutId = finalWorkout.id,
                category = finalWorkout.category,
                totalCalories = totalCalories,
                totalSteps = totalSteps,
                records = records,
                durationInSeconds = workoutDuration.value,
                totalVolumeKg = totalVolumeKg,
                strengthScoreDelta = strengthDelta,
                staminaScoreDelta = staminaDelta
            )

            // Clear state and prep next. The plan goes first, so the tab never offers this workout again.
            updatePlanState()
            isWorkoutOpen.value = false
            targetNotes.clear()
            activeWorkout.value = null
            isWorkoutStarted.value = false
            isTimerPaused.value = false
            workoutDuration.value = 0L
            activeExerciseStates.value = emptyList()
            exerciseCompletionOrder.value = emptyMap()
            scoreGains.clear()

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
                val mainMuscles = WorkoutPerformanceCalculator.muscleGroupsForBodyPart(exercise.bodyPart).ifEmpty { listOf(exercise.bodyPart) }
                for (muscle in mainMuscles) muscleImpacts[muscle] = (muscleImpacts[muscle] ?: 0.0) + completedCount
                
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
                        muscleImpacts["Glutes"] = (muscleImpacts["Glutes"] ?: 0.0) + (completedCount * 0.8)
                        muscleImpacts["Core"] = (muscleImpacts["Core"] ?: 0.0) + (completedCount * 0.3)
                    }
                    "Barbell Row", "Dumbbell Row" -> {
                        muscleImpacts["Biceps"] = (muscleImpacts["Biceps"] ?: 0.0) + (completedCount * 0.5)
                    }
                    "Pull-ups" -> {
                        muscleImpacts["Biceps"] = (muscleImpacts["Biceps"] ?: 0.0) + (completedCount * 0.6)
                    }
                    else -> {
                        // Catches all squat variants (the seeded name is "Barbell Back Squat",
                        // not "Barbell Squat" - exact-match would silently never fire).
                        if (exercise.name.contains("Squat", ignoreCase = true)) {
                            muscleImpacts["Core"] = (muscleImpacts["Core"] ?: 0.0) + (completedCount * 0.3)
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
        launchSetEdit {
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
                    shiftStartingScores(reversedStrength - profile.strengthScore, reversedStamina - profile.staminaScore)
                }
            }
            plans.onWorkoutDeleted(workoutId)
            repository.deleteWorkoutSetsForWorkout(workoutId)
            repository.deleteWorkout(workoutId)
            selectedWorkoutDetail.value = null
            refreshExerciseUsageStats()
        }
    }

    // --- Dynamic Workout Sets & Exercises ---

    fun addSetToExercise(exerciseId: Int) {
        launchSetEdit {
            val activeId = activeWorkout.value?.id ?: return@launchSetEdit
            val sets = repository.getSetsForWorkout(activeId).filter { it.exerciseId == exerciseId }
            val nextSetNum = (sets.maxOfOrNull { it.setNumber } ?: 0) + 1
            
            // Try to copy recommendation from the last set, or use defaults
            val lastSet = sets.lastOrNull()
            val exercise = repository.getExerciseById(exerciseId) ?: return@launchSetEdit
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

    fun removeSetFromExercise(setId: Long, exerciseId: Int) {
        launchSetEdit {
            val activeId = activeWorkout.value?.id ?: return@launchSetEdit
            repository.deleteWorkoutSet(setId)

            // Re-order remaining sets
            repository.getSetsForWorkout(activeId)
                .filter { it.exerciseId == exerciseId }
                .forEachIndexed { index, set -> repository.updateWorkoutSet(set.copy(setNumber = index + 1)) }

            onSetsRemoved(activeId, exerciseId, listOf(setId))
        }
    }

    /** Logged sets can be removed too, so this takes back what they did to timers, records, scores and totals. */
    private suspend fun onSetsRemoved(workoutId: Long, exerciseId: Int, setIds: List<Long>) {
        if (countdownSetId.value in setIds || walks.walk.value?.setId in setIds) cancelCountdown()
        setIds.forEach { undoScoreGain(it) }
        reevaluatePRsForExercise(workoutId, exerciseId)
        loadExerciseStatesForWorkout(workoutId)
        recalculateActiveWorkoutIntensity()
    }

    private fun defaultSetCount(exercise: ExerciseEntity): Int = if (exercise.type == "CARDIO") 1 else 3

    fun addExerciseToWorkout(exerciseId: Int) {
        launchSetEdit {
            val activeId = activeWorkout.value?.id ?: return@launchSetEdit

            // Check if already exists in active workout
            val existingSets = repository.getSetsForWorkout(activeId)
            if (existingSets.any { it.exerciseId == exerciseId }) return@launchSetEdit // Already exists

            val exercise = repository.getExerciseById(exerciseId) ?: return@launchSetEdit
            val rec = recommendationFor(exercise, repository.getUserProfile())
            val setsToInsert = (1..defaultSetCount(exercise)).map { setNum ->
                WorkoutSetEntity(workoutId = activeId, exerciseId = exerciseId, setNumber = setNum).withRecommendation(rec)
            }
            repository.insertWorkoutSets(setsToInsert)
            loadExerciseStatesForWorkout(activeId)
        }
    }

    fun removeExerciseFromWorkout(exerciseId: Int) {
        launchSetEdit {
            val activeId = activeWorkout.value?.id ?: return@launchSetEdit
            val setIds = repository.getSetsForWorkout(activeId).filter { it.exerciseId == exerciseId }.map { it.id }
            setIds.forEach { repository.deleteWorkoutSet(it) }
            onSetsRemoved(activeId, exerciseId, setIds)
        }
    }

    fun replaceExerciseInWorkout(oldExerciseId: Int, newExerciseId: Int) {
        launchSetEdit {
            val activeId = activeWorkout.value?.id ?: return@launchSetEdit
            val newExercise = repository.getExerciseById(newExerciseId) ?: return@launchSetEdit

            // Check if new exercise is already in the workout (can't replace with one that's already there)
            val existingSets = repository.getSetsForWorkout(activeId)
            if (existingSets.any { it.exerciseId == newExerciseId }) return@launchSetEdit

            val sets = existingSets.filter { it.exerciseId == oldExerciseId }
            if (sets.isEmpty()) return@launchSetEdit
            sets.forEach { repository.deleteWorkoutSet(it.id) }

            // As many sets as before, unless one of the two is cardio, which is a single long set.
            val wasCardio = repository.getExerciseById(oldExerciseId)?.type == "CARDIO"
            val count = if (wasCardio == (newExercise.type == "CARDIO")) sets.size else defaultSetCount(newExercise)
            val rec = recommendationFor(newExercise, repository.getUserProfile())
            // Exercises are listed in the order of their sets' ids, so taking those over keeps the place.
            val setsToInsert = List(count) { index ->
                WorkoutSetEntity(
                    id = sets.getOrNull(index)?.id ?: 0, workoutId = activeId, exerciseId = newExerciseId, setNumber = index + 1
                ).withRecommendation(rec)
            }
            repository.insertWorkoutSets(setsToInsert)
            onSetsRemoved(activeId, oldExerciseId, sets.map { it.id })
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
                name = name.trim(),
                type = type,
                bodyPart = bodyPart,
                impactLevel = impactLevel,
                category = categoryForNewExercise(category, bodyPart),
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

    private suspend fun reevaluatePRsForExercise(workoutId: Long, exerciseId: Int) {
        val exercise = repository.getExerciseById(exerciseId) ?: return
        markRecords(workoutId, exercise)

        // The set was corrected, unticked or removed, so there is nothing left to celebrate.
        val hasRecord = repository.getSetsForWorkout(workoutId).any { it.exerciseId == exerciseId && it.isPR }
        if (!hasRecord && recordBrokenCelebration.value?.exerciseName == exercise.name) {
            recordBrokenCelebration.value = null
            celebrationBaselineForExercise.remove("$workoutId:$exerciseId")
        }
    }

    private suspend fun markRecords(workoutId: Long, exercise: ExerciseEntity) {
        val exerciseId = exercise.id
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
                        val oldIncl = if ((pastBestSet.inclinePct ?: 0.0) > 0.0) " at ${formatNumber(pastBestSet.inclinePct ?: 0.0)}%" else ""
                        val newIncl = if ((currentBestSet.inclinePct ?: 0.0) > 0.0) " at ${formatNumber(currentBestSet.inclinePct ?: 0.0)}%" else ""
                        val freshOldRec = "${formatNumber(pastBestSet.distance ?: 0.0)} km$oldIncl"
                        val newRec = "${formatNumber(currentBestSet.distance ?: 0.0)} km$newIncl"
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

    // --- User Profile & Strength Logic ---

    companion object {
        fun currentRecoveryPct(fatigue: MuscleFatigue?, now: Long = System.currentTimeMillis()): Double =
            WorkoutProgressionHelper.currentRecoveryPct(fatigue, now)

        fun deriveRankTier(strengthScore: Double, staminaScore: Double): String =
            WorkoutProgressionHelper.deriveRankTier(strengthScore, staminaScore)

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
        workoutLengthMinutes: Int = 45,
        plan: PlanSetup? = null
    ) {
        // Set before the profile exists, which is what ends onboarding.
        if (plan != null) isStartingPlan.value = true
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

            // Steps were offered during onboarding, so someone who passed them by isn't asked again.
            if (settings.stepsChoice == StepsChoice.NOT_ASKED) settings.stepsChoice = StepsChoice.OFF

            if (plan != null) makePlan(plan)
            updateScores()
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
            plans.forgetExercises()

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
        val planned = draft.planWorkoutId?.let { plans.workout(it) }
        val suits = if (planned != null) PlanExercises.fits(planned.planKind, exercise)
        else exercisePools(draft.category, listOf(exercise)).let { (main, cardio) -> exercise in main || exercise in cardio }
        if (isExerciseAvailable(exercise, owned) && suits) {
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

        // A plan's main lift has its own list of stand-ins.
        plans.replacementForMainLift(exerciseId)?.takeIf { new -> existingSets.none { it.exerciseId == new.id } }?.let {
            replaceExerciseInWorkout(exerciseId, it.id)
            return
        }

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
            plans.forgetExercises()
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
            plans.forgetExercises()
            regenerateActiveDraftIfSafe()
        }
    }

    // Re-rolls exercise selection for the current draft workout - used whenever a setting that
    // feeds into selection (equipment, difficulty) changes, and by the manual shuffle action.
    // Skipped if the draft is already started or completed, since wiping its sets at that point
    // would discard logged progress rather than just reshuffling an unstarted plan.
    private suspend fun regenerateActiveDraftIfSafe() = draftChanges.withLock {
        val draft = activeWorkout.value ?: return@withLock
        if (draft.isCompleted || draft.isStarted) return@withLock
        repository.deleteWorkoutSetsForWorkout(draft.id)
        generateExercisesForWorkout(draft)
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
        launchSetEdit {
            val currentProfile = repository.getUserProfile() ?: return@launchSetEdit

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
            shiftStartingScores(newStrength - currentProfile.strengthScore, newStamina - currentProfile.staminaScore)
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
            plans.forgetExercises()
            regenerateActiveDraftIfSafe()
        }
    }

    fun setAllEquipmentOwned() {
        viewModelScope.launch {
            val currentProfile = repository.getUserProfile() ?: return@launch
            repository.saveUserProfile(currentProfile.copy(equipmentOwned = com.example.workoutbuddy.data.Equipment.allIdsCsv))
            plans.forgetExercises()
        }
    }

    // Bulk replace, used by "Select All" / "Deselect All" and applying a saved preset, rather
    // than toggling each piece of equipment individually.
    fun setEquipmentOwnedSet(equipment: Set<com.example.workoutbuddy.data.Equipment>) {
        viewModelScope.launch {
            val currentProfile = repository.getUserProfile() ?: return@launch
            repository.saveUserProfile(currentProfile.copy(equipmentOwned = equipment.joinToString(",") { it.id }))
            plans.forgetExercises()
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

        viewModelScope.launch { updateScores() }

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
        walks.refresh()
        if (isCountdownActive.value && countdownRemaining.value > 0) {
            if (isCountdownPaused.value) {
                startCountdownJob() // it waits until the timer is resumed
            } else {
                val remaining = (countdownRemaining.value - elapsedSeconds).toInt()
                if (remaining > 0) {
                    countdownRemaining.value = remaining
                    startCountdownJob()
                } else {
                    countdownRemaining.value = 0
                    onCountdownComplete(endedAt = System.currentTimeMillis() + remaining * 1000L)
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

    // Keep this last. A query that is answered right away continues without waiting, and would
    // find properties declared further down still null.
    init {
        viewModelScope.launch {
            repository.getUserProfileFlow().collect { profile ->
                _userProfile.value = profile
                isProfileLoaded.value = true
            }
        }
        viewModelScope.launch {
            repository.seedDatabaseIfEmpty()
            updateScores()
            loadOrGenerateActiveWorkout()
        }
        viewModelScope.launch { repository.observePlanData().conflate().collect { updatePlanState() } }
        // Anything changed before this finishes loading is newer, so it wins.
        viewModelScope.launch { restTimes.value = repository.getRestTimes() + restTimes.value }
        refreshExerciseUsageStats()
        
        // Listen for selected date changes to update history list
        viewModelScope.launch {
            // A workout finished or deleted since changes the list as well.
            combine(selectedDate, repository.getAllCompletedWorkouts()) { timestamp, _ -> timestamp }
                .collect { updateWorkoutsForSelectedDate(it) }
        }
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
    /** Best set and latest set from earlier workouts, or null when it hasn't been done before. */
    val best: SetValues? = null,
    val last: SetValues? = null,
    val target: ExerciseTarget? = null
)

data class ExerciseTarget(val isMainLift: Boolean, val note: TargetNote)

data class WorkoutSummaryState(
    val workoutId: Long,
    val category: String,
    val totalCalories: Double,
    val totalSteps: Int,
    /** Exercise name and winning set of every record broken. */
    val records: List<Pair<String, String>>,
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
