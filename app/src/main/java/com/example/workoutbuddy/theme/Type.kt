package com.example.workoutbuddy.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.example.workoutbuddy.R

val Gabarito = FontFamily(
    Font(R.font.gabarito_regular, FontWeight.Normal),
    Font(R.font.gabarito_medium, FontWeight.Medium),
    Font(R.font.gabarito_semibold, FontWeight.SemiBold),
    Font(R.font.gabarito_bold, FontWeight.Bold)
)

private fun style(size: TextUnit, line: TextUnit, weight: FontWeight) = TextStyle(
    fontFamily = Gabarito,
    fontWeight = weight,
    fontSize = size,
    lineHeight = line,
    letterSpacing = 0.sp
)

val Typography = Typography(
    displayLarge = style(64.sp, 66.sp, FontWeight.Bold), // big timers
    displayMedium = style(52.sp, 54.sp, FontWeight.Bold), // numbers being logged
    displaySmall = style(40.sp, 42.sp, FontWeight.Bold),
    headlineLarge = style(36.sp, 38.sp, FontWeight.Bold), // screen titles
    headlineMedium = style(30.sp, 33.sp, FontWeight.Bold),
    headlineSmall = style(25.sp, 29.sp, FontWeight.Bold),
    titleLarge = style(22.sp, 26.sp, FontWeight.Bold),
    titleMedium = style(17.sp, 22.sp, FontWeight.Bold),
    titleSmall = style(15.sp, 20.sp, FontWeight.Bold),
    bodyLarge = style(17.sp, 24.sp, FontWeight.Normal),
    bodyMedium = style(15.sp, 21.sp, FontWeight.Normal),
    bodySmall = style(14.sp, 19.sp, FontWeight.Normal),
    labelLarge = style(16.sp, 20.sp, FontWeight.Bold), // buttons
    labelMedium = style(14.sp, 18.sp, FontWeight.SemiBold),
    labelSmall = style(13.sp, 16.sp, FontWeight.SemiBold)
)
