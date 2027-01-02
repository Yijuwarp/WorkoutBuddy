package com.example.workoutbuddy.steps

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.workoutbuddy.data.AppSettings
import com.example.workoutbuddy.data.WorkoutRepository
import com.example.workoutbuddy.data.database.WorkoutDatabase
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Steps through the real database, with pretend sources. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class StepManagerTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
    private val repository = WorkoutRepository(db.workoutDao())
    private val settings = AppSettings(context)
    private val today = LocalDate.of(2026, 11, 4).toEpochDay() // a Wednesday
    private val healthConnect = FakeSource()
    private val phone = FakeSource()
    private val both = StepDevice(HealthConnectStatus.READY, healthConnectCounts = false, phoneCounter = true)

    private fun at(day: Long, hour: Int = 12) = StepCalendar.startOf(day) + hour * 3_600_000L
    private fun manager(device: StepDevice = both, live: LiveSteps = FakeLiveSteps()) =
        StepManager(repository, settings, fakeSources(healthConnect, phone, device), live)

    @After
    fun tearDown() = db.close()

    @Test
    fun peekingReadsTodayWithoutSavingIt() = runTest {
        val steps = manager()
        assertNull("not while steps are off", steps.peekToday(at(today)))
        healthConnect.counts[today] = 4000
        steps.turnOn(at(today))
        steps.correct(today, 500, at(today))
        healthConnect.counts[today] = 5000
        assertEquals(5500, steps.peekToday(at(today))!!.total)
        assertEquals(4500, repository.getStepDaysSince(today).single().total)
        healthConnect.fails = true
        phone.fails = true
        assertNull(steps.peekToday(at(today)))
    }

    @Test
    fun offUntilTurnedOnAndThenReadsAMonth() = runTest {
        val steps = manager()
        steps.refresh(at(today))
        assertEquals(StepsStatus.NOT_ASKED, steps.state.value!!.status)
        assertNull("nothing is read before the user says yes", healthConnect.lastRead)

        (today - 29..today).forEach { healthConnect.counts[it] = 7000 }
        steps.turnOn(at(today))
        assertEquals(today - 29..today, healthConnect.lastRead)
        val state = steps.state.value!!
        assertEquals(StepsStatus.ON, state.status)
        assertEquals(7, state.days.size)
        assertEquals(7700, state.today!!.goal)

        steps.refresh(at(today))
        assertEquals("then only the last week", today - 6..today, healthConnect.lastRead)
    }

    @Test
    fun aDayTakesTheHigherSourceAndNeverTheSum() = runTest {
        healthConnect.counts[today] = 4000
        phone.counts[today] = 5000
        phone.counts[today - 1] = 900
        manager().run {
            turnOn(at(today))
            assertEquals(5000, state.value!!.today!!.total)
            assertEquals(900, state.value!!.days[5].total)
        }
    }

    @Test
    fun oneSourceFailingOrHangingLeavesTheOther() = runTest {
        healthConnect.counts[today] = 4000
        phone.counts[today] = 3000
        healthConnect.fails = true
        val steps = manager()
        steps.turnOn(at(today))
        assertEquals(3000, steps.state.value!!.today!!.total)
        phone.hangs = true
        steps.refresh(at(today))
        assertEquals("nothing could be read, so the last number stays", 3000, steps.state.value!!.today!!.total)
        assertEquals(StepsStatus.ON, steps.state.value!!.status)
    }

    @Test
    fun permissionTakenAwayPausesAndKeepsPastDays() = runTest {
        healthConnect.counts[today] = 4000
        phone.allowed = false
        val steps = manager()
        steps.turnOn(at(today))
        healthConnect.allowed = false
        steps.refresh(at(today + 2))
        val state = steps.state.value!!
        assertEquals(StepsStatus.PAUSED, state.status)
        assertEquals(listOf(4000, null, null), state.days.takeLast(3).map { it.total })
        assertEquals(listOf(StepSourceId.HEALTH_CONNECT, StepSourceId.PHONE), steps.sources.missing())
    }

    /** Health Connect counts by itself here, but too late to show steps while walking. */
    @Test
    fun theSensorIsAskedForAfterHealthConnect() = runTest {
        val live = FakeLiveSteps(isAllowed = false)
        healthConnect.allowed = false
        val steps = manager(both.copy(healthConnectCounts = true), live)
        assertEquals("the sensor alone can't count days", listOf(StepSourceId.HEALTH_CONNECT), steps.missing())

        healthConnect.allowed = true
        assertEquals(listOf(StepSourceId.PHONE), steps.missing())
        steps.turnOn(at(today))
        assertEquals("steps work without it", StepsStatus.ON, steps.state.value!!.status)
        assertTrue(steps.state.value!!.isLiveMissing)

        live.isAllowed = true
        steps.refresh(at(today))
        assertTrue(steps.missing().isEmpty())
        assertFalse(steps.state.value!!.isLiveMissing)
    }

    @Test
    fun theSensorIsNotAskedForTwiceOrWithoutOne() = runTest {
        phone.allowed = false
        assertEquals(listOf(StepSourceId.PHONE), manager(live = FakeLiveSteps(isAllowed = false)).missing())
        val noSensor = FakeLiveSteps(isAvailable = false, isAllowed = false)
        assertTrue(manager(both.copy(healthConnectCounts = true), noSensor).missing().isEmpty())
    }

    @Test
    fun aFailedFirstReadDoesNotFixTheGoal() = runTest {
        healthConnect.fails = true
        phone.fails = true
        val steps = manager()
        steps.turnOn(at(today))
        healthConnect.fails = false
        (today - 29..today).forEach { healthConnect.counts[it] = 7000 }
        steps.refresh(at(today))
        assertEquals(7700, steps.state.value!!.today!!.goal)
    }

    @Test
    fun aDayLeftHalfReadIsCompletedHoweverLongTheAppWasClosed() = runTest {
        healthConnect.counts[today] = 2000
        val steps = manager()
        steps.turnOn(at(today))
        healthConnect.counts[today] = 9000
        healthConnect.counts[today + 3] = 5000
        steps.refresh(at(today + 20))
        assertEquals(listOf(9000, 5000), repository.getStepDaysSince(today).filter { it.total != null }.map { it.total })
        // From then on that day is fixed.
        healthConnect.counts[today] = 100
        steps.refresh(at(today + 20))
        assertEquals(9000, repository.getStepDaysSince(today).first().total)
    }

    @Test
    fun oldDaysStayAsTheyWere() = runTest {
        healthConnect.counts[today] = 9000
        val steps = manager()
        steps.turnOn(at(today))
        steps.correct(today, 500, at(today))
        steps.refresh(at(today + 20)) // after this, that day is no longer read
        val before = repository.getStepDaysSince(today).filter { it.day <= today + 20 }

        for (later in listOf(40, 50, 120)) {
            healthConnect.counts[today + later] = 5000
            steps.refresh(at(today + later))
            assertEquals("after $later days", before, repository.getStepDaysSince(today).filter { it.day <= today + 20 })
        }
        assertEquals(9500, before.first().total)
    }

    @Test
    fun theGoalIsKeptWhenTheAppWasClosedForMonths() = runTest {
        (today - 29..today).forEach { healthConnect.counts[it] = 7000 }
        val steps = manager()
        steps.turnOn(at(today))
        assertEquals(7700, steps.state.value!!.today!!.goal)
        steps.refresh(at(today + 90))
        assertEquals(7700, steps.state.value!!.today!!.goal)
    }

    @Test
    fun correctionsChangeOnlyTheLastSevenDays() = runTest {
        healthConnect.counts[today - 6] = 1000
        val steps = manager()
        steps.turnOn(at(today))
        steps.correct(today - 6, 1500, at(today))
        steps.correct(today - 1, 3000, at(today)) // nothing was counted that day
        steps.correct(today, -500, at(today))
        steps.correct(today - 7, 500, at(today))
        steps.correct(today + 1, 500, at(today))
        assertEquals(listOf(2500, null, null, null, null, 3000, null), steps.state.value!!.days.map { it.total })
        assertTrue(repository.getStepDaysSince(today - 40).none { it.day == today - 7 && it.total != null })
    }

    @Test
    fun saysWhenNothingHasComeInForDays() = runTest {
        val steps = manager()
        steps.turnOn(at(today))
        steps.refresh(at(today + 2))
        assertFalse(steps.state.value!!.isQuiet)
        steps.refresh(at(today + 3))
        assertTrue(steps.state.value!!.isQuiet)
        healthConnect.counts[today + 3] = 10
        steps.refresh(at(today + 3))
        assertFalse(steps.state.value!!.isQuiet)
    }

    @Test
    fun turningOffKeepsOrDeletesPastSteps() = runTest {
        healthConnect.counts[today] = 4000
        val steps = manager()
        steps.turnOn(at(today))
        steps.turnOff(deleteDays = false)
        assertEquals(StepsStatus.OFF, steps.state.value!!.status)
        assertTrue(phone.stopped)
        assertEquals(1, repository.getStepDaysSince(today).size)
        steps.turnOn(at(today))
        steps.turnOff(deleteDays = true)
        assertTrue(repository.getStepDaysSince(0).isEmpty())
    }

    @Test
    fun aPhoneThatCannotCountShowsNothing() = runTest {
        val steps = manager(StepDevice(HealthConnectStatus.UNAVAILABLE, healthConnectCounts = false, phoneCounter = false))
        steps.refresh(at(today))
        assertEquals(StepsStatus.UNSUPPORTED, steps.state.value!!.status)
    }
}
