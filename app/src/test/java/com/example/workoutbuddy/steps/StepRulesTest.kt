package com.example.workoutbuddy.steps

import com.example.workoutbuddy.data.database.StepDayEntity
import com.example.workoutbuddy.data.database.UserProfileEntity
import com.example.workoutbuddy.viewmodel.WorkoutProgressionHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone

class StepRulesTest {

    private val utc = TimeZone.getTimeZone("UTC")
    private val monday = LocalDate.of(2026, 11, 2).toEpochDay()

    private fun days(vararg totals: Pair<Long, Int?>, goal: Int = 6000) = totals.map { (day, total) -> StepDayEntity(day, counted = total, goal = goal) }
    private fun counts(from: Long, to: Long, count: Int) = (from..to).associateWith { count }
    private fun update(saved: List<StepDayEntity>, counts: Map<Long, Int>, since: Long, today: Long) =
        StepRules.updateDays(saved, counts, since, today).associateBy { it.day }

    // --- Calendar ---

    @Test
    fun daysMatchTheLocalCalendarEverywhere() {
        for (id in listOf("UTC", "Asia/Kolkata", "America/New_York", "Australia/Lord_Howe", "Pacific/Auckland", "America/Sao_Paulo")) {
            val zone = TimeZone.getTimeZone(id)
            for (day in monday - 400..monday + 400) {
                val date = LocalDate.ofEpochDay(day)
                val start = date.atStartOfDay(ZoneId.of(id)).toInstant().toEpochMilli()
                assertEquals("$id $date", start, StepCalendar.startOf(day, zone))
                assertEquals("$id $date", day, StepCalendar.dayOf(start, zone))
                assertEquals("$id $date", day - 1, StepCalendar.dayOf(start - 1, zone))
                assertEquals(date.dayOfWeek == DayOfWeek.MONDAY, StepCalendar.isMonday(day))
            }
        }
    }

    // --- Goal ---

    @Test
    fun goalIsTenPercentAboveTheTypicalDay() {
        assertEquals(5500, StepGoal.next(List(14) { 5000 }, null))
        // One long hike doesn't change what is typical.
        assertEquals(5500, StepGoal.next(List(13) { 5000 } + 40_000, null))
        assertEquals(6100, StepGoal.next(listOf(5000, 5000, 5000, 5000, 6000, 6000, 6000, 6000), null)) // 6050
    }

    @Test
    fun goalStaysWithinItsLimits() {
        assertEquals(StepGoal.LOWEST, StepGoal.next(List(14) { 1000 }, null))
        assertEquals(StepGoal.HIGHEST, StepGoal.next(List(14) { 15_000 }, null))
        assertEquals(7500, StepGoal.next(List(14) { 9000 }, own = 7000))
        assertEquals(6500, StepGoal.next(List(14) { 1000 }, own = 7000))
        assertNull(StepGoal.next(List(6) { 8000 }, own = null))
    }

    @Test
    fun startsAtSixThousandAndGetsItsOwnGoalOnTheMondayAfterAWeek() {
        val since = monday + 2 // a Wednesday
        val rows = update(emptyList(), counts(since, monday + 14, 8000), since, monday + 14)
        // Five days by the first Monday is too few.
        (since..monday + 13).forEach { assertEquals(6000, rows.getValue(it).goal) }
        // The first own goal may move further than 500.
        assertEquals(8800, rows.getValue(monday + 14).goal)
        assertTrue(rows.getValue(monday + 14).isOwnGoal)
    }

    @Test
    fun earlierStepsGiveAnOwnGoalStraightAway() {
        val since = monday + 3
        val rows = update(emptyList(), counts(since - 29, since, 7000), since, since)
        assertEquals(7700, rows.getValue(since).goal)
        assertEquals("earlier days are shown against the first goal", 7700, rows.getValue(since - 10).goal)
        assertEquals("the goal changes on Mondays only", 7700, update(rows.values.toList(), mapOf(since + 1 to 20_000), since, since + 3).getValue(since + 3).goal)
    }

    @Test
    fun missedMondaysAreWorkedOutInOrder() {
        val since = monday
        val first = update(emptyList(), counts(since - 14, since, 9000), since, since)
        assertEquals(9900, first.getValue(since).goal)
        val rows = update(first.values.toList(), counts(since, since + 22, 4000), since, since + 22)
        assertEquals(listOf(9900, 9400, 8900, 8400), listOf(0, 7, 14, 21).map { rows.getValue(since + it).goal })
        assertEquals("a day keeps the goal it had", 9900, rows.getValue(since + 6).goal)
    }

    @Test
    fun unknownDaysAreSkippedAndTodayIsNotCounted() {
        val since = monday - 14
        val known = counts(since, since + 6, 8000)
        val rows = update(emptyList(), known + (monday to 50_000), since, monday)
        assertNull(rows.getValue(monday - 1).total)
        assertEquals(8800, rows.getValue(monday).goal)
    }

    @Test
    fun correctionsSurviveNewCounts() {
        val saved = listOf(StepDayEntity(monday, counted = 1000, correction = 500, goal = 6000))
        assertEquals(2500, update(saved, mapOf(monday to 2000), monday, monday).getValue(monday).total)
        assertEquals(0, StepDayEntity(monday, counted = 300, correction = -500).total)
        assertEquals("nothing read keeps what was saved", 1500, update(saved, emptyMap(), monday, monday).getValue(monday).total)
    }

    // --- Stamina ---

    private fun at(day: Long, hour: Int = 12) = day * MS_PER_DAY + hour * 3_600_000L
    private fun profile(stamina: Double, lastActivity: Long) = UserProfileEntity(
        nickname = "Sam", age = 25, height = 175.0, weight = 70.0, gender = "Male", strengthScore = 100.0, staminaScore = stamina,
        lastStrengthActivityAt = lastActivity, lastStaminaActivityAt = lastActivity, lastStrengthDecayAt = lastActivity, lastStaminaDecayAt = lastActivity
    )
    private fun award(profile: UserProfileEntity, days: List<StepDayEntity>, now: Long, endurance: Set<Long> = emptySet(), since: Long = monday) =
        StepRules.award(profile, days, endurance, since, now, utc)

    @Test
    fun reachingTheGoalAddsStaminaOnceAndRestartsTheClock() {
        val now = at(monday)
        val result = award(profile(150.0, at(monday - 3)), days(monday to 6000), now)
        assertEquals(150.3, result.profile.staminaScore, 1e-9)
        assertEquals(now, result.profile.lastStaminaActivityAt)
        assertEquals("strength keeps its own clock", at(monday - 3), result.profile.lastStrengthActivityAt)
        assertEquals(0.3, result.days.single().staminaGiven, 0.0)

        assertTrue(award(result.profile, result.days, now + 1000).days.isEmpty())
        // Taking steps away later doesn't take the stamina back, or let it be earned again.
        val lower = result.days.single().copy(correction = -3000)
        assertTrue(award(result.profile, listOf(lower), now + 2000).days.isEmpty())
        assertTrue(lower.isReached)
    }

    @Test
    fun shortOfTheGoalOrBeforeTurningOnEarnsNothing() {
        val p = profile(150.0, at(monday))
        assertTrue(award(p, days(monday to 5999, monday - 1 to 20_000), at(monday)).days.isEmpty())
    }

    @Test
    fun cardioThatDayEarnsNothingMore() {
        val p = profile(150.0, at(monday))
        val result = award(p, days(monday to 9000), at(monday), endurance = setOf(monday))
        assertEquals(p, result.profile)
        assertEquals(0.0, result.days.single().staminaGiven, 0.0)
        assertTrue("and can't be earned later either", result.days.single().reachedAt != null)
    }

    @Test
    fun missedDaysAreSettledInOrderSoGoalDaysHoldTheDropBack() {
        val start = at(monday, 0)
        val p = profile(150.0, start)
        val now = at(monday + 12)
        // Goals on days 4 and 8: never more than five days apart, so nothing drops.
        val active = award(p, days(monday + 8 to 7000, monday + 4 to 7000), now)
        val settled = WorkoutProgressionHelper.applyScoreDecay(active.profile, now)
        assertEquals(150.6, settled.staminaScore, 1e-9)
        assertTrue(settled.strengthScore <= 100.0)

        // Without them it does.
        assertTrue(WorkoutProgressionHelper.applyScoreDecay(p, now).staminaScore < 145.0)

        // A goal after a long gap comes too late for the days that were lost before it.
        val late = award(p, days(monday + 10 to 7000), now)
        val lost = WorkoutProgressionHelper.applyScoreDecay(p, StepCalendar.startOf(monday + 11, utc) - 1).staminaScore
        assertEquals(lost + 0.3, late.profile.staminaScore, 1e-9)
    }

    @Test
    fun aLateCorrectionDoesNotGiveBackWhatDroppedOrMoveTheClockBack() {
        val now = at(monday + 9)
        val dropped = WorkoutProgressionHelper.applyScoreDecay(profile(150.0, at(monday, 0)), now)
        val result = award(dropped, days(monday + 5 to 7000), now)
        assertEquals(dropped.staminaScore + 0.3, result.profile.staminaScore, 1e-9)

        val trainedToday = dropped.copy(lastStaminaActivityAt = now)
        assertEquals(now, award(trainedToday, days(monday + 5 to 7000), now).profile.lastStaminaActivityAt)
    }

    // --- Sources ---

    @Test
    fun picksTheSourcesThePhoneHas() {
        fun sources(status: HealthConnectStatus, counts: Boolean, phone: Boolean) = sourcesFor(StepDevice(status, counts, phone))
        val hc = StepSourceId.HEALTH_CONNECT
        val phone = StepSourceId.PHONE
        assertEquals(listOf(hc), sources(HealthConnectStatus.READY, counts = true, phone = true))
        assertEquals(listOf(hc, phone), sources(HealthConnectStatus.READY, counts = false, phone = true))
        assertEquals(listOf(hc), sources(HealthConnectStatus.READY, counts = false, phone = false))
        for (status in HealthConnectStatus.entries - HealthConnectStatus.READY) {
            assertEquals(listOf(phone), sources(status, counts = false, phone = true))
            assertEquals(emptyList<StepSourceId>(), sources(status, counts = true, phone = false))
        }
        assertFalse(StepSources({ StepDevice(HealthConnectStatus.UNAVAILABLE, false, false) }, emptyMap()).isSupported)
    }
}
