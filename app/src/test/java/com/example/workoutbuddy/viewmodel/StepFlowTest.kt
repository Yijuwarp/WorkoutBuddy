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
import com.example.workoutbuddy.steps.FakeLiveSteps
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
    private val live = FakeLiveSteps()
    private val todayLive = FakeLiveSteps()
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
        vm = WorkoutViewModel(app, repository, fakeSources(source), live, todayLive)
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

    @Test
    fun todayMovesWithTheSensorBetweenReads() {
        source.counts[today] = 4000
        turnOn()
        fun shown() = vm.steps.state.value!!.today!!.total
        vm.steps.watchToday()
        assertEquals(4000, shown())
        Thread.sleep(5)
        todayLive.walk(30)
        assertEquals(4030, shown())
        refreshed() // the source is still behind
        assertEquals(4030, shown())
        source.counts[today] = 4050 // and now has steps from before the sensor was heard too
        refreshed()
        assertEquals(4050, shown())
        assertEquals("only what the source has is saved", 4050, runBlocking { repository.getStepDaysSince(today) }.single().counted)

        vm.steps.stopWatchingToday()
        assertEquals(false, todayLive.isListening)
    }

    // --- Timed walks ---

    /** A started workout with one walk of [seconds], with its timer running. Returns the set. */
    private fun startWalk(seconds: Int = 600, exercise: String = "Walking"): Long {
        runBlocking {
            val id = repository.getAllExercises().first().first { it.type == "CARDIO" && exercise in it.name }.id
            val workout = repository.createActiveWorkoutDraft("CARDIO", 100.0, 150.0)
            repository.insertWorkoutSet(WorkoutSetEntity(workoutId = workout.id, exerciseId = id, setNumber = 1, recommendedTime = seconds, recommendedDistance = 0.8))
        }
        vm.loadOrGenerateActiveWorkout()
        waitUntil("the workout is loaded") { vm.activeExerciseStates.value.isNotEmpty() }
        vm.startWorkout()
        val setId = vm.activeExerciseStates.value.single().sets.single().id
        vm.startCountdown(setId, exercise, seconds)
        Thread.sleep(5) // steps in the same millisecond would count as before the start
        return setId
    }

    private fun set(id: Long) = runBlocking { repository.getSetsForWorkout(vm.activeWorkout.value!!.id).first { it.id == id } }

    /** Walks for [seconds] and presses Done. */
    private fun walkAndStop(steps: Int, seconds: Int = 60) {
        live.walk(steps)
        vm.countdownRemaining.value -= seconds
        vm.completeCountdownEarly()
    }

    @Test
    fun aTimedWalkIsCheckedBeforeItIsLogged() {
        turnOn()
        val id = startWalk()
        live.walk(1000)
        assertEquals(1000, vm.walks.walk.value!!.steps)
        assertEquals(0.72, vm.walks.walk.value!!.distance!!, 0.011) // 175 cm tall
        walkAndStop(500, seconds = 300)

        val walk = vm.walks.walk.value!!
        assertEquals(300, walk.seconds)
        assertEquals(1500, walk.steps)
        assertEquals(false, set(id).isCompleted)

        // Can't finish the workout and lose the walk.
        vm.walks.openCheck(false)
        vm.completeWorkout()
        assertTrue(vm.walks.walk.value!!.isCheckOpen)

        vm.walks.setSteps(2000)
        vm.logWalk()
        waitUntil("the set is logged") { set(id).isCompleted }
        set(id).let {
            assertEquals(2000, it.steps)
            assertEquals(300, it.time)
            assertEquals(1.45, it.distance!!, 0.001)
            assertTrue(it.walkEndedAt!! >= it.walkStartedAt!!)
        }
        assertNull(vm.walks.walk.value)
        // Health Connect has none of them, so the day gets all 2,000.
        waitUntil("the day has them") { vm.steps.state.value!!.today!!.total == 2000 }
        source.counts[today] = 1900
        source.during = { 1900 }
        vm.refreshSteps()
        waitUntil("they are not counted twice") { vm.steps.state.value!!.today!!.total == 2000 && vm.steps.state.value!!.today!!.counted == 1900 }

        vm.completeWorkout()
        waitUntil("the workout is finished") { vm.workoutSummary.value != null }
        assertEquals(2000, vm.workoutSummary.value!!.workout.totalSteps)
    }

    @Test
    fun stepsDuringAPauseAreLeftOut() {
        turnOn()
        startWalk()
        live.walk(300)
        Thread.sleep(5)
        vm.toggleCountdownPause()
        Thread.sleep(5)
        live.walk(0)
        Thread.sleep(5)
        live.walk(400)
        vm.toggleCountdownPause()
        Thread.sleep(5)
        live.walk(0)
        Thread.sleep(5)
        live.walk(200)
        assertEquals(500.0, vm.walks.walk.value!!.steps!!.toDouble(), 1.0)
    }

    @Test
    fun withoutTheSensorStepsAreLookedUpAtTheEnd() {
        live.isAllowed = false
        turnOn()
        startWalk()
        assertNull(vm.walks.walk.value!!.steps)
        source.during = { 620 }
        vm.countdownRemaining.value -= 300
        vm.completeCountdownEarly()
        waitUntil("they are found") { vm.walks.walk.value!!.steps == 620 }
    }

    @Test
    fun aWalkWithNoStepsKeepsThePlannedShareAndTheEstimate() {
        turnOn()
        val id = startWalk()
        vm.countdownRemaining.value -= 300
        vm.completeCountdownEarly()
        vm.logWalk()
        waitUntil("the set is logged") { set(id).isCompleted }
        assertNull(set(id).steps)
        assertEquals(0.4, set(id).distance!!, 0.001)
    }

    @Test
    fun withStepsOffTheTimerLogsByItself() {
        val id = startWalk()
        assertNull(vm.walks.walk.value)
        vm.countdownRemaining.value -= 300
        vm.completeCountdownEarly()
        waitUntil("the set is logged") { set(id).isCompleted }
        assertNull(set(id).walkStartedAt)
    }

    @Test
    fun otherCardioIsNotCounted() {
        turnOn()
        startWalk(exercise = "Elliptical")
        assertNull(vm.walks.walk.value)
        assertTrue(vm.isCountdownActive.value)
        assertEquals(false, live.isListening)
    }

    @Test
    fun aWalkSurvivesAndroidClosingTheApp() {
        turnOn()
        val id = startWalk(seconds = 600)
        vm.viewModelScope.cancel()
        // Started 12 minutes ago, so it ended 2 minutes ago.
        val begun = System.currentTimeMillis() - 12 * 60_000
        vm.settings.savedWalk = "$id;600;;;|$begun-"
        source.during = { range -> if (range.first == begun && range.last == begun + 600_000) 1100 else 0 }
        vm = WorkoutViewModel(app, repository, fakeSources(source), FakeLiveSteps())
        waitUntil("the walk is back with its steps") { vm.walks.walk.value?.steps == 1100 }
        assertEquals(600, vm.walks.walk.value!!.seconds)
        vm.logWalk()
        waitUntil("the set is logged") { set(id).isCompleted }
        assertNull(vm.settings.savedWalk)
    }

    @Test
    fun loggingTheSetByHandDropsTheWalk() {
        turnOn()
        val id = startWalk()
        walkAndStop(500)
        vm.toggleSetCompletion(id, true)
        assertNull(vm.walks.walk.value)
        waitUntil("the set is logged") { set(id).isCompleted }
        assertNull(set(id).steps)
    }
}
