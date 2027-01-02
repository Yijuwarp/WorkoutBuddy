package com.example.workoutbuddy.data.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutDao {
    // Exercise Queries
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertExercises(exercises: List<ExerciseEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertExercise(exercise: ExerciseEntity): Long

    @Query("SELECT COUNT(*) FROM exercises")
    fun getExerciseCount(): Int

    @Query("SELECT name FROM exercises")
    fun getAllExerciseNames(): List<String>

    @Query("SELECT * FROM exercises")
    fun getAllExercisesOnce(): List<ExerciseEntity>

    @Query("SELECT * FROM exercises")
    fun getAllExercises(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercises WHERE id = :id")
    fun getExerciseById(id: Int): ExerciseEntity?

    // Workout Queries
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertWorkout(workout: WorkoutEntity): Long

    @Update
    fun updateWorkout(workout: WorkoutEntity)

    // The timer may still be saving when the workout is finished, which must not undo that.
    @Query("UPDATE workouts SET durationInSeconds = :seconds WHERE id = :workoutId AND isCompleted = 0")
    fun saveDraftDuration(workoutId: Long, seconds: Long)

    @Query("DELETE FROM workouts WHERE id = :workoutId")
    fun deleteWorkout(workoutId: Long)

    @Query("SELECT * FROM workouts WHERE isCompleted = 0 LIMIT 1")
    fun getActiveWorkoutDraft(): WorkoutEntity?

    @Query("SELECT * FROM workouts WHERE isCompleted = 1 ORDER BY date DESC LIMIT 5")
    fun getLast5CompletedWorkouts(): List<WorkoutEntity>

    @Query("SELECT * FROM workouts WHERE isCompleted = 1 ORDER BY date DESC LIMIT 100")
    fun getLast100CompletedWorkouts(): List<WorkoutEntity>

    @Query("SELECT * FROM workouts WHERE isCompleted = 1 ORDER BY date DESC")
    fun getAllCompletedWorkouts(): Flow<List<WorkoutEntity>>

    @Query("SELECT * FROM workouts WHERE id = :id")
    fun getWorkoutById(id: Long): WorkoutEntity?

    @Query("SELECT * FROM workouts WHERE isCompleted = 1 AND date >= :startOfDay AND date < :endOfDay ORDER BY date DESC")
    fun getCompletedWorkoutsForDate(startOfDay: Long, endOfDay: Long): List<WorkoutEntity>

    @Query("SELECT MAX(w.date) FROM workouts w INNER JOIN workout_sets s ON s.workoutId = w.id INNER JOIN exercises e ON e.id = s.exerciseId WHERE w.isCompleted = 1 AND s.isCompleted = 1 AND e.type IN (:types)")
    fun getLastCompletedWorkoutDateForTypes(types: List<String>): Long?

    // Workout Set Queries
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertWorkoutSets(sets: List<WorkoutSetEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertWorkoutSet(set: WorkoutSetEntity): Long

    @Update
    fun updateWorkoutSet(set: WorkoutSetEntity)

    @Query("DELETE FROM workout_sets WHERE id = :setId")
    fun deleteWorkoutSet(setId: Long)

    @Query("DELETE FROM workout_sets WHERE workoutId = :workoutId")
    fun deleteWorkoutSetsForWorkout(workoutId: Long)

    @Query("SELECT * FROM workout_sets WHERE workoutId = :workoutId ORDER BY setNumber ASC, id ASC")
    fun getSetsForWorkout(workoutId: Long): List<WorkoutSetEntity>

    @Query("SELECT * FROM workout_sets WHERE workoutId = :workoutId ORDER BY setNumber ASC")
    fun getSetsForWorkoutFlow(workoutId: Long): Flow<List<WorkoutSetEntity>>

    // PR and History Queries
    @Query("SELECT MAX(s.weight) FROM workout_sets s INNER JOIN workouts w ON s.workoutId = w.id WHERE s.exerciseId = :exerciseId AND s.isCompleted = 1 AND w.isCompleted = 1")
    fun getBestWeightForExercise(exerciseId: Int): Double?

    @Query("SELECT MAX(s.time) FROM workout_sets s INNER JOIN workouts w ON s.workoutId = w.id WHERE s.exerciseId = :exerciseId AND s.isCompleted = 1 AND w.isCompleted = 1")
    fun getBestTimeForExercise(exerciseId: Int): Int?

    @Query("SELECT MAX(s.distance) FROM workout_sets s INNER JOIN workouts w ON s.workoutId = w.id WHERE s.exerciseId = :exerciseId AND s.isCompleted = 1 AND w.isCompleted = 1")
    fun getBestDistanceForExercise(exerciseId: Int): Double?

    // Gets all sets of an exercise from the most recent workout where it was performed
    @Query("SELECT s.* FROM workout_sets s INNER JOIN workouts w ON s.workoutId = w.id WHERE s.exerciseId = :exerciseId AND w.isCompleted = 1 AND s.workoutId = (SELECT s2.workoutId FROM workout_sets s2 INNER JOIN workouts w2 ON s2.workoutId = w2.id WHERE s2.exerciseId = :exerciseId AND s2.isCompleted = 1 AND w2.isCompleted = 1 ORDER BY s2.id DESC LIMIT 1) ORDER BY s.setNumber ASC")
    fun getPreviousWorkoutSetsForExercise(exerciseId: Int): List<WorkoutSetEntity>

    @Query("SELECT s.* FROM workout_sets s INNER JOIN workouts w ON s.workoutId = w.id WHERE s.exerciseId = :exerciseId AND s.isCompleted = 1 AND w.isCompleted = 1 ORDER BY s.weight DESC, s.reps DESC LIMIT 1")
    fun getBestSetForExercise(exerciseId: Int): WorkoutSetEntity?

    // Bodyweight lifts are ranked on reps alone, even if old sets have a weight logged.
    @Query("SELECT s.* FROM workout_sets s INNER JOIN workouts w ON s.workoutId = w.id WHERE s.exerciseId = :exerciseId AND s.isCompleted = 1 AND w.isCompleted = 1 ORDER BY s.reps DESC LIMIT 1")
    fun getBestRepsSetForExercise(exerciseId: Int): WorkoutSetEntity?

    @Query("SELECT s.* FROM workout_sets s INNER JOIN workouts w ON s.workoutId = w.id WHERE s.exerciseId = :exerciseId AND s.isCompleted = 1 AND w.isCompleted = 1 ORDER BY s.distance DESC, COALESCE(s.inclinePct, 0.0) DESC, s.time ASC LIMIT 1")
    fun getBestDistanceSetForExercise(exerciseId: Int): WorkoutSetEntity?

    @Query("SELECT s.* FROM workout_sets s INNER JOIN workouts w ON s.workoutId = w.id WHERE s.exerciseId = :exerciseId AND s.isCompleted = 1 AND w.isCompleted = 1 ORDER BY s.time DESC LIMIT 1")
    fun getBestTimeSetForExercise(exerciseId: Int): WorkoutSetEntity?

    @Query("SELECT COUNT(DISTINCT s.workoutId) FROM workout_sets s INNER JOIN workouts w ON s.workoutId = w.id WHERE s.exerciseId = :exerciseId AND s.isCompleted = 1 AND w.isCompleted = 1")
    fun getCompletedWorkoutCountForExercise(exerciseId: Int): Int

    // Per-exercise usage stats (times logged + most recent use) for the exercise picker's
    // "Most Logged" / "Recent" sort modes, computed in one pass rather than N+1 per exercise.
    @Query("SELECT s.exerciseId AS exerciseId, COUNT(*) AS logCount, MAX(w.date) AS lastUsedDate FROM workout_sets s INNER JOIN workouts w ON s.workoutId = w.id WHERE s.isCompleted = 1 AND w.isCompleted = 1 GROUP BY s.exerciseId")
    fun getExerciseUsageStats(): List<ExerciseUsageStat>

    // User Profile Queries
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertUserProfile(profile: UserProfileEntity)

    @Query("SELECT * FROM user_profile WHERE id = 1 LIMIT 1")
    fun getUserProfile(): UserProfileEntity?

    @Query("SELECT * FROM user_profile WHERE id = 1 LIMIT 1")
    fun getUserProfileFlow(): Flow<UserProfileEntity?>

    // Exercise Preference Queries
    @Query("SELECT * FROM exercise_preferences")
    fun getAllPreferences(): Flow<List<ExercisePreferenceEntity>>

    @Query("SELECT * FROM exercise_preferences")
    fun getAllPreferencesOnce(): List<ExercisePreferenceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertPreference(preference: ExercisePreferenceEntity)

    @Query("DELETE FROM exercise_preferences WHERE exerciseId = :exerciseId")
    fun deletePreference(exerciseId: Int)

    // Rest Time Queries
    @Query("SELECT * FROM exercise_rest_times")
    fun getRestTimes(): List<ExerciseRestTimeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertRestTime(restTime: ExerciseRestTimeEntity)

    @Query("DELETE FROM exercise_rest_times WHERE exerciseId = :exerciseId")
    fun deleteRestTime(exerciseId: Int)

    // Equipment Preset Queries
    @Query("SELECT * FROM equipment_presets ORDER BY id ASC")
    fun getAllEquipmentPresets(): Flow<List<EquipmentPresetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertEquipmentPreset(preset: EquipmentPresetEntity): Long

    @Query("DELETE FROM equipment_presets WHERE id = :id")
    fun deleteEquipmentPreset(id: Int)

    // Recovery: completed sets of recent workouts, including the one in progress
    @Transaction
    @Query("SELECT s.*, w.date AS workoutDate, w.category AS workoutCategory FROM workout_sets s INNER JOIN workouts w ON s.workoutId = w.id WHERE s.isCompleted = 1 AND w.date >= :since")
    fun getLoggedSetsSince(since: Long): List<LoggedSet>

    @Transaction
    @Query("SELECT s.*, w.date AS workoutDate, w.category AS workoutCategory FROM workout_sets s INNER JOIN workouts w ON s.workoutId = w.id WHERE s.isCompleted = 1 AND w.date >= :since")
    fun getLoggedSetsSinceFlow(since: Long): Flow<List<LoggedSet>>

    // Every planned set of the last two workouts the exercise was done in, newest workout first
    @Query("SELECT s.* FROM workout_sets s INNER JOIN workouts w ON s.workoutId = w.id WHERE s.exerciseId = :exerciseId AND w.isCompleted = 1 AND w.id IN (SELECT w2.id FROM workouts w2 INNER JOIN workout_sets s2 ON s2.workoutId = w2.id WHERE s2.exerciseId = :exerciseId AND s2.isCompleted = 1 AND w2.isCompleted = 1 GROUP BY w2.id ORDER BY w2.date DESC LIMIT 2) ORDER BY w.date DESC, w.id DESC, s.setNumber ASC")
    fun getRecentSessionSets(exerciseId: Int): List<WorkoutSetEntity>

    // Plan Queries
    @Insert
    fun insertPlan(plan: PlanEntity): Long

    @Update
    fun updatePlan(plan: PlanEntity)

    @Query("SELECT * FROM plans WHERE id = :id")
    fun getPlan(id: Long): PlanEntity?

    @Query("SELECT * FROM plans WHERE status = 'ACTIVE' ORDER BY id DESC LIMIT 1")
    fun getActivePlan(): PlanEntity?

    @Query("SELECT * FROM plans ORDER BY id DESC LIMIT 1")
    fun getLatestPlan(): PlanEntity?

    @Query("UPDATE plans SET status = 'REPLACED', finishedAt = :now WHERE status = 'ACTIVE'")
    fun replaceActivePlan(now: Long)

    @Insert
    fun insertPlanWorkouts(workouts: List<PlanWorkoutEntity>)

    @Update
    fun updatePlanWorkout(workout: PlanWorkoutEntity)

    @Query("SELECT * FROM plan_workouts WHERE planId = :planId ORDER BY position ASC")
    fun getPlanWorkouts(planId: Long): List<PlanWorkoutEntity>

    @Query("SELECT * FROM plan_workouts WHERE id = :id")
    fun getPlanWorkout(id: Long): PlanWorkoutEntity?

    @Query("SELECT * FROM plan_workouts WHERE completedWorkoutId = :workoutId")
    fun getPlanWorkoutCompletedBy(workoutId: Long): PlanWorkoutEntity?

    @Query("UPDATE plan_workouts SET exerciseIds = NULL WHERE completedWorkoutId IS NULL")
    fun clearPlannedExercises()

    /** Emits whenever plans or logged workouts change. The number itself means nothing. */
    @Query("SELECT (SELECT COUNT(*) FROM plans) + (SELECT COUNT(*) FROM plan_workouts) + (SELECT COUNT(*) FROM workouts) + (SELECT COUNT(*) FROM workout_sets)")
    fun observePlanData(): Flow<Int>

    @Query("SELECT MAX(date) FROM workouts WHERE isCompleted = 1 AND planWorkoutId IS NOT NULL")
    fun getLastPlannedWorkoutDate(): Long?

    @Query("SELECT * FROM workouts WHERE isCompleted = 1 AND planId = :planId")
    fun getWorkoutsInPlan(planId: Long): List<WorkoutEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertPlanMainLifts(lifts: List<PlanMainLiftEntity>)

    @Query("SELECT * FROM plan_main_lifts WHERE planId = :planId")
    fun getPlanMainLifts(planId: Long): List<PlanMainLiftEntity>

    @Transaction
    fun startPlan(plan: PlanEntity, kinds: List<String>, mainLifts: List<PlanMainLiftEntity>): Long {
        replaceActivePlan(plan.startedAt)
        val planId = insertPlan(plan)
        insertPlanWorkouts(kinds.mapIndexed { index, kind -> PlanWorkoutEntity(planId = planId, position = index, kind = kind) })
        upsertPlanMainLifts(mainLifts.map { it.copy(planId = planId) })
        return planId
    }

    // Step Queries
    @Query("SELECT * FROM step_days WHERE day >= :day ORDER BY day ASC")
    fun getStepDaysSince(day: Long): List<StepDayEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertStepDays(days: List<StepDayEntity>)

    @Query("DELETE FROM step_days")
    fun deleteStepDays()

    // Logged walks and runs that were done with the timer
    @Query("SELECT * FROM workout_sets WHERE isCompleted = 1 AND steps IS NOT NULL AND walkStartedAt >= :since AND walkEndedAt IS NOT NULL")
    fun getTimedWalks(since: Long): List<WorkoutSetEntity>

    // Finished workouts with cardio or a hold
    @Query("SELECT DISTINCT w.date FROM workouts w INNER JOIN workout_sets s ON s.workoutId = w.id INNER JOIN exercises e ON e.id = s.exerciseId WHERE w.isCompleted = 1 AND s.isCompleted = 1 AND e.type IN ('CARDIO', 'HOLD') AND w.date >= :since")
    fun getEnduranceWorkoutDates(since: Long): List<Long>

    // Distinct exercises the user has logged at least one completed set for, used by the Body
    // tab's Results list to only show exercises that "have been done."
    @Query("SELECT DISTINCT s.exerciseId FROM workout_sets s INNER JOIN workouts w ON s.workoutId = w.id WHERE s.isCompleted = 1 AND w.isCompleted = 1")
    fun getLoggedExerciseIds(): List<Int>

    // All completed sets for an exercise, oldest workout first, used to derive a trend
    // (best-per-session across the last few sessions) for the Body tab's Results list.
    @Query("SELECT s.* FROM workout_sets s INNER JOIN workouts w ON s.workoutId = w.id WHERE s.exerciseId = :exerciseId AND s.isCompleted = 1 AND w.isCompleted = 1 ORDER BY w.date ASC, s.id ASC")
    fun getCompletedSetsForExerciseOrdered(exerciseId: Int): List<WorkoutSetEntity>

    // The same with the date of each workout, for the exercise's history page
    @Transaction
    @Query("SELECT s.*, w.date AS workoutDate, w.category AS workoutCategory FROM workout_sets s INNER JOIN workouts w ON s.workoutId = w.id WHERE s.exerciseId = :exerciseId AND s.isCompleted = 1 AND w.isCompleted = 1 ORDER BY w.date ASC, w.id ASC, s.setNumber ASC, s.id ASC")
    fun getLoggedSetsForExercise(exerciseId: Int): List<LoggedSet>
}
