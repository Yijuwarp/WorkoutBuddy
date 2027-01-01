package com.example.workoutbuddy.viewmodel

import android.app.Application
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.workoutbuddy.data.Equipment
import com.example.workoutbuddy.data.Frequency
import com.example.workoutbuddy.data.WorkoutRepository
import com.example.workoutbuddy.data.database.ExerciseEntity
import com.example.workoutbuddy.data.database.PlanEntity
import com.example.workoutbuddy.data.database.UserProfileEntity
import com.example.workoutbuddy.data.database.WorkoutDatabase
import com.example.workoutbuddy.data.database.WorkoutSetEntity
import com.example.workoutbuddy.plan.PlanGoal
import com.example.workoutbuddy.plan.PlanKind
import com.example.workoutbuddy.plan.PlanSetup
import com.example.workoutbuddy.plan.planKind
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** A workout plan from start to finish, through the real ViewModel and database. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class PlanFlowTest {

    private val day = 86_400_000L
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var db: WorkoutDatabase
    private lateinit var repository: WorkoutRepository
    private lateinit var vm: WorkoutViewModel

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(app, WorkoutDatabase::class.java).build()
        repository = WorkoutRepository(db.workoutDao())
        val now = System.currentTimeMillis()
        runBlocking {
            repository.seedDatabaseIfEmpty()
            repository.saveUserProfile(
                UserProfileEntity(
                    nickname = "Sam", age = 25, height = 175.0, weight = 70.0, gender = "Male", strengthScore = 100.0, staminaScore = 90.0,
                    equipmentOwned = Equipment.allIdsCsv, difficultyCeiling = "HARD", hasSeenWorkoutTour = true, workoutLengthMinutes = 45,
                    lastStrengthActivityAt = now, lastStaminaActivityAt = now, lastStrengthDecayAt = now, lastStaminaDecayAt = now
                )
            )
        }
        vm = WorkoutViewModel(app, repository)
        waitUntil("a workout is planned") { vm.activeExerciseStates.value.isNotEmpty() }
    }

    @After
    fun tearDown() = db.close()

    private fun waitUntil(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10_000
        while (!condition()) {
            assertTrue("Timed out waiting until $what", System.currentTimeMillis() < deadline)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
    }

    private fun exercise(name: String): ExerciseEntity = runBlocking { repository.getAllExercises().first().first { it.name == name } }
    private fun names() = vm.activeExerciseStates.value.map { it.exercise.name }
    private fun choices() = runBlocking { vm.plans.choices() }
    private fun kinds() = choices()!!.choices.map { it.workout.planKind }
    private fun draft() = runBlocking { repository.getActiveWorkoutDraft() }

    private fun waitUntilOpen(planWorkoutId: Long?) = waitUntil("planned workout $planWorkoutId is open") {
        vm.activeWorkout.value?.let { open ->
            open.planWorkoutId == planWorkoutId && open.id == draft()?.id &&
                vm.activeExerciseStates.value.firstOrNull()?.sets?.first()?.workoutId == open.id
        } ?: false
    }

    private fun startPlan(setup: PlanSetup = PlanSetup(PlanGoal.STRENGTH, 3)): PlanEntity {
        vm.startPlan(setup)
        waitUntil("the plan is active") { runBlocking { vm.plans.activePlan() }?.goal == setup.goal.name }
        waitUntilOpen(choices()!!.choices.first().workout.id)
        return runBlocking { vm.plans.activePlan() }!!
    }

    private fun open(index: Int): Long {
        val id = choices()!!.choices[index].workout.id
        vm.openPlannedWorkout(id)
        waitUntilOpen(id)
        return id
    }

    private fun finishWorkout(setsToLog: Int = 1): Long {
        val id = vm.activeWorkout.value!!.id
        vm.startWorkout()
        waitUntil("it has started") { draft()?.isStarted == true }
        vm.activeExerciseStates.value.first().sets.take(setsToLog).forEach { vm.toggleSetCompletion(it.id, true) }
        waitUntil("the sets are logged") { runBlocking { repository.getSetsForWorkout(id) }.count { it.isCompleted } == setsToLog }
        vm.completeWorkout()
        waitUntil("the next workout is ready") { vm.activeWorkout.value?.let { it.id != id } ?: false && vm.activeExerciseStates.value.isNotEmpty() }
        return id
    }

    @Test
    fun finishingAPlannedWorkoutUsesItUpAndKeepsTheOnesPassed() {
        val plan = startPlan()
        assertEquals(24, plan.totalWorkouts)
        assertEquals(listOf(PlanKind.FULL_LEGS, PlanKind.FULL_PUSH, PlanKind.FULL_PULL), kinds())
        assertEquals("FULL_BODY", vm.activeWorkout.value!!.category)
        assertEquals("Barbell Back Squat", names().first())
        assertTrue(choices()!!.readyAt <= System.currentTimeMillis())

        open(1)
        assertEquals("Barbell Bench Press", names().first())
        finishWorkout()
        assertEquals(listOf(PlanKind.FULL_LEGS, PlanKind.FULL_PULL, PlanKind.FULL_PUSH), kinds())
        assertEquals(1, choices()!!.done)
        val wait = choices()!!.readyAt - System.currentTimeMillis()
        assertTrue("wait was ${wait / 3_600_000.0} h", wait in 43 * 3_600_000L..44 * 3_600_000L)
    }

    @Test
    fun comingBackToAWorkoutShowsTheSameExercisesUntilShuffled() {
        startPlan()
        val first = names()
        open(2)
        open(0)
        assertEquals(first, names())

        val mainLifts = first.take(3)
        repeat(10) { vm.shuffleActiveWorkout() } // quick taps mustn't mix their results
        waitUntil("shuffling changes the extras") { names().toSet() != first.toSet() }
        repeat(50) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(10) }
        assertEquals(mainLifts, names().take(3))
        assertEquals(first.size, names().size)
        assertTrue(vm.activeExerciseStates.value.all { it.sets.size == 3 })
    }

    @Test
    fun quickTapsLeaveOneDraft() {
        startPlan()
        val ids = choices()!!.choices.map { it.workout.id }
        ids.forEach { vm.openPlannedWorkout(it) }
        ids.forEach { vm.openPlannedWorkout(it) }
        waitUntilOpen(ids.last())
        val drafts = db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM workouts WHERE isCompleted = 0").use { it.moveToFirst(); it.getInt(0) }
        assertEquals(1, drafts)
    }

    @Test
    fun aWorkoutInProgressBlocksSwitchingAndNewPlans() {
        startPlan()
        val open = vm.activeWorkout.value!!.id
        vm.startWorkout()
        waitUntil("it has started") { draft()?.isStarted == true }
        vm.openPlannedWorkout(choices()!!.choices[1].workout.id)
        assertNull(runBlocking { vm.plans.start(PlanSetup(PlanGoal.LOSE_FAT, 4)) })
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(open, draft()!!.id)
        assertEquals(PlanGoal.STRENGTH.name, runBlocking { vm.plans.activePlan() }!!.goal)
    }

    @Test
    fun extrasCountInResultsWithoutUsingUpAWorkout() {
        val plan = startPlan()
        vm.loadOrGenerateActiveWorkout("PULL")
        waitUntil("the extra is open") { vm.activeWorkout.value?.category == "PULL" && vm.activeExerciseStates.value.isNotEmpty() }
        waitUntilOpen(null)
        val row = exercise("Barbell Row")
        vm.addExerciseToWorkout(row.id)
        waitUntil("rows are in") { "Barbell Row" in names() }
        vm.startWorkout()
        val set = vm.activeExerciseStates.value.first { it.exercise.id == row.id }.sets.first()
        vm.toggleSetCompletion(set.id, true, 70.0, 8)
        waitUntil("it is logged") { vm.activeExerciseStates.value.any { state -> state.sets.any { it.isCompleted } } }
        vm.completeWorkout()
        waitUntilOpen(choices()!!.choices.first().workout.id)

        assertEquals(0, choices()!!.done)
        assertEquals(24, choices()!!.total)
        val results = runBlocking { vm.plans.results(plan.id) }!!
        assertEquals(0, results.workoutsDone)
        assertEquals(1, results.extras)
        assertEquals(70.0, results.lifts.first { it.exercise.id == row.id }.now!!.weight!!, 0.001)
        // Extras tire muscles but don't restart the spacing between planned workouts.
        val now = System.currentTimeMillis()
        assertTrue(choices()!!.choices.first { it.workout.planKind == PlanKind.FULL_LEGS }.readyAt <= now)
    }

    @Test
    fun theLastWorkoutEndsThePlanAndDeletingItReopensIt() {
        val plan = startPlan()
        // Everything but the last is done already.
        runBlocking {
            repository.getPlanWorkouts(plan.id).drop(1).forEach { repository.updatePlanWorkout(it.copy(completedWorkoutId = 9_000L + it.id)) }
        }
        assertEquals(1, choices()!!.choices.size)
        val last = finishWorkout()
        val finished = runBlocking { repository.getPlan(plan.id) }!!
        assertEquals(PlanEntity.FINISHED, finished.status)
        assertNotNull(finished.endStaminaScore)
        assertNull(choices())
        assertNull("without a plan, workouts take turns again", vm.activeWorkout.value!!.planWorkoutId)
        val results = runBlocking { vm.plans.results(plan.id) }!!
        assertEquals(1, results.workoutsDone)
        assertTrue(results.staminaScore > plan.startStaminaScore)

        vm.deleteCompletedWorkout(last)
        waitUntil("the plan is active again") { runBlocking { vm.plans.activePlan() }?.id == plan.id }
        assertEquals(1, choices()!!.choices.size)
    }

    @Test
    fun aNewPlanKeepsMainLiftsAndStartsFromTheLatestWeights() {
        val squat = exercise("Barbell Back Squat")
        runBlocking {
            val past = repository.createActiveWorkoutDraft("LOWER_BODY", 100.0, 90.0)
            repository.insertWorkoutSets(
                List(3) { WorkoutSetEntity(workoutId = past.id, exerciseId = squat.id, setNumber = it + 1, weight = 80.0, reps = 8, isCompleted = true) }
            )
            repository.updateWorkout(past.copy(isCompleted = true, date = System.currentTimeMillis() - 3 * day))
        }
        val first = startPlan()
        assertEquals(80.0, vm.activeExerciseStates.value.first().sets.first().recommendedWeight!!, 0.001)
        assertEquals(8, vm.activeExerciseStates.value.first().sets.first().recommendedReps)
        assertEquals(80.0, runBlocking { vm.plans.results(first.id) }!!.lifts.first { it.exercise.id == squat.id }.start!!.weight!!, 0.001)

        val lifts = runBlocking { repository.getPlanMainLifts(first.id) }.associate { it.lift to it.exerciseId }
        val second = startPlan(PlanSetup(PlanGoal.LOSE_FAT, 4, weeks = 6))
        assertEquals(PlanEntity.REPLACED, runBlocking { repository.getPlan(first.id) }!!.status)
        assertEquals(24, second.totalWorkouts)
        assertEquals(lifts, runBlocking { repository.getPlanMainLifts(second.id) }.associate { it.lift to it.exerciseId })
    }

    @Test
    fun rulingOutAMainLiftReplacesItForThePlan() {
        val plan = startPlan()
        vm.setExerciseFrequency(exercise("Barbell Back Squat").id, Frequency.NEVER)
        waitUntil("today's workout changes") { "Leg Press" in names() && "Barbell Back Squat" !in names() }
        assertTrue(runBlocking { repository.getPlanMainLifts(plan.id) }.any { it.lift == "SQUAT" && it.exerciseId == exercise("Leg Press").id })
    }

    @Test
    fun losingFatEndsWithTenMinutesOfCardio() {
        startPlan(PlanSetup(PlanGoal.LOSE_FAT, 3))
        val cardio = vm.activeExerciseStates.value.single { it.exercise.type == "CARDIO" }
        assertTrue(cardio.sets.single().recommendedTime!! <= 600)
        assertEquals(cardio, vm.activeExerciseStates.value.last())
    }

    @Test
    fun undoingASetAndDeletingAWorkoutUndoTheirFatigue() {
        startPlan()
        val watching = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch { vm.muscleGroupRecovery.collect {} }
        fun quads() = vm.muscleGroupRecovery.value["Quads"]?.fatiguePct ?: 0.0
        vm.startWorkout()
        val set = vm.activeExerciseStates.value.first().sets.first()
        vm.toggleSetCompletion(set.id, true)
        waitUntil("quads are tired") { quads() > 0.0 }
        val once = quads()
        vm.toggleSetCompletion(set.id, false)
        waitUntil("undone") { quads() == 0.0 }
        vm.toggleSetCompletion(set.id, true)
        waitUntil("logged again") { quads() > 0.0 }
        assertEquals(once, quads(), 0.001)

        val id = vm.activeWorkout.value!!.id
        vm.completeWorkout()
        waitUntil("finished") { vm.activeWorkout.value?.let { it.id != id } ?: false }
        assertNotEquals(0.0, quads(), 0.001)
        vm.deleteCompletedWorkout(id)
        waitUntil("rested") { quads() == 0.0 }
        waitUntil("it is back in its place") { kinds() == listOf(PlanKind.FULL_LEGS, PlanKind.FULL_PUSH, PlanKind.FULL_PULL) }
        watching.cancel()
    }
}
