package com.example.workoutbuddy.data

import com.example.workoutbuddy.data.database.*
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
                    existing.usesWeight != seed.usesWeight ->
                    existing.copy(
                        description = seed.description,
                        howToSteps = seed.howToSteps,
                        youtubeUrl = seed.youtubeUrl,
                        bodyPart = seed.bodyPart,
                        category = seed.category,
                        difficulty = seed.difficulty,
                        type = seed.type,
                        impactLevel = seed.impactLevel,
                        usesWeight = seed.usesWeight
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

    suspend fun getExercisesByCategory(category: String): List<ExerciseEntity> = withContext(Dispatchers.IO) {
        workoutDao.getExercisesByCategory(category)
    }

    suspend fun getActiveWorkoutDraft(): WorkoutEntity? = withContext(Dispatchers.IO) {
        workoutDao.getActiveWorkoutDraft()
    }

    suspend fun createActiveWorkoutDraft(category: String, startingStrength: Double, startingStamina: Double): WorkoutEntity = withContext(Dispatchers.IO) {
        val newWorkout = WorkoutEntity(
            date = System.currentTimeMillis(),
            category = category,
            isCompleted = false,
            startingStrengthScore = startingStrength,
            startingStaminaScore = startingStamina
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

    fun getAllRecoveryFlow(): Flow<List<MuscleGroupRecoveryEntity>> = workoutDao.getAllRecoveryFlow()

    suspend fun getRecovery(muscleGroup: String): MuscleGroupRecoveryEntity? = withContext(Dispatchers.IO) {
        workoutDao.getRecovery(muscleGroup)
    }

    suspend fun upsertRecovery(recovery: MuscleGroupRecoveryEntity) = withContext(Dispatchers.IO) {
        workoutDao.upsertRecovery(recovery)
    }

    suspend fun getLoggedExerciseIds(): List<Int> = withContext(Dispatchers.IO) {
        workoutDao.getLoggedExerciseIds()
    }

    suspend fun getCompletedSetsForExerciseOrdered(exerciseId: Int): List<WorkoutSetEntity> = withContext(Dispatchers.IO) {
        workoutDao.getCompletedSetsForExerciseOrdered(exerciseId)
    }
}
