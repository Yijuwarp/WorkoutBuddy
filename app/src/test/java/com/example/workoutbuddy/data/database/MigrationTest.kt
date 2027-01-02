package com.example.workoutbuddy.data.database

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class MigrationTest {
    private val TEST_DB = "migration-test"

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        WorkoutDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory()
    )

    @Test
    fun migrate15To16() {
        var db = helper.createDatabase(TEST_DB, 15).apply {
            execSQL(
                "INSERT INTO exercises (id, name, category, type, bodyPart, calorieBurnRate, description, howToSteps, impactLevel, youtubeUrl, equipment) " +
                    "VALUES (1, 'Bench Press', 'PUSH', 'LIFT', 'Chest', 5.0, 'Description', 'Steps', 'HIGH', '', '')"
            )
            execSQL(
                "INSERT INTO user_profile (id, nickname, age, height, weight, gender, strengthScore, staminaScore, gymExperience, restTimerEnabled, equipmentOwned) " +
                    "VALUES (1, 'John', 25, 175.0, 70.0, 'Male', 100.0, 100.0, 'Beginner', 1, '')"
            )
            close()
        }

        db = helper.runMigrationsAndValidate(TEST_DB, 16, true, WorkoutDatabase.MIGRATION_15_16)

        val cursorEx = db.query("SELECT difficulty FROM exercises WHERE id = 1")
        assertTrue(cursorEx.moveToFirst())
        assertEquals("HARD", cursorEx.getString(cursorEx.getColumnIndexOrThrow("difficulty")))
        cursorEx.close()

        val cursorProf = db.query("SELECT difficultyCeiling FROM user_profile WHERE id = 1")
        assertTrue(cursorProf.moveToFirst())
        assertEquals("MEDIUM", cursorProf.getString(cursorProf.getColumnIndexOrThrow("difficultyCeiling")))
        cursorProf.close()
    }

    @Test
    fun migrate16To17() {
        helper.createDatabase(TEST_DB, 16).close()
        val db = helper.runMigrationsAndValidate(TEST_DB, 17, true, WorkoutDatabase.MIGRATION_16_17)
        db.execSQL("INSERT INTO equipment_presets (name, equipmentCsv) VALUES ('Home', 'dumbbells')")
        val cursor = db.query("SELECT * FROM equipment_presets")
        assertTrue(cursor.moveToFirst())
        cursor.close()
    }

    @Test
    fun migrate17To18() {
        helper.createDatabase(TEST_DB, 17).apply {
            execSQL(
                "INSERT INTO user_profile (id, nickname, age, height, weight, gender, strengthScore, staminaScore, gymExperience, restTimerEnabled, equipmentOwned, difficultyCeiling) " +
                    "VALUES (1, 'John', 25, 175.0, 70.0, 'Male', 100.0, 100.0, 'Beginner', 1, '', 'MEDIUM')"
            )
            close()
        }
        val db = helper.runMigrationsAndValidate(TEST_DB, 18, true, WorkoutDatabase.MIGRATION_17_18)
        val cursor = db.query("SELECT hasSeenWorkoutTour FROM user_profile WHERE id = 1")
        assertTrue(cursor.moveToFirst())
        assertEquals(0, cursor.getInt(cursor.getColumnIndexOrThrow("hasSeenWorkoutTour")))
        cursor.close()
    }

    @Test
    fun migrate18To19() {
        helper.createDatabase(TEST_DB, 18).close()
        val db = helper.runMigrationsAndValidate(TEST_DB, 19, true, WorkoutDatabase.MIGRATION_18_19)
        db.execSQL("INSERT INTO muscle_group_recovery (muscleGroup, fatiguePct, lastUpdatedAt) VALUES ('PUSH', 25.0, 1000)")
        val cursor = db.query("SELECT * FROM muscle_group_recovery WHERE muscleGroup = 'PUSH'")
        assertTrue(cursor.moveToFirst())
        cursor.close()
    }

    @Test
    fun migrate19To20() {
        helper.createDatabase(TEST_DB, 19).apply {
            execSQL(
                "INSERT INTO user_profile (id, nickname, age, height, weight, gender, strengthScore, staminaScore, gymExperience, restTimerEnabled, equipmentOwned, difficultyCeiling, hasSeenWorkoutTour) " +
                    "VALUES (1, 'John', 25, 175.0, 70.0, 'Male', 100.0, 100.0, 'Beginner', 1, '', 'MEDIUM', 0)"
            )
            close()
        }
        val db = helper.runMigrationsAndValidate(TEST_DB, 20, true, WorkoutDatabase.MIGRATION_19_20)
        val cursor = db.query("SELECT workoutLengthMinutes FROM user_profile WHERE id = 1")
        assertTrue(cursor.moveToFirst())
        assertEquals(45, cursor.getInt(cursor.getColumnIndexOrThrow("workoutLengthMinutes")))
        cursor.close()
    }

    @Test
    fun migrateAll15To20() {
        helper.createDatabase(TEST_DB, 15).apply {
            execSQL(
                "INSERT INTO exercises (id, name, category, type, bodyPart, calorieBurnRate, description, howToSteps, impactLevel, youtubeUrl, equipment) " +
                    "VALUES (1, 'Bench Press', 'PUSH', 'LIFT', 'Chest', 5.0, 'Description', 'Steps', 'HIGH', '', '')"
            )
            execSQL(
                "INSERT INTO user_profile (id, nickname, age, height, weight, gender, strengthScore, staminaScore, gymExperience, restTimerEnabled, equipmentOwned) " +
                    "VALUES (1, 'John', 25, 175.0, 70.0, 'Male', 100.0, 100.0, 'Beginner', 1, '')"
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(
            TEST_DB,
            20,
            true,
            WorkoutDatabase.MIGRATION_15_16,
            WorkoutDatabase.MIGRATION_16_17,
            WorkoutDatabase.MIGRATION_17_18,
            WorkoutDatabase.MIGRATION_18_19,
            WorkoutDatabase.MIGRATION_19_20
        )

        val cursor = db.query("SELECT * FROM exercises WHERE id = 1")
        assertTrue(cursor.moveToFirst())
        assertEquals("HARD", cursor.getString(cursor.getColumnIndexOrThrow("difficulty")))
        cursor.close()

        val cursorProf = db.query("SELECT difficultyCeiling, hasSeenWorkoutTour, workoutLengthMinutes FROM user_profile WHERE id = 1")
        assertTrue(cursorProf.moveToFirst())
        assertEquals("MEDIUM", cursorProf.getString(cursorProf.getColumnIndexOrThrow("difficultyCeiling")))
        assertEquals(0, cursorProf.getInt(cursorProf.getColumnIndexOrThrow("hasSeenWorkoutTour")))
        assertEquals(45, cursorProf.getInt(cursorProf.getColumnIndexOrThrow("workoutLengthMinutes")))
        cursorProf.close()
    }

    @Test
    fun migrate20To21_marksBodyweightLiftsAndStartsDecayClocks() {
        helper.createDatabase(TEST_DB, 20).apply {
            listOf("Step-ups" to "LIFT", "Barbell Row" to "LIFT", "Plank" to "HOLD").forEachIndexed { i, (name, type) ->
                execSQL(
                    "INSERT INTO exercises (id, name, category, type, bodyPart, calorieBurnRate, description, howToSteps, impactLevel, youtubeUrl, equipment, difficulty) " +
                        "VALUES (${i + 1}, '$name', 'PULL', '$type', 'Back', 1.0, '', '', 'LOW', '', '', 'EASY')"
                )
            }
            execSQL(
                "INSERT INTO user_profile (id, nickname, age, height, weight, gender, strengthScore, staminaScore, gymExperience, restTimerEnabled, equipmentOwned, difficultyCeiling, hasSeenWorkoutTour, workoutLengthMinutes) " +
                    "VALUES (1, 'John', 25, 175.0, 70.0, 'Male', 120.0, 110.0, 'Beginner', 1, 'DUMBBELL', 'EASY', 1, 30)"
            )
            execSQL(
                "INSERT INTO workouts (id, date, category, isCompleted, totalCalories, totalSteps, prCount, durationInSeconds, totalVolumeKg, startingStrengthScore, startingStaminaScore, intensityScore, isStarted, strengthGain, staminaGain) " +
                    "VALUES (1, 5000, 'PULL', 1, 0, 0, 0, 0, 0, 100, 100, 0, 1, 0, 0)"
            )
            execSQL("INSERT INTO workout_sets (workoutId, exerciseId, setNumber, weight, reps, isCompleted, isPR) VALUES (1, 1, 1, 7.5, 10, 1, 0)")
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 21, true, WorkoutDatabase.MIGRATION_20_21)

        val usesWeight = mutableMapOf<String, Int>()
        db.query("SELECT name, usesWeight FROM exercises").use { while (it.moveToNext()) usesWeight[it.getString(0)] = it.getInt(1) }
        assertEquals(mapOf("Step-ups" to 0, "Barbell Row" to 1, "Plank" to 0), usesWeight)

        // Logged history is untouched.
        db.query("SELECT weight, reps FROM workout_sets").use {
            assertTrue(it.moveToFirst())
            assertEquals(7.5, it.getDouble(0), 0.001)
            assertEquals(10, it.getInt(1))
        }
        // Strength was last trained in that workout; stamina never was, so its clock starts now.
        // Neither score may drop for time that passed before the update.
        db.query("SELECT lastStrengthActivityAt, lastStaminaActivityAt, lastStrengthDecayAt, lastStaminaDecayAt, strengthScore, equipmentOwned FROM user_profile").use {
            assertTrue(it.moveToFirst())
            assertEquals(5000L, it.getLong(0))
            (1..3).forEach { col -> assertTrue(it.getLong(col) > 1_000_000_000_000L) }
            assertEquals(120.0, it.getDouble(4), 0.001)
            assertEquals("DUMBBELL", it.getString(5))
        }
    }

    @Test
    fun migrate21To22_addsEmptyRestTimes() {
        helper.createDatabase(TEST_DB, 21).close()
        val db = helper.runMigrationsAndValidate(TEST_DB, 22, true, WorkoutDatabase.MIGRATION_21_22)
        db.query("SELECT COUNT(*) FROM exercise_rest_times").use {
            assertTrue(it.moveToFirst())
            assertEquals(0, it.getInt(0))
        }
    }

    @Test
    fun migrate22To23_addsPlansAndKeepsHistoryAndDrafts() {
        helper.createDatabase(TEST_DB, 22).apply {
            // Finished, in progress and not started yet.
            for ((id, completed, started) in listOf(Triple(1, 1, 1), Triple(2, 0, 1), Triple(3, 0, 0))) {
                execSQL(
                    "INSERT INTO workouts (id, date, category, isCompleted, totalCalories, totalSteps, prCount, durationInSeconds, totalVolumeKg, startingStrengthScore, startingStaminaScore, intensityScore, isStarted, strengthGain, staminaGain) " +
                        "VALUES ($id, ${id * 1000}, 'PULL', $completed, 10, 0, 1, 600, 225, 100, 100, 5, $started, 1, 2)"
                )
                execSQL("INSERT INTO workout_sets (workoutId, exerciseId, setNumber, weight, reps, isCompleted, isPR) VALUES ($id, 1, 1, 22.5, 10, $completed, 0)")
            }
            execSQL("INSERT INTO muscle_group_recovery (muscleGroup, fatiguePct, lastUpdatedAt) VALUES ('Back', 100, 1000)")
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 23, true, WorkoutDatabase.MIGRATION_22_23)
        db.query("SELECT id, date, isCompleted, isStarted, totalVolumeKg, planId, planWorkoutId FROM workouts ORDER BY id").use {
            assertEquals(3, it.count)
            while (it.moveToNext()) {
                assertEquals(it.getLong(0) * 1000, it.getLong(1))
                assertEquals(225.0, it.getDouble(4), 0.001)
                assertTrue(it.isNull(5) && it.isNull(6))
            }
        }
        db.query("SELECT COUNT(*) FROM workout_sets WHERE weight = 22.5 AND reps = 10").use {
            it.moveToFirst()
            assertEquals(3, it.getInt(0))
        }
        db.query("SELECT COUNT(*) FROM plans").use {
            it.moveToFirst()
            assertEquals(0, it.getInt(0))
        }
    }

    @Test
    fun migrate23To24_addsEmptyStepDays() {
        helper.createDatabase(TEST_DB, 23).close()
        val db = helper.runMigrationsAndValidate(TEST_DB, 24, true, WorkoutDatabase.MIGRATION_23_24)
        db.query("SELECT COUNT(*) FROM step_days").use {
            assertTrue(it.moveToFirst())
            assertEquals(0, it.getInt(0))
        }
    }

    @Test
    fun migrate24To25_keepsStepDays() {
        helper.createDatabase(TEST_DB, 24).apply {
            execSQL("INSERT INTO step_days (day, counted, correction, goal, isOwnGoal, staminaGiven) VALUES (20000, 5000, 500, 6000, 0, 0.0)")
            close()
        }
        val db = helper.runMigrationsAndValidate(TEST_DB, 25, true, WorkoutDatabase.MIGRATION_24_25)
        db.query("SELECT counted, correction, fromWalks FROM step_days").use {
            assertTrue(it.moveToFirst())
            assertEquals(listOf(5000, 500, 0), (0..2).map(it::getInt))
        }
    }

    @Test
    fun migrate25To26_startsWithAnyDumbbell() {
        helper.createDatabase(TEST_DB, 25).apply {
            execSQL("INSERT INTO equipment_presets (name, equipmentCsv) VALUES ('Home', 'DUMBBELL')")
            close()
        }
        val db = helper.runMigrationsAndValidate(TEST_DB, 26, true, WorkoutDatabase.MIGRATION_25_26)
        db.query("SELECT name, equipmentCsv, dumbbellWeights FROM equipment_presets").use {
            assertTrue(it.moveToFirst())
            assertEquals(listOf("Home", "DUMBBELL", ""), (0..2).map(it::getString))
        }
    }

    /** What people updating from the 2.1 release on the Play Store go through. */
    @Test
    fun migrate20To26_keepsHistoryFromThePlayStoreVersion() {
        helper.createDatabase(TEST_DB, 20).apply {
            fun insert(table: String, vararg values: Pair<String, Any>) =
                insert(table, android.database.sqlite.SQLiteDatabase.CONFLICT_FAIL, android.content.ContentValues().apply {
                    // Every other column that needs a value gets a plain one.
                    query("PRAGMA table_info($table)").use {
                        while (it.moveToNext()) if (it.getInt(3) == 1 && it.isNull(4)) put(it.getString(1), if (it.getString(2) == "TEXT") "" else "0")
                    }
                    values.forEach { (column, value) -> put(column, value.toString()) }
                })
            insert("exercises", "id" to 1, "name" to "Bench Press", "type" to "LIFT").also { assertTrue(it > 0) }
            insert("user_profile", "id" to 1, "nickname" to "John", "strengthScore" to 123.0)
            insert("workouts", "id" to 7, "category" to "PUSH", "isCompleted" to 1, "totalSteps" to 900)
            insert("workout_sets", "id" to 9, "workoutId" to 7, "exerciseId" to 1, "setNumber" to 1, "weight" to 60.0, "reps" to 8, "isCompleted" to 1)
            close()
        }
        val db = helper.runMigrationsAndValidate(
            TEST_DB, 26, true, WorkoutDatabase.MIGRATION_20_21, WorkoutDatabase.MIGRATION_21_22,
            WorkoutDatabase.MIGRATION_22_23, WorkoutDatabase.MIGRATION_23_24, WorkoutDatabase.MIGRATION_24_25,
            WorkoutDatabase.MIGRATION_25_26
        )
        db.query("SELECT s.weight, s.reps, w.totalSteps, p.strengthScore, s.steps FROM workout_sets s JOIN workouts w ON w.id = s.workoutId, user_profile p").use {
            assertTrue(it.moveToFirst())
            assertEquals(listOf(60.0, 8.0, 900.0, 123.0), (0..3).map(it::getDouble))
            assertTrue(it.isNull(4))
        }
    }
}
