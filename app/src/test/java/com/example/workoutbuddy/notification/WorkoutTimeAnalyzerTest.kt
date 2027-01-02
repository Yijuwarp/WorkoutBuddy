package com.example.workoutbuddy.notification

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.workoutbuddy.data.database.WorkoutDatabase
import com.example.workoutbuddy.data.database.WorkoutEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class WorkoutTimeAnalyzerTest {

    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Application>(), WorkoutDatabase::class.java)
        .allowMainThreadQueries().build()
    private val analyzer = WorkoutTimeAnalyzer(db.workoutDao())

    @After
    fun tearDown() = db.close()

    /** June 2026 starts on a Monday. */
    private fun june(day: Int, hour: Int, minute: Int = 0): Long =
        Calendar.getInstance().apply { clear(); set(2026, Calendar.JUNE, day, hour, minute) }.timeInMillis

    private fun finished(at: Long, minutes: Long) = runBlocking {
        db.workoutDao().insertWorkout(WorkoutEntity(date = at, category = "PUSH", isCompleted = true, durationInSeconds = minutes * 60))
    }

    @Test
    fun withoutWorkoutsItRemindsAtEight() {
        assertEquals(june(15, 8), analyzer.nextReminderAt(june(15, 7)))
        assertEquals(june(16, 8), analyzer.nextReminderAt(june(15, 8)))
    }

    @Test
    fun itRemindsBeforeTheUsualStartOnTheDayOfTheReminder() {
        for (week in 0..1) {
            finished(june(1 + 7 * week, 8), minutes = 60) // Mondays from 7:00 to 8:00
            finished(june(2 + 7 * week, 19), minutes = 60) // Tuesdays from 18:00 to 19:00
        }
        assertEquals(june(15, 6, 55), analyzer.nextReminderAt(june(15, 5)))
        // Monday's has passed, so the next one is for Tuesday.
        assertEquals(june(16, 17, 55), analyzer.nextReminderAt(june(15, 9)))
    }
}
