package com.example.workoutbuddy.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.workoutbuddy.data.database.WorkoutDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** What an exported file holds, shown before it replaces anything. */
data class BackupContents(val nickname: String, val workouts: Int, val lastWorkoutAt: Long?)

/** Why a file can't be imported. */
sealed class BackupException(message: String) : Exception(message) {
    class NotABackup : BackupException("Not an exported file")
    class FromNewerApp : BackupException("Exported by a newer version")
    class BadLine(val line: Int, cause: Exception? = null) : BackupException("Line $line can't be read") {
        init { cause?.let(::initCause) }
    }
}

/**
 * Exports everything the app keeps to one CSV file, and imports it again.
 *
 * The file has a section per table: its name, a row with the columns, and the rows. Exercises are
 * written by name, because their ids differ between phones, and times as dates, which spreadsheets
 * leave alone.
 */
class Backup(private val context: Context, private val settings: AppSettings) {

    private val oneAtATime = Mutex()
    private var checkedSettings: Map<String, String>? = null

    suspend fun export(database: WorkoutDatabase, out: OutputStream) = run {
        val text = StringBuilder("\uFEFF") // without it, Excel gets accented letters wrong
        text.append(Csv.line(listOf(TITLE, WorkoutDatabase.VERSION.toString())))
        database.runInTransaction {
            val db = database.openHelper.writableDatabase
            val names = db.exerciseNames()
            val used = sortedSetOf<String>()
            fun nameOf(id: Int) = names[id]?.also { used.add(it) }

            for (table in TABLES) text.appendTable(db, table, ::nameOf) { true }
            val saved = settings.forBackup().mapNotNull { (key, value) -> key.withExercise { it.toIntOrNull()?.let(::nameOf) }?.let { listOf(it, value) } }
            if (saved.isNotEmpty()) text.appendSection(SETTINGS, listOf("name", "value"), saved)
            // In case a later version no longer has one of them.
            text.appendTable(db, EXERCISES, ::nameOf) { it.getString(it.getColumnIndexOrThrow("name")) in used }
        }
        out.write(text.toString().toByteArray())
        out.flush()
    }

    /**
     * Reads a file and gets it ready for [import], without changing anything in the app.
     * @throws BackupException when the file can't be used
     */
    suspend fun check(input: InputStream): BackupContents = run {
        checkedSettings = null
        val sections = readSections(input.readAtMost(MAX_BYTES))
        val file = context.getDatabasePath(CHECKED)
        deleteDatabase(file)
        val database = WorkoutDatabase.builder(context, CHECKED).build()
        var isUsable = false
        try {
            WorkoutRepository(database.workoutDao()).seedDatabaseIfEmpty()
            database.runInTransaction { fill(database.openHelper.writableDatabase, sections) }
            readContents(database.openHelper.writableDatabase).also { isUsable = true }
        } finally {
            database.close()
            if (!isUsable) deleteDatabase(file)
        }
    }

    /**
     * Replaces everything in the app with the file that was last [check]ed. It takes effect when the
     * app starts again, which has to follow at once: what the app saves until then is lost.
     */
    suspend fun import() = run {
        val saved = checkNotNull(checkedSettings) { "Nothing was checked" }
        val ready = context.getDatabasePath(READY)
        ready.delete()
        if (!context.getDatabasePath(CHECKED).renameTo(ready)) throw IOException("The import couldn't be put in place")
        settings.replaceFromBackup(saved)
    }

    suspend fun cancelImport() = run {
        checkedSettings = null
        deleteDatabase(context.getDatabasePath(CHECKED))
    }

    // --- Writing ---

    private fun StringBuilder.appendSection(name: String, columns: List<String>, rows: List<List<String>>) {
        append("\r\n").append(Csv.line(listOf(name))).append(Csv.line(columns))
        rows.forEach { append(Csv.line(it)) }
    }

    private fun StringBuilder.appendTable(db: SupportSQLiteDatabase, table: String, nameOf: (Int) -> String?, isIncluded: (Cursor) -> Boolean) {
        db.query("SELECT * FROM $table ORDER BY rowid").use { cursor ->
            val columns = cursor.columnNames.toList()
            val rows = buildList {
                while (cursor.moveToNext()) if (isIncluded(cursor)) add(columns.mapIndexed { i, column -> cursor.text(i, column, nameOf) })
            }
            if (rows.isNotEmpty()) appendSection(table, columns.map { RENAMED[it] ?: it }, rows)
        }
    }

    private fun Cursor.text(index: Int, column: String, nameOf: (Int) -> String?): String = when {
        isNull(index) -> ""
        column == "exerciseId" -> nameOf(getInt(index)).orEmpty()
        column == "exerciseIds" -> getString(index).split(",").mapNotNull { it.trim().toIntOrNull()?.let(nameOf) }.joinToString(LIST_SEPARATOR)
        column == "day" -> dayFormat().format(Date(getLong(index) * DAY_MS))
        column in TIMES -> timeFormat().format(Date(getLong(index)))
        // As text, SQLite would round it.
        getType(index) == Cursor.FIELD_TYPE_FLOAT -> getDouble(index).toString()
        else -> getString(index)
    }

    // --- Reading ---

    private class Section(val columns: List<String>, val rows: List<Csv.Row>)

    private fun readSections(text: String): Map<String, Section> {
        val rows = try {
            Csv.parse(text.removePrefix("\uFEFF"))
        } catch (e: IllegalArgumentException) {
            throw BackupException.NotABackup()
        }
        val title = rows.firstOrNull()?.values.orEmpty()
        val version = title.getOrNull(1)?.toIntOrNull()
        if (title.firstOrNull() != TITLE || version == null) throw BackupException.NotABackup()
        if (version > WorkoutDatabase.VERSION) throw BackupException.FromNewerApp()

        val sections = mutableMapOf<String, Section>()
        var i = 1
        while (i < rows.size) {
            if (rows[i].isBlank) { i++; continue }
            val name = rows[i].values.first()
            val columns = rows.getOrNull(i + 1)
            if ((name !in TABLES && name != SETTINGS && name != EXERCISES) || name in sections || columns == null) throw BackupException.BadLine(rows[i].line)
            val content = rows.drop(i + 2).takeWhile { !it.isBlank }
            sections[name] = Section(columns.values, content)
            i += 2 + content.size
        }
        return sections
    }

    private fun fill(db: SupportSQLiteDatabase, sections: Map<String, Section>) {
        val builtIn = db.exerciseNames().values.toSet()
        sections[EXERCISES]?.let { section ->
            val name = section.columns.indexOf("name")
            insert(db, EXERCISES, Section(section.columns, section.rows.filter { it.values.getOrNull(name) !in builtIn })) { null }
        }
        val ids = db.exerciseNames().entries.associate { (id, name) -> name to id }
        for (table in TABLES) sections[table]?.let { insert(db, table, it, ids::get) }

        checkedSettings = sections[SETTINGS]?.rows.orEmpty().mapNotNull { row ->
            val key = row.values.first().withExercise { ids[it]?.toString() }
            row.values.getOrNull(1)?.let { value -> key?.let { it to value } }
        }.toMap()
    }

    private class Column(val name: String, val type: String, val isRequired: Boolean)

    private fun insert(db: SupportSQLiteDatabase, table: String, section: Section, idOf: (String) -> Int?) {
        val columns = db.query("PRAGMA table_info($table)").use {
            buildList { while (it.moveToNext()) add(Column(it.getString(1), it.getString(2), it.getInt(3) == 1 && it.isNull(4))) }
        }.filterNot { table == EXERCISES && it.name == "id" } // they get new ones here
        val positions = columns.associateWith { section.columns.indexOf(RENAMED[it.name] ?: it.name) }
        for (row in section.rows) {
            try {
                val values = ContentValues()
                for ((column, position) in positions) {
                    val text = row.values.getOrNull(position)
                    when {
                        !text.isNullOrEmpty() -> values.putParsed(column, text, idOf)
                        // Left out, so the column gets its default, or nothing.
                        !column.isRequired -> {}
                        column.type == "TEXT" -> values.put(column.name, "")
                        // A column added since the file was made. Any other number has to be there.
                        position < 0 && column.name != "exerciseId" -> values.put(column.name, 0)
                        else -> throw IllegalArgumentException("No ${column.name}")
                    }
                }
                db.insert(table, SQLiteDatabase.CONFLICT_ABORT, values)
            } catch (e: IllegalArgumentException) {
                throw BackupException.BadLine(row.line, e)
            } catch (e: SQLiteException) {
                throw BackupException.BadLine(row.line, e)
            }
        }
    }

    private fun ContentValues.putParsed(column: Column, text: String, idOf: (String) -> Int?) = when {
        column.name == "exerciseId" -> put(column.name, requireNotNull(idOf(text)) { "Unknown exercise" })
        column.name == "exerciseIds" -> put(column.name, text.split(LIST_SEPARATOR).mapNotNull(idOf).joinToString(","))
        column.name == "day" -> put(column.name, Math.floorDiv(dayFormat().parseAll(text), DAY_MS))
        column.name in TIMES -> put(column.name, timeFormat().parseAll(text))
        column.type == "INTEGER" -> put(column.name, text.toLong())
        column.type == "REAL" -> put(column.name, text.toDouble().also { require(it.isFinite()) })
        else -> put(column.name, text)
    }

    private fun readContents(db: SupportSQLiteDatabase): BackupContents {
        val nickname = db.query("SELECT nickname FROM user_profile WHERE id = 1").use { if (it.moveToFirst()) it.getString(0) else null }
            ?: throw BackupException.NotABackup()
        return db.query("SELECT COUNT(*), MAX(date) FROM workouts WHERE isCompleted = 1").use {
            it.moveToFirst()
            BackupContents(nickname, it.getInt(0), if (it.isNull(1)) null else it.getLong(1))
        }
    }

    private fun SupportSQLiteDatabase.exerciseNames(): Map<Int, String> =
        query("SELECT id, name FROM $EXERCISES").use { buildMap { while (it.moveToNext()) put(it.getInt(0), it.getString(1)) } }

    /** Swaps the exercise in the name of a plus and minus setting. Other names stay as they are. */
    private fun String.withExercise(swap: (String) -> String?): String? {
        val match = EXERCISE_SETTING.matchEntire(this) ?: return this
        return swap(match.groupValues[1])?.let { "step_${it}_${match.groupValues[2]}" }
    }

    private suspend fun <T> run(block: suspend () -> T): T = oneAtATime.withLock { withContext(Dispatchers.IO) { block() } }

    companion object {
        private const val TITLE = "Workout Buddy export"
        private const val CHECKED = "import_checked"
        private const val READY = "import_ready"
        private const val EXERCISES = "exercises"
        private const val SETTINGS = "settings"
        private const val LIST_SEPARATOR = " | "
        private const val MAX_BYTES = 50 * 1024 * 1024
        private const val DAY_MS = 86_400_000L

        /** In the order they can be filled: a row comes after the ones it points to. */
        private val TABLES = listOf(
            "user_profile", "workouts", "workout_sets", "plans", "plan_workouts", "plan_main_lifts", "step_days",
            "exercise_preferences", "exercise_rest_times", "equipment_presets"
        )
        private val RENAMED = mapOf("exerciseId" to "exercise", "exerciseIds" to "exercises")
        private val TIMES = setOf(
            "date", "startedAt", "finishedAt", "reachedAt", "walkStartedAt", "walkEndedAt",
            "lastStrengthActivityAt", "lastStaminaActivityAt", "lastStrengthDecayAt", "lastStaminaDecayAt"
        )
        private val EXERCISE_SETTING = Regex("step_(.+)_([A-Z]+)")

        private fun dayFormat() = utcFormat("yyyy-MM-dd")
        private fun timeFormat() = utcFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'")
        private fun utcFormat(pattern: String) = SimpleDateFormat(pattern, Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
            isLenient = false
        }

        private fun SimpleDateFormat.parseAll(text: String): Long {
            val end = ParsePosition(0)
            val date = parse(text, end)
            require(date != null && end.index == text.length) { "Not a date" }
            return date.time
        }

        /** Puts an imported database in the place of [name]. Call before that one is opened. */
        fun finishImport(context: Context, name: String) {
            val ready = context.getDatabasePath(READY)
            if (!ready.exists()) return
            val live = context.getDatabasePath(name)
            // If this is cut short, the ready file is still there and the next start does it again.
            deleteDatabase(live)
            ready.renameTo(live)
        }

        private fun deleteDatabase(file: File) = listOf("", "-wal", "-shm", "-journal").forEach { File(file.path + it).delete() }

        private fun InputStream.readAtMost(limit: Int): String {
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = read(buffer)
                if (count < 0) return out.toString("UTF-8")
                if (out.size() + count > limit) throw BackupException.NotABackup()
                out.write(buffer, 0, count)
            }
        }
    }
}
