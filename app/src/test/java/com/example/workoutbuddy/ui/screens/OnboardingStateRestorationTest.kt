package com.example.workoutbuddy.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.workoutbuddy.WorkoutApplication
import com.example.workoutbuddy.data.WorkoutRepository
import com.example.workoutbuddy.data.database.WorkoutDatabase
import com.example.workoutbuddy.viewmodel.WorkoutViewModel
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Recreating the activity (e.g. by rotating) must not restart onboarding or clear its answers. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class OnboardingStateRestorationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<WorkoutApplication>()
    private val db = Room.inMemoryDatabaseBuilder(app, WorkoutDatabase::class.java).build()
    private val viewModel by lazy { WorkoutViewModel(app, WorkoutRepository(db.workoutDao())) }

    // The app may still be saving something when a test is done.
    @After
    fun tearDown() {
        viewModel.viewModelScope.cancel()
        db.close()
    }

    @Test
    fun stepAndNicknameSurviveRecreation() {
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent { OnboardingScreen(viewModel = viewModel) }

        composeRule.onNode(hasSetTextAction()).performTextInput("Sam")
        composeRule.onNodeWithText("Next").performScrollTo().performClick()
        composeRule.onNodeWithText("About you").assertIsDisplayed()

        restorationTester.emulateSavedInstanceStateRestore()

        composeRule.onNodeWithText("About you").assertIsDisplayed()
        composeRule.onNodeWithText("Back").performScrollTo().performClick()
        composeRule.onNodeWithText("Sam").assertIsDisplayed()
    }

    @Test
    fun aboutYouNeedsAGender() {
        composeRule.setContent { OnboardingScreen(viewModel = viewModel) }

        composeRule.onNode(hasSetTextAction()).performTextInput("Sam")
        composeRule.onNodeWithText("Next").performScrollTo().performClick()

        composeRule.onNodeWithText("Step 2 of 7").assertIsDisplayed()
        composeRule.onNodeWithText("Next").assertIsNotEnabled()
        composeRule.onNodeWithText("Female").performScrollTo().performClick()
        composeRule.onNodeWithText("Next").assertIsEnabled()
    }
}
