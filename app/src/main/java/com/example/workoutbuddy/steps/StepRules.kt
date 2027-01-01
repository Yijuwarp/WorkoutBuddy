package com.example.workoutbuddy.steps

import com.example.workoutbuddy.data.database.StepDayEntity
import com.example.workoutbuddy.data.database.UserProfileEntity
import com.example.workoutbuddy.viewmodel.WorkoutProgressionHelper
import java.util.TimeZone
import kotlin.math.roundToInt

/** How many days, today included, are read again and can be corrected. */
const val RECENT_DAYS = 7

/** How far back steps are read when counting is turned on. Health Connect allows 30 days. */
const val HISTORY_DAYS = 30

const val MAX_DAY_STEPS = 100_000

/** The daily goal, which follows what the user usually walks. */
object StepGoal {
    const val STARTING = 6_000
    const val LOWEST = 4_000
    const val HIGHEST = 10_000
    const val WEEKLY_CHANGE = 500
    const val WINDOW_DAYS = 14
    const val DAYS_NEEDED = 7
    const val PUSH = 1.1

    /**
     * The next goal from the [totals] of the last [WINDOW_DAYS] days, leaving out days nothing is
     * known about. [own] is the goal last worked out from the user's steps, if there is one.
     * Null when there are too few days to go by.
     */
    fun next(totals: List<Int>, own: Int?): Int? {
        if (totals.size < DAYS_NEEDED) return null
        val goal = ((median(totals) * PUSH / 100).roundToInt() * 100).coerceIn(LOWEST, HIGHEST)
        return if (own == null) goal else goal.coerceIn(own - WEEKLY_CHANGE, own + WEEKLY_CHANGE)
    }

    // The typical day. An average would be thrown off by one long hike.
    private fun median(values: List<Int>): Double {
        val sorted = values.sorted()
        return (sorted[(sorted.size - 1) / 2] + sorted[sorted.size / 2]) / 2.0
    }
}

/** What changed after reaching goals: the profile with its new score, and the days to save. */
data class StepAwards(val profile: UserProfileEntity, val days: List<StepDayEntity>)

object StepRules {
    const val STAMINA_PER_GOAL = 0.3

    /**
     * Brings the saved days up to date with newly read [counts], and gives every day since counting
     * was turned on ([since]) a goal. Goals change on Mondays, worked out in order for missed weeks.
     * [fromWalks] are the steps of timed walks the source missed, for every day it is known for.
     */
    fun updateDays(
        saved: List<StepDayEntity>,
        counts: Map<Long, Int>,
        since: Long,
        today: Long,
        fromWalks: Map<Long, Int> = emptyMap()
    ): List<StepDayEntity> {
        val days = saved.associateBy { it.day }.toSortedMap()
        counts.forEach { (day, count) -> days[day] = (days[day] ?: StepDayEntity(day)).copy(counted = count) }
        fromWalks.forEach { (day, count) -> if (count > 0 || day in days) days[day] = (days[day] ?: StepDayEntity(day)).copy(fromWalks = count) }

        for (day in since..today) {
            val current = days[day] ?: StepDayEntity(day)
            if (current.goal > 0) continue
            val before = days.headMap(day).values.lastOrNull { it.goal > 0 }
            val next = if (day != since && !StepCalendar.isMonday(day)) null else StepGoal.next(
                totals = (day - StepGoal.WINDOW_DAYS until day).mapNotNull { days[it]?.total },
                own = before?.takeIf { it.isOwnGoal }?.goal
            )
            days[day] = current.copy(
                goal = next ?: before?.goal ?: StepGoal.STARTING,
                isOwnGoal = next != null || before?.isOwnGoal == true
            )
        }
        // Steps from before counting was turned on had no goal. They are shown against the first one.
        val first = days[since]?.goal ?: return days.values.toList()
        return days.values.map { if (it.goal > 0) it else it.copy(goal = first) }
    }

    /**
     * Counts goals reached since counting was turned on that weren't counted before. Each adds
     * stamina and restarts the clock that lowers it, in date order so that the score only drops for
     * the gaps in between. [enduranceDays] are days with cardio or a hold, which already raised it.
     */
    fun award(
        profile: UserProfileEntity,
        days: List<StepDayEntity>,
        enduranceDays: Set<Long>,
        since: Long,
        now: Long,
        zone: TimeZone = TimeZone.getDefault()
    ): StepAwards {
        val today = StepCalendar.dayOf(now, zone)
        var updated = profile
        val reached = days.filter { it.day in since..today && it.reachedAt == null && it.goal > 0 && (it.total ?: 0) >= it.goal }
            .sortedBy { it.day }
            .map { day ->
                val at = if (day.day == today) now else StepCalendar.startOf(day.day + 1, zone) - 1
                if (day.day in enduranceDays) return@map day.copy(reachedAt = at)
                updated = WorkoutProgressionHelper.applyScoreDecay(updated, at).let {
                    it.copy(
                        staminaScore = (it.staminaScore + STAMINA_PER_GOAL).coerceAtMost(999.0),
                        lastStaminaActivityAt = maxOf(it.lastStaminaActivityAt, at)
                    )
                }
                day.copy(reachedAt = at, staminaGiven = STAMINA_PER_GOAL)
            }
        return StepAwards(updated, reached)
    }
}
