package com.example.workoutbuddy.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.workoutbuddy.WorkoutApplication
import com.example.workoutbuddy.viewmodel.WorkoutViewModel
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

    @Test
    fun stepAndNicknameSurviveRecreation() {
        val app = ApplicationProvider.getApplicationContext<WorkoutApplication>()
        val viewModel = WorkoutViewModel(app, app.repository)
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent { OnboardingScreen(viewModel = viewModel) }

        composeRule.onNode(hasSetTextAction()).performTextInput("Sam")
        composeRule.onNodeWithText("Next").performScrollTo().performClick()
        composeRule.onNodeWithText("What's your gender?").assertIsDisplayed()

        restorationTester.emulateSavedInstanceStateRestore()

        composeRule.onNodeWithText("What's your gender?").assertIsDisplayed()
        composeRule.onNodeWithText("Back").performScrollTo().performClick()
        composeRule.onNodeWithText("Sam").assertIsDisplayed()
    }
}
