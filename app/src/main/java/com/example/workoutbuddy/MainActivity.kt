package com.example.workoutbuddy

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.workoutbuddy.notification.DailyReminderScheduler
import com.example.workoutbuddy.theme.WorkoutBuddyTheme
import com.example.workoutbuddy.theme.isDark
import com.example.workoutbuddy.ui.components.SystemBarIcons
import com.example.workoutbuddy.ui.util.LocalSoundPlayer
import com.example.workoutbuddy.viewmodel.WorkoutViewModel

class MainActivity : ComponentActivity() {

    private val workoutViewModel: WorkoutViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val app = application as WorkoutApplication
                return WorkoutViewModel(app, app.repository) as T
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Fully transparent bars. SystemBarIcons sets the icon colour once the theme is known.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        )

        // Notification and battery-optimization permissions are requested during onboarding
        // (OnboardingPermissionsStep) instead of on every launch.
        DailyReminderScheduler.scheduleNext(this)

        setContent {
            val appearance by workoutViewModel.settings.appearance.collectAsState()
            WorkoutBuddyTheme(isDark = appearance.isDark()) {
                SystemBarIcons()
                CompositionLocalProvider(LocalSoundPlayer provides workoutViewModel.soundPlayer) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        MainNavigation(workoutViewModel)
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        workoutViewModel.onAppForegrounded()
    }

    override fun onStop() {
        super.onStop()
        workoutViewModel.onAppBackgrounded()
    }
}
