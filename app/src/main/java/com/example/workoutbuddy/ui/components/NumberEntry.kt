package com.example.workoutbuddy.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.workoutbuddy.data.PadText
import com.example.workoutbuddy.data.SetField
import com.example.workoutbuddy.data.formatField
import com.example.workoutbuddy.data.formatNumber
import com.example.workoutbuddy.theme.SheetShape
import com.example.workoutbuddy.theme.Warm
import kotlinx.coroutines.delay

private const val REPEAT_MILLIS = 130L
private const val FAST_REPEAT_MILLIS = 45L
private const val STEPS_BEFORE_FAST = 12

/**
 * One number of a set: minus and plus change it by a step, tapping it opens the number pad.
 * Holding a button keeps going. [onStep] is called with -1 or 1 for each change, and
 * [onStepsDone] once when the button is let go, which is the moment to save.
 */
@Composable
fun NumberStepper(
    field: SetField,
    value: Double?,
    onStep: (Int) -> Unit,
    onStepsDone: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StepButton(Icons.Default.Remove, "Less: ${field.label}", { onStep(-1) }, onStepsDone)
        val text = formatField(field, value)
        val underline = Warm.colors.outline
        Column(
            modifier = Modifier
                .weight(1f)
                .clip(MaterialTheme.shapes.small)
                .clickable(onClickLabel = "Type a number", role = Role.Button, onClick = onEdit)
                .semantics { contentDescription = field.label; stateDescription = text }
                .padding(horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = text,
                modifier = Modifier
                    .drawBehind {
                        drawLine(
                            underline, Offset(0f, size.height), Offset(size.width, size.height), 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
                        )
                    }
                    .padding(horizontal = 8.dp),
                style = if (text.length > 5) MaterialTheme.typography.displaySmall else MaterialTheme.typography.displayMedium,
                color = Warm.colors.ink,
                maxLines = 1
            )
            Text(field.unit, style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted)
        }
        StepButton(Icons.Default.Add, "More: ${field.label}", { onStep(1) }, onStepsDone)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StepButton(icon: ImageVector, description: String, onStep: () -> Unit, onDone: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    var repeating by remember { mutableStateOf(false) }
    val step by rememberUpdatedState(onStep)
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(repeating) {
        var steps = 0
        while (repeating) {
            step()
            delay(if (steps++ < STEPS_BEFORE_FAST) REPEAT_MILLIS else FAST_REPEAT_MILLIS)
        }
    }
    LaunchedEffect(pressed) {
        if (!pressed && repeating) {
            repeating = false
            done()
        }
    }
    Box(
        modifier = Modifier
            .size(60.dp)
            .cardShadow(Warm.colors, CircleShape)
            .clip(CircleShape)
            .background(Warm.colors.surface)
            .combinedClickable(
                interactionSource = interactions,
                indication = LocalIndication.current,
                role = Role.Button,
                onLongClick = { repeating = true },
                onClick = { step(); done() }
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(26.dp), tint = Warm.colors.ink)
    }
}

/**
 * Number pad for typing an exact value. It also holds the exercise's [last] and [best] values as
 * shortcuts, and how much plus and minus change the number by ([step], hidden when null).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NumberPadSheet(
    field: SetField,
    value: Double?,
    onDone: (Double) -> Unit,
    onDismiss: () -> Unit,
    last: Double? = null,
    best: Double? = null,
    step: Double? = null,
    onStepChange: (Double) -> Unit = {}
) {
    var text by rememberSaveable(field) { mutableStateOf("") }
    val pad = PadText(field, text)
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        sheetMaxWidth = if (isLandscape) 820.dp else BottomSheetDefaults.SheetMaxWidth,
        shape = SheetShape,
        containerColor = Warm.colors.surface,
        contentColor = Warm.colors.ink,
        dragHandle = null
    ) {
        val content = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)
        val keys: @Composable (Modifier) -> Unit = { modifier ->
            PadKeys(pad.allowsDecimals, { text = pad.press(it).text }, { text = pad.delete().text }, modifier)
        }
        if (isLandscape) {
            Row(content, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    PadValue(pad, value, last, best, onDone)
                    if (step != null) PadSteps(field, step, onStepChange)
                }
                keys(Modifier.weight(1f).verticalScroll(rememberScrollState()))
            }
        } else {
            Column(Modifier.verticalScroll(rememberScrollState()).then(content)) {
                PadValue(pad, value, last, best, onDone)
                keys(Modifier.padding(bottom = 14.dp))
                if (step != null) PadSteps(field, step, onStepChange)
            }
        }
    }
}

@Composable
private fun ColumnScope.PadValue(pad: PadText, current: Double?, last: Double?, best: Double?, onDone: (Double) -> Unit) {
    val untouched = pad.text.isEmpty()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(pad.kind.label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Button(
            onClick = { onDone(pad.value ?: current ?: 0.0) },
            colors = ButtonDefaults.buttonColors(containerColor = Warm.colors.ink, contentColor = Warm.colors.onInk),
            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp)
        ) { Text("Done", style = MaterialTheme.typography.labelLarge) }
    }
    // Highlighted until something is typed, because the first key replaces it.
    Text(
        text = if (untouched) formatField(pad.kind, current) else pad.display,
        modifier = Modifier
            .align(Alignment.CenterHorizontally)
            .clip(MaterialTheme.shapes.extraSmall)
            .background(if (untouched) Warm.colors.tint else Warm.colors.surface)
            .padding(horizontal = 12.dp),
        style = MaterialTheme.typography.displayMedium,
        maxLines = 1
    )
    Row(
        modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (last != null) ChoiceChip("Last ${formatField(pad.kind, last)}", selected = false, onClick = { onDone(last) })
        if (best != null) ChoiceChip("Best ${formatField(pad.kind, best)}", selected = false, onClick = { onDone(best) })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PadSteps(field: SetField, step: Double, onStepChange: (Double) -> Unit) {
    Text("Plus and minus change by", style = MaterialTheme.typography.bodySmall, color = Warm.colors.muted)
    FlowRow(
        modifier = Modifier.padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        field.steps.forEach { option ->
            ChoiceChip(stepLabel(field, option), selected = option == step, onClick = { onStepChange(option) })
        }
    }
}

private fun stepLabel(field: SetField, step: Double): String = when {
    field == SetField.TIME && step >= 60 -> "${(step / 60).toInt()} min"
    field == SetField.TIME -> "${step.toInt()} s"
    field == SetField.INCLINE -> "${formatNumber(step)}%"
    field == SetField.REPS -> formatNumber(step)
    else -> "${formatNumber(step)} ${field.unit}"
}

@Composable
private fun PadKeys(allowsDecimals: Boolean, onKey: (Char) -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("123", "456", "789", ".0<").forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { key ->
                    val keyModifier = Modifier.weight(1f).height(54.dp)
                    when {
                        key == '.' && !allowsDecimals -> Spacer(keyModifier)
                        key == '<' -> PadKey(onDelete, keyModifier) {
                            Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Delete", Modifier.size(24.dp))
                        }
                        else -> PadKey({ onKey(key) }, keyModifier) {
                            Text(key.toString(), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PadKey(onClick: () -> Unit, modifier: Modifier, content: @Composable () -> Unit) {
    Surface(onClick, modifier, shape = MaterialTheme.shapes.small, color = Warm.colors.tint, contentColor = Warm.colors.ink) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}
