package com.example.workoutbuddy.ui.components

import kotlin.math.roundToInt
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.workoutbuddy.theme.Warm

// Every exercise has two drawings in drawable-nodpi, named after it: ic_ex_* is cropped for the
// round thumbnail and art_ex_* (960x630) shows each position, numbered, with the working muscle in red.
fun exerciseDrawableName(prefix: String, exerciseName: String): String {
    val clean = exerciseName.lowercase()
        .replace(Regex("[^a-z0-9]"), "_")
        .replace(Regex("_+"), "_")
        .trim('_')
    return "${prefix}_ex_$clean"
}

@Composable
private fun exerciseDrawableId(prefix: String, exerciseName: String): Int {
    val context = LocalContext.current
    return remember(prefix, exerciseName) {
        context.resources.getIdentifier(exerciseDrawableName(prefix, exerciseName), "drawable", context.packageName)
    }
}

/** The full drawing of an exercise, or nothing if it has none. */
@Composable
fun ExerciseIllustration(exerciseName: String, modifier: Modifier = Modifier) {
    val resId = exerciseDrawableId("art", exerciseName)
    if (resId == 0) return
    Image(
        painter = painterResource(id = resId),
        contentDescription = "How to do $exerciseName",
        modifier = modifier.aspectRatio(960f / 630f).clip(RoundedCornerShape(20.dp)),
        contentScale = ContentScale.Crop
    )
}

@Composable
fun ExerciseThumbnail(
    exerciseName: String,
    modifier: Modifier = Modifier
) {
    val resId = exerciseDrawableId("ic", exerciseName)

    Crossfade(targetState = resId, label = "exerciseThumbnailCrossfade") { animatedResId ->
        if (animatedResId != 0) {
            Image(
                painter = painterResource(id = animatedResId),
                contentDescription = "$exerciseName thumbnail",
                modifier = modifier
                    .clip(CircleShape)
                    .background(Warm.colors.track),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                modifier = modifier
                    .clip(CircleShape)
                    .background(Warm.colors.tint),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.FitnessCenter,
                    contentDescription = "Placeholder",
                    tint = Warm.colors.ink,
                    modifier = Modifier.fillMaxSize(0.5f)
                )
            }
        }
    }
}

// --- Frequency Slider (Never <-> Always, 5 snap positions) ---

// The middle position is intentionally `null` and unlabeled: it represents "no change" /
// neutral, the same as an exercise with no preference row at all. It's a real, reachable slider
// position (not just a fallback default) so users can explicitly drag back to neutral instead
// of only being able to move away from it.
private val FREQUENCY_SLIDER_STEPS: List<com.example.workoutbuddy.data.Frequency?> = listOf(
    com.example.workoutbuddy.data.Frequency.NEVER,
    com.example.workoutbuddy.data.Frequency.LESS,
    null,
    com.example.workoutbuddy.data.Frequency.OFTEN,
    com.example.workoutbuddy.data.Frequency.ALWAYS
)

private val FREQUENCY_SLIDER_NEUTRAL_DEFAULT_INDEX = 2 // the null/no-change position

/**
 * A 5-position discrete slider between Never and Always, used both in the in-context exercise
 * card menu and the Manage Exercises screen. The middle position is the unlabeled "no change"
 * slot. Reports the snapped [Frequency] (or `null` for "no change") only once the user releases
 * the thumb on a different position than where it started.
 */
@Composable
fun FrequencySlider(
    currentFrequency: com.example.workoutbuddy.data.Frequency?,
    onFrequencyChange: (com.example.workoutbuddy.data.Frequency?) -> Unit,
    modifier: Modifier = Modifier
) {
    val initialIndex = currentFrequency?.let { FREQUENCY_SLIDER_STEPS.indexOf(it) }
        .let { if (it == null || it < 0) FREQUENCY_SLIDER_NEUTRAL_DEFAULT_INDEX else it }
    var sliderPosition by remember(currentFrequency) { mutableFloatStateOf(initialIndex.toFloat()) }
    val snappedIndex = sliderPosition.roundToInt().coerceIn(0, FREQUENCY_SLIDER_STEPS.lastIndex)

    Column(modifier = modifier.fillMaxWidth()) {
        WarmSlider(
            value = sliderPosition,
            onValueChange = { sliderPosition = it },
            onValueChangeFinished = {
                val finalIndex = sliderPosition.roundToInt().coerceIn(0, FREQUENCY_SLIDER_STEPS.lastIndex)
                sliderPosition = finalIndex.toFloat()
                if (finalIndex != initialIndex) {
                    onFrequencyChange(FREQUENCY_SLIDER_STEPS[finalIndex])
                }
            },
            positions = FREQUENCY_SLIDER_STEPS.size
        )
        NotchLabels(listOf("Never", "Less", "", "Often", "Always"), snappedIndex)
    }
}

private val ThumbSize = 26.dp

/** A slider that snaps to [positions] stops, valued 0 to positions - 1. */
@Composable
private fun WarmSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    positions: Int,
    modifier: Modifier = Modifier,
    onValueChangeFinished: (() -> Unit)? = null
) {
    val last = (positions - 1).coerceAtLeast(1)
    WarmSlider(value, onValueChange, 0f..last.toFloat(), modifier, steps = last - 1, onValueChangeFinished)
}

/** Thick rounded slider with a round thumb. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WarmSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null
) {
    val ink = Warm.colors.ink
    val trackColor = Warm.colors.track

    Slider(
        value = value,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        valueRange = valueRange,
        steps = steps,
        modifier = modifier,
        thumb = { Box(Modifier.size(ThumbSize).clip(CircleShape).background(ink)) },
        track = { state ->
            Canvas(Modifier.fillMaxWidth().height(8.dp)) {
                val radius = CornerRadius(size.height / 2)
                drawRoundRect(trackColor, cornerRadius = radius)
                val filled = size.width * ((state.value - valueRange.start) / (valueRange.endInclusive - valueRange.start)).coerceIn(0f, 1f)
                if (filled > 0f) drawRoundRect(ink, size = Size(filled, size.height), cornerRadius = radius)
            }
        }
    )
}

/**
 * Labels centred under the stops of a [WarmSlider], pulled inwards at the ends so they are never
 * cut off. With very large text a label that would overlap its neighbour drops to a second line.
 */
@Composable
private fun NotchLabels(labels: List<String>, selectedIndex: Int) {
    Layout(
        content = {
            labels.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    color = if (selected) Warm.colors.ink else Warm.colors.muted
                )
            }
        },
        modifier = Modifier.fillMaxWidth()
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val width = constraints.maxWidth
        val inset = ThumbSize.toPx() / 2
        val lineHeight = placeables.maxOfOrNull { it.height } ?: 0
        var firstLineEnd = 0
        val positions = placeables.mapIndexed { index, placeable ->
            val fraction = if (labels.size == 1) 0.5f else index.toFloat() / (labels.size - 1)
            val centre = inset + (width - 2 * inset) * fraction
            val x = (centre - placeable.width / 2f).roundToInt().coerceIn(0, (width - placeable.width).coerceAtLeast(0))
            val overlaps = placeable.width > 0 && x < firstLineEnd
            if (!overlaps && placeable.width > 0) firstLineEnd = x + placeable.width + 4.dp.roundToPx()
            x to if (overlaps) lineHeight else 0
        }
        val height = positions.maxOfOrNull { it.second }?.plus(lineHeight) ?: 0

        layout(width, height) {
            placeables.forEachIndexed { index, placeable ->
                placeable.placeRelative(positions[index].first, positions[index].second)
            }
        }
    }
}

// --- Difficulty Slider (Easy -> Hard, 3 snap positions) ---

private val DIFFICULTY_SLIDER_STEPS = listOf(
    com.example.workoutbuddy.data.Difficulty.EASY,
    com.example.workoutbuddy.data.Difficulty.MEDIUM,
    com.example.workoutbuddy.data.Difficulty.HARD
)

/** A slider with evenly spaced snap positions and a label under each one. */
@Composable
fun SnapNotchSlider(
    labels: List<String>,
    selectedIndex: Int,
    onIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val index = selectedIndex.coerceIn(0, labels.lastIndex)

    Column(modifier = modifier.fillMaxWidth()) {
        WarmSlider(
            value = index.toFloat(),
            onValueChange = { onIndexChange(it.roundToInt().coerceIn(0, labels.lastIndex)) },
            positions = labels.size
        )
        NotchLabels(labels, index)
    }
}

/**
 * A 3-position discrete slider between Easy and Hard, used for both the first-launch difficulty
 * ceiling picker and the later settings control. Unlike [FrequencySlider] there's no neutral/
 * untagged state to preserve, so [onSelectedChange] fires on every settled position (including
 * landing back on the value it started at) and callers hold their own "pending selection" state
 * until an explicit Continue/Save action persists it.
 */
@Composable
fun DifficultySlider(
    selected: com.example.workoutbuddy.data.Difficulty,
    onSelectedChange: (com.example.workoutbuddy.data.Difficulty) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedIndex = DIFFICULTY_SLIDER_STEPS.indexOf(selected).coerceIn(0, DIFFICULTY_SLIDER_STEPS.lastIndex)

    SnapNotchSlider(
        labels = listOf("Easy", "Medium", "Hard"),
        selectedIndex = selectedIndex,
        onIndexChange = { index -> onSelectedChange(DIFFICULTY_SLIDER_STEPS[index]) },
        modifier = modifier
    )
}
