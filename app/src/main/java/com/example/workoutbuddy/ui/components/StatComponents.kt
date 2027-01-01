package com.example.workoutbuddy.ui.components

import java.text.SimpleDateFormat
import java.util.*
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.workoutbuddy.audio.AppSound
import com.example.workoutbuddy.data.database.WorkoutEntity
import com.example.workoutbuddy.theme.*
import com.example.workoutbuddy.ui.util.LocalSoundPlayer

// --- Custom Calendar Widget ---

/** Month title with arrows, and the month's days with a coloured bar for each workout. Swipe to change month. */
@Composable
fun CalendarWidget(
    completedWorkouts: List<WorkoutEntity>,
    selectedDate: Long?,
    onDateSelected: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var calendar by rememberSaveable { mutableStateOf(Calendar.getInstance()) }
    val monthTitle = remember(calendar) {
        val sameYear = calendar.get(Calendar.YEAR) == Calendar.getInstance().get(Calendar.YEAR)
        SimpleDateFormat(if (sameYear) "MMMM" else "MMMM yyyy", Locale.getDefault()).format(calendar.time)
    }
    val workoutsInMonth = completedWorkouts.count { isSameMonth(it.date, calendar.timeInMillis) }

    val days = remember(calendar) {
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH)

        val tempCal = Calendar.getInstance()
        tempCal.set(Calendar.YEAR, year)
        tempCal.set(Calendar.MONTH, month)
        tempCal.set(Calendar.DAY_OF_MONTH, 1)

        val firstDayOfWeek = tempCal.get(Calendar.DAY_OF_WEEK)
        val daysInMonth = tempCal.getActualMaximum(Calendar.DAY_OF_MONTH)

        val list = mutableListOf<Long?>()
        // Padding for empty start slots
        for (i in 1 until firstDayOfWeek) {
            list.add(null)
        }
        // Actual days
        for (day in 1..daysInMonth) {
            tempCal.set(Calendar.DAY_OF_MONTH, day)
            // Save midnight timestamp
            tempCal.set(Calendar.HOUR_OF_DAY, 0)
            tempCal.set(Calendar.MINUTE, 0)
            tempCal.set(Calendar.SECOND, 0)
            tempCal.set(Calendar.MILLISECOND, 0)
            list.add(tempCal.timeInMillis)
        }
        // Padding for empty end slots to make it a multiple of 7
        while (list.size % 7 != 0) {
            list.add(null)
        }
        list
    }

    var dragAmountSum by remember { mutableStateOf(0f) }
    val soundPlayer = LocalSoundPlayer.current

    fun changeMonth(by: Int) {
        calendar = Calendar.getInstance().apply {
            timeInMillis = calendar.timeInMillis
            add(Calendar.MONTH, by)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(calendar) {
                detectHorizontalDragGestures(
                    onDragStart = { dragAmountSum = 0f },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        dragAmountSum += dragAmount
                    },
                    onDragEnd = {
                        val threshold = 100f // threshold in pixels to trigger swipe
                        if (dragAmountSum > threshold) {
                            changeMonth(-1) // swiped right
                        } else if (dragAmountSum < -threshold) {
                            changeMonth(1) // swiped left
                        }
                    }
                )
            }
    ) {
        ScreenTitle(monthTitle) {
            IconButton(onClick = { changeMonth(-1) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous Month", tint = Warm.colors.ink)
            }
            IconButton(onClick = { changeMonth(1) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next Month", tint = Warm.colors.ink)
            }
        }
        Text(
            text = if (workoutsInMonth == 1) "1 workout" else "$workoutsInMonth workouts",
            modifier = Modifier.padding(start = 20.dp, bottom = 12.dp),
            style = MaterialTheme.typography.labelMedium,
            color = Warm.colors.muted
        )

        Column(modifier = Modifier.padding(horizontal = 12.dp)) {
            // Days of the Week Header
            Row(modifier = Modifier.fillMaxWidth()) {
                listOf("S", "M", "T", "W", "T", "F", "S").forEach { day ->
                    Text(
                        text = day,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                        color = Warm.colors.muted
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Calendar Days Grid - AnimatedContent slides/fades between months on swipe/arrow nav
            AnimatedContent(
                targetState = days,
                label = "calendarMonthTransition",
                transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(220)) }
            ) { animatedDays ->
                Column {
                    animatedDays.chunked(7).forEach { week ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            week.forEach { day ->
                                Box(modifier = Modifier.weight(1f)) {
                                    if (day != null) {
                                        DayCell(
                                            day = day,
                                            isSelected = selectedDate != null && isSameDay(day, selectedDate),
                                            workouts = completedWorkouts.filter { isSameDay(it.date, day) },
                                            onClick = {
                                                soundPlayer.play(AppSound.BUTTON_TAP)
                                                onDateSelected(day)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(day: Long, isSelected: Boolean, workouts: List<WorkoutEntity>, onClick: () -> Unit) {
    val colors = Warm.colors
    val isToday = isSameDay(day, System.currentTimeMillis())
    val circleColor by animateColorAsState(
        targetValue = when {
            isSelected -> colors.ink
            isToday -> colors.tint
            else -> Color.Transparent
        },
        label = "dayCellBackground"
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 32.dp, minHeight = 32.dp)
                .clip(CircleShape)
                .background(circleColor),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = Calendar.getInstance().apply { timeInMillis = day }.get(Calendar.DAY_OF_MONTH).toString(),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (isSelected || isToday || workouts.isNotEmpty()) FontWeight.Bold else FontWeight.Normal
                ),
                color = if (isSelected) colors.onInk else colors.ink
            )
        }
        Row(
            modifier = Modifier.padding(top = 2.dp).height(5.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            workouts.take(3).forEach { workout ->
                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .size(width = 14.dp, height = 5.dp)
                        .clip(CircleShape)
                        .background(WorkoutType.from(workout.category)?.let { colors.type(it).mark } ?: colors.ink)
                )
            }
        }
    }
}

private fun isSameDay(time1: Long, time2: Long): Boolean =
    isSame(time1, time2, Calendar.DAY_OF_YEAR)

private fun isSameMonth(time1: Long, time2: Long): Boolean =
    isSame(time1, time2, Calendar.MONTH)

private fun isSame(time1: Long, time2: Long, field: Int): Boolean {
    val cal1 = Calendar.getInstance().apply { timeInMillis = time1 }
    val cal2 = Calendar.getInstance().apply { timeInMillis = time2 }
    return cal1.get(Calendar.YEAR) == cal2.get(Calendar.YEAR) && cal1.get(field) == cal2.get(field)
}
