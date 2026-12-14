package com.aol.moneytracker.presentation.screens.activity

import com.aol.moneytracker.presentation.components.SmoothShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aol.moneytracker.presentation.components.liquidTouch
import com.aol.moneytracker.presentation.theme.MoneyTrackerTheme

private val DayRowHeight = 44.dp
private val WeekdayHeight = 18.dp
private val WeekdayGap = 4.dp
private val CalendarPadding = 12.dp

/** Height of the month with every week showing. */
internal fun calendarHeight(weeks: Int): Dp =
    CalendarPadding * 2 + WeekdayHeight + WeekdayGap + DayRowHeight * weeks

/** How much of that height folds away to leave a single week. */
internal fun calendarFoldRange(weeks: Int): Dp = DayRowHeight * (weeks - 1)

/**
 * The month grid. As [fold] goes from 0 to 1 it closes up around [focusWeek], which slides under the
 * weekday names while the other weeks fade out.
 */
@Composable
internal fun ActivityCalendar(
    weekdays: List<String>,
    leadingSlots: Int,
    days: Int,
    selectedDay: Int?,
    today: Int,
    summaries: Map<Int, DayTransactionSummary>,
    focusWeek: Int,
    fold: Float,
    onDayClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val weeks = (leadingSlots + days + 6) / 7
    Surface(
        shape = SmoothShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = CalendarPadding)) {
            Row(modifier = Modifier.fillMaxWidth().height(WeekdayHeight)) {
                weekdays.forEach { name ->
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(WeekdayGap))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(DayRowHeight * weeks - calendarFoldRange(weeks) * fold)
                    .clipToBounds()
            ) {
                Column(
                    modifier = Modifier
                        .wrapContentHeight(Alignment.Top, unbounded = true)
                        .requiredHeight(DayRowHeight * weeks)
                        .offset(y = -DayRowHeight * (focusWeek * fold))
                ) {
                    repeat(weeks) { week ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(DayRowHeight)
                                .alpha(if (week == focusWeek) 1f else (1f - fold * 1.6f).coerceAtLeast(0f))
                        ) {
                            repeat(7) { column ->
                                val day = week * 7 + column - leadingSlots + 1
                                Box(
                                    modifier = Modifier.weight(1f).height(DayRowHeight),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (day in 1..days) {
                                        DayCell(
                                            day = day,
                                            isSelected = selectedDay == day,
                                            isToday = day == today,
                                            summary = summaries[day],
                                            onClick = { onDayClick(day) }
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
private fun DayCell(
    day: Int,
    isSelected: Boolean,
    isToday: Boolean,
    summary: DayTransactionSummary?,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .liquidTouch(CircleShape)
            .clip(CircleShape)
            .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
            .clickable(onClick = onClick)
            .then(
                if (isToday && !isSelected) {
                    Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$day",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                    fontSize = 13.sp
                ),
                color = when {
                    isSelected -> MaterialTheme.colorScheme.onPrimary
                    isToday -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurface
                }
            )
            if (summary?.hasIncome == true || summary?.hasExpense == true) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.padding(top = 1.dp)
                ) {
                    if (summary.hasIncome) {
                        Dot(if (isSelected) MaterialTheme.colorScheme.onPrimary else MoneyTrackerTheme.colors.income)
                    }
                    if (summary.hasExpense) {
                        Dot(if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun Dot(color: Color) {
    Box(modifier = Modifier.size(4.dp).clip(CircleShape).background(color))
}
