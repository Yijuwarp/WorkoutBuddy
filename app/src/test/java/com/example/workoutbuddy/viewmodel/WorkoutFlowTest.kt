package com.example.workoutbuddy.viewmodel

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.example.workoutbuddy.data.OwnedWeights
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
import java.time.Duration

/** Drives the real ViewModel against a real (in-memory) database. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class WorkoutFlowTest {

    private val day = 86_400_000L
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var db: WorkoutDatabase
    private lateinit var repository: WorkoutRepository
    private val viewModels = mutableListOf<WorkoutViewModel>()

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
    fun tearDown() {
        viewModels.forEach { it.stop() }
        db.close()
    }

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
        viewModels += vm
        // Without a plan nothing is prepared, unless a workout was left open.
        if (runBlocking { repository.getActiveWorkoutDraft() } == null) vm.openExtraWorkout("PUSH")
        waitUntil("a workout is planned") { vm.activeExerciseStates.value.isNotEmpty() }
    }

    private fun WorkoutViewModel.names() = activeExerciseStates.value.map { it.exercise.name }

    @Test
    fun pickedDumbbellsChangeTheTargetsButNotTheExercises() {
        seedWith(profile.copy(equipmentOwned = "DUMBBELL,WEIGHT_BENCH", strengthScore = 200.0))
        val vm = startViewModel()
        // Exercises are picked at random, so make sure that one of them uses dumbbells.
        if ("Dumbbell Bench Press" !in vm.names()) vm.addExerciseToWorkout(exercise("Dumbbell Bench Press").id)
        waitUntil("there is a dumbbell exercise") { "Dumbbell Bench Press" in vm.names() }
        val before = vm.names()
        fun weights() = vm.activeExerciseStates.value.filter { it.exercise.equipment.contains("DUMBBELL") }
            .flatMap { state -> state.sets.map { it.recommendedWeight } }.toSet()
        assertTrue("there is something to change: ${weights()}", weights().any { it!! > 7.5 })
        vm.setDumbbellWeights(OwnedWeights.parse("5,7.5"))
        waitUntil("the targets use them") { weights().all { it == 5.0 || it == 7.5 } }
        assertEquals(before, vm.names())

        vm.saveEquipmentPreset("Home")
        waitUntil("the preset is saved") { runBlocking { repository.getAllEquipmentPresets().first() }.size == 1 }
        vm.setDumbbellWeights(OwnedWeights.Any)
        waitUntil("any weight goes") { vm.userProfile.value?.dumbbellWeights == "" }
        vm.applyEquipmentPreset(runBlocking { repository.getAllEquipmentPresets().first() }.single())
        waitUntil("the preset brings them back") { vm.userProfile.value?.dumbbellWeights == "5,7.5" }
    }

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
    fun noRestOnceEverySetIsDone() {
        seedWith(profile)
        val vm = startViewModel()
        val stepUps = vm.addAndGet("Step-ups")
        vm.startWorkout()
        val others = vm.activeExerciseStates.value.map { it.exercise.id } - stepUps.exercise.id
        others.forEach { vm.removeExerciseFromWorkout(it) }
        waitUntil("only step-ups are left") { vm.names() == listOf("Step-ups") }

        val (first, second, third) = stepUps.sets.map { it.id }
        vm.toggleSetCompletion(first, true)
        waitUntil("rest starts") { vm.cooldownExerciseName.value != null }
        vm.skipCooldown()
        vm.toggleSetCompletion(third, true)
        waitUntil("there is a rest while a set is left") { vm.cooldownExerciseName.value != null }

        // Done while that rest still runs.
        vm.toggleSetCompletion(second, true)
        waitUntil("every set is logged") { vm.saved("Step-ups").all { it.isCompleted } }
        waitUntil("the rest stops") { vm.cooldownExerciseName.value == null }
        assertEquals(0, vm.cooldownRemaining.value)

        // An added set brings rests back, and removing it ends the workout's last one.
        vm.addSetToExercise(stepUps.exercise.id)
        waitUntil("a set is added") { vm.saved("Step-ups").size == 4 }
        vm.toggleSetCompletion(first, false)
        vm.toggleSetCompletion(first, true)
        waitUntil("rest starts again") { vm.cooldownExerciseName.value != null }
        vm.removeSetFromExercise(vm.saved("Step-ups").last().id, stepUps.exercise.id)
        waitUntil("the rest stops again") { vm.cooldownExerciseName.value == null }
    }

    @Test
    fun loggingAllSetsRestsOnceAndNotAfterTheLastExercise() {
        seedWith(profile)
        val vm = startViewModel()
        vm.addAndGet("Step-ups")
        vm.startWorkout()
        val rests = mutableListOf<String>()
        val watching = CoroutineScope(Dispatchers.Main.immediate).launch { vm.cooldownExerciseName.collect { it?.let(rests::add) } }
        fun logAll(name: String) {
            vm.saved(name).forEach { vm.toggleSetCompletion(it.id, true) }
            waitUntil("$name is logged") { vm.saved(name).all { it.isCompleted } }
        }
        val names = vm.names()
        names.dropLast(1).forEach { name ->
            logAll(name)
            waitUntil("rest after $name") { vm.cooldownExerciseName.value == name }
            vm.skipCooldown()
        }
        logAll(names.last())
        // Saved after the last set, so that one is fully handled by now.
        vm.addSetToExercise(vm.activeExerciseStates.value.first().exercise.id)
        waitUntil("the set is added") { vm.activeExerciseStates.value.any { state -> state.sets.any { !it.isCompleted } } }
        watching.cancel()
        assertEquals(names.dropLast(1), rests)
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

    @Test
    fun aTimerPausedWhileTheAppWasAwayCanBeResumed() {
        seedWith(profile)
        val vm = startViewModel()
        val walk = vm.addAndGet("Walking").sets.single()
        vm.startWorkout()
        vm.startCountdown(walk.id, "Walking", 600)
        vm.toggleCountdownPause()
        vm.onAppBackgrounded()
        vm.onAppForegrounded()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5))
        assertEquals(600, vm.countdownRemaining.value)

        vm.toggleCountdownPause()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5))
        assertTrue(vm.countdownRemaining.value < 600)
    }

    @Test
    fun untickingOrRemovingASetTakesBackItsScoreAndRecord() {
        seedWith(profile)
        logPastWorkout(exercise("Step-ups"), weight = 0.0, reps = 5, daysAgo = 2)
        val vm = startViewModel()
        val set = vm.addAndGet("Step-ups").sets.first()
        vm.startWorkout()
        val before = score()

        fun tick() {
            vm.toggleSetCompletion(set.id, true, null, 12)
            waitUntil("the set counts") { score() > before && vm.recordBrokenCelebration.value != null }
        }
        fun assertUndone() {
            waitUntil("the set no longer counts") { score() <= before + 1e-9 && vm.recordBrokenCelebration.value == null }
            waitUntil("the calories are gone") { vm.activeWorkout.value!!.totalCalories == 0.0 }
            assertEquals(before, score(), 1e-9)
        }
        tick()
        val once = score()
        vm.toggleSetCompletion(set.id, false)
        assertUndone()
        tick()
        assertEquals(once, score(), 1e-9)
        vm.removeSetFromExercise(set.id, exercise("Step-ups").id)
        assertUndone()
        assertEquals(listOf(1, 2), vm.saved("Step-ups").map { it.setNumber })

        vm.toggleSetCompletion(vm.saved("Step-ups").first().id, true, null, 12)
        waitUntil("another set counts") { score() > before && vm.recordBrokenCelebration.value != null }
        vm.removeExerciseFromWorkout(exercise("Step-ups").id)
        assertUndone()
    }

    @Test
    fun editingPersonalDetailsMidWorkoutIsNotAWorkoutGain() {
        seedWith(profile)
        val vm = startViewModel()
        val sets = vm.addAndGet("Step-ups").sets
        vm.startWorkout()
        vm.toggleSetCompletion(sets.first().id, true)
        waitUntil("the set counts") { score() > 300.0 }
        val earned = score() - 300.0

        vm.updateUserProfile("Sam", 60, 175.0, 110.0, "Female")
        waitUntil("the scores change") { vm.activeWorkout.value!!.startingStrengthScore != 150.0 }
        assertEquals(60, saved().age)
        val open = vm.activeWorkout.value!!
        assertEquals(earned, score() - open.startingStrengthScore - open.startingStaminaScore, 1e-6)
    }

    @Test
    fun replacingAnExerciseKeepsItsPlaceAndUsesTheRightNumberOfSets() {
        seedWith(profile)
        val vm = startViewModel()
        val first = vm.activeExerciseStates.value.first().exercise
        val rest = vm.names().drop(1)
        vm.replaceExerciseInWorkout(first.id, exercise("Walking").id)
        waitUntil("walking is in") { "Walking" in vm.names() }
        assertEquals(listOf("Walking") + rest, vm.names())
        assertEquals(1, vm.saved("Walking").size)

        vm.replaceExerciseInWorkout(exercise("Walking").id, first.id)
        waitUntil("the lift is back") { first.name in vm.names() }
        assertEquals(3, vm.saved(first.name).size)
    }

    @Test
    fun addingAnExerciseTwiceQuicklyAddsItOnce() {
        seedWith(profile)
        val vm = startViewModel()
        val id = exercise("Walking").id
        vm.addExerciseToWorkout(id)
        vm.addExerciseToWorkout(id)
        vm.addSetToExercise(id)
        waitUntil("the extra set is in") { "Walking" in vm.names() && vm.saved("Walking").size >= 2 }
        assertEquals(2, vm.saved("Walking").size)
    }

    @Test
    fun theLogOfAChosenDayFollowsWhatIsFinished() {
        seedWith(profile)
        val vm = startViewModel()
        vm.selectedDate.value = System.currentTimeMillis()
        val set = vm.addAndGet("Walking").sets.single()
        vm.startWorkout()
        vm.toggleSetCompletion(set.id, true)
        waitUntil("it is logged") { vm.saved("Walking").single().isCompleted }
        vm.completeWorkout()
        waitUntil("the workout is listed") { vm.workoutsForSelectedDate.value.size == 1 }

        vm.loadWorkoutDetail(vm.workoutsForSelectedDate.value.single().id)
        waitUntil("its details load") { vm.selectedWorkoutDetail.value != null }
        assertEquals(listOf("Quads", "Calves"), vm.selectedWorkoutDetail.value!!.muscles)
        vm.deleteCompletedWorkout(vm.workoutsForSelectedDate.value.single().id)
        waitUntil("it is gone again") { vm.workoutsForSelectedDate.value.isEmpty() }
    }

    private fun saved() = runBlocking { repository.getUserProfile() }!!
    private fun score() = saved().let { it.strengthScore + it.staminaScore }

    private fun logPastWorkout(exercise: ExerciseEntity, weight: Double, reps: Int, daysAgo: Int) = runBlocking {
        val workout: WorkoutEntity = repository.createActiveWorkoutDraft(exercise.category, 150.0, 150.0)
        repository.insertWorkoutSets(
            listOf(WorkoutSetEntity(workoutId = workout.id, exerciseId = exercise.id, setNumber = 1, weight = weight, reps = reps, isCompleted = true))
        )
        repository.updateWorkout(workout.copy(isCompleted = true, isStarted = true, date = System.currentTimeMillis() - daysAgo * day))
    }
}
