package com.example.workoutbuddy.data.database

import com.example.workoutbuddy.data.Backup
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
        ExerciseRestTimeEntity::class,
        PlanEntity::class,
        PlanWorkoutEntity::class,
        PlanMainLiftEntity::class,
        StepDayEntity::class
    ],
    version = WorkoutDatabase.VERSION,
    exportSchema = true
)
abstract class WorkoutDatabase : RoomDatabase() {
    abstract fun workoutDao(): WorkoutDao

    companion object {
        const val VERSION = 26
        private const val NAME = "workout_database"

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

        // Adds workout plans. Existing workouts belong to no plan. Recovery is now worked out from
        // the logged sets, so the table that kept a running total goes.
        val MIGRATION_22_23 = object : Migration(22, 23) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `plans` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `goal` TEXT NOT NULL, " +
                        "`daysPerWeek` INTEGER NOT NULL, `split` TEXT NOT NULL, `totalWorkouts` INTEGER NOT NULL, `status` TEXT NOT NULL, " +
                        "`startedAt` INTEGER NOT NULL, `finishedAt` INTEGER, `startStrengthScore` REAL NOT NULL, " +
                        "`startStaminaScore` REAL NOT NULL, `endStrengthScore` REAL, `endStaminaScore` REAL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `plan_workouts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `planId` INTEGER NOT NULL, " +
                        "`position` INTEGER NOT NULL, `kind` TEXT NOT NULL, `exerciseIds` TEXT, `completedWorkoutId` INTEGER, " +
                        "FOREIGN KEY(`planId`) REFERENCES `plans`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_plan_workouts_planId` ON `plan_workouts` (`planId`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `plan_main_lifts` (`planId` INTEGER NOT NULL, `lift` TEXT NOT NULL, " +
                        "`exerciseId` INTEGER NOT NULL, `startWeight` REAL, `startReps` INTEGER, PRIMARY KEY(`planId`, `lift`), " +
                        "FOREIGN KEY(`planId`) REFERENCES `plans`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL("ALTER TABLE workouts ADD COLUMN planId INTEGER")
                db.execSQL("ALTER TABLE workouts ADD COLUMN planWorkoutId INTEGER")
                db.execSQL("DROP TABLE IF EXISTS muscle_group_recovery")
            }
        }

        // Adds daily steps. Starts empty: counting steps is optional.
        val MIGRATION_23_24 = object : Migration(23, 24) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `step_days` (`day` INTEGER NOT NULL, `counted` INTEGER, `correction` INTEGER NOT NULL, " +
                        "`goal` INTEGER NOT NULL, `isOwnGoal` INTEGER NOT NULL, `reachedAt` INTEGER, `staminaGiven` REAL NOT NULL, PRIMARY KEY(`day`))"
                )
            }
        }

        // Adds the steps and times of timed walks. Earlier sets have none.
        val MIGRATION_24_25 = object : Migration(24, 25) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE workout_sets ADD COLUMN steps INTEGER")
                db.execSQL("ALTER TABLE workout_sets ADD COLUMN walkStartedAt INTEGER")
                db.execSQL("ALTER TABLE workout_sets ADD COLUMN walkEndedAt INTEGER")
                db.execSQL("ALTER TABLE step_days ADD COLUMN fromWalks INTEGER NOT NULL DEFAULT 0")
            }
        }

        // Adds the dumbbells the user owns. Until they are picked, any weight can be suggested.
        val MIGRATION_25_26 = object : Migration(25, 26) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE user_profile ADD COLUMN dumbbellWeights TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE equipment_presets ADD COLUMN dumbbellWeights TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getDatabase(context: Context): WorkoutDatabase {
            return INSTANCE ?: synchronized(this) {
                Backup.finishImport(context, NAME)
                val instance = builder(context, NAME).build()
                INSTANCE = instance
                instance
            }
        }

        fun builder(context: Context, name: String): RoomDatabase.Builder<WorkoutDatabase> =
            Room.databaseBuilder(context.applicationContext, WorkoutDatabase::class.java, name)
                .addMigrations(MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25, MIGRATION_25_26)
    }
}

