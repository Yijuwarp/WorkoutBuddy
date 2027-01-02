package com.example.workoutbuddy.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.workoutbuddy.WorkoutApplication
import com.example.workoutbuddy.steps.AskBackgroundSteps
import com.example.workoutbuddy.steps.HealthConnectSteps
import com.example.workoutbuddy.steps.HealthConnectStatus
import com.example.workoutbuddy.steps.StepsStatus
import com.example.workoutbuddy.theme.Warm
import com.example.workoutbuddy.theme.WorkoutBuddyTheme
import com.example.workoutbuddy.theme.isDark
import com.example.workoutbuddy.ui.components.PrimaryButton
import com.example.workoutbuddy.ui.components.ScreenTitle
import com.example.workoutbuddy.ui.components.SecondaryButton
import com.example.workoutbuddy.ui.components.SystemBarIcons
import com.example.workoutbuddy.ui.screens.rememberStepsSetup
import kotlinx.coroutines.launch

/**
 * Asks for what the steps widget needs, while it is being added and never before. Closes by itself
 * when there is nothing to ask. The widget is added whatever the answers are.
 */
class StepsWidgetActivity : ComponentActivity() {

    private enum class Need { STEPS, BACKGROUND }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as WorkoutApplication
        val steps = app.widgetStepManager

        suspend fun need(): Need? = when {
            steps.status() in listOf(StepsStatus.NOT_ASKED, StepsStatus.OFF, StepsStatus.PAUSED) -> Need.STEPS
            steps.status() == StepsStatus.ON && steps.sources.device.healthConnect == HealthConnectStatus.READY &&
                HealthConnectSteps.canAskForBackground(this) -> Need.BACKGROUND
            else -> null
        }

        setContent {
            val appearance by app.settings.appearance.collectAsState()
            var need by remember { mutableStateOf<Need?>(null) }
            val scope = rememberCoroutineScope()
            LaunchedEffect(Unit) { need = need() ?: return@LaunchedEffect finishWithWidget() }

            val askBackground = rememberLauncherForActivityResult(AskBackgroundSteps()) { finishWithWidget() }
            val setUpSteps = rememberStepsSetup(
                steps, app.settings,
                onAllowed = {
                    scope.launch {
                        steps.turnOn()
                        if (need() == Need.BACKGROUND) askBackground.launch(Unit) else finishWithWidget()
                    }
                },
                onRefused = ::finishWithWidget
            )

            WorkoutBuddyTheme(isDark = appearance.isDark()) {
                SystemBarIcons()
                Surface(Modifier.fillMaxSize(), color = Warm.colors.page, contentColor = Warm.colors.ink) {
                    val now = need ?: return@Surface
                    Column(Modifier.safeDrawingPadding()) {
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                            ScreenTitle(if (now == Need.STEPS) "Count your steps" else "Keep your steps up to date")
                            Text(
                                if (now == Need.STEPS) "To show your steps on your home screen, Workout Buddy needs to read them, also while the app is closed. Android asks you about both."
                                else "Android asks next whether Workout Buddy may read your steps while the app is closed. Without that, the widget only updates when you open the app.",
                                Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                "Only your step count is read, and it stays on your phone.",
                                Modifier.padding(horizontal = 20.dp, vertical = 12.dp), style = MaterialTheme.typography.bodyMedium, color = Warm.colors.muted
                            )
                        }
                        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            PrimaryButton("Continue", { if (now == Need.STEPS) setUpSteps() else askBackground.launch(Unit) }, Modifier.fillMaxWidth())
                            SecondaryButton("Not now", ::finishWithWidget, Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
    }

    private fun finishWithWidget() {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        finish()
    }

    // The home screen leaves the first update to this screen.
    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) HomeWidgets.update(applicationContext)
    }
}
