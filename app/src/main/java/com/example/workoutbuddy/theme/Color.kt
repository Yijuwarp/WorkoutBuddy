package com.example.workoutbuddy.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/** The kinds of workout, each with its own colour. [id] is the category stored in the database. */
enum class WorkoutType(val id: String, val label: String) {
    PUSH("PUSH", "Push"),
    PULL("PULL", "Pull"),
    LOWER_BODY("LOWER_BODY", "Lower body"),
    UPPER_BODY("UPPER_BODY", "Upper body"),
    CARDIO("CARDIO", "Cardio"),
    FULL_BODY("FULL_BODY", "Full body");

    companion object {
        fun from(category: String?): WorkoutType? = entries.find { it.id == category }
    }
}

private val Aubergine = Color(0xFF2D1A3A)

/** The colour that stands for a workout type: [fill] for headers and tags, [mark] for bars and dots. */
data class TypeColor(val fill: Color, val onFill: Color, val mark: Color)

private val LightTypes = mapOf(
    WorkoutType.PUSH to TypeColor(Color(0xFFFF9580), Aubergine, Color(0xFFCB766F)),
    WorkoutType.PULL to TypeColor(Color(0xFF8FCDF2), Aubergine, Color(0xFF7297BB)),
    WorkoutType.LOWER_BODY to TypeColor(Color(0xFFFFD264), Aubergine, Color(0xFFAB8853)),
    WorkoutType.UPPER_BODY to TypeColor(Color(0xFFF79AC0), Aubergine, Color(0xFFBC6F95)),
    WorkoutType.CARDIO to TypeColor(Color(0xFF8EDCB5), Aubergine, Color(0xFF6C988A)),
    WorkoutType.FULL_BODY to TypeColor(Color(0xFFCDB2F5), Aubergine, Color(0xFF9D84BD))
)

private val DarkTypes = mapOf(
    WorkoutType.PUSH to TypeColor(Color(0xFFB3533E), Color.White, Color(0xFFB3533E)),
    WorkoutType.PULL to TypeColor(Color(0xFF40789A), Color.White, Color(0xFF40789A)),
    // Yellow turns muddy when darkened like the others, so it stays golden with dark text.
    WorkoutType.LOWER_BODY to TypeColor(Color(0xFFDDAA3C), Aubergine, Color(0xFFDDAA3C)),
    WorkoutType.UPPER_BODY to TypeColor(Color(0xFFA34C73), Color.White, Color(0xFFB45C84)),
    WorkoutType.CARDIO to TypeColor(Color(0xFF3D7D5D), Color.White, Color(0xFF3D7D5D)),
    WorkoutType.FULL_BODY to TypeColor(Color(0xFF8064A8), Color.White, Color(0xFF8064A8))
)

// The page takes on a wash of the workout's colour in light mode.
private val LightWash = mapOf(
    WorkoutType.PUSH to Color(0xFFFFEEEB),
    WorkoutType.PULL to Color(0xFFEDF7FD),
    WorkoutType.LOWER_BODY to Color(0xFFFFF8E6),
    WorkoutType.UPPER_BODY to Color(0xFFFEF0F6),
    WorkoutType.CARDIO to Color(0xFFEDF9F3),
    WorkoutType.FULL_BODY to Color(0xFFF7F3FD)
)

/**
 * Every colour the app uses. Text and main buttons are [ink], with [onInk] on top.
 * Read it with [Warm.colors]; it already accounts for light/dark and the current workout.
 */
data class WarmColors(
    val isDark: Boolean,
    val page: Color,
    val surface: Color,
    /** Quiet fill on top of a surface: number keys, info boxes, selected rows. */
    val tint: Color,
    val ink: Color,
    val onInk: Color,
    val muted: Color,
    val line: Color,
    /** Unfilled part of bars, rings and sliders. */
    val track: Color,
    /** Borders of controls such as text fields, empty check marks and outlined buttons. */
    val outline: Color,
    val good: Color,
    val warning: Color,
    val bad: Color,
    val record: Color,
    val sun: Color,
    val onSun: Color,
    /** Header colour of the current workout. */
    val header: Color,
    val onHeader: Color,
    /** The current workout's colour, strong enough for thin bars and dots. */
    val mark: Color,
    private val types: Map<WorkoutType, TypeColor>
) {
    fun type(type: WorkoutType): TypeColor = types.getValue(type)

    /** Pill on the header, such as the workout clock. Moves away from the text so it stays readable. */
    val headerChip: Color get() = lerp(header, if (onHeader == Color.White) Color.Black else Color.White, 0.2f)
    /** Behind the steps at the bottom of the Workout tab: a paler version of the header above. */
    val footer: Color get() = lerp(page, header, 0.45f)
    val footerTrack: Color get() = if (isDark) Color.Black.copy(alpha = 0.4f) else surface.copy(alpha = 0.75f)
    /** The steps widget's background. */
    val stepsBand: Color get() = if (isDark) Color(0xFF183526) else Color(0xFFD5F1E3)

    /** Quiet header for screens about the plan rather than one workout. */
    fun withPlainHeader(): WarmColors =
        if (isDark) copy(header = Color(0xFF43304F), onHeader = Color.White, mark = Color(0xFF9D84BD))
        else copy(header = Color(0xFFE3D6EC), onHeader = Aubergine, mark = Color(0xFF8064A8))

    val headerTrack: Color get() = lerp(header, onHeader, 0.2f)
    val hillBack: Color get() = lerp(header, Aubergine, 0.13f)
    val hillFront: Color get() = lerp(header, Aubergine, 0.24f)
}

/** Colours for the given workout, or the neutral set when [type] is null (Body, Log, Profile, setup). */
fun warmColors(isDark: Boolean, type: WorkoutType?): WarmColors {
    val types = if (isDark) DarkTypes else LightTypes
    val current = types.getValue(type ?: WorkoutType.PUSH)
    return if (isDark) WarmColors(
        isDark = true,
        page = Color(0xFF0D0710),
        surface = Color(0xFF271E2C),
        tint = Color(0xFF3D3541),
        ink = Color(0xFFF2F1F3),
        onInk = Color(0xFF0D0710),
        muted = Color(0xFFADABAF),
        line = Color(0xFF2B252E),
        track = Color(0xFF3A333D),
        outline = Color(0xFF747076),
        good = Color(0xFF4DB57F),
        warning = Color(0xFFD99A20),
        bad = Color(0xFFE27A70),
        record = Color(0xFFD0A652),
        sun = Color(0xFFFFD577),
        onSun = Aubergine,
        header = current.fill, onHeader = current.onFill, mark = current.mark, types = types
    ) else WarmColors(
        isDark = false,
        page = LightWash[type] ?: Color(0xFFF4F1F6),
        surface = Color.White,
        tint = Color(0xFFEAE6ED),
        ink = Aubergine,
        onInk = Color.White,
        muted = Color(0xFF65576E),
        line = Color(0xFFDFD6E2),
        track = Color(0xFFDDD3DE),
        outline = Color(0xFF8C8093),
        good = Color(0xFF217549),
        warning = Color(0xFF9A6500),
        bad = Color(0xFFB53A2F),
        record = Color(0xFF8A5C00),
        sun = if (type == WorkoutType.LOWER_BODY) Color(0xFFFFAB48) else Color(0xFFFFE08A),
        onSun = Aubergine,
        header = current.fill, onHeader = current.onFill, mark = current.mark, types = types
    )
}

val LocalWarmColors = staticCompositionLocalOf { warmColors(isDark = false, type = null) }

object Warm {
    val colors: WarmColors
        @Composable @ReadOnlyComposable get() = LocalWarmColors.current
}
