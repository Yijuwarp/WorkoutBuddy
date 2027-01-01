package com.example.workoutbuddy.viewmodel

import android.app.Application
import android.os.Looper
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.workoutbuddy.data.WorkoutRepository
import com.example.workoutbuddy.data.database.ExerciseEntity
import com.example.workoutbuddy.data.database.UserProfileEntity
import com.example.workoutbuddy.data.database.WorkoutDatabase
import com.example.workoutbuddy.data.database.WorkoutEntity
import com.example.workoutbuddy.data.database.WorkoutSetEntity
import com.example.workoutbuddy.steps.FakeSource
import com.example.workoutbuddy.steps.StepCalendar
import com.example.workoutbuddy.steps.StepsStatus
import com.example.workoutbuddy.steps.fakeSources
import com.example.workoutbuddy.steps.isReached
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** What steps do to the stamina score, through the real ViewModel and database. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class StepFlowTest {

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val db = Room.inMemoryDatabaseBuilder(app, WorkoutDatabase::class.java).build()
    private val repository = WorkoutRepository(db.workoutDao())
    private val source = FakeSource()
    private val now = System.currentTimeMillis()
    private val today = StepCalendar.dayOf(now)
    private lateinit var vm: WorkoutViewModel

    @Before
    fun setUp() {
        runBlocking {
            repository.seedDatabaseIfEmpty()
            repository.saveUserProfile(
                UserProfileEntity(
                    nickname = "Sam", age = 25, height = 175.0, weight = 70.0, gender = "Male", strengthScore = 100.0, staminaScore = 150.0,
                    hasSeenWorkoutTour = true, lastStrengthActivityAt = now, lastStaminaActivityAt = now, lastStrengthDecayAt = now, lastStaminaDecayAt = now
                )
            )
        }
        vm = WorkoutViewModel(app, repository, fakeSources(source))
        waitUntil("steps load") { vm.steps.state.value != null && vm.userProfile.value != null }
    }

    // The app may still be saving something when a test is done.
    @After
    fun tearDown() {
        vm.viewModelScope.cancel()
        db.close()
    }

    private fun waitUntil(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10_000
        while (!condition()) {
            assertTrue("Timed out waiting until $what", System.currentTimeMillis() < deadline)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
    }

    private fun stamina() = runBlocking { repository.getUserProfile()!!.staminaScore }
    private fun refreshed() {
        // Long enough for several rounds of reading and saving.
        repeat(3) { vm.refreshSteps() }
        repeat(60) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5) }
    }
    private fun turnOn() {
        vm.turnStepsOn()
        waitUntil("steps are on") { vm.steps.state.value?.status == StepsStatus.ON }
    }

    @Test
    fun reachingTheGoalRaisesStaminaOnce() {
        turnOn()
        refreshed()
        assertEquals(150.0, stamina(), 1e-9)
        source.counts[today] = 6500
        refreshed()
        assertEquals(150.3, stamina(), 1e-9)
        assertTrue(vm.steps.state.value!!.today!!.isReached)
    }

    @Test
    fun aCorrectedDayCanReachItsGoal() {
        source.counts[today] = 5000
        turnOn()
        vm.correctSteps(today, 1000)
        waitUntil("the goal is counted") { stamina() > 150.2 }
        assertEquals(150.3, stamina(), 1e-9)
    }

    @Test
    fun theGoalWaitsWhileAWorkoutIsInProgress() {
        turnOn()
        refreshed()
        val draft = runBlocking { repository.createActiveWorkoutDraft("PUSH", 100.0, 150.0).copy(isStarted = true).also { repository.updateWorkout(it) } }
        source.counts[today] = 6500
        refreshed()
        assertEquals(150.0, stamina(), 1e-9)
        runBlocking { repository.updateWorkout(draft.copy(isCompleted = true)) }
        refreshed()
        assertEquals(150.3, stamina(), 1e-9)
    }

    @Test
    fun cardioTheSameDayAlreadyEarnedIt() {
        turnOn()
        refreshed()
        runBlocking {
            val walking: ExerciseEntity = repository.getAllExercises().first().first { it.name == "Walking" }
            val workout: WorkoutEntity = repository.createActiveWorkoutDraft("CARDIO", 100.0, 150.0)
            repository.insertWorkoutSet(WorkoutSetEntity(workoutId = workout.id, exerciseId = walking.id, setNumber = 1, time = 600, distance = 1.0, isCompleted = true))
            repository.updateWorkout(workout.copy(isCompleted = true, date = now))
        }
        source.counts[today] = 6500
        refreshed()
        assertEquals(150.0, stamina(), 1e-9)
        assertTrue(vm.steps.state.value!!.today!!.isReached)
    }

    @Test
    fun withStepsOffNothingIsReadOrEarned() {
        source.counts[today] = 20_000
        refreshed()
        assertNull(source.lastRead)
        assertEquals(150.0, stamina(), 1e-9)
    }
}
