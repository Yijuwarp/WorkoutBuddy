package com.example.workoutbuddy.steps

import com.example.workoutbuddy.data.AppSettings
import com.example.workoutbuddy.data.database.ExerciseEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Metres per step for someone [heightCm] tall, or null for an exercise whose steps aren't counted. */
fun ExerciseEntity.strideMeters(heightCm: Double): Double? = when {
    type != "CARDIO" -> null
    name.contains("Walking", ignoreCase = true) -> 0.414 * heightCm / 100
    // 1,250 steps a kilometre at 178 cm. Rougher, because a running stride depends on speed.
    name.contains("Running", ignoreCase = true) -> 0.8 * heightCm / 178
    else -> null
}

/** A walk or run being timed, and then checked before it is logged. */
data class Walk(
    val setId: Long,
    val exerciseName: String,
    val plannedSeconds: Int,
    val strideMeters: Double,
    /** When the user was walking, leaving out pauses. The last one is still going on without an end. */
    val stretches: List<Stretch>,
    /** Null while nothing is known about them. */
    val steps: Int? = null,
    /** Set once the timer is done and the numbers are being checked. */
    val seconds: Int? = null,
    /** The distance to suggest when there are no steps to estimate it from. */
    val plainDistance: Double? = null,
    /** A distance the user entered. It is no longer estimated. */
    val ownDistance: Double? = null,
    val isCheckOpen: Boolean = false
) {
    data class Stretch(val from: Long, val to: Long? = null)

    val isDone: Boolean get() = seconds != null
    val isPaused: Boolean get() = stretches.lastOrNull()?.to != null
    val startedAt: Long get() = stretches.first().from
    val endedAt: Long? get() = stretches.last().to

    /** In km. */
    val estimatedDistance: Double? get() = steps?.takeIf { it > 0 }?.let { Math.round(it * strideMeters / 10) / 100.0 }
    val distance: Double? get() = ownDistance ?: estimatedDistance ?: plainDistance

    fun walkedMillis(now: Long): Long = stretches.sumOf { (it.to ?: now) - it.from }

    /** When the planned time was over, leaving out pauses. */
    fun plannedEnd(): Long? {
        var left = plannedSeconds * 1000L
        for (stretch in stretches) {
            val length = (stretch.to ?: Long.MAX_VALUE) - stretch.from
            if (length >= left) return stretch.from + left
            left -= length
        }
        return null
    }

    fun endAt(time: Long): Walk = copy(
        stretches = stretches.filter { it.from <= time }.map { if (it.to == null || it.to > time) it.copy(to = time) else it }
    )
}

/** Counts the steps of a timed walk or run. It is saved as it goes, so it survives the app being closed. */
class WalkTracker(
    private val scope: CoroutineScope,
    private val settings: AppSettings,
    private val manager: StepManager,
    private val live: LiveSteps
) {
    private val _walk = MutableStateFlow<Walk?>(null)
    val walk: StateFlow<Walk?> = _walk

    private var track: StepTrack? = null
    private var checking: Job? = null
    private var areStepsEdited = false

    /** Whether Android still has to be asked before steps can be counted live. Asked once. */
    val shouldAskForLiveSteps: Boolean get() = live.isAvailable && !live.isAllowed && !settings.wasAskedForLiveSteps

    /** [ownDistance] is one the user entered before starting. */
    fun start(setId: Long, exercise: ExerciseEntity, strideMeters: Double, seconds: Int, ownDistance: Double?, now: Long = System.currentTimeMillis()) {
        clear()
        _walk.value = Walk(setId, exercise.name, seconds, strideMeters, listOf(Walk.Stretch(now)), ownDistance = ownDistance)
        if (live.isAvailable && live.isAllowed) {
            track = StepTrack(now)
            listen()
        }
        save()
    }

    private fun listen() = live.listen { time, total ->
        track?.add(time, total)
        update { if (!it.isDone) it.copy(steps = liveSteps(it)) else if (areStepsEdited) it else it.withAtLeast(liveSteps(it)) }
    }

    /** Asks for the latest count after the screen was off. */
    fun refresh() {
        if (track != null) listen()
    }

    fun setPaused(paused: Boolean, now: Long = System.currentTimeMillis()) {
        update { walk ->
            when {
                paused == walk.isPaused -> walk
                paused -> walk.endAt(now)
                else -> walk.copy(stretches = walk.stretches + Walk.Stretch(now))
            }
        }
        save()
    }

    /** The timer is done: shows the numbers to check. [plainDistance] is used when there are no steps. */
    fun finish(seconds: Int, plainDistance: Double?, now: Long = System.currentTimeMillis()) {
        update { it.endAt(now).copy(seconds = seconds, plainDistance = plainDistance, isCheckOpen = true) }
        save()
        // The sensor and Health Connect both run behind by up to a minute or so. Keep looking
        // until the user changes the number or logs the walk.
        checking = scope.launch {
            while (true) {
                val walk = _walk.value ?: return@launch
                val saved = manager.stepsDuring(walk.stretches.mapNotNull { s -> s.to?.let { s.from..it } })
                if (areStepsEdited) return@launch
                update { it.withAtLeast(liveSteps(it)).withAtLeast(saved) }
                delay(CHECK_EVERY_MS)
            }
        }
    }

    // Whichever counted more wins: a watch sees steps that a phone lying on a treadmill misses.
    private fun Walk.withAtLeast(count: Int?) = copy(steps = listOfNotNull(steps, count).maxOrNull())

    private fun liveSteps(walk: Walk): Int? {
        val track = track ?: return null
        return walk.stretches.mapNotNull { track.between(it.from, it.to ?: Long.MAX_VALUE) }.takeIf { it.isNotEmpty() }?.sum()
    }

    fun setSeconds(seconds: Int) = update { it.copy(seconds = seconds) }
    fun setDistance(distance: Double) = update { it.copy(ownDistance = distance) }
    fun setSteps(steps: Int) {
        areStepsEdited = true
        update { it.copy(steps = steps) }
    }

    fun openCheck(open: Boolean) = update { it.copy(isCheckOpen = open) }

    fun clear() {
        live.stop()
        checking?.cancel()
        checking = null
        track = null
        areStepsEdited = false
        _walk.value = null
        settings.savedWalk = null
    }

    /**
     * Picks up a walk that was going on when Android closed the app. Live counting missed a part,
     * so its steps are looked up at the end.
     */
    fun restore(exerciseOf: (setId: Long) -> ExerciseEntity?, heightCm: Double): Walk? {
        val saved = settings.savedWalk?.let(::decode) ?: return null
        val exercise = exerciseOf(saved.setId)
        val stride = exercise?.strideMeters(heightCm)
        if (stride == null) {
            clear()
            return null
        }
        return saved.copy(exerciseName = exercise.name, strideMeters = stride).also { _walk.value = it }
    }

    private fun update(change: (Walk) -> Walk) {
        _walk.value = _walk.value?.let(change)
    }

    private fun save() {
        settings.savedWalk = _walk.value?.let(::encode)
    }

    companion object {
        private const val CHECK_EVERY_MS = 5_000L

        internal fun encode(walk: Walk): String =
            listOf(walk.setId, walk.plannedSeconds, walk.seconds ?: "", walk.ownDistance ?: "", walk.plainDistance ?: "").joinToString(";") +
                "|" + walk.stretches.joinToString(";") { "${it.from}-${it.to ?: ""}" }

        internal fun decode(text: String): Walk? = try {
            val (numbers, stretches) = text.split("|")
            val (setId, planned, seconds, own, plain) = numbers.split(";")
            Walk(
                setId.toLong(), "", planned.toInt(), 0.0,
                stretches.split(";").map { s -> s.split("-").let { Walk.Stretch(it[0].toLong(), it[1].toLongOrNull()) } },
                seconds = seconds.toIntOrNull(), ownDistance = own.toDoubleOrNull(), plainDistance = plain.toDoubleOrNull()
            )
        } catch (_: Exception) {
            null
        }
    }
}
