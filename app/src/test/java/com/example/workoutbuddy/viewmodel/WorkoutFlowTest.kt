package com.example.workoutbuddy.viewmodel

import android.app.Application
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.workoutbuddy.data.Frequency
import com.example.workoutbuddy.data.WorkoutRepository
import com.example.workoutbuddy.data.database.ExerciseEntity
import com.example.workoutbuddy.data.database.UserProfileEntity
import com.example.workoutbuddy.data.database.WorkoutDatabase
import com.example.workoutbuddy.data.database.WorkoutEntity
import com.example.workoutbuddy.data.database.WorkoutSetEntity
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

/** Drives the real ViewModel against a real (in-memory) database. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class WorkoutFlowTest {

    private val day = 86_400_000L
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var db: WorkoutDatabase
    private lateinit var repository: WorkoutRepository

    private val profile = UserProfileEntity(
        nickname = "Sam", age = 25, height = 175.0, weight = 70.0, gender = "Male",
        strengthScore = 150.0, staminaScore = 150.0, equipmentOwned = "DUMBBELL,PULL_UP_BAR",
        difficultyCeiling = "EASY", hasSeenWorkoutTour = true, workoutLengthMinutes = 30,
        lastStrengthActivityAt = System.currentTimeMillis(), lastStaminaActivityAt = System.currentTimeMillis(),
        lastStrengthDecayAt = System.currentTimeMillis(), lastStaminaDecayAt = System.currentTimeMillis()
    )

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(app, WorkoutDatabase::class.java).build()
        repository = WorkoutRepository(db.workoutDao())
    }

    @After
    fun tearDown() = db.close()

    private fun waitUntil(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10_000
        while (!condition()) {
            assertTrue("Timed out waiting until $what", System.currentTimeMillis() < deadline)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
    }

    private fun exercise(name: String): ExerciseEntity =
        runBlocking { repository.getAllExercises().first().first { it.name == name } }

    private fun seedWith(profile: UserProfileEntity) = runBlocking {
        repository.seedDatabaseIfEmpty()
        repository.saveUserProfile(profile)
    }

    private fun startViewModel(): WorkoutViewModel = WorkoutViewModel(app, repository).also { vm ->
        // Without a plan nothing is prepared, unless a workout was left open.
        if (runBlocking { repository.getActiveWorkoutDraft() } == null) vm.openExtraWorkout("PUSH")
        waitUntil("a workout is planned") { vm.activeExerciseStates.value.isNotEmpty() }
    }

    private fun WorkoutViewModel.names() = activeExerciseStates.value.map { it.exercise.name }

    @Test
    fun alwaysPullUpsJoinTodaysPullWorkoutForAnEasyUser() {
        seedWith(profile)
        val vm = startViewModel()
        vm.openExtraWorkout("PULL")
        waitUntil("it is a pull day") { vm.activeWorkout.value?.category == "PULL" && vm.activeExerciseStates.value.isNotEmpty() }
        assertTrue("Pull-ups" !in vm.names())

        vm.setExerciseFrequency(exercise("Pull-ups").id, Frequency.ALWAYS)
        waitUntil("pull-ups are in the plan") { "Pull-ups" in vm.names() }
    }

    @Test
    fun editingPersonalDetailsKeepsOtherSettings() {
        seedWith(profile)
        val vm = startViewModel()
        vm.updateUserProfile("Alex", 26, 176.0, 71.0, "Male")
        waitUntil("the profile is saved") { vm.userProfile.value?.nickname == "Alex" }

        val saved = vm.userProfile.value!!
        assertEquals("DUMBBELL,PULL_UP_BAR", saved.equipmentOwned)
        assertEquals("EASY", saved.difficultyCeiling)
        assertEquals(30, saved.workoutLengthMinutes)
        assertTrue(saved.hasSeenWorkoutTour)
        assertEquals(profile.lastStrengthActivityAt, saved.lastStrengthActivityAt)
    }

    @Test
    fun bodyweightSetIsLoggedWithoutWeightAndBeatsRecordsOnReps() {
        seedWith(profile)
        val stepUps = exercise("Step-ups")
        logPastWorkout(stepUps, weight = 7.5, reps = 10, daysAgo = 2)
        val vm = startViewModel()
        vm.addExerciseToWorkout(stepUps.id)
        waitUntil("step-ups are added") { "Step-ups" in vm.names() }
        val state = vm.activeExerciseStates.value.first { it.exercise.id == stepUps.id }
        assertEquals(10, state.best?.reps)
        assertEquals(10, state.last?.reps)

        vm.startWorkout()
        vm.toggleSetCompletion(state.sets.first().id, true, 7.5, 11)
        waitUntil("the record is celebrated") { vm.recordBrokenCelebration.value != null }
        assertEquals("10 reps", vm.recordBrokenCelebration.value!!.oldRecord)
        assertEquals("11 reps", vm.recordBrokenCelebration.value!!.newRecord)
        val logged = runBlocking { repository.getSetsForWorkout(vm.activeWorkout.value!!.id) }.first { it.id == state.sets.first().id }
        assertEquals(0.0, logged.weight!!, 0.001)
    }

    @Test
    fun timeOffLowersScoresAndTodaysTargets() {
        val longAgo = System.currentTimeMillis() - 30 * day
        seedWith(
            profile.copy(
                lastStrengthActivityAt = longAgo, lastStaminaActivityAt = longAgo,
                lastStrengthDecayAt = longAgo, lastStaminaDecayAt = longAgo
            )
        )
        val curl = exercise("Dumbbell Row")
        logPastWorkout(curl, weight = 40.0, reps = 10, daysAgo = 30)
        // A workout planned before the break, still asking for more than last time.
        val draft = runBlocking { repository.createActiveWorkoutDraft("PULL", 150.0, 150.0) }
        runBlocking {
            repository.insertWorkoutSets(
                listOf(WorkoutSetEntity(workoutId = draft.id, exerciseId = curl.id, setNumber = 1, recommendedWeight = 40.0, recommendedReps = 11))
            )
        }

        val vm = startViewModel()
        waitUntil("the profile loads") { (vm.userProfile.value?.strengthScore ?: 150.0) < 150.0 }
        val set = vm.activeExerciseStates.value.single().sets.single()
        assertTrue("weight was ${set.recommendedWeight}", set.recommendedWeight!! < 40.0)
        assertTrue("reps were ${set.recommendedReps}", set.recommendedReps!! < 10)
        assertEquals(vm.userProfile.value!!.strengthScore, vm.activeWorkout.value!!.startingStrengthScore, 0.001)
        assertNull(set.weight)
    }

    private fun WorkoutViewModel.addAndGet(name: String): ActiveExerciseState {
        addExerciseToWorkout(exercise(name).id)
        waitUntil("$name is added") { name in names() }
        return activeExerciseStates.value.first { it.exercise.name == name }
    }

    private fun WorkoutViewModel.saved(name: String) =
        activeExerciseStates.value.first { it.exercise.name == name }.sets

    @Test
    fun valuesTypedJustBeforeLoggingAreKept() {
        seedWith(profile)
        val vm = startViewModel()
        val walk = vm.addAndGet("Walking").sets.single()
        vm.startWorkout()
        vm.updateSetValues(walk.id, null, null, 900, 1.5, 3.0)
        vm.toggleSetCompletion(walk.id, true)
        waitUntil("the walk is logged") { vm.saved("Walking").single().isCompleted }
        val logged = vm.saved("Walking").single()
        assertEquals(listOf(900, 1.5, 3.0), listOf(logged.time, logged.distance, logged.inclinePct))
    }

    @Test
    fun stoppingCardioEarlyCreditsPartOfTheSuggestedDistance() {
        seedWith(profile)
        val vm = startViewModel()
        val walk = vm.addAndGet("Walking").sets.single()
        vm.startWorkout()
        // Entering an incline also saves the suggested distance shown next to it.
        vm.updateSetValues(walk.id, null, null, 600, walk.recommendedDistance, 3.0)
        vm.startCountdown(walk.id, "Walking", 600)
        vm.countdownRemaining.value = 300
        vm.completeCountdownEarly()
        waitUntil("the walk is logged") { vm.saved("Walking").single().isCompleted }
        val logged = vm.saved("Walking").single()
        assertEquals(300, logged.time)
        assertEquals(walk.recommendedDistance!! / 2, logged.distance!!, 0.01)
    }

    @Test
    fun loggingAllSetsAtOnceCountsEveryOne() {
        seedWith(profile)
        val vm = startViewModel()
        val sets = vm.addAndGet("Step-ups").sets
        vm.startWorkout()
        waitUntil("the profile loads") { vm.userProfile.value != null }
        sets.forEach { vm.toggleSetCompletion(it.id, true) }
        waitUntil("all sets are logged") { vm.saved("Step-ups").all { it.isCompleted } }
        // Each lift set nudges stamina; overlapping saves used to lose all but one. Logged sets
        // beat the score here, so each adds at least 0.1.
        waitUntil("every set counted") { vm.userProfile.value!!.staminaScore >= 150.3 }
    }

    @Test
    fun restTimeIsAdjustedMidRestAndRememberedPerExercise() {
        seedWith(profile)
        val vm = startViewModel()
        val stepUps = vm.addAndGet("Step-ups")
        val pullUps = vm.addAndGet("Pull-ups")
        val default = vm.restSecondsFor(stepUps.exercise)
        val pullUpsDefault = vm.restSecondsFor(pullUps.exercise)
        vm.startWorkout()
        vm.toggleSetCompletion(stepUps.sets.first().id, true)
        waitUntil("rest starts") { vm.cooldownExerciseName.value != null }
        assertEquals(default, vm.cooldownDuration.value)

        val before = vm.cooldownRemaining.value
        vm.adjustRunningRest(15)
        vm.adjustRunningRest(15)
        assertEquals(default + 30, vm.cooldownDuration.value)
        assertEquals(before + 30, vm.cooldownRemaining.value)
        waitUntil("it is saved") { runBlocking { repository.getRestTimes() } == mapOf(stepUps.exercise.id to default + 30) }

        // Another exercise keeps its own time and doesn't touch the running timer.
        vm.adjustRestTime(pullUps.exercise, 15)
        assertEquals(default + 30, vm.cooldownDuration.value)
        assertEquals(pullUpsDefault + 15, vm.restSecondsFor(pullUps.exercise))

        // Reopening the app, including its refresh of built-in exercises, keeps both.
        waitUntil("both are saved") { runBlocking { repository.getRestTimes() }.size == 2 }
        val reopened = startViewModel()
        waitUntil("rest times load") { reopened.restTimes.value.size == 2 }
        assertEquals(default + 30, reopened.restSecondsFor(stepUps.exercise))
    }

    @Test
    fun restTimeStaysInRangeAndShorteningPastTheEndStopsTheTimer() {
        seedWith(profile)
        val vm = startViewModel()
        val stepUps = vm.addAndGet("Step-ups")
        vm.startWorkout()
        vm.toggleSetCompletion(stepUps.sets.first().id, true)
        waitUntil("rest starts") { vm.cooldownExerciseName.value != null }
        vm.cooldownRemaining.value = 10
        vm.adjustRunningRest(-15)
        assertNull(vm.cooldownExerciseName.value)
        assertEquals(0, vm.cooldownRemaining.value)

        repeat(50) { vm.adjustRestTime(stepUps.exercise, -15) }
        assertEquals(15, vm.restSecondsFor(stepUps.exercise))
        repeat(50) { vm.adjustRestTime(stepUps.exercise, 15) }
        assertEquals(600, vm.restSecondsFor(stepUps.exercise))
    }

    private fun logPastWorkout(exercise: ExerciseEntity, weight: Double, reps: Int, daysAgo: Int) = runBlocking {
        val workout: WorkoutEntity = repository.createActiveWorkoutDraft(exercise.category, 150.0, 150.0)
        repository.insertWorkoutSets(
            listOf(WorkoutSetEntity(workoutId = workout.id, exerciseId = exercise.id, setNumber = 1, weight = weight, reps = reps, isCompleted = true))
        )
        repository.updateWorkout(workout.copy(isCompleted = true, isStarted = true, date = System.currentTimeMillis() - daysAgo * day))
    }
}
