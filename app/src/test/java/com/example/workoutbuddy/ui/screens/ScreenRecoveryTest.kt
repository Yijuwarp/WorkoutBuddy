package com.example.workoutbuddy.ui.screens

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import android.os.Looper
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.workoutbuddy.WorkoutApplication
import com.example.workoutbuddy.data.WorkoutRepository
import com.example.workoutbuddy.data.database.UserProfileEntity
import com.example.workoutbuddy.data.database.WorkoutDatabase
import com.example.workoutbuddy.data.database.WorkoutSetEntity
import com.example.workoutbuddy.MainNavigation
import com.example.workoutbuddy.ui.components.ExercisePickerDialog
import com.example.workoutbuddy.ui.util.LocalSoundPlayer
import com.example.workoutbuddy.viewmodel.WorkoutViewModel
import com.example.workoutbuddy.viewmodel.stop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Screens that used to get stuck or lose what the user entered. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class ScreenRecoveryTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<WorkoutApplication>()
    private lateinit var db: WorkoutDatabase
    private lateinit var repository: WorkoutRepository
    private lateinit var viewModel: WorkoutViewModel

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(app, WorkoutDatabase::class.java).build()
        repository = WorkoutRepository(db.workoutDao())
        runBlocking {
            repository.seedDatabaseIfEmpty()
            repository.saveUserProfile(
                UserProfileEntity(
                    nickname = "Sam", age = 25, height = 175.0, weight = 70.0, gender = "Male",
                    strengthScore = 100.0, staminaScore = 100.0, hasSeenWorkoutTour = true
                )
            )
        }
        viewModel = WorkoutViewModel(app, repository)
    }

    @After
    fun tearDown() {
        viewModel.stop()
        db.close()
    }

    private fun startWorkout() {
        composeRule.setContent {
            CompositionLocalProvider(LocalSoundPlayer provides viewModel.soundPlayer) { MainNavigation(viewModel) }
        }
        viewModel.openExtraWorkout("PUSH")
        waitUntil { viewModel.activeExerciseStates.value.isNotEmpty() }
        viewModel.startWorkout()
    }

    @Test
    fun anEmptyWorkoutStillOffersToAddAnExercise() {
        startWorkout()
        viewModel.activeExerciseStates.value.forEach { viewModel.removeExerciseFromWorkout(it.exercise.id) }
        waitUntil { viewModel.activeExerciseStates.value.isEmpty() }
        waitUntil { shows("No exercises in this workout.") }
        assertTrue(shows("Add exercise"))
    }

    @Test
    fun resultsAndRecoveryOpenWithASwipeOrATap() {
        composeRule.setContent { BodyScreen(viewModel) }
        val results = "Log a few exercises and your results will show up here."
        waitUntil { shows(results) }
        composeRule.onRoot().performTouchInput { swipeLeft() }
        waitUntil { shows("Chest") && !shows(results) }
        composeRule.onNodeWithText("Recovery").assertIsSelected()
        composeRule.onRoot().performTouchInput { swipeRight() }
        waitUntil { shows(results) && !shows("Chest") }
        composeRule.onNodeWithText("Results").assertIsSelected()
        composeRule.onNodeWithText("Recovery").performClick()
        waitUntil { shows("Chest") && !shows(results) }
    }

    @Test
    fun removingTheLastSetLeavesTheExerciseScreen() {
        startWorkout()
        val state = viewModel.activeExerciseStates.value.first()
        waitUntil { shows(state.exercise.name) }
        composeRule.onAllNodesWithText(state.exercise.name).onFirst().performClick()
        waitUntil { backButtons() == 1 && viewModel.isExerciseScreenOpen.value }
        state.sets.forEach { viewModel.removeSetFromExercise(it.id, state.exercise.id) }
        waitUntil { backButtons() == 0 && !viewModel.isExerciseScreenOpen.value }

        // Adding it again must not jump back into it.
        viewModel.addExerciseToWorkout(state.exercise.id)
        waitUntil { viewModel.activeExerciseStates.value.any { it.exercise.id == state.exercise.id } }
        composeRule.waitForIdle()
        assertEquals(0, backButtons())
    }

    @Test
    fun deletingAWorkoutAsksFirst() {
        val exercise = runBlocking { repository.getAllExercises().first().first { it.name == "Step-ups" } }
        val id = runBlocking {
            val workout = repository.createActiveWorkoutDraft(exercise.category, 100.0, 100.0)
            repository.insertWorkoutSets(
                listOf(WorkoutSetEntity(workoutId = workout.id, exerciseId = exercise.id, setNumber = 1, reps = 8, isCompleted = true))
            )
            repository.updateWorkout(workout.copy(isCompleted = true, isStarted = true))
            workout.id
        }
        composeRule.setContent {
            CompositionLocalProvider(LocalSoundPlayer provides viewModel.soundPlayer) { LogScreen(viewModel) }
        }
        viewModel.loadWorkoutDetail(id)
        waitUntil { composeRule.onAllNodesWithContentDescription("More").fetchSemanticsNodes().isNotEmpty() }
        // Not a touch, which would miss while the sheet is still sliding in.
        fun press(text: String) { composeRule.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick) }
        fun tapDelete() {
            composeRule.onNodeWithContentDescription("More").performClick()
            waitUntil { shows("Delete workout") }
            press("Delete workout")
            waitUntil { shows("Keep it") }
        }
        tapDelete()
        press("Keep it")
        composeRule.waitForIdle()
        assertNotNull(runBlocking { repository.getWorkoutById(id) })

        tapDelete()
        press("Delete")
        waitUntil { runBlocking { repository.getWorkoutById(id) } == null }
    }

    @Test
    fun personalDetailsKeepEditsUntilClosed() {
        composeRule.setContent { ProfileScreen(viewModel) }
        waitUntil { viewModel.userProfile.value != null }
        val nickname = hasSetTextAction() and hasText("Sam")
        fun open() = composeRule.onNodeWithText("Personal details").performScrollTo().performClick()
        open()
        composeRule.onNode(nickname).performTextReplacement("Alex")
        runBlocking { repository.saveUserProfile(repository.getUserProfile()!!.copy(strengthScore = 120.0)) }
        waitUntil { viewModel.userProfile.value?.strengthScore == 120.0 }
        composeRule.waitForIdle()
        assertTrue(shows("Alex"))

        // Leaving without saving drops them.
        composeRule.onAllNodesWithContentDescription("Back").onFirst().performClick()
        open()
        composeRule.onNode(nickname).assertExists()
    }

    @Test
    fun searchIgnoresSpacesAndNamesAreUnique() {
        val exercises = runBlocking { repository.getAllExercises().first() }
        composeRule.setContent {
            ExercisePickerDialog(
                title = "Add exercise", exercises = exercises, onDismiss = {}, onExerciseSelected = {},
                onCreateExercise = { _, _, _, _, _ -> }, takenNames = exercises.map { it.name.lowercase() }.toSet()
            )
        }
        composeRule.onNode(hasSetTextAction()).performTextInput("pull-ups ")
        waitUntil { shows("Pull-ups") }

        composeRule.onNodeWithText("Create your own").performClick()
        composeRule.onNode(hasSetTextAction()).performTextInput("PULL-UPS ")
        waitUntil { shows("You already have an exercise with this name.") }
    }

    private fun shows(text: String) = composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    private fun backButtons() = composeRule.onAllNodesWithContentDescription("Back to Workout").fetchSemanticsNodes().size

    /** The ViewModel works on real background threads, so let those and the main thread catch up. */
    private fun waitUntil(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10_000
        while (!condition()) {
            check(System.currentTimeMillis() < deadline) { "Timed out" }
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.mainClock.advanceTimeByFrame()
            Thread.sleep(10)
        }
    }
}
