package com.example.workoutbuddy.data

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.workoutbuddy.WorkoutApplication
import com.example.workoutbuddy.data.database.EquipmentPresetEntity
import com.example.workoutbuddy.data.database.ExerciseEntity
import com.example.workoutbuddy.data.database.WorkoutDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class BackupTest {

    private val app = ApplicationProvider.getApplicationContext<WorkoutApplication>()
    private val settings = AppSettings(app)
    private val backup = Backup(app, settings)
    private var db = open()

    private fun open(): WorkoutDatabase {
        Backup.finishImport(app, NAME)
        return WorkoutDatabase.builder(app, NAME).allowMainThreadQueries().build()
    }

    private fun sql(text: String) = db.openHelper.writableDatabase.execSQL(text)

    private fun rows(query: String): List<List<String?>> = db.query(query, null).use { c ->
        buildList { while (c.moveToNext()) add((0 until c.columnCount).map { if (c.isNull(it)) null else if (c.getType(it) == 2) c.getDouble(it).toString() else c.getString(it) }) }
    }

    /** Every table, with exercises by name so that it can be compared between databases. */
    private fun everything() = listOf(
        "user_profile", "workouts", "plans", "plan_workouts", "step_days", "equipment_presets"
    ).associateWith { rows("SELECT * FROM $it") } + listOf("workout_sets", "plan_main_lifts", "exercise_preferences", "exercise_rest_times")
        .associateWith { rows("SELECT e.name, t.* FROM $it t JOIN exercises e ON e.id = t.exerciseId").map { row -> row.filterIndexed { i, v -> i == 0 || v != idOfPress() } } }

    private fun idOfPress() = rows("SELECT id FROM exercises WHERE name = 'Barbell Bench Press'").single().single()

    private fun export() = ByteArrayOutputStream().also { runBlocking { backup.export(db, it) } }.toString("UTF-8")
    private fun check(text: String) = runBlocking { backup.check(text.byteInputStream()) }

    @Before
    fun setUp() = runBlocking {
        WorkoutRepository(db.workoutDao()).seedDatabaseIfEmpty()
        val press = idOfPress()
        sql("INSERT INTO user_profile (id, nickname, age, height, weight, gender, strengthScore, staminaScore, gymExperience, restTimerEnabled, equipmentOwned, difficultyCeiling, hasSeenWorkoutTour, workoutLengthMinutes, lastStrengthActivityAt, lastStaminaActivityAt, lastStrengthDecayAt, lastStaminaDecayAt, dumbbellWeights) VALUES (1, 'Zoë \"Z\", Jr', 30, 175.5, 70.25, 'Other', 123.45678901234567, 99.1, 'Beginner', 1, 'DUMBBELL,BARBELL', NULL, 1, 45, 1798871222504, 0, 1, 2, '5,7.5')")
        sql("INSERT INTO plans VALUES (3, 'STRENGTH', 3, 'FULL_BODY', 24, 'ACTIVE', 1798000000001, NULL, 100.5, 90.0, NULL, NULL)")
        sql("INSERT INTO plan_workouts VALUES (11, 3, 0, 'FULL_A', '$press,2', 7)")
        sql("INSERT INTO plan_workouts VALUES (12, 3, 1, 'FULL_B', NULL, NULL)")
        sql("INSERT INTO plan_main_lifts VALUES (3, 'PRESS', $press, 60.0, 8)")
        sql("INSERT INTO workouts VALUES (7, 1798871222504, 'PUSH', 1, 250.123, 900, 1, 2640, 3810.0, 100.0, 100.0, 1.5, 1, 1.2, 0.1, 3, 11)")
        sql("INSERT INTO workout_sets (id, workoutId, exerciseId, setNumber, weight, reps, isCompleted, isPR, walkStartedAt) VALUES (9, 7, $press, 1, 62.5, 8, 1, 1, 1798871000123)")
        sql("INSERT INTO exercise_preferences VALUES ($press, 'ALWAYS')")
        sql("INSERT INTO exercise_rest_times VALUES ($press, 90)")
        sql("INSERT INTO step_days VALUES (20820, 8000, -50, 7500, 1, 1798871222504, 0.2, 40)")
        db.workoutDao().insertEquipmentPreset(EquipmentPresetEntity(name = "Home,\nback room", equipmentCsv = "DUMBBELL"))
        settings.setAppearance(Appearance.DARK)
        settings.setStep(press!!.toInt(), SetField.WEIGHT, 0.5)
        settings.savedWalk = "walk"
        Unit
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun importingBringsBackEverything() {
        val before = everything()
        val exercises = rows("SELECT exerciseIds FROM plan_workouts WHERE id = 11").single().single()!!.split(",").map { nameOf(it) }
        val file = export()
        db.close()

        // Another phone, where exercises have other ids.
        app.deleteDatabase(NAME)
        db = open()
        db.close()
        settings.setAppearance(Appearance.LIGHT)
        settings.setStep(999, SetField.REPS, 5.0)

        assertEquals(BackupContents("Zoë \"Z\", Jr", 1, 1798871222504), check(file))
        runBlocking { backup.import() }
        db = open()

        assertEquals(before, everything())
        assertEquals(exercises, rows("SELECT exerciseIds FROM plan_workouts WHERE id = 11").single().single()!!.split(",").map { nameOf(it) })
        val after = AppSettings(app)
        assertEquals(Appearance.DARK, after.appearance.value)
        assertEquals(0.5, after.stepFor(idOfPress()!!.toInt(), SetField.WEIGHT), 0.0)
        assertEquals(1.0, after.stepFor(999, SetField.REPS), 0.0)
        assertEquals(null, after.savedWalk)
        assertFalse(app.getDatabasePath("import_ready").exists())
    }

    private fun nameOf(id: String) = rows("SELECT name FROM exercises WHERE id = $id").single().single()

    @Test
    fun exercisesAreMatchedByNameNotId() {
        val file = export()
        // As on a phone that got its exercises in another order.
        sql("UPDATE exercises SET id = id + 5000")
        sql("UPDATE workout_sets SET exerciseId = exerciseId + 5000")
        val moved = export()
        fun setsIn(text: String) = text.substringAfter("workout_sets\r\n").substringBefore("\r\n\r\n")
        assertEquals(setsIn(file), setsIn(moved))
        assertTrue(setsIn(file).contains("9,7,Barbell Bench Press,1,62.5,8"))
    }

    @Test
    fun exercisesTheAppNoLongerHasComeAlong() = runBlocking {
        db.workoutDao().insertExercises(
            listOf(ExerciseEntity(name = "Old Lift", category = "PUSH", type = "LIFT", bodyPart = "Chest", calorieBurnRate = 5.0, description = "d", howToSteps = "one\ntwo", impactLevel = "LOW"))
        )
        sql("INSERT INTO workout_sets (workoutId, exerciseId, setNumber, isCompleted, isPR) SELECT 7, id, 2, 1, 0 FROM exercises WHERE name = 'Old Lift'")
        check(export())
        backup.import()
        db.close()
        db = open()
        assertEquals(listOf("one\ntwo"), rows("SELECT e.howToSteps FROM workout_sets s JOIN exercises e ON e.id = s.exerciseId WHERE s.setNumber = 2").single())
    }

    @Test
    fun aFileSavedBySpreadsheetStillWorks() {
        // They fill up short rows, end lines with \n alone and may drop the mark at the start.
        val padded = Csv.parse(export().removePrefix("\uFEFF")).joinToString("") { Csv.line(it.values + List(25 - it.values.size) { "" }) }
        assertEquals(1, check(padded.replace("\r\n", "\n")).workouts)
    }

    @Test
    fun aFileWithoutNewerColumnsGetsDefaults() {
        val rows = Csv.parse(export())
        val header = rows.indexOfFirst { it.values.first() == "user_profile" } + 1
        val dropped = rows[header].values.indexOf("dumbbellWeights")
        val file = rows.withIndex().joinToString("") { (i, row) ->
            Csv.line(if (i == header || i == header + 1) row.values.filterIndexed { c, _ -> c != dropped } else row.values)
        }
        check(file)
    }

    @Test
    fun filesThatCantBeUsedChangeNothing() {
        val before = everything()
        val file = export()
        for (text in listOf("", "hello", "a,b\n1,2", file.take(60), file + "\"open")) {
            assertThrows(BackupException.NotABackup::class.java) { check(text) }
        }
        assertThrows(BackupException.FromNewerApp::class.java) { check(file.replaceFirst("export,${WorkoutDatabase.VERSION}", "export,999")) }
        val broken = mapOf(
            "62.5" to "heavy", "Barbell Bench Press,1" to "Nonsense Press,1", "2027-01-02,8000" to "1/2/2027,8000", "9,7,Barbell" to "9,70,Barbell"
        )
        for ((from, to) in broken) {
            assertTrue(from, from in file)
            val error = assertThrows(BackupException.BadLine::class.java) { check(file.replaceFirst(from, to)) }
            val wrong = file.replaceFirst(from, to).lineSequence().indexOfFirst { to in it } + 1
            assertEquals(wrong, error.line)
        }
        assertEquals(before, everything())
        assertFalse(app.getDatabasePath("import_checked").exists())
    }

    private companion object {
        const val NAME = "backup_test"
    }
}
