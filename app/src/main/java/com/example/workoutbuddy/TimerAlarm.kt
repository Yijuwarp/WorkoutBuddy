package com.example.workoutbuddy

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/** The notification at the end of a rest or a timed exercise while the app is closed. There is at most one of each. */
object TimerAlarm {
    private fun id(isRest: Boolean) = if (isRest) 1001 else 1002

    fun scheduleRest(context: Context, exerciseName: String, endsAt: Long) =
        schedule(context, "Rest Complete!", "Time for your next set of $exerciseName!", endsAt, isRest = true)

    fun scheduleExercise(context: Context, exerciseName: String?, endsAt: Long) =
        schedule(context, "Timer Complete!", "${exerciseName ?: "Cardio"} set complete!", endsAt, isRest = false)

    private fun schedule(context: Context, title: String, message: String, endsAt: Long, isRest: Boolean) {
        val intent = Intent(context, TimerExpiredReceiver::class.java).apply {
            putExtra("title", title)
            putExtra("message", message)
            putExtra("isRest", isRest)
        }
        val atEnd = broadcast(context, intent, isRest)
        val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()) {
                // setAlarmClock is the one exact alarm Doze never defers or rate-limits, so
                // back-to-back rest timers still fire on time with the screen off.
                val showIntent = PendingIntent.getActivity(
                    context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                alarms.setAlarmClock(AlarmManager.AlarmClockInfo(endsAt, showIntent), atEnd)
            } else {
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endsAt, atEnd)
            }
        } catch (_: SecurityException) {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endsAt, atEnd)
        }
    }

    /** Also takes away a notification that is already showing. */
    fun cancel(context: Context, isRest: Boolean) {
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
            .cancel(broadcast(context, Intent(context, TimerExpiredReceiver::class.java), isRest))
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(id(isRest))
    }

    private fun broadcast(context: Context, intent: Intent, isRest: Boolean) =
        PendingIntent.getBroadcast(context, id(isRest), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}
