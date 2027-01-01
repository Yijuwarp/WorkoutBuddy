package com.example.workoutbuddy.steps

/**
 * Keeps today's steps moving between reads. The sources run a minute or so behind, so steps the
 * sensor saw since are shown on top of them until the source has them too. Only for showing:
 * what is saved, and what the goal earns, always comes from the sources.
 */
class TodayLead {
    private var day = 0L
    private var source: Int? = null
    private var shown = 0
    private var lastTotal: Long? = null
    private var track = StepTrack(0)

    /** The source now says [steps] for [day]. */
    fun onRead(day: Long, steps: Int, now: Long) {
        if (day != this.day || source == null) shown = steps
        this.day = day
        source = steps
        limit(now)
    }

    /** The sensor's count since the phone was started. */
    fun onTotal(time: Long, total: Long, now: Long) {
        val last = lastTotal
        lastTotal = total
        if (last != null && total < last) track = StepTrack(0)
        // The first number has the time of the last step, which can be hours ago.
        track.add(if (last == null) now else time, total)
        // Steps from before midnight must not land on the new day, which starts with a read.
        if (last == null || total < last || source == null || StepCalendar.dayOf(now) != day) return
        shown += (total - last).toInt()
        limit(now)
    }

    // A source that still doesn't have steps after a while isn't going to count them, so it wins.
    private fun limit(now: Long) {
        val steps = source ?: return
        track.forgetBefore(now - LONGEST_DELAY_MS)
        val recent = track.between(now - LONGEST_DELAY_MS, now) ?: 0
        shown = shown.coerceIn(steps, steps + recent)
    }

    /** Steps on [day] the source doesn't have yet. */
    fun on(day: Long): Int = if (day == this.day) shown - (source ?: shown) else 0

    private companion object {
        const val LONGEST_DELAY_MS = 10 * 60_000L
    }
}
