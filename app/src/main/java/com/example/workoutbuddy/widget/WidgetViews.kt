package com.example.workoutbuddy.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import com.example.workoutbuddy.R
import com.example.workoutbuddy.WorkoutApplication
import com.example.workoutbuddy.data.Appearance
import com.example.workoutbuddy.theme.WarmColors
import com.example.workoutbuddy.theme.warmColors
import com.example.workoutbuddy.ui.screens.count
import java.util.Date

// Draws the widgets. They live in the home screen app, which can only show simple views, so every
// shape is a white picture that is tinted here with the app's own colours.

private val Light = warmColors(isDark = false, type = null)
private val Dark = warmColors(isDark = true, type = null)

/** Sets colours that suit light and dark mode, following the app's own setting for it. */
private class Painter(private val context: Context, private val views: RemoteViews, private val appearance: Appearance) {
    fun paint(id: Int, method: String, color: (WarmColors) -> Color) {
        val light = color(Light).toArgb()
        val dark = color(Dark).toArgb()
        when {
            appearance != Appearance.SYSTEM -> views.setInt(id, method, if (appearance == Appearance.DARK) dark else light)
            // Changes with the phone by itself. Before Android 12 it waits for the next update.
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> views.setColorInt(id, method, light, dark)
            else -> {
                val isDark = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
                views.setInt(id, method, if (isDark) dark else light)
            }
        }
    }

    fun tint(id: Int, color: (WarmColors) -> Color) = paint(id, "setColorFilter", color)
    fun text(id: Int, color: (WarmColors) -> Color) = paint(id, "setTextColor", color)
}

private fun RemoteViews.show(id: Int, isShown: Boolean) = setViewVisibility(id, if (isShown) View.VISIBLE else View.GONE)

/** Below this height there is no room for the line under the time as well as buttons. */
private const val ROOMY_HEIGHT_DP = 140

internal fun workoutViews(app: WorkoutApplication, face: WorkoutFace, options: Bundle?): RemoteViews {
    val views = RemoteViews(app.packageName, R.layout.widget_workout)
    val paint = Painter(app, views, app.settings.appearance.value)
    val height = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)?.takeIf { it > 0 } ?: Int.MAX_VALUE

    paint.tint(R.id.widget_back) { it.type(face.type).fill }
    listOf(R.id.widget_label, R.id.widget_big, R.id.widget_countdown, R.id.widget_detail).forEach { id -> paint.text(id) { it.type(face.type).onFill } }
    views.setTextViewText(R.id.widget_label, face.label)
    views.setTextViewText(R.id.widget_detail, face.detail)
    views.show(R.id.widget_detail, face.detail.isNotEmpty() && (face.buttons.isEmpty() || height >= ROOMY_HEIGHT_DP))

    val countdownTo = face.countdownTo
    views.show(R.id.widget_big, countdownTo == null)
    views.show(R.id.widget_countdown, countdownTo != null)
    if (countdownTo != null) {
        views.setChronometerCountDown(R.id.widget_countdown, true)
        views.setChronometer(R.id.widget_countdown, SystemClock.elapsedRealtime() + countdownTo - System.currentTimeMillis(), null, true)
    } else {
        views.setChronometer(R.id.widget_countdown, SystemClock.elapsedRealtime(), null, false)
        views.setTextViewText(R.id.widget_big, face.big)
        views.setTextViewTextSize(R.id.widget_big, TypedValue.COMPLEX_UNIT_DIP, when { face.big.length <= 6 -> 34f; face.big.length <= 8 -> 28f; else -> 24f })
    }

    views.show(R.id.widget_buttons, face.buttons.isNotEmpty())
    val (quiet, main) = face.buttons.takeIf { it.size == 2 } ?: listOf(null, null)
    if (quiet != null && main != null) {
        views.setTextViewText(R.id.widget_quiet_text, quiet.label)
        views.setTextViewText(R.id.widget_main_text, main.label)
        paint.tint(R.id.widget_quiet_back) { it.type(face.type).onFill }
        views.setInt(R.id.widget_quiet_back, "setImageAlpha", 40)
        paint.text(R.id.widget_quiet_text) { it.type(face.type).onFill }
        paint.tint(R.id.widget_main_back) { it.type(face.type).onFill }
        paint.text(R.id.widget_main_text) { it.type(face.type).fill }
        views.setOnClickPendingIntent(R.id.widget_quiet, buttonIntent(app, quiet))
        views.setOnClickPendingIntent(R.id.widget_main, buttonIntent(app, main))
    }
    views.setOnClickPendingIntent(android.R.id.background, openAppIntent(app, showSteps = false))
    return views
}

private fun buttonIntent(context: Context, button: WidgetButton): PendingIntent = PendingIntent.getBroadcast(
    context, 0, Intent(context, WidgetReceiver::class.java).setAction(button.name), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
)

internal fun stepsViews(app: WorkoutApplication, face: StepsFace): RemoteViews {
    val views = RemoteViews(app.packageName, R.layout.widget_steps)
    val paint = Painter(app, views, app.settings.appearance.value)
    val message = face.message
    paint.tint(R.id.widget_back) { it.stepsBand }
    listOf(R.id.widget_total, R.id.widget_unit, R.id.widget_time, R.id.widget_message).forEach { id -> paint.text(id) { it.ink } }
    views.show(R.id.widget_ring, message == null)
    views.show(R.id.widget_message, message != null)
    views.show(R.id.widget_time, message == null && face.readAt != null)
    if (message != null) views.setTextViewText(R.id.widget_message, message) else {
        val total = count(face.total)
        views.setTextViewText(R.id.widget_total, total)
        views.setTextViewTextSize(R.id.widget_total, TypedValue.COMPLEX_UNIT_DIP, if (total.length <= 5) 24f else 21f)
        views.setImageViewBitmap(R.id.widget_track, ring(1f))
        views.setImageViewBitmap(R.id.widget_arc, ring(if (face.goal > 0) face.total.toFloat() / face.goal else 0f))
        paint.tint(R.id.widget_track) { it.surface }
        paint.tint(R.id.widget_arc) { it.good }
        views.setContentDescription(android.R.id.background, "$total of ${count(face.goal)} steps")
        face.readAt?.let { views.setTextViewText(R.id.widget_time, "at ${DateFormat.getTimeFormat(app).format(Date(it))}") }
    }
    views.setOnClickPendingIntent(android.R.id.background, if (face.needsSetup) stepsSetupIntent(app) else openAppIntent(app, showSteps = true))
    return views
}

private fun stepsSetupIntent(context: Context): PendingIntent = PendingIntent.getActivity(
    context, 2, Intent(context, StepsWidgetActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
)

private const val RING_PX = 320

/** A white ring filled to [fraction], starting at the top. */
private fun ring(fraction: Float): Bitmap {
    val bitmap = createBitmap(RING_PX, RING_PX)
    if (fraction <= 0f) return bitmap
    val width = RING_PX * 0.085f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = width
        strokeCap = Paint.Cap.ROUND
    }
    val inset = width / 2 + 1
    Canvas(bitmap).drawArc(RectF(inset, inset, RING_PX - inset, RING_PX - inset), -90f, 360f * fraction.coerceAtMost(1f), false, paint)
    return bitmap
}
