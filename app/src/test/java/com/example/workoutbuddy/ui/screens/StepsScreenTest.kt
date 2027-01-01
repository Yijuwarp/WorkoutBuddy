package com.example.workoutbuddy.ui.screens

import android.Manifest
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.workoutbuddy.MainNavigation
import com.example.workoutbuddy.WorkoutApplication
import com.example.workoutbuddy.data.StepsChoice
import com.example.workoutbuddy.data.WorkoutRepository
import com.example.workoutbuddy.data.database.UserProfileEntity
import com.example.workoutbuddy.data.database.WorkoutDatabase
import com.example.workoutbuddy.data.database.WorkoutSetEntity
import com.example.workoutbuddy.plan.PlanGoal
import com.example.workoutbuddy.steps.FakeLiveSteps
import com.example.workoutbuddy.steps.FakeSource
import com.example.workoutbuddy.steps.HealthConnectStatus
import com.example.workoutbuddy.steps.StepCalendar
import com.example.workoutbuddy.steps.StepDevice
import com.example.workoutbuddy.steps.StepSources
import com.example.workoutbuddy.steps.StepsStatus
import com.example.workoutbuddy.steps.fakeSources
import com.example.workoutbuddy.steps.stepSources
import com.example.workoutbuddy.ui.util.LocalSoundPlayer
import com.example.workoutbuddy.viewmodel.WorkoutViewModel
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class StepsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<WorkoutApplication>()
    private val db = Room.inMemoryDatabaseBuilder(app, WorkoutDatabase::class.java).build()
    private val repository = WorkoutRepository(db.workoutDao())
    private val today = StepCalendar.dayOf(System.currentTimeMillis())
    private var viewModel: WorkoutViewModel? = null
    private val source = FakeSource(counts = mutableMapOf(today to 4200, today - 1 to 7000))

    @Before
    fun setUp() = runBlocking {
        app.settings.stepsChoice = StepsChoice.NOT_ASKED
        repository.seedDatabaseIfEmpty()
        repository.saveUserProfile(
            UserProfileEntity(
                nickname = "Sam", age = 25, height = 175.0, weight = 70.0, gender = "Male",
                strengthScore = 100.0, staminaScore = 100.0, hasSeenWorkoutTour = true
            )
        )
    }

    // The app may still be saving something when a test is done.
    @After
    fun tearDown() {
        viewModel?.viewModelScope?.cancel()
        db.close()
    }

    private fun isShown(text: String) = composeRule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    private fun waitUntil(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10_000
        while (!condition()) {
            assertTrue("Timed out waiting until $what", System.currentTimeMillis() < deadline)
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.mainClock.advanceTimeByFrame()
            Thread.sleep(10)
        }
    }

    private fun waitForText(text: String) = waitUntil("\"$text\" shows") { isShown(text) }

    private fun tap(text: String) {
        waitForText(text)
        composeRule.onAllNodesWithText(text, substring = true).onFirst().performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun openTab(name: String) =
        composeRule.onNode(hasText(name) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)

    /** Answers Android's permission questions, and keeps what was asked. */
    private class FakeAnswers(private val answer: () -> Boolean) : ActivityResultRegistry(), ActivityResultRegistryOwner {
        val asked = mutableListOf<Any?>()
        override val activityResultRegistry get() = this
        override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
            asked += input
            Handler(Looper.getMainLooper()).post { dispatchResult(requestCode, answer()) }
        }
    }

    private fun start(
        sources: StepSources,
        live: FakeLiveSteps = FakeLiveSteps(isAvailable = false),
        answers: FakeAnswers = FakeAnswers { false }
    ): Pair<WorkoutViewModel, StateRestorationTester> {
        val viewModel = WorkoutViewModel(app, repository, sources, todaySteps = live).also { viewModel = it }
        val tester = StateRestorationTester(composeRule)
        tester.setContent {
            CompositionLocalProvider(LocalSoundPlayer provides viewModel.soundPlayer, LocalActivityResultRegistryOwner provides answers) {
                MainNavigation(viewModel)
            }
        }
        tap("Set up my plan")
        tap(PlanGoal.entries.first().title)
        tap("Next")
        waitForText("days a week")
        tap("Next")
        tap("Start this plan")
        waitForText("Workout 1 of")
        return viewModel to tester
    }

    @Test
    fun turnsOnFromTheCardAndCorrectsToday() {
        val (viewModel, tester) = start(fakeSources(source))
        waitForText("Count your steps too?")
        tap("Turn on")
        waitForText("4,200 steps")
        waitForText("1,800 to go")
        waitForText("70%")

        tap("4,200 steps")
        waitForText("Last 7 days")
        tester.emulateSavedInstanceStateRestore()
        waitForText("Last 7 days")
        composeRule.onNodeWithContentDescription("Today, 4,200 steps").performSemanticsAction(SemanticsActions.OnClick)
        waitForText("New total 4,200")
        repeat(4) { composeRule.onNodeWithContentDescription("500 more steps").performSemanticsAction(SemanticsActions.OnClick) }
        waitForText("New total 6,200")
        tap("Save")
        waitForText("Goal reached. Stamina +0.3")
        assertEquals(6200, viewModel.steps.state.value!!.today!!.total)
    }

    /** Health Connect alone runs minutes behind, so setup also asks for the sensor. No isn't final. */
    @Test
    fun turningOnAsksForTheSensorAndWorksWithoutIt() {
        app.settings.wasAskedForLiveSteps = false
        app.settings.setStepRefusals("PHONE", 0)
        val live = FakeLiveSteps(isAllowed = false)
        var allow = false
        val answers = FakeAnswers { allow.also { live.isAllowed = it } }
        val (viewModel, _) = start(fakeSources(source), live, answers)
        tap("Turn on")
        waitForText("4,200 steps")
        assertEquals(listOf<Any?>(Manifest.permission.ACTIVITY_RECOGNITION), answers.asked)
        assertTrue(app.settings.wasAskedForLiveSteps)
        assertTrue(!live.isListening)

        allow = true
        openTab("Profile")
        tap("Count steps")
        tap("Update steps as you walk")
        waitUntil("the sensor is allowed") { viewModel.steps.state.value?.isLiveMissing == false }
        assertEquals(2, answers.asked.size)
        openTab("Workout")
        waitUntil("the sensor is used") { live.isListening }
        live.walk(50)
        waitForText("4,250 steps")
    }

    @Test
    fun notNowRemovesTheCardForGood() {
        val (viewModel, _) = start(fakeSources(source))
        tap("Not now")
        waitUntil("the card is gone") { !isShown("Count your steps too?") }
        assertEquals(StepsChoice.OFF, app.settings.stepsChoice)
        assertEquals(StepsStatus.OFF, viewModel.steps.state.value!!.status)
    }

    @Test
    fun showsWhenCountingIsPaused() {
        app.settings.stepsChoice = StepsChoice.ON
        app.settings.stepsSince = today
        source.allowed = false
        start(fakeSources(source))
        waitForText("Step counting is paused")
        waitForText("Fix")
    }

    @Test
    fun aPhoneWithoutACounterSaysNothingAboutSteps() {
        val (viewModel, _) = start(StepSources({ StepDevice(HealthConnectStatus.UNAVAILABLE, false, false) }, emptyMap()))
        waitUntil("steps load") { viewModel.steps.state.value != null }
        assertEquals(StepsStatus.UNSUPPORTED, viewModel.steps.state.value!!.status)
        assertTrue(!isShown("Count your steps"))
    }

    /** A walk timer asks for live counting once, shows steps, and logs only after the check. */
    @Test
    fun timedWalkAsksOnceAndIsCheckedBeforeLogging() {
        app.settings.stepsChoice = StepsChoice.ON
        app.settings.stepsSince = today
        app.settings.wasAskedForLiveSteps = false
        runBlocking {
            val walking = repository.getAllExercises().first().first { it.name == "Walking" }
            val workout = repository.createActiveWorkoutDraft("CARDIO", 100.0, 100.0)
            repository.insertWorkoutSet(WorkoutSetEntity(workoutId = workout.id, exerciseId = walking.id, setNumber = 1, recommendedTime = 600, recommendedDistance = 0.8))
            repository.updateWorkout(workout.copy(isStarted = true))
        }
        val live = FakeLiveSteps(isAllowed = false)
        val viewModel = WorkoutViewModel(app, repository, fakeSources(source), live).also { viewModel = it }
        composeRule.setContent { CompositionLocalProvider(LocalSoundPlayer provides viewModel.soundPlayer) { MainNavigation(viewModel) } }
        tap("Walking")
        tap("Start timer")
        waitForText("Count steps while you move?")
        live.isAllowed = true
        tap("Not now")
        waitUntil("the timer runs") { live.isListening }
        Thread.sleep(5)
        live.walk(1000)
        waitForText("1,000")
        waitForText("estimated")
        viewModel.countdownRemaining.value -= 300
        tap("Done")
        waitForText("Check the numbers")
        composeRule.onNodeWithContentDescription("100 more steps").performSemanticsAction(SemanticsActions.OnClick)
        waitForText("1,100")
        tap("Log it")
        waitUntil("it is logged") { viewModel.activeExerciseStates.value.single().sets.single().let { it.isCompleted && it.steps == 1100 } }
        assertTrue(app.settings.wasAskedForLiveSteps)
    }

    /** The Health Connect library needs a newer Android than the app does. */
    @Test
    @Config(sdk = [24])
    fun android7NeverTouchesHealthConnect() = runBlocking {
        val sources = stepSources(app)
        assertEquals(HealthConnectStatus.UNAVAILABLE, sources.device.healthConnect)
        assertTrue(sources.allowed().isEmpty())
    }
}
