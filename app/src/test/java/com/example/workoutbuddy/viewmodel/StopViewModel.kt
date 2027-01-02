package com.example.workoutbuddy.viewmodel

import android.os.Looper
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.job
import org.robolectric.Shadows.shadowOf

/** Ends its work, so that closing the database afterwards doesn't fail a query that still runs. */
internal fun WorkoutViewModel.stop() {
    val job = viewModelScope.coroutineContext.job
    viewModelScope.cancel()
    val deadline = System.currentTimeMillis() + 5_000
    while (!job.isCompleted && System.currentTimeMillis() < deadline) {
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(5)
    }
}
