package com.denser.june.presentation.screens.home.timeline.components.common

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.denser.june.core.domain.model.Journal
import com.denser.june.core.utils.*
import java.time.*
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale

private val YearTileShape = RoundedCornerShape(12.dp)

@Immutable
class YearCalendarTextCache(
    val weekdayLayouts: List<TextLayoutResult>,
    val normalDayLayouts: List<TextLayoutResult>,
    val boldDayLayouts: List<TextLayoutResult>
)

@Composable
fun rememberYearCalendarTextCache(
    startOfWeek: DayOfWeek,
    tileScale: Float = 1f
): YearCalendarTextCache {
    val locale = LocalLocale.current.platformLocale
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer(cacheSize = 128)

    val clampedScale = density.fontScale.coerceIn(1f, 1.15f) * tileScale.coerceIn(1f, 1.35f)
    val microFontSize = with(density) { (9.dp * clampedScale).toSp() }
    val weekdayFontSize = with(density) { (8.dp * clampedScale).toSp() }

    val weekdayTextStyle = remember(weekdayFontSize) {
        TextStyle(
            fontSize = weekdayFontSize,
            lineHeight = weekdayFontSize * 1.1f,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center
        )
    }
    val dayNormalStyle = remember(microFontSize) {
        TextStyle(
            fontSize = microFontSize,
            lineHeight = microFontSize * 1.1f,
            fontWeight = FontWeight.Normal
        )
    }
    val dayBoldStyle = remember(microFontSize) {
        TextStyle(
            fontSize = microFontSize,
            lineHeight = microFontSize * 1.1f,
            fontWeight = FontWeight.Bold
        )
    }

    val weekdayLayouts = remember(startOfWeek, locale, weekdayTextStyle, textMeasurer) {
        (0..6).map { offset ->
            val label =
                startOfWeek.plus(offset.toLong()).getDisplayName(JavaTextStyle.NARROW, locale)
            textMeasurer.measure(label, weekdayTextStyle, maxLines = 1)
        }
    }
    val normalDayLayouts = remember(dayNormalStyle, textMeasurer) {
        List(31) { index ->
            textMeasurer.measure(
                (index + 1).toString(),
                dayNormalStyle,
                maxLines = 1,
                softWrap = false
            )
        }
    }
    val boldDayLayouts = remember(dayBoldStyle, textMeasurer) {
        List(31) { index ->
            textMeasurer.measure(
                (index + 1).toString(),
                dayBoldStyle,
                maxLines = 1,
                softWrap = false
            )
        }
    }

    return remember(weekdayLayouts, normalDayLayouts, boldDayLayouts) {
        YearCalendarTextCache(weekdayLayouts, normalDayLayouts, boldDayLayouts)
    }
}

@Composable
fun TimelineYearCalendarPage(
    year: Int,
    currentMonth: YearMonth,
    journals: List<Journal>,
    startOfWeek: DayOfWeek,
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 0.dp,
    textCache: YearCalendarTextCache = rememberYearCalendarTextCache(startOfWeek),
    onMonthClick: (YearMonth) -> Unit
) {
    val locale = LocalLocale.current.platformLocale
    val colorScheme = MaterialTheme.colorScheme
    val today = remember { LocalDate.now() }
    val entryDates = remember(journals) {
        if (journals.isEmpty()) emptySet() else journals.mapTo(mutableSetOf()) { it.dateTime.toLocalDate() }
    }

    val monthRows = remember { (1..12).chunked(3) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val gridWidth = minOf(maxWidth, 540.dp)
        val tileWidth = (gridWidth - 14.dp) / 3f
        val canvasWidth = (tileWidth - 6.dp).coerceAtLeast(60.dp)
        val colWidth = (canvasWidth - 6.dp) / 7f
        val cellHeight = (colWidth / 1.1f).coerceIn(14.dp, 22.dp)
        val weekdayHeight = (cellHeight * 0.7f).coerceIn(10.dp, 15.dp)
        val tileScale = (cellHeight / 14.dp).coerceIn(1f, 1.35f)
        val effectiveTextCache = if (tileScale <= 1.01f) {
            textCache
        } else {
            rememberYearCalendarTextCache(startOfWeek = startOfWeek, tileScale = tileScale)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 540.dp)
                    .fillMaxWidth()
                    .padding(
                        start = 6.dp,
                        top = 2.dp,
                        end = 6.dp,
                        bottom = bottomPadding + 48.dp
                    ),
                verticalArrangement = Arrangement.spacedBy(if (tileScale > 1.15f) 4.dp else 1.dp)
            ) {
                monthRows.forEach { rowMonths ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(if (tileScale > 1.15f) 4.dp else 1.dp)
                    ) {
                        rowMonths.forEach { month ->
                            val yearMonth = remember(year, month) { YearMonth.of(year, month) }
                            YearMonthTile(
                                yearMonth = yearMonth,
                                isSelectedMonth = yearMonth == currentMonth,
                                isTodayMonth = yearMonth.year == today.year && yearMonth.month == today.month,
                                today = today,
                                entryDates = entryDates,
                                textCache = effectiveTextCache,
                                colorScheme = colorScheme,
                                startOfWeek = startOfWeek,
                                locale = locale,
                                cellHeight = cellHeight,
                                weekdayHeight = weekdayHeight,
                                modifier = Modifier.weight(1f),
                                onClick = { onMonthClick(yearMonth) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun YearMonthTile(
    yearMonth: YearMonth,
    isSelectedMonth: Boolean,
    isTodayMonth: Boolean,
    today: LocalDate,
    entryDates: Set<LocalDate>,
    textCache: YearCalendarTextCache,
    colorScheme: ColorScheme,
    startOfWeek: DayOfWeek,
    locale: Locale,
    cellHeight: Dp,
    weekdayHeight: Dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val startOffset = remember(yearMonth, startOfWeek) {
        (yearMonth.atDay(1).dayOfWeek.value - startOfWeek.value + 7) % 7
    }
    val totalDays = remember(yearMonth) { yearMonth.lengthOfMonth() }
    val todayDayOfMonth = if (isTodayMonth) today.dayOfMonth else -1
    val entryMask = remember(yearMonth, entryDates) {
        if (entryDates.isEmpty()) {
            0L
        } else {
            var mask = 0L
            for (day in 1..totalDays) {
                if (yearMonth.atDay(day) in entryDates) {
                    mask = mask or (1L shl day)
                }
            }
            mask
        }
    }

    val containerColor = if (isSelectedMonth) {
        colorScheme.primaryContainer.copy(alpha = 0.4f)
    } else {
        Color.Transparent
    }
    val weekdayColor = colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
    val entryBgColor = colorScheme.secondaryContainer
    val entryTextColor = colorScheme.onSecondaryContainer
    val todayColor = colorScheme.primary
    val regularTextColor = colorScheme.onSurfaceVariant

    Column(
        modifier = modifier
            .clip(YearTileShape)
            .background(containerColor)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 3.dp, vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = yearMonth.month.getDisplayName(JavaTextStyle.SHORT, locale)
                .replaceFirstChar { it.titlecase(locale) },
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (isSelectedMonth || isTodayMonth) FontWeight.Bold else FontWeight.SemiBold,
            color = when {
                isSelectedMonth -> colorScheme.onPrimaryContainer
                isTodayMonth -> todayColor
                else -> colorScheme.onSurface
            },
            maxLines = 1
        )

        Spacer(modifier = Modifier.height(2.dp))

        val headerBottomGap = 2.dp
        val canvasHeight = weekdayHeight + headerBottomGap + (cellHeight * 6) + 5.dp

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(canvasHeight)
        ) {
            val gapPx = 1.dp.toPx()
            val colWidth = (size.width - gapPx * 6f) / 7f
            val weekdayHeightPx = weekdayHeight.toPx()
            val headerBottomGapPx = headerBottomGap.toPx()
            val cellHeightPx = cellHeight.toPx()
            val gridTop = weekdayHeightPx + headerBottomGapPx
            val outerCorner = CornerRadius(cellHeightPx * 0.5f)
            val innerCorner = CornerRadius(2.dp.toPx())
            val todayStrokeWidth = 1.dp.toPx()
            val path = Path()

            for (col in 0 until 7) {
                val layout = textCache.weekdayLayouts[col]
                val x = col * (colWidth + gapPx) + (colWidth - layout.size.width) * 0.5f
                val y = (weekdayHeightPx - layout.size.height) * 0.5f
                drawText(layout, color = weekdayColor, topLeft = Offset(x, y))
            }

            for (day in 1..totalDays) {
                val slot = startOffset + day - 1
                val row = slot / 7
                val col = slot % 7
                val left = col * (colWidth + gapPx)
                val top = gridTop + row * (cellHeightPx + gapPx)

                val hasEntry = (entryMask and (1L shl day)) != 0L
                val isToday = day == todayDayOfMonth

                if (hasEntry || isToday) {
                    val connectLeft =
                        hasEntry && col > 0 && day > 1 && (entryMask and (1L shl (day - 1))) != 0L
                    val connectRight =
                        hasEntry && col < 6 && day < totalDays && (entryMask and (1L shl (day + 1))) != 0L
                    val leftRadius = if (connectLeft) innerCorner else outerCorner
                    val rightRadius = if (connectRight) innerCorner else outerCorner

                    path.reset()
                    path.addRoundRect(
                        RoundRect(
                            left = left,
                            top = top,
                            right = left + colWidth,
                            bottom = top + cellHeightPx,
                            topLeftCornerRadius = leftRadius,
                            bottomLeftCornerRadius = leftRadius,
                            topRightCornerRadius = rightRadius,
                            bottomRightCornerRadius = rightRadius
                        )
                    )
                    if (hasEntry) {
                        drawPath(path, color = entryBgColor)
                    }
                    if (isToday) {
                        val inset = todayStrokeWidth * 0.5f
                        path.reset()
                        path.addRoundRect(
                            RoundRect(
                                left = left + inset,
                                top = top + inset,
                                right = left + colWidth - inset,
                                bottom = top + cellHeightPx - inset,
                                topLeftCornerRadius = leftRadius,
                                bottomLeftCornerRadius = leftRadius,
                                topRightCornerRadius = rightRadius,
                                bottomRightCornerRadius = rightRadius
                            )
                        )
                        drawPath(path, color = todayColor, style = Stroke(width = todayStrokeWidth))
                    }
                }

                val dayLayout =
                    if (hasEntry || isToday) textCache.boldDayLayouts[day - 1] else textCache.normalDayLayouts[day - 1]
                val textColor = when {
                    hasEntry -> entryTextColor
                    isToday -> todayColor
                    else -> regularTextColor
                }
                drawText(
                    textLayoutResult = dayLayout,
                    color = textColor,
                    topLeft = Offset(
                        x = left + (colWidth - dayLayout.size.width) * 0.5f,
                        y = top + (cellHeightPx - dayLayout.size.height) * 0.5f
                    )
                )
            }
        }
    }
}
