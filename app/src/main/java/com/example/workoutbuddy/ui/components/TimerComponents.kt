package com.example.workoutbuddy.ui.components

import android.content.res.Configuration
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import com.example.workoutbuddy.audio.AppSound
import com.example.workoutbuddy.data.MAX_REST_SECONDS
import com.example.workoutbuddy.data.MIN_REST_SECONDS
import com.example.workoutbuddy.data.REST_STEP_SECONDS
import com.example.workoutbuddy.data.formatTime
import com.example.workoutbuddy.theme.PillShape
import com.example.workoutbuddy.theme.Warm
import com.example.workoutbuddy.ui.util.LocalSoundPlayer

/** The exercise that comes after a timer, with [detail] such as "Set 2 · 80 kg × 8 reps". */
data class NextUp(val name: String, val detail: String)

/** Timer for an exercise done for a time, such as a plank or a run. Tapping the ring pauses it. [numbers] go under the ring. */
@Composable
fun CountdownTimerScreen(
    exerciseName: String,
    remainingSeconds: Int,
    totalDuration: Int,
    isPaused: Boolean,
    next: NextUp?,
    onTapTimer: () -> Unit,
    onDone: () -> Unit,
    onCancel: () -> Unit,
    onMinimize: () -> Unit,
    numbers: @Composable () -> Unit = {}
) {
    val soundPlayer = LocalSoundPlayer.current
    TimerScreen(
        title = exerciseName,
        remainingSeconds = remainingSeconds,
        totalDuration = totalDuration,
        ringNote = if (isPaused) "Paused, tap to resume" else "Tap to pause",
        isPaused = isPaused,
        onTapRing = onTapTimer,
        onMinimize = onMinimize
    ) {
        numbers()
        NextUpText("After this", next)
        Spacer(Modifier.weight(1f).heightIn(min = 16.dp))
        TimerButtons(
            onMinimize = { soundPlayer.play(AppSound.BUTTON_TAP); onMinimize() },
            action = "Done",
            onAction = { soundPlayer.play(AppSound.BUTTON_TAP); onDone() }
        )
        TextButton(
            onClick = { soundPlayer.play(AppSound.BUTTON_TAP); onCancel() },
            modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp)
        ) { Text("Cancel timer", style = MaterialTheme.typography.labelLarge, color = Warm.colors.bad) }
    }
}

/** Rest between sets. Changing the rest time here also remembers it for the exercise. */
@Composable
fun RestTimerScreen(
    exerciseName: String,
    remainingSeconds: Int,
    totalDuration: Int,
    next: NextUp?,
    onAdjust: (Int) -> Unit,
    onSkip: () -> Unit,
    onMinimize: () -> Unit
) {
    val soundPlayer = LocalSoundPlayer.current
    TimerScreen(
        title = "Rest",
        remainingSeconds = remainingSeconds,
        totalDuration = totalDuration,
        onMinimize = onMinimize
    ) {
        NextUpText("Next up", next)
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RestStepButton(-REST_STEP_SECONDS, totalDuration, onAdjust)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Rest time", style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted)
                Text(formatTime(totalDuration), style = MaterialTheme.typography.titleLarge)
            }
            RestStepButton(REST_STEP_SECONDS, totalDuration, onAdjust)
        }
        Text(
            text = "Remembered for $exerciseName",
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = Warm.colors.muted,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.weight(1f).heightIn(min = 16.dp))
        TimerButtons(
            onMinimize = { soundPlayer.play(AppSound.BUTTON_TAP); onMinimize() },
            action = "Skip rest",
            onAction = { soundPlayer.play(AppSound.BUTTON_TAP); onSkip() }
        )
    }
}

/** Big ring on a coloured header with [controls] under it, or beside it in landscape. */
@Composable
private fun TimerScreen(
    title: String,
    remainingSeconds: Int,
    totalDuration: Int,
    onMinimize: () -> Unit,
    ringNote: String? = null,
    isPaused: Boolean = false,
    onTapRing: (() -> Unit)? = null,
    controls: @Composable ColumnScope.() -> Unit
) {
    FullScreenDialog(onDismissRequest = onMinimize, onHeader = true) {
        val ring: @Composable (Dp) -> Unit = { size ->
            TimerRing(remainingSeconds, totalDuration, ringNote, isPaused, onTapRing, Modifier.size(size))
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val height = maxHeight
            val width = maxWidth
            if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                Row {
                    CompositionLocalProvider(LocalContentColor provides Warm.colors.onHeader) {
                        Column(
                            modifier = Modifier
                                .weight(0.44f)
                                .fillMaxHeight()
                                .background(Warm.colors.header)
                                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical))
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(title, Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                ring((height - 120.dp).coerceAtMost(width * 0.36f))
                            }
                        }
                    }
                    Column(
                        Modifier
                            .weight(0.56f)
                            .verticalScroll(rememberScrollState())
                            .heightIn(min = height)
                            .height(IntrinsicSize.Min)
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End + WindowInsetsSides.Vertical))
                            .padding(20.dp),
                        content = controls
                    )
                }
            } else {
                Column(Modifier.verticalScroll(rememberScrollState()).heightIn(min = height).height(IntrinsicSize.Min)) {
                    HillsHeader {
                        Text(title, style = MaterialTheme.typography.headlineLarge)
                        Spacer(Modifier.height(20.dp))
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            // Leaves room for the controls on short screens and with large text.
                            ring((height - 430.dp * LocalDensity.current.fontScale).coerceIn(190.dp, width * 0.72f))
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                    Column(
                        Modifier.weight(1f).navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp),
                        content = controls
                    )
                }
            }
        }
    }
}

@Composable
private fun TimerRing(
    remainingSeconds: Int,
    totalDuration: Int,
    note: String?,
    isPaused: Boolean,
    onTap: (() -> Unit)?,
    modifier: Modifier
) {
    // A small pulse in the last three seconds.
    val scale by animateFloatAsState(
        targetValue = if (!isPaused && remainingSeconds in 1..3) 1.05f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessHigh),
        label = "timerPulse"
    )
    ProgressRing(
        fraction = if (totalDuration > 0) remainingSeconds.toFloat() / totalDuration else 0f,
        color = Warm.colors.onHeader,
        track = Warm.colors.headerTrack,
        stroke = 18.dp,
        modifier = modifier
            .scale(scale)
            .clip(CircleShape)
            .then(if (onTap != null) Modifier.clickable(onClickLabel = if (isPaused) "Resume" else "Pause", onClick = onTap) else Modifier)
    ) {
        val time = formatTime(remainingSeconds)
        Text(
            time,
            style = if (time.length > 5) MaterialTheme.typography.displaySmall else MaterialTheme.typography.displayLarge,
            maxLines = 1
        )
        Text("left of ${formatTime(totalDuration)}", style = MaterialTheme.typography.bodyMedium)
        if (note != null) Text(note, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun NextUpText(label: String, next: NextUp?) {
    if (next == null) return
    Text(label, style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted)
    Text(next.name, style = MaterialTheme.typography.titleLarge)
    Text(next.detail, style = MaterialTheme.typography.bodyMedium, color = Warm.colors.muted)
}

@Composable
private fun TimerButtons(onMinimize: () -> Unit, action: String, onAction: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SecondaryButton("Minimise", onMinimize, Modifier.weight(1f))
        PrimaryButton(action, onAction, Modifier.weight(1.2f))
    }
}

@Composable
private fun RestStepButton(change: Int, current: Int, onAdjust: (Int) -> Unit, compact: Boolean = false) {
    val soundPlayer = LocalSoundPlayer.current
    val enabled = if (change < 0) current > MIN_REST_SECONDS else current < MAX_REST_SECONDS
    val label = "${if (change < 0) "−" else "+"}${REST_STEP_SECONDS}s"
    val modifier = Modifier.semantics {
        contentDescription = "${if (change < 0) "Shorten" else "Lengthen"} rest by $REST_STEP_SECONDS seconds"
    }
    val onClick = { soundPlayer.play(AppSound.BUTTON_TAP); onAdjust(change) }
    val content = if (enabled) Warm.colors.ink else Warm.colors.muted
    if (compact) {
        TextButton(onClick, modifier, enabled, contentPadding = PaddingValues(horizontal = 8.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = content)
        }
    } else {
        Box(
            modifier = modifier
                .cardShadow(Warm.colors, PillShape)
                .clip(PillShape)
                .background(Warm.colors.surface)
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 24.dp, vertical = 15.dp)
        ) { Text(label, style = MaterialTheme.typography.labelLarge, color = content) }
    }
}

/** Compact rest time with buttons to change it, for the exercise screen. */
@Composable
fun RestTimeStepper(seconds: Int, onAdjust: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text("Rest", style = MaterialTheme.typography.bodyMedium, color = Warm.colors.muted)
        RestStepButton(-REST_STEP_SECONDS, seconds, onAdjust, compact = true)
        Text(
            text = formatTime(seconds),
            modifier = Modifier.widthIn(min = 40.dp),
            style = MaterialTheme.typography.titleSmall,
            color = Warm.colors.ink,
            textAlign = TextAlign.Center
        )
        RestStepButton(REST_STEP_SECONDS, seconds, onAdjust, compact = true)
    }
}

/** A minimised timer. Tapping it opens the full timer again. */
@Composable
fun TimerBanner(
    label: String,
    remainingSeconds: Int,
    action: String,
    onAction: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val soundPlayer = LocalSoundPlayer.current
    Surface(
        onClick = { soundPlayer.play(AppSound.BUTTON_TAP); onOpen() },
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = Warm.colors.ink,
        contentColor = Warm.colors.onInk
    ) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(formatTime(remainingSeconds), Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { soundPlayer.play(AppSound.BUTTON_TAP); onAction() }, modifier = Modifier.heightIn(min = 52.dp)) {
                Text(action, style = MaterialTheme.typography.labelLarge, color = Warm.colors.onInk)
            }
        }
    }
}
