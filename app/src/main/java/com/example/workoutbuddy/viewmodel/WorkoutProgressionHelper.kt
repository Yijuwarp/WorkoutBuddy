package com.example.workoutbuddy.viewmodel

import com.example.workoutbuddy.data.OwnedWeights
import com.example.workoutbuddy.data.database.ExerciseEntity
import com.example.workoutbuddy.data.database.UserProfileEntity
import com.example.workoutbuddy.data.database.WorkoutSetEntity
import com.example.workoutbuddy.plan.MuscleFatigue
import com.example.workoutbuddy.plan.Recovery
import kotlin.math.pow
import kotlin.math.sqrt

// Canonical individual muscles the Body tab's Recovery view tracks/displays, in display order.
val RECOVERY_MUSCLE_GROUPS = listOf(
    "Chest", "Back", "Shoulders", "Biceps", "Triceps", "Quads", "Hamstrings", "Glutes", "Calves", "Core"
)

data class SetRecommendation(
    val weight: Double? = null,
    val reps: Int? = null,
    val time: Int? = null,
    val distance: Double? = null,
    val reason: TargetReason = TargetReason.FIRST_TIME
)

/** Why a set's target is what it is. */
enum class TargetReason {
    FIRST_TIME,
    /** Top of the range on every set, two workouts in a row. */
    WEIGHT_UP,
    REP_UP,
    CARDIO_UP,
    /** Top of the range on every set, once so far. */
    ONE_MORE_TO_GO_UP,
    /** Not there yet: same weight, same aim. */
    KEEP_GOING,
    /** Below the range, two workouts in a row. */
    WEIGHT_DOWN,
    TIME_OFF
}

object WorkoutProgressionHelper {

    val MAIN_LIFT_REPS = 6..8
    val EXTRA_LIFT_REPS = 8..12
    const val WEIGHT_STEP = 2.5
    private const val BIG_LEG_LIFT_STEP = 5.0
    const val CARDIO_PROGRESSION_FACTOR = 1.05
    const val RECOVERY_PCT_PER_DAY = 20.0
    const val MS_PER_DAY = 86400000.0
    const val DECAY_GRACE_DAYS = 5
    const val DECAY_RATE_PER_DAY = 0.03
    // Below this share of last session's score, recommendations go down instead of up.
    const val DETRAINED_RATIO = 0.98
    const val MIN_DETRAINING_RATIO = 0.4

    fun workoutSizing(lengthMinutes: Int): Pair<Int, Int> = when {
        lengthMinutes <= 15 -> 2 to 0
        lengthMinutes <= 30 -> 3 to 0
        lengthMinutes <= 45 -> 4 to 1
        lengthMinutes <= 60 -> 5 to 1
        else -> 7 to 1
    }

    fun cardioWorkoutSizing(lengthMinutes: Int): Pair<Int, Int> = when {
        lengthMinutes <= 15 -> 0 to 1
        lengthMinutes <= 30 -> 2 to 1
        lengthMinutes <= 45 -> 2 to 2
        lengthMinutes <= 60 -> 3 to 2
        else -> 3 to 3
    }

    /** Keeps the pace but stops at [maxSeconds]. */
    fun shortenCardio(target: SetRecommendation, maxSeconds: Int): SetRecommendation {
        val time = target.time ?: return target
        if (time <= maxSeconds) return target
        return target.copy(time = maxSeconds, distance = target.distance?.let { Math.round(it * maxSeconds / time * 10) / 10.0 })
    }

    fun progressCardio(lastDistance: Double?, lastTime: Int): Pair<Double?, Int> {
        val nextDist = lastDistance?.let { it * CARDIO_PROGRESSION_FACTOR }
        val nextTime = Math.round(lastTime * CARDIO_PROGRESSION_FACTOR).toInt()
        return nextDist to nextTime
    }

    /**
     * Returns an adaptive starting weight based on the user's strength score and body weight.
     * Used only when no PR exists for the exercise. Scales proportionally so stronger
     * users get heavier defaults without the original hardcoded values.
     *
     * Rationale fractions (of body weight) are calibrated to be an easy starting point:
     *   Squat 0.75x, Deadlift 0.40x, Bench 0.40x, OHP 0.15x, Row 0.30x, Dumbbell 0.15x
     * These are then blended with the strength score (S) as a secondary scaling factor
     * so that a user with a higher S gets nudged toward heavier weights.
     */
    fun getAdaptiveStartWeight(name: String, strengthScore: Double, bodyWeight: Double): Double {
        // Strength score modifier: S=100 is baseline, scales linearly
        val sFactor = (strengthScore / 100.0).coerceIn(0.5, 3.0)
        val raw = when {
            // Bodyweight/unloaded exercises must be checked first - matched before the
            // "Squat" check below so "Bodyweight Squats" doesn't pick up a barbell ratio.
            name.contains("Bodyweight", ignoreCase = true) ||
                name.contains("Push-ups", ignoreCase = true) ||
                name.contains("Dips", ignoreCase = true) ||
                name.contains("Pull-ups", ignoreCase = true) ||
                name.contains("Chin-ups", ignoreCase = true) ||
                name.contains("Pike Push-ups", ignoreCase = true) ||
                name.contains("Inverted Row", ignoreCase = true)  -> 0.0  // bodyweight exercises
            // Matches "Barbell Back Squat" (the actual seeded name) without also matching
            // Front/Goblet/Hack Squat, which intentionally use the generic ratio below.
            name.contains("Barbell", ignoreCase = true) && name.contains("Squat", ignoreCase = true) -> bodyWeight * 0.75
            name.contains("Deadlift", ignoreCase = true)          -> bodyWeight * 0.40
            name.contains("Barbell Bench Press", ignoreCase = true) -> bodyWeight * 0.40
            name.contains("Barbell Overhead Press", ignoreCase = true) -> bodyWeight * 0.15
            name.contains("Barbell Row", ignoreCase = true)       -> bodyWeight * 0.30
            name.contains("Dumbbell", ignoreCase = true)          -> bodyWeight * 0.15
            else -> bodyWeight * 0.10
        }
        // Round to nearest 2.5kg plate increment
        val scaled = raw * sFactor
        return (Math.round(scaled / 2.5) * 2.5).coerceAtLeast(0.0)
    }

    /**
     * Default starting duration, driven by stamina score so the user always has a
     * sensible amount of time to complete their recommended distance.
     * - Distance-tracked cardio (Running/Walking/Cycling/Elliptical/etc.): derived from
     *   the recommended distance at an easy default pace, so the time actually matches
     *   the distance instead of being picked independently.
     * - Pure time-based cardio (Jump Rope): anchored directly off stamina, so a stamina
     *   score of 50 maps to a 1-minute default.
     */
    fun getStandardStartDuration(name: String, staminaScore: Double): Int {
        if (WorkoutPerformanceCalculator.isTimeOnlyCardio(name)) {
            val staminaFactor = staminaScore / 50.0
            val seconds = staminaFactor * 60.0
            return (Math.round(seconds / 15.0) * 15).toInt().coerceAtLeast(15)
        }
        val distanceKm = getStandardStartDistance(name, staminaScore)
        val paceKmh = when {
            name.contains("Running", ignoreCase = true) -> 8.0
            name.contains("Walking", ignoreCase = true) -> 5.0
            name.contains("Cycling", ignoreCase = true) -> 15.0
            name.contains("Elliptical", ignoreCase = true) -> 7.0
            name.contains("Rowing", ignoreCase = true) -> 12.0
            name.contains("Stair Climber", ignoreCase = true) -> 4.0
            name.contains("Battle Ropes", ignoreCase = true) -> 3.0
            else -> 5.0
        }
        val seconds = (distanceKm / paceKmh) * 3600.0
        return (Math.round(seconds / 30.0) * 30).toInt().coerceAtLeast(60)
    }

    /**
     * Default starting distance, driven entirely by stamina score. Anchored so a
     * stamina score of 50 maps to a 1km running default; other cardio exercises are
     * scaled relative to running. Always rounded to the nearest 0.5km.
     */
    fun getStandardStartDistance(name: String, staminaScore: Double): Double {
        val staminaFactor = staminaScore / 50.0
        val relativeFactor = when {
            name.contains("Running", ignoreCase = true) -> 1.0
            name.contains("Walking", ignoreCase = true) -> 0.8
            name.contains("Cycling", ignoreCase = true) -> 2.0
            name.contains("Elliptical", ignoreCase = true) -> 1.2
            name.contains("Rowing", ignoreCase = true) -> 2.5
            name.contains("Stair Climber", ignoreCase = true) -> 0.6
            name.contains("Battle Ropes", ignoreCase = true) -> 0.5
            else -> 0.4
        }
        val raw = staminaFactor * relativeFactor
        return (Math.round(raw / 0.5) * 0.5).coerceAtLeast(0.5)
    }

    /**
     * Recommends the next set of [exercise] from the last two workouts it was done in
     * ([recentSessions], newest first, with every planned set). Targets go up once they have been
     * met. If the relevant score has dropped since the last session started (time off, see
     * [applyScoreDecay]), last time's numbers are scaled down instead.
     */
    fun recommendSet(
        exercise: ExerciseEntity,
        recentSessions: List<List<WorkoutSetEntity>>,
        lastStrengthScore: Double?,
        lastStaminaScore: Double?,
        strengthScore: Double,
        staminaScore: Double,
        bodyWeight: Double,
        isMainLift: Boolean = false,
        owned: OwnedWeights = OwnedWeights.Any
    ): SetRecommendation = when (exercise.type) {
        "LIFT" -> {
            val ratio = detrainingRatio(strengthScore, lastStrengthScore)
            val lastSession = recentSessions.firstOrNull().orEmpty()
            val last = lastSession.filter { it.isCompleted && it.reps != null }.maxWithOrNull(
                if (exercise.usesWeight) compareBy<WorkoutSetEntity> { it.weight ?: 0.0 }.thenBy { it.reps ?: 0 }
                else compareBy<WorkoutSetEntity> { it.reps ?: 0 }
            )
            val lastWeight = if (exercise.usesWeight) last?.weight else 0.0
            val lastReps = last?.reps
            if (lastWeight == null || lastReps == null) {
                val isFullBody = exercise.category == "FULL_BODY" || exercise.bodyPart.contains("Full Body", ignoreCase = true)
                SetRecommendation(
                    weight = if (exercise.usesWeight) owned.nearest(getAdaptiveStartWeight(exercise.name, strengthScore, bodyWeight)) else 0.0,
                    reps = if (isFullBody) 20 else if (isMainLift && exercise.usesWeight) MAIN_LIFT_REPS.last else 10
                )
            } else if (ratio < DETRAINED_RATIO) {
                // Weighted lifts take most of the cut on the weight; bodyweight lifts only have reps.
                val repsRatio = if (lastWeight > 0.0) sqrt(ratio) else ratio
                SetRecommendation(
                    weight = scaleDown(lastWeight, ratio, step = 2.5, min = 2.5).let { owned.atMost(it) ?: owned.nearest(it) },
                    reps = scaleDown(lastReps.toDouble(), repsRatio, step = 1.0, min = 5.0).toInt(),
                    reason = TargetReason.TIME_OFF
                )
            } else if (lastWeight == 0.0) {
                nextReps(lastSession)
            } else {
                nextWeight(exercise, recentSessions, if (isMainLift) MAIN_LIFT_REPS else EXTRA_LIFT_REPS, owned)
            }
        }
        "CARDIO" -> {
            val ratio = detrainingRatio(staminaScore, lastStaminaScore)
            val last = recentSessions.firstOrNull()?.firstOrNull { it.isCompleted }
            val lastTime = last?.time
            val timeOnly = WorkoutPerformanceCalculator.isTimeOnlyCardio(exercise.name, exercise.category)
            val target = when {
                lastTime == null -> SetRecommendation(
                    distance = getStandardStartDistance(exercise.name, staminaScore),
                    time = getStandardStartDuration(exercise.name, staminaScore)
                )
                ratio < DETRAINED_RATIO -> SetRecommendation(
                    distance = last.distance?.let { scaleDown(it, ratio, step = 0.5, min = 0.5) },
                    time = scaleDown(lastTime.toDouble(), ratio, step = 15.0, min = 60.0).toInt(),
                    reason = TargetReason.TIME_OFF
                )
                metCardioTarget(last, timeOnly) -> {
                    val (distance, time) = progressCardio(last.distance, lastTime)
                    SetRecommendation(distance = distance, time = time, reason = TargetReason.CARDIO_UP)
                }
                else -> SetRecommendation(
                    distance = last.recommendedDistance ?: last.distance,
                    time = last.recommendedTime ?: lastTime,
                    reason = TargetReason.KEEP_GOING
                )
            }
            if (timeOnly) target.copy(distance = null) else target
        }
        "HOLD" -> {
            val ratio = detrainingRatio(staminaScore, lastStaminaScore)
            val lastTime = recentSessions.firstOrNull()?.firstOrNull { it.isCompleted }?.time
            SetRecommendation(
                time = when {
                    lastTime == null -> 60
                    ratio < DETRAINED_RATIO -> scaleDown(lastTime.toDouble(), ratio, step = 15.0, min = 30.0).toInt()
                    else -> lastTime
                },
                reason = when {
                    lastTime == null -> TargetReason.FIRST_TIME
                    ratio < DETRAINED_RATIO -> TargetReason.TIME_OFF
                    else -> TargetReason.KEEP_GOING
                }
            )
        }
        else -> SetRecommendation()
    }

    // Distance decides when there is one, so covering it faster counts as well.
    private fun metCardioTarget(set: WorkoutSetEntity, timeOnly: Boolean): Boolean {
        val distance = set.distance
        val targetDistance = set.recommendedDistance
        return if (!timeOnly && distance != null && targetDistance != null) distance >= targetDistance * 0.99
        else (set.time ?: 0) >= (set.recommendedTime ?: 0)
    }

    // Lifts without weight: one more rep once every set met the target, otherwise aim for the best
    // set of last time on all of them.
    private fun nextReps(session: List<WorkoutSetEntity>): SetRecommendation {
        val reps = session.filter { it.isCompleted }.mapNotNull { it.reps }
        // Later sets are raised when an earlier one beats its target, so the first holds the original.
        val target = session.firstNotNullOfOrNull { it.recommendedReps } ?: reps.min()
        return if (session.all { it.isCompleted } && reps.min() >= target) {
            SetRecommendation(weight = 0.0, reps = reps.min() + 1, reason = TargetReason.REP_UP)
        } else {
            SetRecommendation(weight = 0.0, reps = minOf(target, reps.max()).coerceAtLeast(1), reason = TargetReason.KEEP_GOING)
        }
    }

    private class LiftSession(val weight: Double, val toppedOut: Boolean, val fellShort: Boolean, val inRange: Boolean)

    private fun summarise(session: List<WorkoutSetEntity>, range: IntRange): LiftSession? {
        val done = session.filter { it.isCompleted && it.weight != null && it.reps != null }
        // The weight most sets were done at, so one heavier or lighter set doesn't decide it.
        val weight = done.groupingBy { it.weight!! }.eachCount().entries
            .maxWithOrNull(compareBy({ it.value }, { it.key }))?.key ?: return null
        fun everySetReached(reps: Int) = session.all { it.isCompleted && (it.weight ?: 0.0) >= weight && (it.reps ?: 0) >= reps }
        return LiftSession(
            weight = weight,
            toppedOut = everySetReached(range.last),
            fellShort = done.any { it.weight!! <= weight && it.reps!! < range.first },
            inRange = everySetReached(range.first)
        )
    }

    /** The weight most sets of a workout were done at. */
    fun workingWeight(session: List<WorkoutSetEntity>): Double? = summarise(session, EXTRA_LIFT_REPS)?.weight

    private fun nextWeight(exercise: ExerciseEntity, sessions: List<List<WorkoutSetEntity>>, range: IntRange, owned: OwnedWeights): SetRecommendation {
        val last = summarise(sessions.first(), range) ?: return SetRecommendation(reps = range.first)
        val before = sessions.getOrNull(1)?.let { summarise(it, range) }?.takeIf { it.weight == last.weight }
        val heavier = if (owned.isAny) last.weight + weightStep(exercise) else owned.above(last.weight)
        val lighter = if (owned.isAny) (last.weight - WEIGHT_STEP).takeIf { it > 0 } else owned.below(last.weight)
        val available = owned.nearest(last.weight)
        return when {
            // Done with a weight the user no longer has.
            available != last.weight ->
                SetRecommendation(available, if (available > last.weight) range.first else range.last, reason = TargetReason.KEEP_GOING)
            // Nothing heavier to go to, so the reps keep going up.
            last.toppedOut && heavier == null ->
                SetRecommendation(last.weight, sessions.first().minOf { it.reps ?: range.last } + 1, reason = TargetReason.REP_UP)
            last.toppedOut && before?.toppedOut == true && heavier != null ->
                SetRecommendation(heavier, range.first, reason = TargetReason.WEIGHT_UP)
            last.toppedOut -> SetRecommendation(last.weight, range.last, reason = TargetReason.ONE_MORE_TO_GO_UP)
            last.fellShort && before?.fellShort == true && lighter != null ->
                SetRecommendation(lighter, range.first, reason = TargetReason.WEIGHT_DOWN)
            else -> SetRecommendation(last.weight, if (last.inRange) range.last else range.first, reason = TargetReason.KEEP_GOING)
        }
    }

    /** How much a lift goes up by once it is time for more weight. */
    private fun weightStep(exercise: ExerciseEntity): Double {
        val name = exercise.name
        val bigLegLift = listOf("Back Squat", "Front Squat", "Hack Squat", "Leg Press", "Deadlift", "Hip Thrust")
            .any { name.contains(it, ignoreCase = true) } && !name.contains("Dumbbell", ignoreCase = true)
        return if (bigLegLift) BIG_LEG_LIFT_STEP else WEIGHT_STEP
    }

    private fun detrainingRatio(current: Double, last: Double?): Double =
        if (last == null || last <= 0.0) 1.0 else (current / last).coerceIn(MIN_DETRAINING_RATIO, 1.0)

    // Rounds to the nearest step, but never below min or above what was actually done last time.
    private fun scaleDown(last: Double, ratio: Double, step: Double, min: Double): Double =
        (Math.round(last * ratio / step) * step).coerceAtLeast(min).coerceAtMost(last)

    /**
     * After [DECAY_GRACE_DAYS] without training, a score loses [DECAY_RATE_PER_DAY] of whatever it
     * has above [baseline] each day. Only time since [lastDecayAt] counts, so evaluating often or
     * rarely gives the same result. A score at or below the baseline is left alone.
     */
    fun decayScore(score: Double, baseline: Double, lastActivityAt: Long, lastDecayAt: Long, now: Long): Double {
        val decayFrom = maxOf(lastActivityAt + (DECAY_GRACE_DAYS * MS_PER_DAY).toLong(), lastDecayAt)
        if (now <= decayFrom || score <= baseline) return score
        val days = (now - decayFrom) / MS_PER_DAY
        return baseline + (score - baseline) * (1.0 - DECAY_RATE_PER_DAY).pow(days)
    }

    // Within the grace period nothing is due, so there is nothing to record.
    private fun decayCheckedAt(lastActivityAt: Long, lastDecayAt: Long, now: Long): Long =
        if (now > lastActivityAt + (DECAY_GRACE_DAYS * MS_PER_DAY).toLong()) maxOf(lastDecayAt, now) else lastDecayAt

    /** Brings both scores up to date. Strength and stamina run on separate activity clocks. */
    fun applyScoreDecay(profile: UserProfileEntity, now: Long): UserProfileEntity {
        // 0 means the clock was never started: start it now rather than decaying from 1970.
        val strengthActivity = profile.lastStrengthActivityAt.takeIf { it > 0L } ?: now
        val staminaActivity = profile.lastStaminaActivityAt.takeIf { it > 0L } ?: now
        return with(profile) {
            copy(
                strengthScore = decayScore(
                    strengthScore, calculateInitialStrengthScore(age, height, weight, gender, gymExperience),
                    strengthActivity, lastStrengthDecayAt, now
                ),
                staminaScore = decayScore(
                    staminaScore, calculateInitialStaminaScore(age, height, weight, gender, gymExperience),
                    staminaActivity, lastStaminaDecayAt, now
                ),
                lastStrengthActivityAt = strengthActivity,
                lastStaminaActivityAt = staminaActivity,
                lastStrengthDecayAt = decayCheckedAt(strengthActivity, lastStrengthDecayAt, now),
                lastStaminaDecayAt = decayCheckedAt(staminaActivity, lastStaminaDecayAt, now)
            )
        }
    }

    fun currentRecoveryPct(fatigue: MuscleFatigue?, now: Long = System.currentTimeMillis()): Double =
        100.0 - (fatigue?.let { Recovery.remaining(it, now) } ?: 0.0)

    /** Every rank with the average score it ends at. */
    private val RANK_LIMITS = listOf(
        "Bronze" to 60.0,
        "Silver" to 80.0,
        "Gold" to 100.0,
        "Platinum" to 125.0,
        "Diamond" to 160.0,
        "Master" to 200.0,
        "Grandmaster" to 260.0
    )

    fun deriveRankTier(strengthScore: Double, staminaScore: Double): String {
        val average = (strengthScore + staminaScore) / 2.0
        return RANK_LIMITS.find { (_, limit) -> average < limit }?.first ?: "Legend"
    }

    /** How far the average of the two scores, which decides the rank, is through that rank, from 0 to 1. */
    fun progressThroughRank(strengthScore: Double, staminaScore: Double): Float {
        val index = RANK_LIMITS.indexOfFirst { it.first == deriveRankTier(strengthScore, staminaScore) }
        if (index < 0) return 1f
        val average = (strengthScore + staminaScore) / 2.0
        val start = if (index == 0) 0.0 else RANK_LIMITS[index - 1].second
        return ((average - start) / (RANK_LIMITS[index].second - start)).toFloat().coerceIn(0f, 1f)
    }

    /** The rank after [rank], or nothing after the last one. */
    fun nextRank(rank: String): String? {
        val index = RANK_LIMITS.indexOfFirst { it.first == rank }
        if (index < 0) return null
        return RANK_LIMITS.getOrNull(index + 1)?.first ?: "Legend"
    }

    private fun ageMultStrengthFor(age: Int): Double = when {
        age < 18 -> 0.8
        age in 18..35 -> 1.0
        else -> (1.0 - (age - 35) * 0.01).coerceAtLeast(0.6)
    }

    private fun ageMultStaminaFor(age: Int): Double = when {
        age < 18 -> 0.85
        age in 18..35 -> 1.0
        else -> (1.0 - (age - 35) * 0.015).coerceAtLeast(0.5)
    }

    private fun heightMultFor(height: Double): Double = when {
        height > 180.0 -> 1.05
        height < 160.0 -> 0.95
        else -> 1.0
    }

    private fun weightMultStrengthFor(weight: Double): Double = when {
        weight > 90.0 -> 1.05
        weight < 60.0 -> 0.95
        else -> 1.0
    }

    private fun gymMultFor(gymExperience: String): Double = when (gymExperience) {
        "Beginner" -> 0.7
        "Intermediate" -> 1.0
        "Expert" -> 1.3
        else -> 0.7
    }

    fun calculateInitialStrengthScore(age: Int, height: Double, weight: Double, gender: String, gymExperience: String): Double {
        val genderMult = when (gender) {
            "Male" -> 1.2
            "Female" -> 0.9
            else -> 1.05
        }
        val base = height * 0.45 * genderMult
        return (base * ageMultStrengthFor(age) * weightMultStrengthFor(weight) * gymMultFor(gymExperience)).coerceIn(30.0, 999.0)
    }

    fun calculateInitialStaminaScore(age: Int, height: Double, weight: Double, gender: String, gymExperience: String): Double {
        val weightFactorStamina = (70.0 / weight).coerceIn(0.7, 1.3)
        val genderStam = when (gender) {
            "Male" -> 0.95
            "Female" -> 1.05
            else -> 1.0
        }
        return (100.0 * weightFactorStamina * genderStam * ageMultStaminaFor(age) * heightMultFor(height) * gymMultFor(gymExperience)).coerceIn(30.0, 999.0)
    }
}
