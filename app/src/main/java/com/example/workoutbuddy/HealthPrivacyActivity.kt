package com.example.workoutbuddy

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.example.workoutbuddy.data.AppSettings
import com.example.workoutbuddy.theme.Warm
import com.example.workoutbuddy.theme.WorkoutBuddyTheme
import com.example.workoutbuddy.theme.isDark
import com.example.workoutbuddy.ui.components.ScreenTitle
import com.example.workoutbuddy.ui.components.SecondaryButton
import com.example.workoutbuddy.ui.components.SystemBarIcons

private const val PRIVACY_POLICY = "https://yijuwarp.github.io/WorkoutBuddy/privacy-policy.html"

// Must say the same as docs/privacy-policy.html, which is the version on the Play Store.
private val StepsPrivacy = listOf(
    "What is read" to "Your step counts, and only after you turn on step counting. They come from Health Connect or from your phone's own step counter. No other health data is read, and nothing is written to Health Connect.",
    "When it is read" to "While you use the app. If you add the steps widget to your home screen and allow it, also now and then while the app is closed, to keep the widget up to date.",
    "What it is for" to "Showing your steps and daily goal, filling in the steps and distance of walks and runs you time, and raising your stamina score when you reach the goal. Never for advertising or analytics.",
    "Where it is kept" to "Only in this app on your phone. Workout Buddy has no internet access and shares your steps with no one. If you export your data, the file you save includes your steps. If backup is turned on in your phone's settings, Android may include the app's data in your own Google backup.",
    "How to remove it" to "Turn off Count steps in Profile and choose to delete past steps, or uninstall the app. Steps logged with a walk or run are deleted with that workout. You can take the permission back at any time in Health Connect or your phone's settings."
)

/** What the app does with steps. Android opens it from Health Connect's permission screens. */
class HealthPrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val appearance = ((application as? WorkoutApplication)?.settings ?: AppSettings(this)).appearance.value
        setContent {
            WorkoutBuddyTheme(isDark = appearance.isDark()) {
                SystemBarIcons()
                Surface(Modifier.fillMaxSize(), color = Warm.colors.page, contentColor = Warm.colors.ink) {
                    Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState())) {
                        ScreenTitle("Your steps and privacy", onBack = ::finish)
                        Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                            StepsPrivacy.forEach { (title, text) ->
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(title, style = MaterialTheme.typography.titleMedium)
                                    Text(text, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            SecondaryButton("Full privacy policy", {
                                try {
                                    startActivity(Intent(Intent.ACTION_VIEW, PRIVACY_POLICY.toUri()))
                                } catch (_: ActivityNotFoundException) {
                                    Toast.makeText(this@HealthPrivacyActivity, PRIVACY_POLICY, Toast.LENGTH_LONG).show()
                                }
                            }, Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
    }
}
