package com.example.workoutbuddy.plan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PlanScheduleTest {

    private val hour = 3_600_000L

    private fun everySetup() = sequence {
        for (goal in PlanGoal.entries) for (days in 2..6) for (split in PlanSplit.entries) for (weeks in listOf(6, 8, 12)) {
            yield(PlanSetup(goal, days, split, weeks))
        }
    }

    @Test
    fun everyPlanRunsToItsEndWithRealChoices() {
        for (setup in everySetup()) repeat(5) { seed ->
            val rng = Random(seed)
            val queue = PlanSchedule.workouts(setup).toMutableList()
            assertEquals(setup.daysPerWeek * setup.weeks, queue.size)
            while (queue.isNotEmpty()) {
                val choices = PlanSchedule.choices(queue.withIndex().toList()) { it.value }
                assertEquals("$setup", choices.size, choices.map { it.value }.distinct().size)
                assertEquals("$setup", 0, choices.first().index)
                assertEquals("$setup", minOf(3, queue.distinct().size), choices.size)
                queue.removeAt(choices.random(rng).index)
            }
        }
    }

    @Test
    fun theOrderFitsTheDays() {
        fun start(days: Int, goal: PlanGoal = PlanGoal.STRENGTH, split: PlanSplit = PlanSplit.RECOMMENDED) =
            PlanSchedule.workouts(PlanSetup(goal, days, split)).take(5)
        assertEquals(listOf(PlanKind.PUSH, PlanKind.LOWER, PlanKind.PULL, PlanKind.FULL, PlanKind.PUSH), start(4))
        assertEquals(listOf(PlanKind.PUSH, PlanKind.PULL, PlanKind.LOWER, PlanKind.UPPER, PlanKind.LOWER), start(5))
        assertEquals(listOf(PlanKind.FULL_LEGS, PlanKind.FULL_PUSH, PlanKind.FULL_PULL), start(3).take(3))
        assertEquals(listOf(PlanKind.PUSH, PlanKind.PULL, PlanKind.LOWER), start(3, split = PlanSplit.PUSH_PULL_LOWER).take(3))
        assertEquals(PlanKind.CARDIO, start(3, goal = PlanGoal.STAMINA)[1])
    }

    @Test
    fun countdownWaitsForBothMusclesAndSpacing() {
        val last = 1_000 * 24 * hour
        fun ready(days: Int, fatigue: Map<String, MuscleFatigue> = emptyMap()) =
            (PlanSchedule.readyAt(PlanKind.PUSH, fatigue, last, days) - last) / hour
        assertEquals(listOf(72L, 44L, 30L, 21L, 20L), (2..6).map { ready(it) })

        val tiredChest = mapOf("Chest" to MuscleFatigue(70.0, last))
        assertEquals(60L, ready(5, tiredChest))
        assertEquals(72L, ready(2, tiredChest))
        // Muscles this workout isn't about don't hold it up.
        assertEquals(44L, ready(3, mapOf("Quads" to MuscleFatigue(100.0, last))))
    }

    @Test
    fun aNewPlanIsReadyStraightAway() {
        assertTrue(PlanSchedule.readyAt(PlanKind.LOWER, emptyMap(), null, 3) <= 0L)
    }
}
