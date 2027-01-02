package com.example.workoutbuddy.data

import com.example.workoutbuddy.data.database.*
import com.example.workoutbuddy.viewmodel.SelectionRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class WorkoutRepository(private val workoutDao: WorkoutDao) {

    suspend fun seedDatabaseIfEmpty() = withContext(Dispatchers.IO) {
        // Full seed on first run. On later runs, top up seed exercises added in an app
        // update (matched by name) and refresh the content fields of existing ones, so
        // fixes to descriptions/how-tos/video links reach existing installs. Scoring
        // fields and user-created exercises are left untouched.
        if (workoutDao.getExerciseCount() == 0) {
            workoutDao.insertExercises(DatabaseInitializer.getSeedExercises())
            return@withContext
        }
        val existingByName = workoutDao.getAllExercisesOnce().associateBy { it.name }
        val toUpsert = DatabaseInitializer.getSeedExercises().mapNotNull { seed ->
            val existing = existingByName[seed.name]
            when {
                existing == null -> seed
                existing.description != seed.description ||
                    existing.howToSteps != seed.howToSteps ||
                    existing.youtubeUrl != seed.youtubeUrl ||
                    existing.bodyPart != seed.bodyPart ||
                    existing.category != seed.category ||
                    existing.difficulty != seed.difficulty ||
                    existing.type != seed.type ||
                    existing.impactLevel != seed.impactLevel ||
                    existing.usesWeight != seed.usesWeight ||
                    existing.equipment != seed.equipment ->
                    existing.copy(
                        description = seed.description,
                        howToSteps = seed.howToSteps,
                        youtubeUrl = seed.youtubeUrl,
                        bodyPart = seed.bodyPart,
                        category = seed.category,
                        difficulty = seed.difficulty,
                        type = seed.type,
                        impactLevel = seed.impactLevel,
                        usesWeight = seed.usesWeight,
                        equipment = seed.equipment
                    )
                else -> null
            }
        }
        if (toUpsert.isNotEmpty()) {
            workoutDao.insertExercises(toUpsert)
        }
    }

    fun getAllExercises(): Flow<List<ExerciseEntity>> = workoutDao.getAllExercises()

    suspend fun insertExercise(exercise: ExerciseEntity): Long = withContext(Dispatchers.IO) {
        workoutDao.insertExercise(exercise)
    }

    suspend fun getExerciseById(id: Int): ExerciseEntity? = withContext(Dispatchers.IO) {
        workoutDao.getExerciseById(id)
    }

    suspend fun getActiveWorkoutDraft(): WorkoutEntity? = withContext(Dispatchers.IO) {
        workoutDao.getActiveWorkoutDraft()
    }

    suspend fun createActiveWorkoutDraft(category: String, startingStrength: Double, startingStamina: Double, planWorkoutId: Long? = null): WorkoutEntity = withContext(Dispatchers.IO) {
        val newWorkout = WorkoutEntity(
            date = System.currentTimeMillis(),
            category = category,
            isCompleted = false,
            startingStrengthScore = startingStrength,
            startingStaminaScore = startingStamina,
            planWorkoutId = planWorkoutId
        )
        val id = workoutDao.insertWorkout(newWorkout)
        newWorkout.copy(id = id)
    }

    suspend fun getWorkoutById(id: Long): WorkoutEntity? = withContext(Dispatchers.IO) {
        workoutDao.getWorkoutById(id)
    }

    suspend fun updateWorkout(workout: WorkoutEntity) = withContext(Dispatchers.IO) {
        workoutDao.updateWorkout(workout)
    }

    suspend fun saveDraftDuration(workoutId: Long, seconds: Long) = withContext(Dispatchers.IO) {
        workoutDao.saveDraftDuration(workoutId, seconds)
    }

    suspend fun deleteWorkout(workoutId: Long) = withContext(Dispatchers.IO) {
        workoutDao.deleteWorkout(workoutId)
    }

    suspend fun getLast5CompletedWorkouts(): List<WorkoutEntity> = withContext(Dispatchers.IO) {
        workoutDao.getLast5CompletedWorkouts()
    }

    fun getAllCompletedWorkouts(): Flow<List<WorkoutEntity>> = workoutDao.getAllCompletedWorkouts()

    suspend fun getCompletedWorkoutsForDate(startOfDay: Long, endOfDay: Long): List<WorkoutEntity> = withContext(Dispatchers.IO) {
        workoutDao.getCompletedWorkoutsForDate(startOfDay, endOfDay)
    }

    suspend fun getLastCompletedWorkoutDateForTypes(types: List<String>): Long? = withContext(Dispatchers.IO) {
        workoutDao.getLastCompletedWorkoutDateForTypes(types)
    }

    suspend fun insertWorkoutSets(sets: List<WorkoutSetEntity>) = withContext(Dispatchers.IO) {
        workoutDao.insertWorkoutSets(sets)
    }

    suspend fun insertWorkoutSet(set: WorkoutSetEntity): Long = withContext(Dispatchers.IO) {
        workoutDao.insertWorkoutSet(set)
    }

    suspend fun updateWorkoutSet(set: WorkoutSetEntity) = withContext(Dispatchers.IO) {
        workoutDao.updateWorkoutSet(set)
    }

    suspend fun deleteWorkoutSet(setId: Long) = withContext(Dispatchers.IO) {
        workoutDao.deleteWorkoutSet(setId)
    }

    suspend fun deleteWorkoutSetsForWorkout(workoutId: Long) = withContext(Dispatchers.IO) {
        workoutDao.deleteWorkoutSetsForWorkout(workoutId)
    }

    suspend fun getSetsForWorkout(workoutId: Long): List<WorkoutSetEntity> = withContext(Dispatchers.IO) {
        workoutDao.getSetsForWorkout(workoutId)
    }

    fun getSetsForWorkoutFlow(workoutId: Long): Flow<List<WorkoutSetEntity>> = workoutDao.getSetsForWorkoutFlow(workoutId)

    suspend fun getBestWeightForExercise(exerciseId: Int): Double? = withContext(Dispatchers.IO) {
        workoutDao.getBestWeightForExercise(exerciseId)
    }

    suspend fun getBestTimeForExercise(exerciseId: Int): Int? = withContext(Dispatchers.IO) {
        workoutDao.getBestTimeForExercise(exerciseId)
    }

    suspend fun getBestDistanceForExercise(exerciseId: Int): Double? = withContext(Dispatchers.IO) {
        workoutDao.getBestDistanceForExercise(exerciseId)
    }

    suspend fun getPreviousWorkoutSetsForExercise(exerciseId: Int): List<WorkoutSetEntity> = withContext(Dispatchers.IO) {
        workoutDao.getPreviousWorkoutSetsForExercise(exerciseId)
    }

    suspend fun getBestLiftSet(exercise: ExerciseEntity): WorkoutSetEntity? = withContext(Dispatchers.IO) {
        if (exercise.usesWeight) workoutDao.getBestSetForExercise(exercise.id)
        else workoutDao.getBestRepsSetForExercise(exercise.id)
    }

    suspend fun getBestDistanceSetForExercise(exerciseId: Int): WorkoutSetEntity? = withContext(Dispatchers.IO) {
        workoutDao.getBestDistanceSetForExercise(exerciseId)
    }

    suspend fun getBestTimeSetForExercise(exerciseId: Int): WorkoutSetEntity? = withContext(Dispatchers.IO) {
        workoutDao.getBestTimeSetForExercise(exerciseId)
    }

    suspend fun getCompletedWorkoutCountForExercise(exerciseId: Int): Int = withContext(Dispatchers.IO) {
        workoutDao.getCompletedWorkoutCountForExercise(exerciseId)
    }

    suspend fun getExerciseUsageStats(): List<ExerciseUsageStat> = withContext(Dispatchers.IO) {
        workoutDao.getExerciseUsageStats()
    }

    fun getUserProfileFlow(): Flow<UserProfileEntity?> = workoutDao.getUserProfileFlow()

    suspend fun getUserProfile(): UserProfileEntity? = withContext(Dispatchers.IO) {
        workoutDao.getUserProfile()
    }

    suspend fun saveUserProfile(profile: UserProfileEntity) = withContext(Dispatchers.IO) {
        workoutDao.insertUserProfile(profile)
    }

    fun getAllPreferences(): Flow<List<ExercisePreferenceEntity>> = workoutDao.getAllPreferences()

    suspend fun getAllPreferencesOnce(): List<ExercisePreferenceEntity> = withContext(Dispatchers.IO) {
        workoutDao.getAllPreferencesOnce()
    }

    suspend fun upsertPreference(preference: ExercisePreferenceEntity) = withContext(Dispatchers.IO) {
        workoutDao.upsertPreference(preference)
    }

    suspend fun deletePreference(exerciseId: Int) = withContext(Dispatchers.IO) {
        workoutDao.deletePreference(exerciseId)
    }

    /** Rest times the user chose, by exercise id. */
    suspend fun getRestTimes(): Map<Int, Int> = withContext(Dispatchers.IO) {
        workoutDao.getRestTimes().associate { it.exerciseId to it.seconds }
    }

    /** Saves the user's rest time for an exercise; null goes back to the default. */
    suspend fun setRestTime(exerciseId: Int, seconds: Int?) = withContext(Dispatchers.IO) {
        if (seconds == null) workoutDao.deleteRestTime(exerciseId)
        else workoutDao.upsertRestTime(ExerciseRestTimeEntity(exerciseId, seconds))
    }

    fun getAllEquipmentPresets(): Flow<List<EquipmentPresetEntity>> = workoutDao.getAllEquipmentPresets()

    suspend fun insertEquipmentPreset(preset: EquipmentPresetEntity): Long = withContext(Dispatchers.IO) {
        workoutDao.insertEquipmentPreset(preset)
    }

    suspend fun deleteEquipmentPreset(id: Int) = withContext(Dispatchers.IO) {
        workoutDao.deleteEquipmentPreset(id)
    }

    fun getLoggedSetsSinceFlow(since: Long): Flow<List<LoggedSet>> = workoutDao.getLoggedSetsSinceFlow(since)

    suspend fun getLoggedSetsSince(since: Long): List<LoggedSet> = withContext(Dispatchers.IO) {
        workoutDao.getLoggedSetsSince(since)
    }

    /** The last two workouts an exercise was done in, newest first, each with all its planned sets. */
    suspend fun getRecentSessions(exerciseId: Int): List<List<WorkoutSetEntity>> = withContext(Dispatchers.IO) {
        workoutDao.getRecentSessionSets(exerciseId).groupBy { it.workoutId }.values.toList()
    }

    /** What may be picked for the user, from their profile and exercise preferences. */
    suspend fun getSelectionRules(): SelectionRules = withContext(Dispatchers.IO) {
        val profile = workoutDao.getUserProfile()
        SelectionRules(
            equipment = Equipment.parseCsv(profile?.equipmentOwned ?: Equipment.allIdsCsv),
            // Set at profile creation or by migration, so MEDIUM is only a defensive fallback.
            difficulty = Difficulty.fromName(profile?.difficultyCeiling) ?: Difficulty.MEDIUM,
            preferences = workoutDao.getAllPreferencesOnce()
                .mapNotNull { pref -> Frequency.fromName(pref.frequency)?.let { pref.exerciseId to it } }
                .toMap()
        )
    }

    // --- Plans ---

    suspend fun startPlan(plan: PlanEntity, kinds: List<String>, mainLifts: List<PlanMainLiftEntity>): Long =
        withContext(Dispatchers.IO) { workoutDao.startPlan(plan, kinds, mainLifts) }

    suspend fun updatePlan(plan: PlanEntity) = withContext(Dispatchers.IO) { workoutDao.updatePlan(plan) }

    suspend fun getPlan(id: Long): PlanEntity? = withContext(Dispatchers.IO) { workoutDao.getPlan(id) }

    suspend fun getActivePlan(): PlanEntity? = withContext(Dispatchers.IO) { workoutDao.getActivePlan() }

    suspend fun getLatestPlan(): PlanEntity? = withContext(Dispatchers.IO) { workoutDao.getLatestPlan() }

    suspend fun updatePlanWorkout(workout: PlanWorkoutEntity) = withContext(Dispatchers.IO) { workoutDao.updatePlanWorkout(workout) }

    suspend fun getPlanWorkouts(planId: Long): List<PlanWorkoutEntity> = withContext(Dispatchers.IO) { workoutDao.getPlanWorkouts(planId) }

    suspend fun getPlanWorkout(id: Long): PlanWorkoutEntity? = withContext(Dispatchers.IO) { workoutDao.getPlanWorkout(id) }

    suspend fun getPlanWorkoutCompletedBy(workoutId: Long): PlanWorkoutEntity? =
        withContext(Dispatchers.IO) { workoutDao.getPlanWorkoutCompletedBy(workoutId) }

    suspend fun clearPlannedExercises() = withContext(Dispatchers.IO) { workoutDao.clearPlannedExercises() }

    fun observePlanData(): Flow<Int> = workoutDao.observePlanData()

    suspend fun getLastPlannedWorkoutDate(): Long? = withContext(Dispatchers.IO) { workoutDao.getLastPlannedWorkoutDate() }

    suspend fun getWorkoutsInPlan(planId: Long): List<WorkoutEntity> = withContext(Dispatchers.IO) { workoutDao.getWorkoutsInPlan(planId) }

    suspend fun getPlanMainLifts(planId: Long): List<PlanMainLiftEntity> = withContext(Dispatchers.IO) { workoutDao.getPlanMainLifts(planId) }

    suspend fun savePlanMainLift(lift: PlanMainLiftEntity) = withContext(Dispatchers.IO) { workoutDao.upsertPlanMainLifts(listOf(lift)) }

    // --- Steps ---

    suspend fun getStepDaysSince(day: Long): List<StepDayEntity> = withContext(Dispatchers.IO) { workoutDao.getStepDaysSince(day) }

    suspend fun saveStepDays(days: List<StepDayEntity>) = withContext(Dispatchers.IO) { workoutDao.upsertStepDays(days) }

    suspend fun deleteStepDays() = withContext(Dispatchers.IO) { workoutDao.deleteStepDays() }

    suspend fun getTimedWalks(since: Long): List<WorkoutSetEntity> = withContext(Dispatchers.IO) { workoutDao.getTimedWalks(since) }

    /** When workouts with cardio or a hold were finished. */
    suspend fun getEnduranceWorkoutDates(since: Long): List<Long> = withContext(Dispatchers.IO) { workoutDao.getEnduranceWorkoutDates(since) }

    suspend fun getLoggedExerciseIds(): List<Int> = withContext(Dispatchers.IO) {
        workoutDao.getLoggedExerciseIds()
    }

    suspend fun getCompletedSetsForExerciseOrdered(exerciseId: Int): List<WorkoutSetEntity> = withContext(Dispatchers.IO) {
        workoutDao.getCompletedSetsForExerciseOrdered(exerciseId)
    }

    suspend fun getLoggedSetsForExercise(exerciseId: Int): List<LoggedSet> = withContext(Dispatchers.IO) {
        workoutDao.getLoggedSetsForExercise(exerciseId)
    }
}
