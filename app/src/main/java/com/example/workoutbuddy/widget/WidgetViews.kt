package com.example.workoutbuddy.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.text.TextPaint
import android.text.TextUtils
import android.text.format.DateFormat
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import com.example.workoutbuddy.R
import com.example.workoutbuddy.WorkoutApplication
import com.example.workoutbuddy.data.Appearance
import com.example.workoutbuddy.theme.WarmColors
import com.example.workoutbuddy.theme.WorkoutType
import com.example.workoutbuddy.theme.warmColors
import com.example.workoutbuddy.ui.screens.count
import java.util.Date
import kotlin.math.ceil

// Draws the widgets. They live in the home screen app, which can only show simple views and not the
// app's font, so every shape and word is a white picture that is tinted here with the app's own
// colours. Only running timers are text, as they have to tick without the app.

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

/** The room a widget has while the phone is upright, in dp. One cell high and two wide is the usual. */
private class Room(options: Bundle?) {
    val width = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)?.takeIf { it > 0 } ?: 126
    val height = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)?.takeIf { it > 0 } ?: 97

    /** Words get smaller in a cell that is lower than three lines. */
    val scale = (height / 80f).coerceIn(0.6f, 1f)

    /** Beside the margins of the text. */
    val line = width - 26f
    /** What the dial leaves free next to it. It is as high as three fifths of the widget. */
    val besideDial = maxOf(line - minOf(height * 0.6f, width.toFloat()) * 0.72f, 58f)
}

private class Words(private val context: Context, private val views: RemoteViews, scale: Float) {
    private val metrics = context.resources.displayMetrics
    private val dp = metrics.density * scale
    private val bold = font(R.font.gabarito_bold, Typeface.DEFAULT_BOLD)
    private val medium = font(R.font.gabarito_medium, Typeface.DEFAULT)

    private fun font(id: Int, other: Typeface) = try {
        ResourcesCompat.getFont(context, id) ?: other
    } catch (_: Resources.NotFoundException) {
        other
    }

    /** Draws [text] up to [size] dp high, smaller if it is wider than [width], and cut off if even [smallest] is. */
    fun write(id: Int, text: String, size: Float, width: Float, isBold: Boolean = true, smallest: Float = size * 0.8f) {
        views.show(id, text.isNotEmpty())
        if (text.isEmpty()) return
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = android.graphics.Color.WHITE
            typeface = if (isBold) bold else medium
            textSize = size * dp
        }
        val room = width * metrics.density
        paint.textSize = (size * dp * room / paint.measureText(text)).coerceIn(smallest * dp, size * dp)
        val shown = TextUtils.ellipsize(text, paint, room, TextUtils.TruncateAt.END).toString()
        val line = paint.fontMetrics
        val bitmap = createBitmap(ceil(paint.measureText(shown)).toInt().coerceAtLeast(1), ceil(line.descent - line.ascent).toInt().coerceAtLeast(1))
        bitmap.density = metrics.densityDpi
        Canvas(bitmap).drawText(shown, 0f, -line.ascent, paint)
        views.setImageViewBitmap(id, bitmap)
    }
}

/** Below this height there is no room for a line under the time as well as buttons. */
private const val ROOMY_HEIGHT_DP = 140
/** Below this height there is no room for what the timer is for either. */
private const val LABEL_HEIGHT_DP = 90

private const val BIG_DP = 28f

internal fun workoutViews(app: WorkoutApplication, face: WorkoutFace, options: Bundle?): RemoteViews {
    val views = RemoteViews(app.packageName, R.layout.widget_workout)
    val paint = Painter(app, views, app.settings.appearance.value)
    val room = Room(options)
    val words = Words(app, views, room.scale)
    val isTimer = face.label != null
    views.fitWords(app, room)
    val line = if (face.dial != null) room.besideDial else room.line

    paint.tint(R.id.widget_back) { it.type(face.type).fill }
    listOf(R.id.widget_label, R.id.widget_big, R.id.widget_small, R.id.widget_strong, R.id.widget_track, R.id.widget_arc)
        .forEach { id -> paint.tint(id) { it.type(face.type).onFill } }
    listOf(R.id.widget_countdown, R.id.widget_strong_countdown).forEach { id -> paint.text(id) { it.type(face.type).onFill } }

    words.write(R.id.widget_label, face.label.orEmpty().takeIf { room.height >= LABEL_HEIGHT_DP }.orEmpty(), 14f, room.line, isBold = false)
    words.write(R.id.widget_big, face.big, BIG_DP, room.line, smallest = 18f)
    words.write(R.id.widget_small, face.small.takeIf { face.buttons.isEmpty() || room.height >= ROOMY_HEIGHT_DP }.orEmpty(), 14f, line, isBold = false)
    words.write(R.id.widget_strong, face.strong.takeIf { face.countdownTo == null }.orEmpty(), 16f, line)
    views.countdown(R.id.widget_countdown, face.countdownTo.takeIf { isTimer })
    views.countdown(R.id.widget_strong_countdown, face.countdownTo.takeIf { !isTimer })
    views.dial(face.dial, R.drawable.widget_dumbbell, app)

    views.show(R.id.widget_buttons, face.buttons.isNotEmpty())
    val (quiet, main) = face.buttons.takeIf { it.size == 2 } ?: listOf(null, null)
    if (quiet != null && main != null) {
        val half = room.width / 2f - 20
        words.write(R.id.widget_quiet_text, quiet.label, 14f, half, smallest = 10f)
        words.write(R.id.widget_main_text, main.label, 14f, half, smallest = 10f)
        views.setContentDescription(R.id.widget_quiet, quiet.label)
        views.setContentDescription(R.id.widget_main, main.label)
        paint.tint(R.id.widget_quiet_back) { it.type(face.type).onFill }
        views.setInt(R.id.widget_quiet_back, "setImageAlpha", 40)
        paint.tint(R.id.widget_quiet_text) { it.type(face.type).onFill }
        paint.tint(R.id.widget_main_back) { it.type(face.type).onFill }
        paint.tint(R.id.widget_main_text) { it.type(face.type).fill }
        views.setOnClickPendingIntent(R.id.widget_quiet, buttonIntent(app, quiet))
        views.setOnClickPendingIntent(R.id.widget_main, buttonIntent(app, main))
    }
    // With buttons or a countdown the parts speak for themselves.
    views.setContentDescription(R.id.widget_words, face.spoken ?: listOfNotNull(face.label, face.big, face.small).filter { it.isNotEmpty() }.joinToString(", "))
    views.setOnClickPendingIntent(android.R.id.background, openAppIntent(app, showSteps = false))
    return views
}

/** Moves the words up in a low widget, so that the last line fits. */
private fun RemoteViews.fitWords(context: Context, room: Room) {
    fun px(dp: Int) = (dp * context.resources.displayMetrics.density).toInt()
    setViewPadding(R.id.widget_words, px(14), px(if (room.height < LABEL_HEIGHT_DP) 3 else 10), px(8), 0)
}

/** Counts down to [until] by itself, or isn't there. */
private fun RemoteViews.countdown(id: Int, until: Long?) {
    show(id, until != null)
    setChronometerCountDown(id, true)
    setChronometer(id, SystemClock.elapsedRealtime() + (until?.minus(System.currentTimeMillis()) ?: 0), null, until != null)
}

private fun buttonIntent(context: Context, button: WidgetButton): PendingIntent = PendingIntent.getBroadcast(
    context, 0, Intent(context, WidgetReceiver::class.java).setAction(button.name), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
)

internal fun stepsViews(app: WorkoutApplication, face: StepsFace, options: Bundle?): RemoteViews {
    val views = RemoteViews(app.packageName, R.layout.widget_steps)
    val paint = Painter(app, views, app.settings.appearance.value)
    val room = Room(options)
    val words = Words(app, views, room.scale)
    val message = face.message
    views.fitWords(app, room)
    paint.tint(R.id.widget_back) { it.surface }
    listOf(R.id.widget_big, R.id.widget_strong).forEach { id -> paint.tint(id) { it.ink } }
    paint.tint(R.id.widget_small) { it.muted }
    // The app's purple, in the shade that stands out from the background.
    listOf(R.id.widget_track, R.id.widget_arc).forEach { id -> paint.tint(id) { (if (it.isDark) Light else Dark).type(WorkoutType.FULL_BODY).fill } }

    views.dial(if (message == null) face.fraction else null, R.drawable.widget_steps_icon, app)
    val spoken = if (message != null) {
        words.write(R.id.widget_big, message, BIG_DP, room.line, smallest = 18f)
        words.write(R.id.widget_small, face.hint, 14f, room.line, isBold = false)
        words.write(R.id.widget_strong, "", 16f, room.line)
        "$message. ${face.hint}"
    } else {
        val total = count(face.total)
        val at = face.readAt?.let { "at ${DateFormat.getTimeFormat(app).format(Date(it))}" }
        words.write(R.id.widget_big, total, BIG_DP, room.line, smallest = 18f)
        words.write(R.id.widget_small, if (face.isGoalMet) "goal" else at ?: "steps", 14f, room.besideDial, isBold = false, smallest = 10f)
        words.write(R.id.widget_strong, face.share, 16f, room.besideDial, smallest = 12f)
        listOfNotNull("$total of ${count(face.goal)} steps", at).joinToString(" ")
    }
    views.setContentDescription(android.R.id.background, spoken)
    views.setOnClickPendingIntent(android.R.id.background, if (face.needsSetup) stepsSetupIntent(app) else openAppIntent(app, showSteps = true))
    return views
}

private fun stepsSetupIntent(context: Context): PendingIntent = PendingIntent.getActivity(
    context, 2, Intent(context, StepsWidgetActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
)

// --- The dial in the bottom corner ---

private const val DIAL_PX = 360
private const val TRACK_ALPHA = 42

/** Fills the dial to [fraction], with [icon] inside it. Null hides it. */
private fun RemoteViews.dial(fraction: Float?, icon: Int, context: Context) {
    show(R.id.widget_dial, fraction != null)
    if (fraction == null) return
    setImageViewBitmap(R.id.widget_track, dialPicture(1f))
    setInt(R.id.widget_track, "setImageAlpha", TRACK_ALPHA)
    setImageViewBitmap(R.id.widget_arc, dialPicture(fraction, ContextCompat.getDrawable(context, icon)))
}

/** A quarter of a white ring around the bottom right corner, filled from the bottom. */
private fun dialPicture(fraction: Float, icon: Drawable? = null): Bitmap {
    val bitmap = createBitmap(DIAL_PX, DIAL_PX)
    val canvas = Canvas(bitmap)
    val width = DIAL_PX * 0.22f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = width
    }
    val radius = DIAL_PX - width / 2 - 1
    val circle = RectF(DIAL_PX - radius, DIAL_PX - radius, DIAL_PX + radius, DIAL_PX + radius)
    if (fraction > 0f) canvas.drawArc(circle, 180f, 90f * fraction.coerceAtMost(1f), false, paint)
    icon?.mutate()?.run {
        setTint(android.graphics.Color.WHITE)
        setBounds((DIAL_PX * 0.43f).toInt(), (DIAL_PX * 0.42f).toInt(), (DIAL_PX * 0.87f).toInt(), (DIAL_PX * 0.86f).toInt())
        draw(canvas)
    }
    return bitmap
}
