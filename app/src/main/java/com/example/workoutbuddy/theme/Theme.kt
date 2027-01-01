package com.example.workoutbuddy.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import com.example.workoutbuddy.data.Appearance

@Composable
fun Appearance.isDark(): Boolean = when (this) {
    Appearance.SYSTEM -> isSystemInDarkTheme()
    Appearance.LIGHT -> false
    Appearance.DARK -> true
}

/**
 * The app's theme. Pass the current workout's [type] on workout screens to use its colours, and
 * leave it out elsewhere. [plainHeader] is for screens about the plan rather than one workout.
 */
@Composable
fun WorkoutBuddyTheme(
    isDark: Boolean = isSystemInDarkTheme(),
    type: WorkoutType? = null,
    plainHeader: Boolean = false,
    content: @Composable () -> Unit
) {
    val colors = remember(isDark, type, plainHeader) { warmColors(isDark, type).let { if (plainHeader) it.withPlainHeader() else it } }
    val scheme = remember(colors) {
        with(colors) {
            (if (isDark) darkColorScheme() else lightColorScheme()).copy(
                primary = ink,
                onPrimary = onInk,
                primaryContainer = tint,
                onPrimaryContainer = ink,
                secondary = ink,
                onSecondary = onInk,
                secondaryContainer = tint,
                onSecondaryContainer = ink,
                tertiary = mark,
                background = page,
                onBackground = ink,
                surface = surface,
                onSurface = ink,
                surfaceVariant = tint,
                onSurfaceVariant = muted,
                surfaceTint = surface,
                surfaceContainerLowest = surface,
                surfaceContainerLow = surface,
                surfaceContainer = surface,
                surfaceContainerHigh = surface,
                surfaceContainerHighest = surface,
                outline = outline,
                outlineVariant = line,
                error = bad,
                onError = onInk
            )
        }
    }
    CompositionLocalProvider(LocalWarmColors provides colors) {
        MaterialTheme(colorScheme = scheme, typography = Typography, shapes = Shapes, content = content)
    }
}
