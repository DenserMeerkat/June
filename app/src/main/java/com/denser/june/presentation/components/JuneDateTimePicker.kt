package com.denser.june.presentation.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.denser.june.core.R
import com.denser.june.core.utils.*
import com.denser.june.presentation.components.overlay.PaneOverlay
import com.denser.june.presentation.utils.PagerSwipeHapticEffect
import com.denser.june.presentation.utils.rememberJuneHaptics
import com.denser.june.presentation.utils.safeHorizontalInsetsPadding
import kotlinx.coroutines.launch
import java.time.*
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

enum class JuneDateTimePickerMode {
    DATE_ONLY,
    TIME_ONLY,
    BOTH,
    DATE_RANGE
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun JuneDateTimePicker(
    initialDateTimeMillis: Long = System.currentTimeMillis(),
    mode: JuneDateTimePickerMode = JuneDateTimePickerMode.BOTH,
    startOfWeek: DayOfWeek = DayOfWeek.SUNDAY,
    is24Hour: Boolean = false,
    initialTab: Int = 0,
    onDateTimeSelected: (Long) -> Unit = {},
    onDismiss: () -> Unit,
    initialStartDateMillis: Long? = null,
    initialEndDateMillis: Long? = null,
    onDateRangeSelected: ((Long?, Long?) -> Unit)? = null
) {
    BackHandler(onBack = onDismiss)

    val scope = rememberCoroutineScope()
    val isRangeMode = mode == JuneDateTimePickerMode.DATE_RANGE
    val initialDate = remember(initialDateTimeMillis, initialStartDateMillis, initialEndDateMillis, isRangeMode, initialTab) {
        if (isRangeMode) {
            val targetMillis = if (initialTab == 1) {
                initialEndDateMillis ?: initialStartDateMillis
            } else {
                initialStartDateMillis ?: initialEndDateMillis
            }
            targetMillis?.toLocalDate() ?: LocalDate.now()
        } else {
            initialDateTimeMillis.toLocalDate()
        }
    }
    val initialTime = remember(initialDateTimeMillis) { initialDateTimeMillis.toLocalTime() }
    val anchorMonth = remember { YearMonth.from(initialDate) }
    var selectedDate by remember { mutableStateOf(initialDate) }
    var rangeStart by remember(initialStartDateMillis) {
        mutableStateOf(initialStartDateMillis?.toLocalDate())
    }
    var rangeEnd by remember(initialEndDateMillis) {
        mutableStateOf(initialEndDateMillis?.toLocalDate())
    }
    var includeTime by remember {
        mutableStateOf(
            when (mode) {
                JuneDateTimePickerMode.DATE_ONLY, JuneDateTimePickerMode.DATE_RANGE -> false
                JuneDateTimePickerMode.TIME_ONLY -> true
                JuneDateTimePickerMode.BOTH -> (initialTime != LocalTime.MIDNIGHT || initialTab == 1)
            }
        )
    }

    var selectedTab by remember {
        mutableIntStateOf(
            when (mode) {
                JuneDateTimePickerMode.DATE_ONLY -> 0
                JuneDateTimePickerMode.TIME_ONLY -> 1
                JuneDateTimePickerMode.BOTH, JuneDateTimePickerMode.DATE_RANGE -> initialTab.coerceIn(0, 1)
            }
        )
    }
    
    var showDialMode by remember { mutableStateOf(false) }
    val timePickerState = rememberTimePickerState(
        initialHour = initialTime.hour,
        initialMinute = initialTime.minute,
        is24Hour = is24Hour
    )
    val initialPageIndex = Int.MAX_VALUE / 2
    val pagerState = rememberPagerState(initialPage = initialPageIndex) { Int.MAX_VALUE }
    val haptics = rememberJuneHaptics()
    PagerSwipeHapticEffect(pagerState) { haptics.gestureThreshold() }
    val currentMonth by remember {
        derivedStateOf {
            val monthsToAdd = pagerState.currentPage - initialPageIndex
            anchorMonth.plusMonths(monthsToAdd.toLong())
        }
    }

    PaneOverlay(
        visible = true,
        dismissOnBackPress = true,
        onDismiss = onDismiss
    ) { _, requestDismiss ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.32f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = requestDismiss
                )
                .statusBarsPadding()
                .safeHorizontalInsetsPadding()
                .navigationBarsPadding()
                .imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
        Column(
            modifier = Modifier
                .widthIn(max = 400.dp)
                .fillMaxWidth()
                .padding(top = 10.dp, start = 4.dp, end = 4.dp, bottom = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (mode == JuneDateTimePickerMode.BOTH || mode == JuneDateTimePickerMode.DATE_RANGE) {
                Row(
                    modifier = Modifier
                        .background(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = CircleShape
                        )
                        .padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val segments = if (isRangeMode) {
                        listOf(stringResource(R.string.from), stringResource(R.string.to))
                    } else {
                        listOf("Date", "Time")
                    }
                    segments.forEachIndexed { index, label ->
                        val isSelected = selectedTab == index
                        val bgContainerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                        val contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant

                        Box(
                            modifier = Modifier
                                .height(36.dp)
                                .clip(CircleShape)
                                .background(bgContainerColor)
                                .clickable {
                                    selectedTab = index
                                    if (!isRangeMode && index == 1) {
                                        includeTime = true
                                    }
                                }
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    painter = painterResource(
                                        if (isRangeMode || index == 0) R.drawable.today_24px else R.drawable.schedule_24px
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = contentColor
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = contentColor
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = false) {}
                    .animateContentSize()
            ) {
                Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 16.dp)
            ) {
                val selectedTime = remember(timePickerState.hour, timePickerState.minute) {
                    LocalTime.of(timePickerState.hour, timePickerState.minute)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val headerText = when {
                        isRangeMode -> formatCompactDateRange(
                            startDateMillis = rangeStart?.let { combineDateAndTime(it, null) },
                            endDateMillis = rangeEnd?.let { combineDateAndTime(it, null) },
                            fallback = stringResource(R.string.date)
                        )
                        selectedTab == 0 -> selectedDate.toFullDate()
                        else -> selectedTime.toFullTime(is24Hour)
                    }
                    if (isRangeMode) {
                        val hasRange = rangeStart != null || rangeEnd != null
                        val labelShape = if (hasRange) {
                            RoundedCornerShape(
                                topStart = 18.dp,
                                bottomStart = 18.dp,
                                topEnd = 6.dp,
                                bottomEnd = 6.dp
                            )
                        } else {
                            CircleShape
                        }
                        val clearShape = RoundedCornerShape(
                            topStart = 6.dp,
                            bottomStart = 6.dp,
                            topEnd = 18.dp,
                            bottomEnd = 18.dp
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
                        ) {
                            Surface(
                                shape = labelShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.height(34.dp)
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = headerText,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1
                                    )
                                }
                            }
                            if (hasRange) {
                                Surface(
                                    onClick = {
                                        rangeStart = null
                                        rangeEnd = null
                                    },
                                    shape = clearShape,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .height(34.dp)
                                        .width(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            painter = painterResource(R.drawable.close_24px),
                                            contentDescription = stringResource(R.string.action_clear),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            text = headerText,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!isRangeMode) {
                        if (selectedTab == 0) {
                            Button(
                                onClick = {
                                    val today = LocalDate.now()
                                    selectedDate = today
                                    val monthsDiff = ChronoUnit.MONTHS.between(anchorMonth, YearMonth.from(today))
                                    scope.launch {
                                        pagerState.animateScrollToPage(initialPageIndex + monthsDiff.toInt())
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                modifier = Modifier.height(32.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.today_24px),
                                    contentDescription = "Jump to Today",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.today), style = MaterialTheme.typography.labelMedium)
                            }
                        } else {
                            Button(
                                onClick = {
                                    val now = LocalTime.now()
                                    timePickerState.hour = now.hour
                                    timePickerState.minute = now.minute
                                    includeTime = true
                                },
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                modifier = Modifier.height(32.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.schedule_24px),
                                    contentDescription = "Jump to Now",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.now), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (isRangeMode || selectedTab == 0) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp)
                    ) {
                        DialogDateMonthStrip(
                            currentMonth = currentMonth,
                            onMonthSelect = { targetMonth ->
                                val monthsDiff = ChronoUnit.MONTHS.between(anchorMonth, targetMonth)
                                scope.launch {
                                    pagerState.animateScrollToPage(initialPageIndex + monthsDiff.toInt())
                                }
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .wrapContentHeight()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(8.dp, 12.dp),
                        verticalAlignment = Alignment.Top
                    ) { page ->
                        val monthForPage = remember(page) {
                            val monthsToAdd = page - initialPageIndex
                            anchorMonth.plusMonths(monthsToAdd.toLong())
                        }
                        CalendarPage(
                            yearMonth = monthForPage,
                            selectedDate = if (isRangeMode) null else selectedDate,
                            rangeStart = if (isRangeMode) rangeStart else null,
                            rangeEnd = if (isRangeMode) rangeEnd else null,
                            startOfWeek = startOfWeek,
                            onDateClick = { clickedDate ->
                                if (isRangeMode) {
                                    if (selectedTab == 0) {
                                        rangeStart = clickedDate
                                        if (rangeEnd != null && rangeEnd!! < clickedDate) {
                                            rangeEnd = null
                                        }
                                        if (rangeEnd == null) {
                                            selectedTab = 1
                                        }
                                    } else {
                                        if (rangeStart != null && clickedDate < rangeStart!!) {
                                            rangeEnd = rangeStart
                                            rangeStart = clickedDate
                                        } else {
                                            rangeEnd = clickedDate
                                        }
                                    }
                                } else {
                                    selectedDate = clickedDate
                                }
                            }
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (showDialMode) {
                            TimePicker(
                                state = timePickerState,
                                layoutType = TimePickerLayoutType.Vertical
                            )
                        } else {
                            TimeInput(state = timePickerState)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isRangeMode && selectedTab == 1) {
                        Switch(
                            checked = showDialMode,
                            onCheckedChange = { showDialMode = it },
                            thumbContent = {
                                Icon(
                                    painter = painterResource(
                                        if (showDialMode) R.drawable.schedule_24px else R.drawable.edit_24px
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize)
                                )
                            }
                        )
                    } else {
                        Spacer(modifier = Modifier.size(1.dp))
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(onClick = requestDismiss) {
                            Text(stringResource(R.string.action_cancel))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = {
                                if (isRangeMode) {
                                    val startMillis = rangeStart?.let { combineDateAndTime(it, null) }
                                    val endMillis = rangeEnd?.let { combineDateAndTime(it, null) }
                                    onDateRangeSelected?.invoke(startMillis, endMillis)
                                } else {
                                    val time = if (includeTime) {
                                        LocalTime.of(timePickerState.hour, timePickerState.minute)
                                    } else null

                                    val millis = combineDateAndTime(selectedDate, time)
                                    onDateTimeSelected(millis)
                                }
                            }
                        ) {
                            Text(stringResource(R.string.ok))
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
fun CalendarPage(
    yearMonth: YearMonth,
    selectedDate: LocalDate?,
    startOfWeek: DayOfWeek = DayOfWeek.SUNDAY,
    onDateClick: (LocalDate) -> Unit,
    rangeStart: LocalDate? = null,
    rangeEnd: LocalDate? = null
) {
    val daysInMonth = remember(yearMonth, startOfWeek) { yearMonth.getDaysInMonthGrid(startOfWeek) }
    val weeks = remember(daysInMonth) { daysInMonth.chunked(7) }
    val cellHeight = 36.dp
    val cellShape = RoundedCornerShape(16.dp)

    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        DaysOfWeekHeader(
            modifier = Modifier.padding(bottom = 8.dp),
            startOfWeek = startOfWeek
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            weeks.forEach { week ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (i in 0 until 7) {
                        val date = week.getOrNull(i)
                        Box(modifier = Modifier.weight(1f)) {
                            if (date != null) {
                                val isEndpoint = date == selectedDate || date == rangeStart || date == rangeEnd
                                val isInRange = rangeStart != null && rangeEnd != null &&
                                    date.isAfter(rangeStart) && date.isBefore(rangeEnd)
                                val isRangeMember = isEndpoint || isInRange
                                val isToday = date == LocalDate.now()

                                fun isInActiveRange(d: LocalDate): Boolean =
                                    d == rangeStart || d == rangeEnd ||
                                        (rangeStart != null && rangeEnd != null &&
                                            d.isAfter(rangeStart) && d.isBefore(rangeEnd))

                                val resolvedShape = if (rangeStart != null && rangeEnd != null && rangeStart != rangeEnd && isRangeMember) {
                                    val prevInRange = i > 0 && week.getOrNull(i - 1)?.let(::isInActiveRange) == true
                                    val nextInRange = i < 6 && week.getOrNull(i + 1)?.let(::isInActiveRange) == true
                                    when {
                                        prevInRange && nextInRange -> RoundedCornerShape(6.dp)
                                        !prevInRange && nextInRange -> RoundedCornerShape(
                                            topStart = 18.dp, bottomStart = 18.dp,
                                            topEnd = 6.dp, bottomEnd = 6.dp
                                        )
                                        prevInRange && !nextInRange -> RoundedCornerShape(
                                            topStart = 6.dp, bottomStart = 6.dp,
                                            topEnd = 18.dp, bottomEnd = 18.dp
                                        )
                                        else -> CircleShape
                                    }
                                } else {
                                    cellShape
                                }

                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(cellHeight)
                                        .clip(resolvedShape)
                                        .background(
                                            when {
                                                isEndpoint -> MaterialTheme.colorScheme.secondaryContainer
                                                isInRange -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                                                else -> Color.Transparent
                                            }
                                        )
                                        .border(
                                            when {
                                                isToday && !isEndpoint -> BorderStroke(
                                                    1.dp,
                                                    MaterialTheme.colorScheme.secondaryContainer
                                                )
                                                else -> BorderStroke(0.dp, Color.Transparent)
                                            },
                                            shape = resolvedShape
                                        )
                                        .clickable { onDateClick(date) }
                                ) {
                                    Text(
                                        text = date.dayOfMonth.toString(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = when {
                                            isEndpoint -> MaterialTheme.colorScheme.onSecondaryContainer
                                            isInRange -> MaterialTheme.colorScheme.onSurface
                                            isToday -> MaterialTheme.colorScheme.onTertiaryContainer
                                            else -> MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.height(cellHeight))
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DialogDateMonthStrip(
    currentMonth: YearMonth,
    onMonthSelect: (YearMonth) -> Unit
) {
    val haptics = rememberJuneHaptics()
    InfiniteMonthStrip(
        currentMonth = currentMonth,
        modifier = Modifier.height(56.dp),
        yearContent = { year ->
            YearHeader(
                year = year,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        monthContent = { ym, isSelected ->
            val label = ym.month.getDisplayName(TextStyle.SHORT, LocalLocale.current.platformLocale)

            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                ToggleButton(
                    checked = isSelected,
                    onCheckedChange = {
                        haptics.segmentTick()
                        onMonthSelect(ym)
                    },
                    shapes = ToggleButtonDefaults.shapes(
                        shape = RoundedCornerShape(10.dp),
                        pressedShape = RoundedCornerShape(18.dp),
                        checkedShape = CircleShape
                    ),
                    colors = ToggleButtonDefaults.toggleButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    modifier = Modifier
                        .height(36.dp)
                        .widthIn(min = 48.dp)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    )
}
