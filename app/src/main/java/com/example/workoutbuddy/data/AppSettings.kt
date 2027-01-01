package com.example.workoutbuddy.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class Appearance(val label: String) {
    SYSTEM("System"), LIGHT("Light"), DARK("Dark")
}

/** A number the user can log for a set, with the amounts its plus and minus buttons can change it by. */
enum class SetField(val label: String, val unit: String, val steps: List<Double>, val defaultStep: Double, val max: Double) {
    WEIGHT("Weight (kg)", "kg", listOf(0.5, 1.0, 2.5, 5.0), 2.5, 999.0),
    REPS("Reps", "reps", listOf(1.0, 2.0, 5.0), 1.0, 999.0),
    DISTANCE("Distance (km)", "km", listOf(0.05, 0.1, 0.5, 1.0), 0.1, 999.0),
    INCLINE("Incline (%)", "% incline", listOf(0.5, 1.0, 2.0), 0.5, 100.0),
    TIME("Time", "time", listOf(5.0, 15.0, 60.0), 15.0, 35999.0)
}

/**
 * Display preferences. Kept out of the database because the appearance is needed before the
 * first frame is drawn, and the database can't be read on the main thread.
 */
class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)

    private val _appearance = MutableStateFlow(
        Appearance.entries.find { it.name == prefs.getString(KEY_APPEARANCE, null) } ?: Appearance.SYSTEM
    )
    val appearance: StateFlow<Appearance> = _appearance

    fun setAppearance(value: Appearance) {
        _appearance.value = value
        prefs.edit { putString(KEY_APPEARANCE, value.name) }
    }

    /** How much plus and minus change [field] for this exercise. */
    fun stepFor(exerciseId: Int, field: SetField, default: Double = field.defaultStep): Double =
        prefs.getFloat(stepKey(exerciseId, field), 0f).toDouble()
            .let { saved -> field.steps.find { kotlin.math.abs(it - saved) < 0.001 } }
            ?: default

    fun setStep(exerciseId: Int, field: SetField, step: Double) =
        prefs.edit { putFloat(stepKey(exerciseId, field), step.toFloat()) }

    private fun stepKey(exerciseId: Int, field: SetField) = "step_${exerciseId}_${field.name}"

    private companion object {
        const val KEY_APPEARANCE = "appearance"
    }
}
