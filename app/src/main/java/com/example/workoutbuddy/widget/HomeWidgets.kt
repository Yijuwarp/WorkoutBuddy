package com.example.workoutbuddy.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import com.example.workoutbuddy.MainActivity
import com.example.workoutbuddy.TimerAlarm
import com.example.workoutbuddy.WorkoutApplication
import com.example.workoutbuddy.data.REST_STEP_SECONDS
import com.example.workoutbuddy.data.database.WorkoutSetEntity
import com.example.workoutbuddy.data.describeSet
import com.example.workoutbuddy.data.valuesFor
import com.example.workoutbuddy.plan.PlanManager
import com.example.workoutbuddy.plan.PlanState
import com.example.workoutbuddy.steps.StepCalendar
import com.example.workoutbuddy.steps.StepsStatus
import com.example.workoutbuddy.theme.WorkoutType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

private const val UPDATE_EVERY_MS = 15 * 60_000L
private const val MAX_BROADCAST_MS = 8_000L // Android allows ten seconds

private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

/** Does [work] after a broadcast, while Android keeps the app alive for it. */
private fun BroadcastReceiver.finishLater(work: suspend () -> Unit) {
    val pending = goAsync()
    widgetScope.launch {
        try {
            withTimeoutOrNull(MAX_BROADCAST_MS) { work() }
        } finally {
            pending?.finish()
        }
    }
}

/** The two widgets on the home screen: the next workout with its timers, and today's steps. */
object HomeWidgets {
    private val updates = Mutex()

    private fun ids(context: Context, provider: Class<*>): IntArray =
        AppWidgetManager.getInstance(context)?.getAppWidgetIds(ComponentName(context, provider)) ?: IntArray(0)

    /** Brings the widgets up to date in the background. Does nothing when there are none. */
    fun update(context: Context) {
        widgetScope.launch { updateNow(context) }
    }

    suspend fun updateNow(context: Context) = updates.withLock {
        val app = context.applicationContext as? WorkoutApplication ?: return@withLock
        val workoutIds = ids(app, WorkoutWidget::class.java)
        val stepsIds = ids(app, StepsWidget::class.java)
        if (workoutIds.isEmpty() && stepsIds.isEmpty()) return@withLock
        val now = System.currentTimeMillis()
        var next = now + UPDATE_EVERY_MS
        // Scheduled first, so that whatever goes wrong below there is another try.
        scheduleUpdate(app, next)
        val manager = AppWidgetManager.getInstance(app)
        if (workoutIds.isNotEmpty()) {
            val face = loadWorkoutFace(app, now)
            workoutIds.forEach { manager.updateAppWidget(it, workoutViews(app, face, manager.getAppWidgetOptions(it))) }
            // Otherwise the countdown would go on below zero. Workout timers have an alarm of their own.
            face.countdownTo?.let { next = minOf(next, it) }
        }
        if (stepsIds.isNotEmpty()) {
            val face = loadStepsFace(app, now)
            stepsIds.forEach { manager.updateAppWidget(it, stepsViews(app, face, manager.getAppWidgetOptions(it))) }
        }
        if (next < now + UPDATE_EVERY_MS) scheduleUpdate(app, next)
    }

    private fun updateIntent(context: Context) = PendingIntent.getBroadcast(
        context, 0, Intent(context, WidgetReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    // Doesn't wake the phone: an update that is due while it sleeps comes when it is next used.
    private fun scheduleUpdate(context: Context, at: Long) {
        val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val isSoon = at < System.currentTimeMillis() + UPDATE_EVERY_MS
        val canBeExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()
        if (isSoon && canBeExact) alarms.setExact(AlarmManager.RTC, at, updateIntent(context))
        else alarms.set(AlarmManager.RTC, at, updateIntent(context))
    }

    fun stopWhenUnused(context: Context) {
        if (ids(context, WorkoutWidget::class.java).isEmpty() && ids(context, StepsWidget::class.java).isEmpty()) {
            (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(updateIntent(context))
        }
    }

    internal suspend fun loadWorkoutFace(app: WorkoutApplication, now: Long): WorkoutFace {
        val timer = app.settings.widgetTimer
        val workout = openWorkout(app, timer)
        val plan = if (workout == null) PlanManager(app.repository).state(now) else PlanState(now, null, null, null, null)
        return workoutFace(now, plan, workout, timer, canControl = app.onWidgetButton != null)
    }

    private suspend fun openWorkout(app: WorkoutApplication, timer: WidgetTimer?): OpenWorkout? {
        val repository = app.repository
        val draft = repository.getActiveWorkoutDraft()?.takeIf { it.isStarted } ?: return null
        val byExercise = repository.getSetsForWorkout(draft.id).groupBy { it.exerciseId }.values.toList()
        fun List<WorkoutSetEntity>.open() = any { !it.isCompleted }
        // The exercise of the timer goes on first, then the ones after it, as the app's own timer shows.
        val at = byExercise.indexOfFirst { it.first().exerciseId == timer?.exerciseId }.coerceAtLeast(0)
        val sets = (byExercise.drop(at) + byExercise.take(at)).firstOrNull { it.open() }
        val exercise = sets?.let { repository.getExerciseById(it.first().exerciseId) }
        return OpenWorkout(
            WorkoutType.from(draft.category) ?: WorkoutType.FULL_BODY,
            exercise?.let {
                val set = sets.first { set -> !set.isCompleted }
                NextSet(it.name, sets.indexOf(set) + 1, sets.size, describeSet(it, set.valuesFor(it)))
            }
        )
    }

    internal suspend fun loadStepsFace(app: WorkoutApplication, now: Long): StepsFace {
        val status = app.widgetStepManager.status()
        when (status) {
            StepsStatus.UNSUPPORTED -> return StepsFace(message = "No steps", hint = "No step sensor")
            StepsStatus.NOT_ASKED, StepsStatus.OFF -> return StepsFace(message = "Steps off", hint = "Tap to turn on", needsSetup = true)
            StepsStatus.ON, StepsStatus.PAUSED -> {}
        }
        val today = StepCalendar.dayOf(now)
        val known = app.settings.widgetSteps?.takeIf { it.day == today }
        // The app may have counted further with the sensor than what can be read by now.
        val read = app.widgetStepManager.peekToday(now)?.let { WidgetSteps(today, maxOf(it.total ?: 0, known?.total ?: 0), it.goal, now) }
        if (read != null) app.settings.widgetSteps = read
        val steps = read ?: known
        return when {
            steps != null -> stepsFace(now, steps)
            status == StepsStatus.PAUSED -> StepsFace(message = "Paused", hint = "Tap to fix steps", needsSetup = true)
            else -> StepsFace(message = "Steps", hint = "Tap to see today")
        }
    }
}

abstract class HomeWidget : AppWidgetProvider() {
    // Also called after the phone restarts and the app is updated, which both end scheduled updates.
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = finishLater { HomeWidgets.updateNow(context) }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle?) =
        finishLater { HomeWidgets.updateNow(context) }

    override fun onDisabled(context: Context) = HomeWidgets.stopWhenUnused(context)
}

class WorkoutWidget : HomeWidget()

class StepsWidget : HomeWidget()

/** Updates the widgets when that is due, and handles their buttons. */
class WidgetReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? WorkoutApplication ?: return
        val button = WidgetButton.entries.find { it.name == intent.action }
        finishLater {
            if (button != null) app.onWidgetButton?.invoke(button)?.join() ?: pressWithoutApp(app, button)
            HomeWidgets.updateNow(app)
        }
    }

    companion object {
        /** Android closed the app, so only the alarm and what the widget shows can be changed. */
        internal suspend fun pressWithoutApp(app: WorkoutApplication, button: WidgetButton) {
            val rest = app.settings.widgetTimer?.takeIf { it.kind == WidgetTimer.Kind.REST } ?: return
            when (button) {
                WidgetButton.MORE_REST -> {
                    if (rest.endsAt <= System.currentTimeMillis()) return
                    val longer = rest.copy(endsAt = rest.endsAt + REST_STEP_SECONDS * 1000)
                    app.settings.widgetTimer = longer
                    app.repository.getExerciseById(rest.exerciseId)?.let { TimerAlarm.scheduleRest(app, it.name, longer.endsAt) }
                }
                WidgetButton.SKIP_REST -> {
                    app.settings.widgetTimer = null
                    TimerAlarm.cancel(app, isRest = true)
                }
                else -> {}
            }
        }
    }
}

internal fun openAppIntent(context: Context, showSteps: Boolean): PendingIntent = PendingIntent.getActivity(
    context, if (showSteps) 1 else 0,
    Intent(context, MainActivity::class.java)
        .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        // Keeps it apart from the intents of notifications.
        .setAction(if (showSteps) MainActivity.SHOW_STEPS else "widget"),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
)
