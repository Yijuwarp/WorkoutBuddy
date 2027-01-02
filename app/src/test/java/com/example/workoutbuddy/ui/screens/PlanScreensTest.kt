package com.example.workoutbuddy.ui.screens

import android.os.Looper
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.workoutbuddy.MainNavigation
import com.example.workoutbuddy.WorkoutApplication
import com.example.workoutbuddy.data.WorkoutRepository
import com.example.workoutbuddy.data.database.ExerciseEntity
import com.example.workoutbuddy.data.database.UserProfileEntity
import com.example.workoutbuddy.data.database.WorkoutDatabase
import com.example.workoutbuddy.data.database.WorkoutSetEntity
import com.example.workoutbuddy.plan.LiftResult
import com.example.workoutbuddy.plan.TargetChange
import com.example.workoutbuddy.plan.targetNote
import com.example.workoutbuddy.ui.util.LocalSoundPlayer
import com.example.workoutbuddy.viewmodel.SetRecommendation
import com.example.workoutbuddy.viewmodel.TargetReason
import com.example.workoutbuddy.viewmodel.WorkoutViewModel
import com.example.workoutbuddy.viewmodel.categoryForNewExercise
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class PlanScreensTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<WorkoutApplication>()

    private fun waitForText(text: String) {
        val deadline = System.currentTimeMillis() + 10_000
        while (composeRule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isEmpty()) {
            assertTrue("\"$text\" never showed", System.currentTimeMillis() < deadline)
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.mainClock.advanceTimeByFrame()
            Thread.sleep(10)
        }
    }

    // A sheet that is still sliding in can't be tapped by position yet.
    private fun tap(text: String) {
        waitForText(text)
        composeRule.onAllNodesWithText(text, substring = true).onFirst().performSemanticsAction(SemanticsActions.OnClick)
    }

    /** Someone who used the app before plans: asked once, then picks, looks at a workout and goes back. */
    @Test
    fun existingUserSetsUpAPlanAndPicksAWorkout() {
        val db = Room.inMemoryDatabaseBuilder(app, WorkoutDatabase::class.java).build()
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
        val viewModel = WorkoutViewModel(app, repository)
        val tester = StateRestorationTester(composeRule)
        tester.setContent { CompositionLocalProvider(LocalSoundPlayer provides viewModel.soundPlayer) { MainNavigation(viewModel) } }

        tap("Set up my plan")
        tap("Lose fat")
        tap("Next")
        waitForText("days a week")
        composeRule.onNodeWithContentDescription("More days").performClick()
        tap("Next")
        waitForText("Push, lower and pull")
        tester.emulateSavedInstanceStateRestore()
        waitForText("32 workouts")
        composeRule.onNodeWithText("Length").performScrollTo().performClick()
        tap("6 weeks, 24 workouts")
        tap("Start this plan")

        waitForText("Workout 1 of 24")
        tap("Lower body")
        waitForText("Start workout")
        waitForText("Main lift")
        assertEquals("LOWER_BODY", viewModel.activeWorkout.value!!.category)
        composeRule.onNodeWithContentDescription("Pick another workout").performClick()
        tap("Workout 1 of 24")
        waitForText("About 6 weeks to go at 4 a week")
        assertEquals(24, runBlocking { repository.getActivePlan() }!!.totalWorkouts)
        viewModel.viewModelScope.cancel() // it may still be saving something
        db.close()
    }

    @Test
    fun waitIsRoundedUp() {
        val minute = 60_000L
        assertNull(formatWait(0))
        assertEquals("1 min", formatWait(1))
        assertEquals("1h", formatWait(60 * minute))
        assertEquals("2h", formatWait(61 * minute))
        assertEquals("1d", formatWait(24 * 60 * minute))
        assertEquals("1d 16h", formatWait(40 * 60 * minute))
    }

    private val lift = ExerciseEntity(
        id = 1, name = "Barbell Row", category = "PULL", type = "LIFT", bodyPart = "Back", usesWeight = true,
        calorieBurnRate = 5.0, description = "", howToSteps = "", impactLevel = "LOW"
    )
    private fun set(weight: Double, reps: Int) =
        WorkoutSetEntity(workoutId = 1, exerciseId = 1, setNumber = 1, weight = weight, reps = reps, isCompleted = true)

    @Test
    fun liftChangeShowsWhatMoved() {
        assertNull(liftChange(LiftResult(lift, set(60.0, 8), null)))
        assertEquals("60 → 65 kg", liftChange(LiftResult(lift, set(60.0, 8), set(65.0, 5))))
        assertEquals("60 kg × 5 reps → 60 kg × 8 reps", liftChange(LiftResult(lift, set(60.0, 5), set(60.0, 8))))
        assertEquals("60 kg × 5 reps", liftChange(LiftResult(lift, null, set(60.0, 5))))
    }

    @Test
    fun targetNotesMatchTheRules() {
        val up = targetNote(lift, SetRecommendation(62.5, 5, reason = TargetReason.WEIGHT_UP), isMainLift = true, isFinisher = false)
        assertEquals(TargetChange.UP to "+2.5 kg", up.change to up.label)
        assertNull(targetNote(lift, SetRecommendation(reason = TargetReason.FIRST_TIME), isMainLift = true, isFinisher = false).label)
    }

    @Test
    fun newExercisesInMixedWorkoutsGoWhereTheyCanBePicked() {
        assertEquals("LOWER_BODY", categoryForNewExercise("FULL_BODY", "Quads & Glutes"))
        assertEquals("PULL", categoryForNewExercise("UPPER_BODY", "Biceps"))
        assertEquals("PUSH", categoryForNewExercise("UPPER_BODY", "Chest"))
        assertEquals("CARDIO", categoryForNewExercise("CARDIO", "Chest"))
    }
}
