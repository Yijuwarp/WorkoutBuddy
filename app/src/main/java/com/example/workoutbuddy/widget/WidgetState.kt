package com.example.workoutbuddy.widget

// What the home screen widgets need to know when the app isn't running. Saved in AppSettings.

/** A timer that was running when the app went to the background. */
data class WidgetTimer(
    val kind: Kind,
    val exerciseId: Int,
    val endsAt: Long = 0,
    /** Seconds left of a paused timer. */
    val pausedSeconds: Int? = null
) {
    enum class Kind {
        REST, EXERCISE,
        /** A timed walk is done, and its numbers wait to be checked. */
        CHECK
    }

    fun encode() = listOf(kind.name, exerciseId, endsAt, pausedSeconds ?: "").joinToString(";")

    companion object {
        fun decode(text: String): WidgetTimer? = try {
            val (kind, exerciseId, endsAt, paused) = text.split(";")
            WidgetTimer(Kind.valueOf(kind), exerciseId.toInt(), endsAt.toLong(), paused.toIntOrNull())
        } catch (_: Exception) {
            null
        }
    }
}

/** The last known steps of [day], read at [readAt]. */
data class WidgetSteps(val day: Long, val total: Int, val goal: Int, val readAt: Long) {

    fun encode() = listOf(day, total, goal, readAt).joinToString(";")

    companion object {
        fun decode(text: String): WidgetSteps? = try {
            val (day, total, goal, readAt) = text.split(";")
            WidgetSteps(day.toLong(), total.toInt(), goal.toInt(), readAt.toLong())
        } catch (_: Exception) {
            null
        }
    }
}

/** The buttons under a running timer. */
enum class WidgetButton(val label: String) { MORE_REST("+15s"), SKIP_REST("Skip"), PAUSE("Pause"), RESUME("Resume"), DONE("Done") }
