package com.example.workoutbuddy.data

import com.example.workoutbuddy.data.database.ExerciseEntity
import kotlin.math.abs

/** Offered to pick from. Any other weight can be added. */
val COMMON_DUMBBELLS = listOf(1.0, 2.0, 2.5, 3.0, 4.0, 5.0, 6.0, 7.5, 8.0, 10.0, 12.5, 15.0, 17.5, 20.0, 22.5, 25.0, 30.0)

/** The weights the user owns, in kg and lightest first. Empty means any weight. */
@JvmInline
value class OwnedWeights private constructor(val kg: List<Double>) {
    val isAny: Boolean get() = kg.isEmpty()

    fun nearest(weight: Double): Double = kg.minByOrNull { abs(it - weight) } ?: weight
    fun above(weight: Double): Double? = kg.firstOrNull { it > weight }
    fun below(weight: Double): Double? = kg.lastOrNull { it < weight }
    fun atMost(weight: Double): Double? = kg.lastOrNull { it <= weight }

    fun toggle(weight: Double): OwnedWeights = of(if (weight in kg) kg - weight else kg + weight)

    fun toCsv(): String = kg.joinToString(",") { formatNumber(it) }

    /** "5 and 7.5 kg", "Any weight", or "5 to 30 kg (11)" for many. */
    fun describe(): String = when {
        isAny -> "Any weight"
        kg.size == 1 -> "${formatNumber(kg[0])} kg"
        kg.size <= 4 -> kg.dropLast(1).joinToString(", ") { formatNumber(it) } + " and ${formatNumber(kg.last())} kg"
        else -> "${formatNumber(kg.first())} to ${formatNumber(kg.last())} kg (${kg.size})"
    }

    companion object {
        val Any = OwnedWeights(emptyList())
        fun of(weights: Collection<Double>) = OwnedWeights(weights.filter { it > 0 }.distinct().sorted())
        fun parse(csv: String) = of(csv.split(",").mapNotNull { it.trim().toDoubleOrNull() })
    }
}

/** The weights that can be used for this exercise. Only dumbbells are limited to what the user owns. */
fun ExerciseEntity.ownedWeights(dumbbells: OwnedWeights): OwnedWeights =
    if (type == "LIFT" && usesWeight && Equipment.DUMBBELL in Equipment.parseCsv(equipment)) dumbbells else OwnedWeights.Any
