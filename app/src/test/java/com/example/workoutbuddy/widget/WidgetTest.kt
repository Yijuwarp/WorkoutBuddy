package com.example.workoutbuddy.widget

import kotlinx.coroutines.flow.first
import android.app.AlarmManager
import android.content.Context
import android.os.Looper
import android.view.View
import android.widget.Chronometer
import android.widget.FrameLayout
import android.widget.TextView
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.workoutbuddy.R
import com.example.workoutbuddy.WorkoutApplication
import com.example.workoutbuddy.data.WorkoutRepository
import com.example.workoutbuddy.data.database.PlanEntity
import com.example.workoutbuddy.data.database.PlanWorkoutEntity
import com.example.workoutbuddy.data.database.UserProfileEntity
import com.example.workoutbuddy.data.database.WorkoutDatabase
import com.example.workoutbuddy.data.database.WorkoutEntity
import com.example.workoutbuddy.plan.DoneToday
import com.example.workoutbuddy.plan.PlanChoice
import com.example.workoutbuddy.plan.PlanChoices
import com.example.workoutbuddy.plan.PlanKind
import com.example.workoutbuddy.plan.PlanState
import com.example.workoutbuddy.theme.WorkoutType
import com.example.workoutbuddy.viewmodel.WorkoutViewModel
import com.example.workoutbuddy.viewmodel.stop
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class WidgetTest {

    private val now = 1_000_000_000L
    private val minute = 60_000L
    private val app = ApplicationProvider.getApplicationContext<WorkoutApplication>()
    private val db = Room.inMemoryDatabaseBuilder(app, WorkoutDatabase::class.java).build()
    private val repository = WorkoutRepository(db.workoutDao())
    private var viewModel: WorkoutViewModel? = null

    @After
    fun tearDown() {
        viewModel?.stop()
        db.close()
    }

    // --- What they say ---

    private val plan = PlanEntity(
        id = 1, goal = "STRENGTH", daysPerWeek = 3, split = "RECOMMENDED", totalWorkouts = 24, status = PlanEntity.ACTIVE,
        startedAt = 0, startStrengthScore = 100.0, startStaminaScore = 100.0
    )

    private fun state(wait: Long, today: DoneToday? = null) = PlanState(
        now, plan,
        PlanChoices(0, 24, listOf(PlanKind.PULL, PlanKind.PUSH, PlanKind.FULL_LEGS).mapIndexed { i, kind ->
            PlanChoice(PlanWorkoutEntity(id = i + 1L, planId = 1, position = i, kind = kind.name), now + wait + i * minute, emptyMap())
        }, emptyList(), null),
        today, null
    )

    private fun face(state: PlanState) = workoutFace(now, state, null, null, canControl = false)

    @Test
    fun countsDownToTheNextWorkout() {
        val hours = face(state(wait = 17 * 60 * minute + minute))
        assertEquals("Next workout in" to "18h", hours.label to hours.big)
        assertEquals("Pull, push or full body", hours.detail)
        assertNull(hours.countdownTo)
        assertEquals("the last hour goes by itself", now + 30 * minute, face(state(wait = 30 * minute)).countdownTo)

        val ready = face(state(wait = 0))
        assertEquals(listOf("Ready to train", "Pull", "Back, Biceps"), listOf(ready.label, ready.big, ready.detail))
        assertEquals(WorkoutType.PULL, ready.type)

        val done = face(state(30 * 60 * minute, DoneToday(WorkoutEntity(date = now, category = "PUSH", isCompleted = true), PlanKind.PUSH)))
        assertEquals(listOf("Done today", "Push", "Next in 1d 6h"), listOf(done.label, done.big, done.detail))
        assertEquals("Start", face(PlanState(now, null, null, null, null)).big)
    }

    private val workout = OpenWorkout(WorkoutType.PUSH, NextSet("Dumbbell Bench Press", 2, 3, "22.5 kg × 7 reps"))
    private fun during(timer: WidgetTimer?, workout: OpenWorkout = this.workout, canControl: Boolean = true) =
        workoutFace(now, state(0), workout, timer, canControl)

    @Test
    fun showsTheTimersOfAWorkout() {
        val rest = WidgetTimer(WidgetTimer.Kind.REST, 5, endsAt = now + minute)
        during(rest).let {
            assertEquals(now + minute, it.countdownTo)
            assertEquals("Dumbbell Bench Press, set 2", it.detail)
            assertEquals(listOf(WidgetButton.MORE_REST, WidgetButton.SKIP_REST), it.buttons)
        }
        assertEquals("Rest over" to "Set 2", during(rest.copy(endsAt = now)).let { it.label to it.big })
        assertEquals("Next up" to "Set 2", during(null).let { it.label to it.big })

        val hold = rest.copy(kind = WidgetTimer.Kind.EXERCISE)
        assertEquals(listOf(WidgetButton.PAUSE, WidgetButton.DONE), during(hold).buttons)
        assertTrue("nothing can log the set", during(hold, canControl = false).buttons.isEmpty())
        during(hold.copy(endsAt = now - 1, pausedSeconds = 45)).let {
            assertEquals("Paused" to "00:45", it.label to it.big)
            assertNull(it.countdownTo)
            assertEquals(WidgetButton.RESUME, it.buttons.first())
        }
        assertEquals("Time's up", during(hold.copy(endsAt = now)).label)
        assertEquals("Finish", during(rest, workout.copy(next = null)).big)
    }

    @Test
    fun stepsSayWhenTheyAreOld() {
        val steps = WidgetSteps(20_000, 4210, 6000, readAt = now)
        assertNull(stepsFace(now + 15 * minute, steps).readAt)
        assertEquals(now, stepsFace(now + 60 * minute, steps).readAt)
        assertEquals(steps, WidgetSteps.decode(steps.encode()))
        assertNull(WidgetSteps.decode("nonsense"))
        listOf(WidgetTimer(WidgetTimer.Kind.REST, 5, 99), WidgetTimer(WidgetTimer.Kind.EXERCISE, 5, 99, 30)).forEach {
            assertEquals(it, WidgetTimer.decode(it.encode()))
        }
    }

    // --- Drawing ---

    private fun draw(face: WorkoutFace): View = workoutViews(app, face, null).apply(app, FrameLayout(app))

    @Test
    fun drawsEveryFace() {
        val rest = draw(during(WidgetTimer(WidgetTimer.Kind.REST, 5, endsAt = now + minute)))
        assertEquals(View.VISIBLE, rest.findViewById<Chronometer>(R.id.widget_countdown).visibility)
        assertEquals(View.GONE, rest.findViewById<View>(R.id.widget_big).visibility)
        assertEquals("+15s", rest.findViewById<TextView>(R.id.widget_quiet_text).text.toString())
        val waiting = draw(face(state(wait = 20 * 60 * minute)))
        assertEquals("20h", waiting.findViewById<TextView>(R.id.widget_big).text.toString())
        assertEquals(View.GONE, waiting.findViewById<View>(R.id.widget_buttons).visibility)

        fun steps(face: StepsFace) = stepsViews(app, face).apply(app, FrameLayout(app))
        assertEquals("4,210", steps(StepsFace(4210, 6000)).findViewById<TextView>(R.id.widget_total).text.toString())
        assertEquals(View.GONE, steps(StepsFace(message = "Steps are off")).findViewById<View>(R.id.widget_ring).visibility)
    }

    // --- Buttons ---

    private fun waitUntil(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10_000
        while (!condition()) {
            assertTrue("Timed out waiting until $what", System.currentTimeMillis() < deadline)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
    }

    private fun press(vm: WorkoutViewModel, button: WidgetButton) {
        val job = vm.onWidgetButton(button)
        waitUntil("$button is handled") { job.isCompleted }
    }

    private fun leave(vm: WorkoutViewModel) {
        vm.settings.widgetTimer = null
        vm.onAppBackgrounded()
    }

    private fun savedTimer(vm: WorkoutViewModel, test: (WidgetTimer?) -> Boolean): WidgetTimer? {
        waitUntil("the timer is saved") { test(vm.settings.widgetTimer) }
        return vm.settings.widgetTimer
    }

    private val alarms get() = shadowOf(app.getSystemService(Context.ALARM_SERVICE) as AlarmManager).scheduledAlarms

    private fun startWorkout(category: String): WorkoutViewModel {
        runBlocking {
            repository.seedDatabaseIfEmpty()
            repository.saveUserProfile(UserProfileEntity(
                nickname = "Sam", age = 25, height = 175.0, weight = 70.0, gender = "Male", strengthScore = 100.0, staminaScore = 100.0,
                equipmentOwned = "", hasSeenWorkoutTour = true, difficultyCeiling = "HARD"
            ))
        }
        return WorkoutViewModel(app, repository).also { vm ->
            viewModel = vm
            vm.openExtraWorkout(category)
            waitUntil("a workout is planned") { vm.activeExerciseStates.value.isNotEmpty() }
            vm.startWorkout()
        }
    }

    @Test
    fun restButtonsWorkWhileTheAppIsAway() {
        val vm = startWorkout("PUSH")
        val exercise = vm.activeExerciseStates.value.first { it.sets.size > 1 && it.exercise.type == "LIFT" }
        vm.toggleSetCompletion(exercise.sets.first().id, true)
        waitUntil("the rest starts") { vm.cooldownRemaining.value > 0 }
        leave(vm)
        val rest = savedTimer(vm) { it != null }!!
        assertEquals(WidgetTimer.Kind.REST to exercise.exercise.id, rest.kind to rest.exerciseId)
        assertEquals(1, alarms.size)

        press(vm, WidgetButton.MORE_REST)
        val longer = savedTimer(vm) { it != null && it.endsAt > rest.endsAt }!!
        assertTrue("${longer.endsAt - rest.endsAt}", longer.endsAt - rest.endsAt in 13_000..17_000)
        assertEquals(longer.endsAt.toDouble(), alarms.single().triggerAtMs.toDouble(), 1000.0)

        press(vm, WidgetButton.SKIP_REST)
        savedTimer(vm) { it == null }
        assertTrue("its notification doesn't come", alarms.isEmpty())
    }

    @Test
    fun aTimedExerciseCanBePausedAndLogged() {
        val vm = startWorkout("FULL_BODY")
        val hold = runBlocking { repository.getAllExercises().first().first { it.name == "Plank" }.id }
        vm.addExerciseToWorkout(hold)
        waitUntil("the plank is there") { vm.activeExerciseStates.value.any { it.exercise.id == hold } }
        val set = vm.activeExerciseStates.value.first { it.exercise.id == hold }.sets.first()
        vm.startCountdown(set.id, "Plank", 60)
        vm.countdownRemaining.value = 40
        leave(vm)
        assertNull(savedTimer(vm) { it != null }!!.pausedSeconds)

        press(vm, WidgetButton.PAUSE)
        savedTimer(vm) { it?.pausedSeconds != null }
        press(vm, WidgetButton.PAUSE)
        assertTrue("a second press of a stale button changes nothing", vm.isCountdownPaused.value)
        assertTrue(alarms.isEmpty())

        press(vm, WidgetButton.DONE)
        val logged = runBlocking { repository.getSetsForWorkout(vm.activeWorkout.value!!.id) }.first { it.id == set.id }
        assertTrue(logged.isCompleted)
        assertTrue("${logged.time}", logged.time!! in 20..22)
        assertEquals("the rest after it", WidgetTimer.Kind.REST, savedTimer(vm) { it?.kind == WidgetTimer.Kind.REST }!!.kind)
    }

    @Test
    fun restCanBeSkippedAfterAndroidClosedTheApp() = runBlocking {
        app.settings.widgetTimer = WidgetTimer(WidgetTimer.Kind.REST, 1, System.currentTimeMillis() + minute)
        WidgetReceiver.pressWithoutApp(app, WidgetButton.DONE)
        assertNotNull(app.settings.widgetTimer)
        WidgetReceiver.pressWithoutApp(app, WidgetButton.SKIP_REST)
        assertNull(app.settings.widgetTimer)
    }
}
