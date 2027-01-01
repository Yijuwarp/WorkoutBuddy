package com.example.workoutbuddy.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ExerciseEntity::class,
        WorkoutEntity::class,
        WorkoutSetEntity::class,
        UserProfileEntity::class,
        ExercisePreferenceEntity::class,
        EquipmentPresetEntity::class,
        MuscleGroupRecoveryEntity::class,
        ExerciseRestTimeEntity::class
    ],
    version = 22,
    exportSchema = true
)
abstract class WorkoutDatabase : RoomDatabase() {
    abstract fun workoutDao(): WorkoutDao

    companion object {
        @Volatile
        private var INSTANCE: WorkoutDatabase? = null

        // Adds exercise difficulty + per-exercise frequency preferences. Existing exercises get
        // difficulty backfilled from their existing impactLevel; existing user profiles get
        // difficultyCeiling defaulted to MEDIUM, since gym experience (which new profiles proxy
        // the ceiling from) isn't a reliable signal for pre-existing profiles - MEDIUM is a
        // neutral guess users can adjust from Profile settings. Written as a real migration
        // instead of relying on fallbackToDestructiveMigration() because that wipes/re-seeds,
        // which would lose existing profiles/workout history.
        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE exercises ADD COLUMN difficulty TEXT NOT NULL DEFAULT 'MEDIUM'")
                db.execSQL(
                    "UPDATE exercises SET difficulty = CASE impactLevel " +
                        "WHEN 'HIGH' THEN 'HARD' WHEN 'LOW' THEN 'EASY' ELSE 'MEDIUM' END"
                )
                db.execSQL("ALTER TABLE user_profile ADD COLUMN difficultyCeiling TEXT")
                db.execSQL("UPDATE user_profile SET difficultyCeiling = 'MEDIUM'")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS exercise_preferences (" +
                        "exerciseId INTEGER NOT NULL PRIMARY KEY, " +
                        "frequency TEXT NOT NULL)"
                )
            }
        }

        // Adds equipment_presets, letting users save/re-apply named equipment setups (e.g.
        // "Home", "Gym") instead of re-toggling each piece by hand.
        val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS equipment_presets (" +
                        "id INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT, " +
                        "name TEXT NOT NULL, " +
                        "equipmentCsv TEXT NOT NULL)"
                )
            }
        }

        // Adds hasSeenWorkoutTour, gating the one-time first-open WorkoutScreen coach-mark tour.
        // Existing profiles default to false (column default), which is fine since they've
        // already passed onboarding and don't need the tour retroactively.
        val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE user_profile ADD COLUMN hasSeenWorkoutTour INTEGER NOT NULL DEFAULT 0")
            }
        }

        // Adds muscle_group_recovery for the Body tab's per-muscle-group fatigue bars.
        // No seed/backfill needed - absence of a row means fully recovered.
        val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS muscle_group_recovery (" +
                        "muscleGroup TEXT NOT NULL PRIMARY KEY, " +
                        "fatiguePct REAL NOT NULL, " +
                        "lastUpdatedAt INTEGER NOT NULL)"
                )
            }
        }

        // Adds workoutLengthMinutes, the target length of auto-generated workouts. Existing
        // profiles default to 45, which matches the pre-existing generation behavior exactly.
        val MIGRATION_19_20 = object : Migration(19, 20) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE user_profile ADD COLUMN workoutLengthMinutes INTEGER NOT NULL DEFAULT 45")
            }
        }

        // Adds ExerciseEntity.usesWeight (Issue #8) and per-modality activity/decay timestamps
        // on UserProfileEntity (Issue #11). Backfills weightless exercises and seeds initial
        // activity timestamps from completed workout history while anchoring decay evaluation
        // at migration time so existing users don't get an unexpected drop immediately on update.
        val MIGRATION_20_21 = object : Migration(20, 21) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE exercises ADD COLUMN usesWeight INTEGER NOT NULL DEFAULT 1")
                db.execSQL(
                    "UPDATE exercises SET usesWeight = 0 WHERE type != 'LIFT' OR name IN (" +
                        "'Pull-ups', 'Chin-ups', 'Inverted Row', " +
                        "'Push-ups', 'Pike Push-ups', 'Dips', " +
                        "'Bodyweight Squats', 'Glute Bridge', 'Ab Wheel Rollout', " +
                        "'Jumping Jacks', 'High Knees', 'Burpees', 'Mountain Climbers', 'Butt Kicks', 'Skater Jumps', " +
                        "'Walking Lunges', 'Reverse Lunge', 'Standing Calf Raise', 'Step-ups'" +
                        ")"
                )
                db.execSQL("ALTER TABLE user_profile ADD COLUMN lastStrengthActivityAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE user_profile ADD COLUMN lastStaminaActivityAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE user_profile ADD COLUMN lastStrengthDecayAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE user_profile ADD COLUMN lastStaminaDecayAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "UPDATE user_profile SET " +
                        "lastStrengthActivityAt = COALESCE(" +
                        "(SELECT MAX(w.date) FROM workouts w " +
                        "INNER JOIN workout_sets s ON s.workoutId = w.id " +
                        "INNER JOIN exercises e ON e.id = s.exerciseId " +
                        "WHERE w.isCompleted = 1 AND s.isCompleted = 1 AND e.type = 'LIFT'), " +
                        "CAST(strftime('%s','now') AS INTEGER) * 1000), " +
                        "lastStaminaActivityAt = COALESCE(" +
                        "(SELECT MAX(w.date) FROM workouts w " +
                        "INNER JOIN workout_sets s ON s.workoutId = w.id " +
                        "INNER JOIN exercises e ON e.id = s.exerciseId " +
                        "WHERE w.isCompleted = 1 AND s.isCompleted = 1 AND e.type IN ('CARDIO', 'HOLD')), " +
                        "CAST(strftime('%s','now') AS INTEGER) * 1000), " +
                        "lastStrengthDecayAt = CAST(strftime('%s','now') AS INTEGER) * 1000, " +
                        "lastStaminaDecayAt = CAST(strftime('%s','now') AS INTEGER) * 1000"
                )
            }
        }

        // Adds the rest times users choose per exercise. Starts empty, so everyone keeps the defaults.
        val MIGRATION_21_22 = object : Migration(21, 22) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `exercise_rest_times` " +
                        "(`exerciseId` INTEGER NOT NULL, `seconds` INTEGER NOT NULL, PRIMARY KEY(`exerciseId`))"
                )
            }
        }

        fun getDatabase(context: Context): WorkoutDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    WorkoutDatabase::class.java,
                    "workout_database"
                )
                .addMigrations(MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22)
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

