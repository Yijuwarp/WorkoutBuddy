package com.example.workoutbuddy.data

import com.example.workoutbuddy.data.database.ExerciseEntity
import com.example.workoutbuddy.data.database.WorkoutSetEntity
import com.example.workoutbuddy.viewmodel.isTimeOnlyCardio
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

// The numbers of a set: which ones an exercise uses, and how they are changed, typed and shown.

/** What was or will be logged for a set. Numbers the exercise doesn't use are null. */
data class SetValues(
    val weight: Double? = null,
    val reps: Int? = null,
    val time: Int? = null,
    val distance: Double? = null,
    val incline: Double? = null
) {
    operator fun get(field: SetField): Double? = when (field) {
        SetField.WEIGHT -> weight
        SetField.REPS -> reps?.toDouble()
        SetField.DISTANCE -> distance
        SetField.INCLINE -> incline
        SetField.TIME -> time?.toDouble()
    }

    fun with(field: SetField, value: Double?): SetValues = when (field) {
        SetField.WEIGHT -> copy(weight = value)
        SetField.REPS -> copy(reps = value?.toInt())
        SetField.DISTANCE -> copy(distance = value)
        SetField.INCLINE -> copy(incline = value)
        SetField.TIME -> copy(time = value?.toInt())
    }
}

/** The numbers to log for a set of this exercise, in the order they are shown. */
val ExerciseEntity.setFields: List<SetField>
    get() = when (type) {
        "LIFT" -> if (usesWeight) listOf(SetField.WEIGHT, SetField.REPS) else listOf(SetField.REPS)
        "CARDIO" -> when {
            isTimeOnlyCardio(name, category) -> listOf(SetField.TIME)
            listOf("Walking", "Running", "Cycling").any { name.contains(it, ignoreCase = true) } ->
                listOf(SetField.TIME, SetField.DISTANCE, SetField.INCLINE)
            else -> listOf(SetField.TIME, SetField.DISTANCE)
        }
        else -> listOf(SetField.TIME)
    }

/** The set's numbers, using the suggested ones where nothing was entered yet. */
fun WorkoutSetEntity.valuesFor(exercise: ExerciseEntity): SetValues {
    val all = SetValues(
        weight = weight ?: recommendedWeight,
        reps = reps ?: recommendedReps,
        time = time ?: recommendedTime,
        distance = distance ?: recommendedDistance,
        incline = inclinePct
    )
    return exercise.setFields.fold(SetValues()) { values, field -> values.with(field, all[field]) }
}

/** Ranks two sets of an exercise the same way records are decided. */
fun compareSets(exercise: ExerciseEntity, a: SetValues, b: SetValues): Int = when {
    exercise.type == "LIFT" && exercise.usesWeight ->
        compareValuesBy(a, b, { it.weight ?: 0.0 }, { it.reps ?: 0 })
    exercise.type == "LIFT" -> compareValuesBy(a, b) { it.reps ?: 0 }
    SetField.DISTANCE in exercise.setFields ->
        compareValuesBy(a, b, { it.distance ?: 0.0 }, { it.incline ?: 0.0 }, { -(it.time ?: Int.MAX_VALUE) })
    else -> compareValuesBy(a, b) { it.time ?: 0 }
}

/** The weight this set suggests could be lifted once (Epley), so that more reps count as progress too. */
fun SetValues.estimatedMax(): Double {
    val lifted = weight ?: 0.0
    return when (val count = reps ?: 0) {
        0 -> 0.0
        1 -> lifted
        else -> lifted * (1 + count / 30.0)
    }
}

// --- Plus and minus ---

fun stepValue(field: SetField, value: Double?, change: Double): Double =
    roundToHundredths((value ?: 0.0) + change).coerceIn(0.0, field.max)

private fun roundToHundredths(value: Double): Double =
    BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).toDouble()

// --- Number pad ---

/**
 * What has been typed on the number pad. Times are typed as digits that fill in from the right,
 * so 1, 2, 3, 0 is 12:30. Keys that would make the number invalid or too large do nothing.
 */
data class PadText(val kind: SetField, val text: String = "") {
    val allowsDecimals: Boolean get() = kind != SetField.REPS && kind != SetField.TIME

    /** Null when nothing has been typed. */
    val value: Double?
        get() = when {
            text.isEmpty() -> null
            kind == SetField.TIME -> timeDigitsToSeconds(text).toDouble()
            else -> text.toDoubleOrNull() ?: 0.0
        }

    val display: String
        get() = if (kind != SetField.TIME) text else {
            val digits = text.padStart(3, '0')
            digits.reversed().chunked(2).joinToString(":").reversed()
        }

    fun press(key: Char): PadText {
        val typed = when {
            key == '.' && (!allowsDecimals || '.' in text) -> return this
            key == '.' && text.isEmpty() -> "0."
            text == "0" && key != '.' -> key.toString()
            else -> text + key
        }
        val next = copy(text = typed)
        val tooPrecise = typed.substringAfter('.', "").length > 2
        val tooLong = kind == SetField.TIME && typed.length > MAX_TIME_DIGITS
        return if (tooPrecise || tooLong || (next.value ?: 0.0) > kind.max) this else next
    }

    fun delete(): PadText = copy(text = text.dropLast(1))
}

private const val MAX_TIME_DIGITS = 5

private fun timeDigitsToSeconds(digits: String): Int {
    val number = digits.toInt()
    return number / 10000 * 3600 + number / 100 % 100 * 60 + number % 100
}

// --- Text ---

/** Up to two decimals, without trailing zeros: 80, 77.5, 81.25. */
fun formatNumber(value: Double): String =
    BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros()
        .let { if (it.signum() == 0) "0" else it.toPlainString() }

fun formatTime(seconds: Int): String {
    val h = seconds / 3600
    val m = seconds % 3600 / 60
    val s = seconds % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s) else String.format(Locale.US, "%d:%02d", m, s)
}

fun formatField(field: SetField, value: Double?): String = when {
    field == SetField.TIME -> formatTime((value ?: 0.0).toInt())
    value == null -> if (field == SetField.INCLINE) "0" else "–"
    else -> formatNumber(value)
}

/** One number with its unit, such as "80 kg" or "12:30". */
fun describeField(field: SetField, value: Double?): String = when (field) {
    SetField.TIME -> formatField(field, value)
    SetField.INCLINE -> "${formatField(field, value)}%"
    else -> "${formatField(field, value)} ${field.unit}"
}

/** A whole set in one line, such as "80 kg × 8 reps" or "12:00 · 2.1 km". */
fun describeSet(exercise: ExerciseEntity, values: SetValues): String =
    exercise.setFields
        .filterNot { it in listOf(SetField.WEIGHT, SetField.INCLINE) && (values[it] ?: 0.0) == 0.0 }
        .joinToString(if (exercise.type == "LIFT") " × " else " · ") { describeField(it, values[it]) }

/** The plan for an exercise, such as "3 × 8 · 80 kg". */
fun describePlan(exercise: ExerciseEntity, sets: List<WorkoutSetEntity>): String {
    val next = (sets.firstOrNull { !it.isCompleted } ?: sets.lastOrNull())?.valuesFor(exercise) ?: return ""
    val count = if (sets.size == 1) "" else "${sets.size} × "
    if (exercise.type != "LIFT") return count + describeSet(exercise, next)
    val reps = if (sets.size == 1) describeField(SetField.REPS, next.reps?.toDouble()) else formatField(SetField.REPS, next.reps?.toDouble())
    val weight = next.weight?.takeIf { it > 0 }?.let { " · ${describeField(SetField.WEIGHT, it)}" }.orEmpty()
    return count + reps + weight
}
