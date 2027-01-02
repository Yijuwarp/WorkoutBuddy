package com.example.workoutbuddy.ui.screens

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.workoutbuddy.data.OwnedWeights
import com.example.workoutbuddy.data.SetValues
import com.example.workoutbuddy.data.database.ExerciseEntity
import com.example.workoutbuddy.theme.WorkoutBuddyTheme
import com.example.workoutbuddy.viewmodel.ExerciseHistory
import com.example.workoutbuddy.viewmodel.HistoryWorkout
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class HistoryScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val day = 86_400_000L
    private val now = System.currentTimeMillis()
    private val bench = ExerciseEntity(
        id = 1, name = "Dumbbell Bench Press", category = "PUSH", type = "LIFT", bodyPart = "Chest",
        calorieBurnRate = 5.0, description = "", howToSteps = "", impactLevel = "HIGH", equipment = "DUMBBELL"
    )

    private fun workout(daysAgo: Int, weight: Double, isRecord: Boolean = false) =
        SetValues(weight, 8).let { HistoryWorkout(now - daysAgo * day, listOf(it, it), it, isRecord) }

    private fun show(vararg workouts: HistoryWorkout) = composeRule.setContent {
        WorkoutBuddyTheme { HistoryScreen(ExerciseHistory(bench, workouts.toList()), onBack = {}, now = now) }
    }

    @Test
    fun chartPicksAWorkoutAndARange() {
        show(workout(200, 10.0), workout(150, 12.5, true), workout(60, 15.0, true), workout(40, 15.0), workout(20, 17.5, true), workout(1, 20.0, true))
        composeRule.onNodeWithText("+10 kg").assertIsDisplayed()
        val chart = composeRule.onNodeWithContentDescription("Best set of each workout")
        chart.performSemanticsAction(SemanticsActions.SetProgress) { it(0f) }
        composeRule.onNodeWithText("15 kg × 8 reps").assertIsDisplayed()
        composeRule.onNodeWithText("All").performClick()
        chart.performSemanticsAction(SemanticsActions.SetProgress) { it(0f) }
        composeRule.onNodeWithText("10 kg × 8 reps").assertIsDisplayed()

        composeRule.onAllNodesWithText("10 kg × 8, 8").assertCountEquals(0)
        composeRule.onNodeWithText("Show all 6").performScrollTo().performClick()
        composeRule.onNodeWithText("10 kg × 8, 8").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun oneWorkoutHasNoChartYet() {
        show(workout(1, 20.0))
        composeRule.onNodeWithText("Your chart starts next time").assertIsDisplayed()
    }

    @Test
    fun anExerciseNeverDoneSaysSo() {
        show()
        composeRule.onNodeWithText("Not done yet").assertIsDisplayed()
    }

    @Test
    fun noProgressIsPointedOut() {
        show(workout(40, 20.0), workout(30, 22.5, true), workout(20, 22.5), workout(10, 22.5), workout(1, 20.0))
        composeRule.onNodeWithText("No record in your last 3 workouts").assertIsDisplayed()
    }

    @Test
    fun dumbbellsCanBePicked() {
        var owned = OwnedWeights.Any
        composeRule.setContent { WorkoutBuddyTheme { DumbbellSheet(owned, { owned = it }, {}) } }
        // Taps don't reach sheets in Robolectric.
        fun press(text: String) { composeRule.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick) }
        press("7.5 kg")
        press("5 kg")
        assertEquals("5 and 7.5 kg", owned.describe())
        press("Any weight")
        assertEquals(OwnedWeights.Any, owned)
    }
}
