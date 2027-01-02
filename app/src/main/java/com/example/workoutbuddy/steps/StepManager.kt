package com.example.workoutbuddy.steps

import com.example.workoutbuddy.data.AppSettings
import com.example.workoutbuddy.data.StepsChoice
import com.example.workoutbuddy.data.WorkoutRepository
import com.example.workoutbuddy.data.database.StepDayEntity
import com.example.workoutbuddy.data.database.UserProfileEntity
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class StepsStatus {
    /** This phone has no way to count steps, so nothing about them is shown. */
    UNSUPPORTED,
    /** Never asked. */
    NOT_ASKED,
    OFF,
    ON,
    /** Turned on, but no longer allowed to read anything. */
    PAUSED
}

/** Everything the screens show about steps. */
data class StepsState(
    val status: StepsStatus,
    /** The last [RECENT_DAYS] days, today last. Empty unless steps are on. */
    val days: List<StepDayEntity> = emptyList(),
    val healthConnect: HealthConnectStatus = HealthConnectStatus.UNAVAILABLE,
    /** Counting is on, but there has been nothing for days. */
    val isQuiet: Boolean = false,
    /** Counting is on, but today's steps wait for the source because the sensor isn't allowed. */
    val isLiveMissing: Boolean = false
) {
    val today: StepDayEntity? get() = days.lastOrNull()
}

val StepDayEntity.isReached: Boolean get() = reachedAt != null || (goal > 0 && (total ?: 0) >= goal)

/** Keeps the user's steps: turning them on, reading them, and what reaching the goal earns. */
class StepManager(
    private val repository: WorkoutRepository,
    private val settings: AppSettings,
    val sources: StepSources,
    private val live: LiveSteps
) {

    private val _state = MutableStateFlow<StepsState?>(null)
    /** Null until first loaded. */
    val state: StateFlow<StepsState?> = _state

    private val lead = TodayLead()
    private var saved: StepsState? = null

    private val needsLive: Boolean get() = live.isAvailable && !live.isAllowed

    /**
     * What still has to be asked for, in order. The sensor comes last, and only once there are
     * steps to read: it makes today's number move while walking, but counting works without it.
     */
    suspend fun missing(): List<StepSourceId> {
        val missing = sources.missing()
        return if (needsLive && StepSourceId.PHONE !in missing && sources.allowed().isNotEmpty()) missing + StepSourceId.PHONE else missing
    }

    /** Counts today's steps as they happen, where the phone allows it. Only while they are on screen. */
    fun watchToday() {
        if (!isOn || !live.isAvailable || !live.isAllowed) return
        live.listen { time, total ->
            lead.onTotal(time, total, System.currentTimeMillis())
            publish()
        }
    }

    fun stopWatchingToday() = live.stop()

    private fun publish() {
        val state = saved ?: return
        val today = state.today
        val ahead = today?.let { lead.on(it.day) } ?: 0
        _state.value = if (today == null || ahead == 0) state
            else state.copy(days = state.days.dropLast(1) + today.copy(counted = (today.counted ?: 0) + ahead))
    }

    private val isOn: Boolean get() = settings.stepsChoice == StepsChoice.ON

    /** Reads new steps and brings the days up to date. Keeps what was saved when nothing can be read. */
    suspend fun refresh(now: Long = System.currentTimeMillis()) {
        if (isOn) {
            val today = StepCalendar.dayOf(now)
            val recent = today - RECENT_DAYS + 1
            // The day of the last read may have gone on after it, however long ago that was.
            val from = minOf(recent, settings.stepsReadDay).coerceAtLeast(today - HISTORY_DAYS + 1)
            val (counts, fromWalks) = coroutineScope {
                val walks = async { stepsOnlyFromWalks(recent..today) }
                sources.read(from..today) to walks.await()
            }
            val saved = savedDays(today)
            // Without any steps the first goal would be a guess, so wait for a read that works.
            if (counts != null || saved.any { it.day >= settings.stepsSince }) {
                val days = StepRules.updateDays(saved, counts.orEmpty(), settings.stepsSince, today, fromWalks)
                repository.saveStepDays(days - saved.toSet())
            }
            if (counts != null) settings.stepsReadDay = today
        }
        updateState(now)
    }

    /**
     * Steps of timed walks that the source doesn't have, by day, such as on a treadmill with the
     * phone put away. Empty when that can't be told now.
     */
    private suspend fun stepsOnlyFromWalks(days: LongRange): Map<Long, Int> {
        val walks = repository.getTimedWalks(StepCalendar.startOf(days.first))
        val counted = sources.readDuring(walks.map { it.walkStartedAt!!..it.walkEndedAt!! }) ?: return emptyMap()
        val missed = walks.zip(counted) { walk, count -> StepCalendar.dayOf(walk.walkStartedAt!!) to (walk.steps!! - count).coerceAtLeast(0) }
            .groupBy({ it.first }, { it.second })
        return days.associateWith { missed[it]?.sum() ?: 0 }
    }

    /** What the sources counted during these times, or null when they can't be read. */
    suspend fun stepsDuring(times: List<LongRange>): Int? = sources.readDuring(times)?.sum()

    /** What reaching goals adds to [profile]. Nothing is saved: see [markAwarded]. */
    suspend fun awards(profile: UserProfileEntity, now: Long): StepAwards {
        if (!isOn) return StepAwards(profile, emptyList())
        val since = maxOf(settings.stepsSince, StepCalendar.dayOf(now) - HISTORY_DAYS + 1)
        val days = repository.getStepDaysSince(since)
        val enduranceDays = repository.getEnduranceWorkoutDates(StepCalendar.startOf(since)).map { StepCalendar.dayOf(it) }.toSet()
        return StepRules.award(profile, days, enduranceDays, since, now)
    }

    suspend fun markAwarded(days: List<StepDayEntity>, now: Long) {
        if (days.isEmpty()) return
        repository.saveStepDays(days)
        updateState(now)
    }

    /** Starts counting from today. Call once something may be read. */
    suspend fun turnOn(now: Long = System.currentTimeMillis()) {
        if (!isOn) {
            val today = StepCalendar.dayOf(now)
            settings.stepsSince = today
            settings.stepsReadDay = today - HISTORY_DAYS + 1
            settings.stepsChoice = StepsChoice.ON
        }
        refresh(now)
    }

    suspend fun turnOff(deleteDays: Boolean) {
        settings.stepsChoice = StepsChoice.OFF
        sources.stop()
        if (deleteDays) repository.deleteStepDays()
        updateState(System.currentTimeMillis())
    }

    /** Adds steps to a day, or takes them away when [change] is negative. */
    suspend fun correct(day: Long, change: Int, now: Long = System.currentTimeMillis()) {
        val today = StepCalendar.dayOf(now)
        if (!isOn || day !in today - RECENT_DAYS + 1..today) return
        val saved = repository.getStepDaysSince(day).firstOrNull { it.day == day } ?: StepDayEntity(day)
        val total = ((saved.total ?: 0) + change).coerceIn(0, MAX_DAY_STEPS)
        repository.saveStepDays(listOf(saved.copy(correction = total - (saved.counted ?: 0) - saved.fromWalks)))
        updateState(now)
    }

    suspend fun status(): StepsStatus = when {
        !sources.isSupported -> StepsStatus.UNSUPPORTED
        settings.stepsChoice == StepsChoice.NOT_ASKED -> StepsStatus.NOT_ASKED
        settings.stepsChoice == StepsChoice.OFF -> StepsStatus.OFF
        sources.allowed().isEmpty() -> StepsStatus.PAUSED
        else -> StepsStatus.ON
    }

    /**
     * Reads today's steps without saving anything, so that it can't undo what the app saves at the
     * same time. Null when they can't be read now.
     */
    suspend fun peekToday(now: Long): StepDayEntity? {
        if (!isOn) return null
        val today = StepCalendar.dayOf(now)
        val counts = sources.read(today..today) ?: return null
        return StepRules.updateDays(savedDays(today), counts, settings.stepsSince, today, stepsOnlyFromWalks(today..today)).find { it.day == today }
    }

    // All of them since counting was turned on: a day left out here would be taken for a blank new one.
    private suspend fun savedDays(today: Long) = repository.getStepDaysSince(minOf(settings.stepsSince, today - HISTORY_DAYS - StepGoal.WINDOW_DAYS))

    private suspend fun updateState(now: Long) {
        val device = sources.device
        val status = status()
        if (status != StepsStatus.ON && status != StepsStatus.PAUSED) {
            saved = StepsState(status, healthConnect = device.healthConnect)
            publish()
            return
        }
        val today = StepCalendar.dayOf(now)
        val first = today - RECENT_DAYS + 1
        val saved = repository.getStepDaysSince(first).associateBy { it.day }
        val goal = saved.values.maxByOrNull { it.day }?.goal?.takeIf { it > 0 } ?: StepGoal.STARTING
        val days = (first..today).map { day -> (saved[day] ?: StepDayEntity(day)).let { if (it.goal > 0) it else it.copy(goal = goal) } }
        val counted = days.last().let { (it.counted ?: 0) + it.fromWalks }
        lead.onRead(today, counted, System.currentTimeMillis())
        this.saved = StepsState(
            status = status,
            days = days,
            healthConnect = device.healthConnect,
            isQuiet = status == StepsStatus.ON && settings.stepsSince <= today - QUIET_DAYS &&
                days.takeLast(QUIET_DAYS + 1).all { (it.total ?: 0) == 0 },
            isLiveMissing = status == StepsStatus.ON && needsLive
        )
        publish()
    }

    private companion object {
        const val QUIET_DAYS = 3
    }
}
