package com.example.workoutbuddy.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.example.workoutbuddy.plan.Recovery
import com.example.workoutbuddy.theme.PillShape
import com.example.workoutbuddy.theme.SheetShape
import com.example.workoutbuddy.theme.Warm
import com.example.workoutbuddy.theme.WarmColors
import com.example.workoutbuddy.theme.WorkoutType

// The building blocks every screen shares. Prefer these over styling Material components by hand.

// --- Headers ---

/** Room to leave under a header's content so the hills never run behind text. */
private val HillsHeight = 58.dp

/**
 * Coloured header with hills and a wavy bottom edge. It runs up behind the status bar, so the
 * screen must not add status bar padding of its own. Turn [behindStatusBar] off for a header that
 * sits below other content.
 */
@Composable
fun HillsHeader(
    modifier: Modifier = Modifier,
    behindStatusBar: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = Warm.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind { drawHills(colors) }
            .then(if (behindStatusBar) Modifier.statusBarsPadding().padding(top = 12.dp) else Modifier)
            .padding(start = 20.dp, end = 20.dp, bottom = HillsHeight)
    ) {
        CompositionLocalProvider(LocalContentColor provides colors.onHeader) { content() }
    }
}

private fun DrawScope.drawHills(colors: WarmColors) {
    val h = size.height
    val sx = size.width / 290f // the drawing is 290 units wide
    val u = 1.2.dp.toPx() // vertical unit, so hills keep their height on wide screens
    fun path(build: Path.() -> Unit) = Path().apply(build)
    drawRect(colors.header)
    drawPath(path {
        moveTo(0f, h - 26 * u)
        quadraticTo(70 * sx, h - 40 * u, 150 * sx, h - 38 * u)
        quadraticTo(230 * sx, h - 36 * u, 290 * sx, h - 58 * u)
        lineTo(290 * sx, h); lineTo(0f, h); close()
    }, colors.hillBack)
    drawPath(path {
        moveTo(0f, h - 16 * u)
        quadraticTo(110 * sx, h - 26 * u, 180 * sx, h - 34 * u)
        quadraticTo(250 * sx, h - 42 * u, 290 * sx, h - 26 * u)
        lineTo(290 * sx, h); lineTo(0f, h); close()
    }, colors.hillFront)
    drawPath(path {
        moveTo(0f, h - 20 * u)
        cubicTo(55 * sx, h - 46 * u, 120 * sx, h, 180 * sx, h - 15 * u)
        cubicTo(240 * sx, h - 30 * u, 262 * sx, h - 26 * u, 290 * sx, h - 16 * u)
        lineTo(290 * sx, h + 1); lineTo(0f, h + 1); close()
    }, colors.page)
}

/** Large screen title, with an optional back button before it and [trailing] content after it. */
@Composable
fun ScreenTitle(
    text: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    backDescription: String = "Back",
    trailing: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(start = if (onBack == null) 20.dp else 8.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = backDescription, tint = Warm.colors.ink)
            }
        }
        Text(
            text = text,
            modifier = Modifier.weight(1f).semantics { heading() },
            style = if (onBack == null) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineSmall,
            color = Warm.colors.ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        trailing()
    }
}

// --- Surfaces ---

/** Raised card with soft corners. */
@Composable
fun WarmCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = MaterialTheme.shapes.medium
    Column(
        modifier = modifier
            .fillMaxWidth()
            .cardShadow(Warm.colors, shape)
            .clip(shape)
            .background(Warm.colors.surface)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(contentPadding),
        content = content
    )
}

fun Modifier.cardShadow(colors: WarmColors, shape: androidx.compose.ui.graphics.Shape): Modifier =
    shadow(
        elevation = if (colors.isDark) 2.dp else 5.dp,
        shape = shape,
        ambientColor = if (colors.isDark) Color.Black else colors.ink,
        spotColor = if (colors.isDark) Color.Black else colors.ink.copy(alpha = 0.5f)
    )

/** Panel used as the content of a centred [androidx.compose.ui.window.Dialog]. */
@Composable
fun DialogPanel(
    modifier: Modifier = Modifier,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = Warm.colors.surface,
        contentColor = Warm.colors.ink
    ) {
        Column(Modifier.padding(20.dp), horizontalAlignment = horizontalAlignment, content = content)
    }
}

/** Yellow band that marks a personal record. */
@Composable
fun RecordBand(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraSmall)
            .background(Warm.colors.sun)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        style = MaterialTheme.typography.titleSmall,
        color = Warm.colors.onSun
    )
}

/** Coloured tag naming a workout type. */
@Composable
fun WorkoutTypeTag(type: WorkoutType, modifier: Modifier = Modifier) {
    val color = Warm.colors.type(type)
    Text(
        text = type.label,
        modifier = modifier.clip(PillShape).background(color.fill).padding(horizontal = 11.dp, vertical = 3.dp),
        style = MaterialTheme.typography.labelMedium,
        color = color.onFill
    )
}

// --- Buttons and choices ---

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 54.dp),
        enabled = enabled,
        shape = PillShape,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Warm.colors.ink,
            contentColor = Warm.colors.onInk,
            disabledContainerColor = Warm.colors.track,
            disabledContentColor = Warm.colors.muted
        )
    ) { ButtonLabel(text, icon) }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    color: Color = Warm.colors.ink
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 54.dp),
        enabled = enabled,
        shape = PillShape,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        border = BorderStroke(1.5.dp, if (enabled) Warm.colors.outline else Warm.colors.track),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color, disabledContentColor = Warm.colors.muted)
    ) { ButtonLabel(text, icon) }
}

@Composable
private fun ButtonLabel(text: String, icon: ImageVector?) {
    if (icon != null) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
    }
    Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
}

/** One choice out of a few short ones, such as Results / Recovery. */
@Composable
fun SegmentedPills(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = Warm.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(PillShape)
            .background(colors.surface)
            .padding(4.dp)
            .selectableGroup()
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(PillShape)
                    .background(if (selected) colors.ink else Color.Transparent)
                    .selectable(selected = selected, role = Role.Tab) { onSelect(index) }
                    .heightIn(min = 44.dp)
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) colors.onInk else colors.ink,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/** Small selectable pill for filters, presets and steps. */
@Composable
fun ChoiceChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = Warm.colors
    Surface(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        shape = PillShape,
        color = if (selected) colors.ink else Color.Transparent,
        contentColor = if (selected) colors.onInk else colors.ink,
        border = if (selected) null else BorderStroke(1.5.dp, colors.outline)
    ) {
        Text(text, Modifier.padding(horizontal = 14.dp, vertical = 9.dp), style = MaterialTheme.typography.labelMedium)
    }
}

/** Full-width choice in a list where one option is picked. */
@Composable
fun OptionRow(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    note: String? = null
) {
    val colors = Warm.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .cardShadow(colors, MaterialTheme.shapes.medium)
            .clip(MaterialTheme.shapes.medium)
            .background(if (selected) colors.ink else colors.surface)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 54.dp)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val content = if (selected) colors.onInk else colors.ink
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = content)
        if (note != null) Text(note, style = MaterialTheme.typography.labelMedium, color = content)
    }
}

/** Round check mark. Decorative: put the click and the state on the row that contains it. */
@Composable
fun CheckMark(checked: Boolean, modifier: Modifier = Modifier, size: Dp = 26.dp) {
    val colors = Warm.colors
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (checked) colors.ink else Color.Transparent)
            .then(if (checked) Modifier else Modifier.drawBehind {
                drawCircle(colors.outline, radius = this.size.minDimension / 2 - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
            }),
        contentAlignment = Alignment.Center
    ) {
        if (checked) Icon(Icons.Default.Check, null, Modifier.size(size * 0.65f), tint = colors.onInk)
    }
}

@Composable
fun warmTextFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Warm.colors.ink,
    unfocusedTextColor = Warm.colors.ink,
    focusedContainerColor = Warm.colors.surface,
    unfocusedContainerColor = Warm.colors.surface,
    focusedBorderColor = Warm.colors.ink,
    unfocusedBorderColor = Warm.colors.outline,
    cursorColor = Warm.colors.ink,
    focusedPlaceholderColor = Warm.colors.muted,
    unfocusedPlaceholderColor = Warm.colors.muted
)

@Composable
fun warmSwitchColors(): SwitchColors = SwitchDefaults.colors(
    checkedThumbColor = Warm.colors.onInk,
    checkedTrackColor = Warm.colors.ink,
    uncheckedThumbColor = Warm.colors.surface,
    uncheckedTrackColor = Warm.colors.outline,
    uncheckedBorderColor = Warm.colors.outline
)

// --- Progress ---

/** Thin progress bar. Unlike Material's, it leaves no dot at the end of an empty track. */
@Composable
fun WarmProgressBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    color: Color = Warm.colors.mark,
    height: Dp = 7.dp,
    track: Color = Warm.colors.track
) {
    Canvas(modifier.fillMaxWidth().height(height).clip(PillShape)) {
        drawRect(track)
        val width = size.width * fraction.coerceIn(0f, 1f)
        drawRoundRect(color, Offset(width - size.width, 0f), size, cornerRadius = CornerRadius(size.height / 2))
    }
}

/** Ring that fills clockwise from the top, with [content] in the middle. */
@Composable
fun ProgressRing(
    fraction: Float,
    color: Color,
    track: Color,
    modifier: Modifier = Modifier,
    stroke: Dp = 12.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier = modifier.aspectRatio(1f).drawBehind {
            val width = stroke.toPx()
            val arc = Size(size.width - width, size.height - width)
            val topLeft = Offset(width / 2, width / 2)
            drawArc(track, 0f, 360f, false, topLeft, arc, style = Stroke(width))
            if (fraction > 0f) {
                drawArc(color, -90f, 360f * fraction.coerceAtMost(1f), false, topLeft, arc, style = Stroke(width, cap = StrokeCap.Round))
            }
        },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, content = content)
    }
}

/** Red, amber or green for how recovered a muscle is. Green means ready to train. */
@Composable
fun recoveryColor(percent: Int): Color = when {
    percent >= READY_PERCENT -> Warm.colors.good
    percent >= 50 -> Warm.colors.warning
    else -> Warm.colors.bad
}

const val READY_PERCENT = 100 - Recovery.READY_FATIGUE_PCT.toInt()

// --- Rank badge ---

private val RankColors = listOf(
    "Bronze" to Color(0xFFC98658),
    "Silver" to Color(0xFFB7BECB),
    "Gold" to Color(0xFFFFC63F),
    "Platinum" to Color(0xFF86D6C6),
    "Diamond" to Color(0xFF84C6F2),
    "Master" to Color(0xFFBFA0F2),
    "Grandmaster" to Color(0xFFFF8570),
    "Legend" to Color(0xFF3A2149)
)

/** A weight plate with eight marks on its rim. One more is lit at each rank, and Legend turns gold. */
@Composable
fun RankBadge(rank: String, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    val index = RankColors.indexOfFirst { it.first == rank }.let { if (it < 0) RankColors.lastIndex else it }
    Canvas(modifier.size(size).semantics { contentDescription = "$rank rank badge" }) {
        val u = this.size.minDimension / 100f
        val plate = RankColors[index].second
        val legend = index == RankColors.lastIndex
        val ink = Color(0xFF2D1A3A)
        val gold = Color(0xFFFFC63F)
        fun shade(amount: Float) = lerp(plate, ink, amount)
        // Silver is so light that its white marks need a darker rim to stand out.
        val rim = if (rank == "Silver") 0.5f else 0.3f

        drawCircle(if (legend) plate else shade(rim), 47 * u)
        drawCircle(if (legend) gold else shade(rim + 0.3f), 46 * u, style = Stroke(3 * u))
        repeat(RankColors.size) { i ->
            val lit = if (legend) gold else Color.White
            drawArc(
                color = if (i <= index) lit else shade(rim + 0.2f),
                startAngle = i * 45f - 90f + 3.8f,
                sweepAngle = 37.5f,
                useCenter = false,
                topLeft = Offset(center.x - 38 * u, center.y - 38 * u),
                size = Size(76 * u, 76 * u),
                style = Stroke(7 * u)
            )
        }
        drawCircle(if (legend) Color(0xFF6B4580) else plate, 29 * u)
        repeat(3) { i ->
            rotate(i * 120f) {
                drawRoundRect(
                    color = if (legend) plate else shade(0.55f),
                    topLeft = Offset(center.x - 8 * u, center.y - 24.5f * u),
                    size = Size(16 * u, 7 * u),
                    cornerRadius = CornerRadius(3.5f * u)
                )
            }
        }
        drawCircle(if (legend) gold else shade(0.75f), 10 * u)
        drawCircle(if (legend) plate else Color(0xFFFFE08A), 5 * u)
    }
}

// --- System bars ---

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Makes the status and navigation bar icons readable. Also call it inside full-screen dialogs,
 * which have a window of their own. Set [onHeader] when a coloured header is behind the status bar.
 */
@Composable
fun SystemBarIcons(onHeader: Boolean = false) {
    val view = LocalView.current
    if (view.isInEditMode) return
    val colors = Warm.colors
    val darkStatusIcons = if (onHeader) colors.onHeader != Color.White else !colors.isDark
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: view.context.findActivity()?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = darkStatusIcons
            isAppearanceLightNavigationBars = !colors.isDark
        }
    }
}

/** A dialog that covers the whole screen, with bars drawn behind by its content. */
@Composable
fun FullScreenDialog(onDismissRequest: () -> Unit, onHeader: Boolean = false, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        SystemBarIcons(onHeader)
        Surface(Modifier.fillMaxSize(), color = Warm.colors.page, contentColor = Warm.colors.ink, content = content)
    }
}

/** Sheet with a title and a list of things to choose from. */
@Composable
fun MenuSheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ContentSheet(onDismiss) {
        Text(title, Modifier.padding(bottom = 6.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        content()
    }
}

/** Sheet that is as tall as what it shows. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContentSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = SheetShape,
        containerColor = Warm.colors.surface,
        contentColor = Warm.colors.ink,
        dragHandle = null
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 20.dp, bottom = 12.dp),
            content = content
        )
    }
}

@Composable
fun MenuRow(
    text: String,
    onClick: () -> Unit,
    color: Color = Warm.colors.ink,
    leading: @Composable () -> Unit = {},
    trailing: @Composable () -> Unit = {}
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 54.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        leading()
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = color)
        trailing()
    }
    HorizontalDivider(color = Warm.colors.line)
}
