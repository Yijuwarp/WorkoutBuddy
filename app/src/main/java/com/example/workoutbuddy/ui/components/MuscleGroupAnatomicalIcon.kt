package com.example.workoutbuddy.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Renders an anatomical body silhouette icon for any muscle group,
 * with the target muscle group highlighted in solid bright white on a dark slate background,
 * matching the reference exercise app design style.
 */
@Composable
fun MuscleGroupAnatomicalIcon(
    muscleGroup: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp
) {
    val shape = RoundedCornerShape(10.dp)
    val containerBg = Color(0xFF1E222D)
    val containerBorder = Color(0xFF2C3242)

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(containerBg)
            .border(1.dp, containerBorder, shape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.75f)) {
            val h = this.size.height

            val bodyColor = Color(0xFF4A5268) // Dark slate mannequin color
            val highlightColor = Color.White    // Target muscle highlight color

            // Normalize muscle group string
            val normalized = muscleGroup.trim().lowercase()

            when {
                normalized.contains("chest") -> drawTorsoFront(bodyColor, chest = highlightColor)
                normalized.contains("abs") || normalized.contains("core") -> drawTorsoFront(bodyColor, abs = highlightColor)
                normalized.contains("bicep") -> drawArmsFront(bodyColor, biceps = highlightColor)
                normalized.contains("shoulder") -> drawTorsoFront(bodyColor, shoulders = highlightColor)
                normalized.contains("quad") || normalized.contains("quadricep") -> drawLegsFront(bodyColor, quads = highlightColor)
                normalized.contains("forearm") -> drawArmsFront(bodyColor, forearms = highlightColor)
                
                normalized.contains("back") -> drawTorsoRear(bodyColor, back = highlightColor)
                normalized.contains("lat") -> drawTorsoRear(bodyColor, lats = highlightColor)
                normalized.contains("trap") -> drawTorsoRear(bodyColor, traps = highlightColor)
                normalized.contains("tricep") -> drawArmsRear(bodyColor, triceps = highlightColor)
                normalized.contains("glute") -> drawLegsRear(bodyColor, glutes = highlightColor)
                normalized.contains("hamstring") -> drawLegsRear(bodyColor, hamstrings = highlightColor)
                normalized.contains("calf") || normalized.contains("calves") -> drawLegsRear(bodyColor, calves = highlightColor)
                normalized.contains("leg") -> drawLegsFront(bodyColor, quads = highlightColor, calves = highlightColor)
                normalized.contains("cardio") -> drawCardioIcon(bodyColor, highlightColor)
                else -> drawTorsoFront(bodyColor, chest = highlightColor, abs = highlightColor) // Full Body / Fallback
            }
        }
    }
}

// --- Front Torso Drawing ---
private fun DrawScope.drawTorsoFront(
    bodyColor: Color,
    chest: Color? = null,
    abs: Color? = null,
    shoulders: Color? = null
) {
    val cx = size.width / 2f
    val h = size.height

    // Head
    drawCircle(color = bodyColor, radius = h * 0.10f, center = Offset(cx, h * 0.12f))

    // Shoulders base
    val shoulderPath = Path().apply {
        moveTo(cx - h * 0.32f, h * 0.30f)
        lineTo(cx - h * 0.18f, h * 0.22f)
        lineTo(cx + h * 0.18f, h * 0.22f)
        lineTo(cx + h * 0.32f, h * 0.30f)
        lineTo(cx + h * 0.26f, h * 0.40f)
        lineTo(cx - h * 0.26f, h * 0.40f)
        close()
    }
    drawPath(shoulderPath, color = shoulders ?: bodyColor)

    // Torso outline
    val torsoPath = Path().apply {
        moveTo(cx - h * 0.22f, h * 0.30f)
        lineTo(cx + h * 0.22f, h * 0.30f)
        lineTo(cx + h * 0.16f, h * 0.72f)
        lineTo(cx - h * 0.16f, h * 0.72f)
        close()
    }
    drawPath(torsoPath, color = bodyColor)

    // Chest Pecs (Highlight if set)
    if (chest != null) {
        val leftPec = Path().apply {
            moveTo(cx - h * 0.20f, h * 0.32f)
            lineTo(cx - h * 0.03f, h * 0.32f)
            lineTo(cx - h * 0.03f, h * 0.46f)
            lineTo(cx - h * 0.16f, h * 0.46f)
            close()
        }
        val rightPec = Path().apply {
            moveTo(cx + h * 0.03f, h * 0.32f)
            lineTo(cx + h * 0.20f, h * 0.32f)
            lineTo(cx + h * 0.16f, h * 0.46f)
            lineTo(cx + h * 0.03f, h * 0.46f)
            close()
        }
        drawPath(leftPec, color = chest)
        drawPath(rightPec, color = chest)
    }

    // Abs 6-Pack Grid (Highlight if set)
    if (abs != null) {
        val absPath = Path().apply {
            val startY = h * 0.48f
            val blockH = h * 0.07f
            val gap = h * 0.02f
            for (i in 0..2) {
                val y = startY + i * (blockH + gap)
                addRoundRect(
                    androidx.compose.ui.geometry.RoundRect(
                        left = cx - h * 0.12f,
                        top = y,
                        right = cx - h * 0.02f,
                        bottom = y + blockH,
                        cornerRadius = CornerRadius(h * 0.015f)
                    )
                )
                addRoundRect(
                    androidx.compose.ui.geometry.RoundRect(
                        left = cx + h * 0.02f,
                        top = y,
                        right = cx + h * 0.12f,
                        bottom = y + blockH,
                        cornerRadius = CornerRadius(h * 0.015f)
                    )
                )
            }
        }
        drawPath(absPath, color = abs)
    }
}

// --- Rear Torso Drawing ---
private fun DrawScope.drawTorsoRear(
    bodyColor: Color,
    back: Color? = null,
    lats: Color? = null,
    traps: Color? = null
) {
    val cx = size.width / 2f
    val h = size.height

    // Head
    drawCircle(color = bodyColor, radius = h * 0.10f, center = Offset(cx, h * 0.12f))

    // Rear Torso Outline
    val torsoPath = Path().apply {
        moveTo(cx - h * 0.24f, h * 0.26f)
        lineTo(cx + h * 0.24f, h * 0.26f)
        lineTo(cx + h * 0.16f, h * 0.72f)
        lineTo(cx - h * 0.16f, h * 0.72f)
        close()
    }
    drawPath(torsoPath, color = bodyColor)

    // Traps (Diamond top)
    if (traps != null || back != null) {
        val trapPath = Path().apply {
            moveTo(cx, h * 0.18f)
            lineTo(cx + h * 0.18f, h * 0.30f)
            lineTo(cx, h * 0.44f)
            lineTo(cx - h * 0.18f, h * 0.30f)
            close()
        }
        drawPath(trapPath, color = traps ?: back ?: bodyColor)
    }

    // Lats (Wings)
    if (lats != null || back != null) {
        val leftLat = Path().apply {
            moveTo(cx - h * 0.22f, h * 0.30f)
            lineTo(cx - h * 0.04f, h * 0.38f)
            lineTo(cx - h * 0.04f, h * 0.58f)
            lineTo(cx - h * 0.15f, h * 0.58f)
            close()
        }
        val rightLat = Path().apply {
            moveTo(cx + h * 0.22f, h * 0.30f)
            lineTo(cx + h * 0.04f, h * 0.38f)
            lineTo(cx + h * 0.04f, h * 0.58f)
            lineTo(cx + h * 0.15f, h * 0.58f)
            close()
        }
        drawPath(leftLat, color = lats ?: back ?: bodyColor)
        drawPath(rightLat, color = lats ?: back ?: bodyColor)
    }
}

// --- Front Arms Drawing ---
private fun DrawScope.drawArmsFront(
    bodyColor: Color,
    biceps: Color? = null,
    forearms: Color? = null
) {
    val cx = size.width / 2f
    val h = size.height

    // Torso silhouette ghost
    drawTorsoFront(bodyColor.copy(alpha = 0.4f))

    // Biceps (Left & Right upper arms)
    val bicepColor = biceps ?: bodyColor
    drawRoundRect(
        color = bicepColor,
        topLeft = Offset(cx - h * 0.34f, h * 0.32f),
        size = Size(h * 0.10f, h * 0.22f),
        cornerRadius = CornerRadius(h * 0.04f)
    )
    drawRoundRect(
        color = bicepColor,
        topLeft = Offset(cx + h * 0.24f, h * 0.32f),
        size = Size(h * 0.10f, h * 0.22f),
        cornerRadius = CornerRadius(h * 0.04f)
    )

    // Forearms
    if (forearms != null) {
        drawRoundRect(
            color = forearms,
            topLeft = Offset(cx - h * 0.35f, h * 0.56f),
            size = Size(h * 0.09f, h * 0.22f),
            cornerRadius = CornerRadius(h * 0.03f)
        )
        drawRoundRect(
            color = forearms,
            topLeft = Offset(cx + h * 0.26f, h * 0.56f),
            size = Size(h * 0.09f, h * 0.22f),
            cornerRadius = CornerRadius(h * 0.03f)
        )
    }
}

// --- Rear Arms Drawing ---
private fun DrawScope.drawArmsRear(
    bodyColor: Color,
    triceps: Color? = null
) {
    val cx = size.width / 2f
    val h = size.height

    // Torso silhouette ghost
    drawTorsoRear(bodyColor.copy(alpha = 0.4f))

    // Triceps (Posterior upper arms)
    val tricepColor = triceps ?: bodyColor
    drawRoundRect(
        color = tricepColor,
        topLeft = Offset(cx - h * 0.33f, h * 0.32f),
        size = Size(h * 0.10f, h * 0.24f),
        cornerRadius = CornerRadius(h * 0.04f)
    )
    drawRoundRect(
        color = tricepColor,
        topLeft = Offset(cx + h * 0.23f, h * 0.32f),
        size = Size(h * 0.10f, h * 0.24f),
        cornerRadius = CornerRadius(h * 0.04f)
    )
}

// --- Front Legs Drawing ---
private fun DrawScope.drawLegsFront(
    bodyColor: Color,
    quads: Color? = null,
    calves: Color? = null
) {
    val cx = size.width / 2f
    val h = size.height

    // Hip base
    drawRoundRect(
        color = bodyColor,
        topLeft = Offset(cx - h * 0.18f, h * 0.12f),
        size = Size(h * 0.36f, h * 0.12f),
        cornerRadius = CornerRadius(h * 0.03f)
    )

    // Quads (Thighs)
    val quadColor = quads ?: bodyColor
    val leftQuad = Path().apply {
        moveTo(cx - h * 0.18f, h * 0.24f)
        lineTo(cx - h * 0.04f, h * 0.24f)
        lineTo(cx - h * 0.06f, h * 0.60f)
        lineTo(cx - h * 0.16f, h * 0.60f)
        close()
    }
    val rightQuad = Path().apply {
        moveTo(cx + h * 0.04f, h * 0.24f)
        lineTo(cx + h * 0.18f, h * 0.24f)
        lineTo(cx + h * 0.16f, h * 0.60f)
        lineTo(cx + h * 0.06f, h * 0.60f)
        close()
    }
    drawPath(leftQuad, color = quadColor)
    drawPath(rightQuad, color = quadColor)

    // Calves (Shins/Calves)
    val calfColor = calves ?: bodyColor
    drawRoundRect(
        color = calfColor,
        topLeft = Offset(cx - h * 0.15f, h * 0.64f),
        size = Size(h * 0.09f, h * 0.26f),
        cornerRadius = CornerRadius(h * 0.03f)
    )
    drawRoundRect(
        color = calfColor,
        topLeft = Offset(cx + h * 0.06f, h * 0.64f),
        size = Size(h * 0.09f, h * 0.26f),
        cornerRadius = CornerRadius(h * 0.03f)
    )
}

// --- Rear Legs Drawing ---
private fun DrawScope.drawLegsRear(
    bodyColor: Color,
    glutes: Color? = null,
    hamstrings: Color? = null,
    calves: Color? = null
) {
    val cx = size.width / 2f
    val h = size.height

    // Glutes (Posterior hips)
    if (glutes != null) {
        drawCircle(color = glutes, radius = h * 0.11f, center = Offset(cx - h * 0.08f, h * 0.22f))
        drawCircle(color = glutes, radius = h * 0.11f, center = Offset(cx + h * 0.08f, h * 0.22f))
    } else {
        drawRoundRect(
            color = bodyColor,
            topLeft = Offset(cx - h * 0.18f, h * 0.12f),
            size = Size(h * 0.36f, h * 0.16f),
            cornerRadius = CornerRadius(h * 0.05f)
        )
    }

    // Hamstrings (Rear thighs)
    val hamColor = hamstrings ?: bodyColor
    drawRoundRect(
        color = hamColor,
        topLeft = Offset(cx - h * 0.16f, h * 0.32f),
        size = Size(h * 0.11f, h * 0.30f),
        cornerRadius = CornerRadius(h * 0.04f)
    )
    drawRoundRect(
        color = hamColor,
        topLeft = Offset(cx + h * 0.05f, h * 0.32f),
        size = Size(h * 0.11f, h * 0.30f),
        cornerRadius = CornerRadius(h * 0.04f)
    )

    // Calves
    val calfColor = calves ?: bodyColor
    drawRoundRect(
        color = calfColor,
        topLeft = Offset(cx - h * 0.15f, h * 0.65f),
        size = Size(h * 0.09f, h * 0.25f),
        cornerRadius = CornerRadius(h * 0.03f)
    )
    drawRoundRect(
        color = calfColor,
        topLeft = Offset(cx + h * 0.06f, h * 0.65f),
        size = Size(h * 0.09f, h * 0.25f),
        cornerRadius = CornerRadius(h * 0.03f)
    )
}

// --- Cardio Drawing ---
private fun DrawScope.drawCardioIcon(bodyColor: Color, highlightColor: Color) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val r = size.height * 0.30f

    val heartPath = Path().apply {
        moveTo(cx, cy + r * 0.7f)
        cubicTo(cx - r * 1.3f, cy, cx - r * 1.2f, cy - r * 0.9f, cx - r * 0.6f, cy - r * 0.9f)
        cubicTo(cx - r * 0.2f, cy - r * 0.9f, cx, cy - r * 0.4f, cx, cy - r * 0.4f)
        cubicTo(cx, cy - r * 0.4f, cx + r * 0.2f, cy - r * 0.9f, cx + r * 0.6f, cy - r * 0.9f)
        cubicTo(cx + r * 1.2f, cy - r * 0.9f, cx + r * 1.3f, cy, cx, cy + r * 0.7f)
        close()
    }
    drawPath(heartPath, color = highlightColor)
}
