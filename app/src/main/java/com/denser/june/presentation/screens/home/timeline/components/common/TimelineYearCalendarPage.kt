package com.denser.june.presentation.screens.home.timeline.components.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.denser.june.core.domain.model.Journal
import com.denser.june.core.utils.getDaysInMonthGrid
import com.denser.june.core.utils.toLocalDate
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle

@Composable
fun TimelineYearCalendarPage(
    year: Int,
    currentMonth: YearMonth,
    journals: List<Journal>,
    startOfWeek: DayOfWeek,
    modifier: Modifier = Modifier,
    onMonthClick: (YearMonth) -> Unit
) {
    val locale = LocalLocale.current.platformLocale
    val entryDates = remember(journals) { journals.mapTo(mutableSetOf()) { it.dateTime.toLocalDate() } }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 100.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, top = 8.dp, end = 12.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(
            items = (1..12).toList(),
            key = { month -> "$year-$month" }
        ) { month ->
            val yearMonth = remember(year, month) { YearMonth.of(year, month) }
            YearMonthCard(
                yearMonth = yearMonth,
                currentMonth = currentMonth,
                entryDates = entryDates,
                startOfWeek = startOfWeek,
                locale = locale,
                onClick = { onMonthClick(yearMonth) }
            )
        }
    }
}

@Composable
private fun YearMonthCard(
    yearMonth: YearMonth,
    currentMonth: YearMonth,
    entryDates: Set<LocalDate>,
    startOfWeek: DayOfWeek,
    locale: java.util.Locale,
    onClick: () -> Unit
) {
    val days = remember(yearMonth, startOfWeek) {
        val monthDays = yearMonth.getDaysInMonthGrid(startOfWeek)
        monthDays + List(42 - monthDays.size) { null }
    }
    val weekdays = remember(startOfWeek, locale) {
        (0..6).map { offset ->
            startOfWeek.plus(offset.toLong()).getDisplayName(TextStyle.NARROW, locale)
        }
    }
    val isCurrentMonth = yearMonth == currentMonth
    val today = LocalDate.now()

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = if (isCurrentMonth) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
        } else {
            null
        },
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 5.dp, vertical = 7.dp)
        ) {
            Text(
                text = yearMonth.month.getDisplayName(TextStyle.SHORT, locale)
                    .replaceFirstChar { it.titlecase(locale) },
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(3.dp))

            Row(modifier = Modifier.fillMaxWidth()) {
                weekdays.forEach { label ->
                    Text(
                        text = label,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 8.sp,
                            lineHeight = 9.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))
            days.chunked(7).forEach { week ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    week.forEach { date ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(15.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (date != null) {
                                val hasEntry = date in entryDates
                                val isToday = date == today
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .then(
                                            if (hasEntry) {
                                                Modifier.background(MaterialTheme.colorScheme.secondaryContainer)
                                            } else {
                                                Modifier
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = date.dayOfMonth.toString(),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 8.sp,
                                            lineHeight = 9.sp
                                        ),
                                        fontWeight = if (hasEntry || isToday) {
                                            FontWeight.SemiBold
                                        } else {
                                            FontWeight.Normal
                                        },
                                        color = when {
                                            isToday -> MaterialTheme.colorScheme.primary
                                            hasEntry -> MaterialTheme.colorScheme.onSecondaryContainer
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1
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

