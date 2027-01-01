package com.example.workoutbuddy.ui.screens

import android.content.res.Configuration
import android.os.Looper
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.workoutbuddy.MainNavigation
import com.example.workoutbuddy.WorkoutApplication
import com.example.workoutbuddy.data.WorkoutRepository
import com.example.workoutbuddy.data.database.UserProfileEntity
import com.example.workoutbuddy.data.database.WorkoutDatabase
import com.example.workoutbuddy.ui.util.LocalSoundPlayer
import com.example.workoutbuddy.viewmodel.WorkoutViewModel
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Rotating swaps the bottom bar for a side rail, which must not reset the screen next to it. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class RotationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<WorkoutApplication>()
    private lateinit var db: WorkoutDatabase
    private var viewModel: WorkoutViewModel? = null

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(app, WorkoutDatabase::class.java).build()
    }

    // The app may still be loading something when the test is done.
    @After
    fun tearDown() {
        viewModel?.viewModelScope?.cancel()
        db.close()
    }

    @Test
    fun openExerciseStaysOpenInBothOrientations() {
        val repository = WorkoutRepository(db.workoutDao())
        runBlocking {
            repository.seedDatabaseIfEmpty()
            repository.saveUserProfile(
                UserProfileEntity(
                    nickname = "Sam", age = 25, height = 175.0, weight = 70.0, gender = "Male",
                    strengthScore = 100.0, staminaScore = 100.0, hasSeenWorkoutTour = true
                )
            )
        }
        val viewModel = WorkoutViewModel(app, repository).also { viewModel = it }
        var orientation = Configuration.ORIENTATION_PORTRAIT
        val tester = StateRestorationTester(composeRule)
        tester.setContent {
            val rotated = Configuration(LocalConfiguration.current).also { it.orientation = orientation }
            CompositionLocalProvider(
                LocalConfiguration provides rotated,
                LocalSoundPlayer provides viewModel.soundPlayer
            ) { MainNavigation(viewModel) }
        }
        viewModel.openExtraWorkout("PUSH")
        waitUntil { viewModel.activeExerciseStates.value.isNotEmpty() }
        viewModel.startWorkout() // shows it without needing a plan
        val name = viewModel.activeExerciseStates.value.first().exercise.name
        waitUntil { composeRule.onAllNodesWithText(name).fetchSemanticsNodes().isNotEmpty() }
        composeRule.onAllNodesWithText(name).onFirst().performClick()
        assertExerciseOpen("before rotating")

        orientation = Configuration.ORIENTATION_LANDSCAPE
        tester.emulateSavedInstanceStateRestore()
        assertExerciseOpen("in landscape")

        orientation = Configuration.ORIENTATION_PORTRAIT
        tester.emulateSavedInstanceStateRestore()
        assertExerciseOpen("back in portrait")
    }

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

    private fun assertExerciseOpen(where: String) {
        composeRule.waitForIdle()
        assertEquals(where, 1, composeRule.onAllNodesWithContentDescription("Back to Workout").fetchSemanticsNodes().size)
    }
}
