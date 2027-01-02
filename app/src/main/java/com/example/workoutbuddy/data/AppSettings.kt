package com.example.workoutbuddy.data

import com.example.workoutbuddy.widget.WidgetSteps
import com.example.workoutbuddy.widget.WidgetTimer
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

/** Whether the user wants steps counted. */
enum class StepsChoice { NOT_ASKED, ON, OFF }

/**
 * Display preferences and whether steps are counted. Kept out of the database because the
 * appearance is needed before the first frame is drawn, and the database can't be read on the main
 * thread.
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

    var stepsChoice: StepsChoice
        get() = StepsChoice.entries.find { it.name == prefs.getString(KEY_STEPS, null) } ?: StepsChoice.NOT_ASKED
        set(value) = prefs.edit { putString(KEY_STEPS, value.name) }

    /** The day step counting was last turned on, as days since 1970. Goals count from here. */
    var stepsSince: Long
        get() = prefs.getLong(KEY_STEPS_SINCE, 0L)
        set(value) = prefs.edit { putLong(KEY_STEPS_SINCE, value) }

    /** The day steps were last read. */
    var stepsReadDay: Long
        get() = prefs.getLong(KEY_STEPS_READ, 0L)
        set(value) = prefs.edit { putLong(KEY_STEPS_READ, value) }

    /** Live step counting needs a permission of its own. It is asked for once, at the first timed walk. */
    var wasAskedForLiveSteps: Boolean
        get() = prefs.getBoolean(KEY_LIVE_STEPS_ASKED, false)
        set(value) = prefs.edit { putBoolean(KEY_LIVE_STEPS_ASKED, value) }

    /** The walk being timed, written and read by WalkTracker. */
    var savedWalk: String?
        get() = prefs.getString(KEY_WALK, null)
        set(value) = prefs.edit { putString(KEY_WALK, value) }

    /** The timer that was running when the app was last left, for the widget. */
    var widgetTimer: WidgetTimer?
        get() = prefs.getString(KEY_WIDGET_TIMER, null)?.let(WidgetTimer::decode)
        set(value) = prefs.edit { putString(KEY_WIDGET_TIMER, value?.encode()) }

    /** The steps the widget last showed. */
    var widgetSteps: WidgetSteps?
        get() = prefs.getString(KEY_WIDGET_STEPS, null)?.let(WidgetSteps::decode)
        set(value) = prefs.edit { putString(KEY_WIDGET_STEPS, value?.encode()) }

    /** How often in a row a step permission was refused. Android stops asking after two. */
    fun stepRefusals(permission: String): Int = prefs.getInt("steps_refused_$permission", 0)

    fun setStepRefusals(permission: String, count: Int) = prefs.edit { putInt("steps_refused_$permission", count) }

    /** What is worth keeping when the app moves to another phone. The rest is about this phone or this moment. */
    fun forBackup(): Map<String, String> = prefs.all.filterKeys(::isBackedUp).mapValues { it.value.toString() }

    fun replaceFromBackup(values: Map<String, String>) = prefs.edit(commit = true) {
        prefs.all.keys.filter { isBackedUp(it) || it == KEY_WALK || it == KEY_WIDGET_TIMER || it == KEY_WIDGET_STEPS }.forEach(::remove)
        values.filterKeys(::isBackedUp).forEach { (key, value) ->
            when (key) {
                KEY_APPEARANCE, KEY_STEPS -> putString(key, value)
                KEY_STEPS_SINCE, KEY_STEPS_READ -> value.toLongOrNull()?.let { putLong(key, it) }
                else -> value.toFloatOrNull()?.let { putFloat(key, it) }
            }
        }
    }

    private fun isBackedUp(key: String) =
        key == KEY_APPEARANCE || key == KEY_STEPS || key == KEY_STEPS_SINCE || key == KEY_STEPS_READ || key.startsWith("step_")

    private fun stepKey(exerciseId: Int, field: SetField) = "step_${exerciseId}_${field.name}"

    private companion object {
        const val KEY_APPEARANCE = "appearance"
        const val KEY_STEPS = "steps"
        const val KEY_STEPS_SINCE = "steps_since"
        const val KEY_STEPS_READ = "steps_read"
        const val KEY_LIVE_STEPS_ASKED = "live_steps_asked"
        const val KEY_WALK = "walk"
        const val KEY_WIDGET_TIMER = "widget_timer"
        const val KEY_WIDGET_STEPS = "widget_steps"
    }
}
