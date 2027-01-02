package com.example.workoutbuddy.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.workoutbuddy.theme.Warm
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** A large number with buttons to step it, used for set up questions. */
@Composable
fun CountStepper(
    value: String,
    unit: String,
    decreaseDescription: String,
    increaseDescription: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    repeatOnHold: Boolean = false
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RoundButton("−", decreaseDescription, repeatOnHold, onDecrease)
        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.displayMedium, color = Warm.colors.ink, maxLines = 1)
            Text(unit, style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted, textAlign = TextAlign.Center)
        }
        RoundButton("+", increaseDescription, repeatOnHold, onIncrease)
    }
}

/** A plus or minus button. With [repeatOnHold] it keeps going while it is held. */
@Composable
internal fun RoundButton(
    symbol: String,
    description: String,
    repeatOnHold: Boolean,
    onClick: () -> Unit,
    size: Dp = 60.dp
) {
    val scope = rememberCoroutineScope()
    var pressed by remember { mutableStateOf(false) }
    val currentOnClick by rememberUpdatedState(onClick)
    val press = Modifier.pointerInput(repeatOnHold) {
        awaitEachGesture {
            awaitFirstDown()
            pressed = true
            var isHeld = false
            val job = scope.launch {
                delay(350L)
                isHeld = true
                while (isActive) {
                    currentOnClick()
                    delay(80L)
                }
            }
            try {
                // Null when the finger starts to scroll the page instead.
                val up = waitForUpOrCancellation()
                if (up != null && !isHeld) currentOnClick()
            } finally {
                job.cancel()
                pressed = false
            }
        }
    }
    Box(
        modifier = Modifier
            .size(size)
            .cardShadow(Warm.colors, CircleShape)
            .clip(CircleShape)
            .background(if (pressed) Warm.colors.tint else Warm.colors.surface)
            .then(if (repeatOnHold) press else Modifier.clickable(onClick = onClick))
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick { currentOnClick(); true }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(symbol, style = MaterialTheme.typography.headlineSmall, color = Warm.colors.ink)
    }
}
