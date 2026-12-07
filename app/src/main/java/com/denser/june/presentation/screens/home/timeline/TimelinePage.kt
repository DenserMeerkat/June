package com.denser.june.presentation.screens.home.timeline

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.denser.june.core.R
import com.denser.june.core.domain.model.Journal
import com.denser.june.core.domain.model.enums.TimeFormat
import com.denser.june.core.utils.*
import com.denser.june.presentation.components.*
import com.denser.june.presentation.components.journal.*
import com.denser.june.presentation.navigation.*
import com.denser.june.presentation.screens.home.timeline.components.common.*
import com.denser.june.presentation.utils.*
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import java.time.*
import java.time.format.TextStyle
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelinePage(
    isActive: Boolean = true,
    viewModel: TimelineVM = koinViewModel()
) {
    val navigator = koinInject<AppNavigator>()
    val timeFormat by viewModel.timeFormat.collectAsStateWithLifecycle()
    val is24Hour = timeFormat == TimeFormat.TWENTY_FOUR_HOUR
    val currentMonth by viewModel.currentMonth.collectAsStateWithLifecycle()
    val yearViewYear by viewModel.yearViewYear.collectAsStateWithLifecycle()
    val journalsInYear by viewModel.journalsInYear.collectAsStateWithLifecycle()
    val isYearView = yearViewYear != null
    var lastActiveYear by remember { mutableIntStateOf(currentMonth.year) }
    val displayedYear = remember(yearViewYear) {
        yearViewYear?.also { lastActiveYear = it } ?: lastActiveYear
    }
    val journalsInMonth by viewModel.journalsInMonth.collectAsStateWithLifecycle()
    val isCalendarExpanded by viewModel.isCalendarExpanded.collectAsStateWithLifecycle()
    val startOfWeek by viewModel.startOfWeek.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    val monthStripState = rememberLazyListState()
    val yearTextCache = rememberYearCalendarTextCache(startOfWeek)

    BackHandler(enabled = isActive && isYearView) {
        viewModel.closeYearView()
    }

    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    var selectedJournalForOptions by remember { mutableStateOf<Journal?>(null) }

    var journalToExport by remember { mutableStateOf<Journal?>(null) }

    ExportJournalSheet(
        journal = journalToExport,
        onDismiss = { journalToExport = null }
    )

    val currentJournalForOptions = remember(selectedJournalForOptions, journalsInMonth) {
        val id = selectedJournalForOptions?.id ?: return@remember null
        journalsInMonth.find { it.id == id }
    }

    JournalOptionsSheet(
        journal = currentJournalForOptions,
        is24Hour = is24Hour,
        onDismiss = { selectedJournalForOptions = null },
        onToggleBookmark = {
            currentJournalForOptions?.id?.let { viewModel.toggleBookmark(it) }
        },
        onToggleLock = {
            currentJournalForOptions?.id?.let { viewModel.toggleLock(it) }
        },
        onExportMarkdown = {
            journalToExport = currentJournalForOptions
            selectedJournalForOptions = null
        },
        onDeleteOrRestore = {
            currentJournalForOptions?.let {
                if (it.isDeleted) {
                    viewModel.restoreJournal(it.id)
                } else {
                    viewModel.deleteJournal(it.id)
                }
            }
        }
    )

    val nonDraftJournalsInMonth =
        remember(journalsInMonth) { journalsInMonth.filter { !it.isDraft } }
    val weeksInMonth =
        remember(currentMonth, startOfWeek) { getWeeksInMonth(currentMonth, startOfWeek) }
    val maxCalendarHeight = remember(weeksInMonth) { (weeksInMonth * 44).dp + 24.dp }
    val maxCalendarHeightPx = with(density) { maxCalendarHeight.toPx() }
    val minCalendarHeightPx = 0f

    val initialHeight = if (isCalendarExpanded) maxCalendarHeightPx else minCalendarHeightPx
    var calendarHeightPx by remember { mutableFloatStateOf(initialHeight) }
    val heightAnimatable = remember { Animatable(initialHeight) }

    LaunchedEffect(isCalendarExpanded, maxCalendarHeightPx) {
        val targetHeight = if (isCalendarExpanded) maxCalendarHeightPx else minCalendarHeightPx
        if (calendarHeightPx != targetHeight) {
            heightAnimatable.animateTo(
                targetValue = targetHeight,
                animationSpec = tween(durationMillis = 300)
            ) {
                calendarHeightPx = value
            }
        }
    }

    val nestedScrollConnection = remember(maxCalendarHeightPx, isCalendarExpanded) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < 0 && calendarHeightPx > minCalendarHeightPx) {
                    val newHeight = calendarHeightPx + available.y
                    val coercedHeight = newHeight.coerceIn(minCalendarHeightPx, maxCalendarHeightPx)
                    if (coercedHeight != calendarHeightPx) {
                        calendarHeightPx = coercedHeight
                        scope.launch { heightAnimatable.snapTo(coercedHeight) }
                        return Offset(0f, available.y)
                    }
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (available.y > 0 && calendarHeightPx < maxCalendarHeightPx) {
                    val newHeight = calendarHeightPx + available.y
                    val coercedHeight = newHeight.coerceIn(minCalendarHeightPx, maxCalendarHeightPx)
                    if (coercedHeight != calendarHeightPx) {
                        calendarHeightPx = coercedHeight
                        scope.launch { heightAnimatable.snapTo(coercedHeight) }
                        return Offset(0f, available.y)
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                val targetState = calendarHeightPx > maxCalendarHeightPx / 2
                val targetHeight = if (targetState) maxCalendarHeightPx else minCalendarHeightPx

                if (targetState != isCalendarExpanded) {
                    viewModel.setCalendarExpanded(targetState)
                } else {
                    scope.launch {
                        heightAnimatable.animateTo(
                            targetValue = targetHeight,
                            animationSpec = tween(durationMillis = 300)
                        ) {
                            calendarHeightPx = value
                        }
                    }
                }
                return super.onPostFling(consumed, available)
            }
        }
    }

    val pagerState = rememberPagerState(
        initialPage = viewModel.initialPage,
        pageCount = { Int.MAX_VALUE }
    )

    val haptic = LocalHapticFeedback.current
    var isProgrammaticScroll by remember { mutableStateOf(false) }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collectLatest { page ->
            if (!isProgrammaticScroll) {
                val newMonth = viewModel.getMonthForPage(page)
                if (newMonth != currentMonth) {
                    haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                    viewModel.onMonthChange(newMonth)
                }
            }
        }
    }

    LaunchedEffect(currentMonth) {
        val targetPage = viewModel.getPageForMonth(currentMonth)
        if (targetPage != pagerState.currentPage) {
            isProgrammaticScroll = true
            try {
                pagerState.animateScrollToPage(targetPage)
            } finally {
                isProgrammaticScroll = false
            }
        }
    }

    var targetScrollDate by remember { mutableStateOf<LocalDate?>(null) }
    val layoutClass = LocalJuneLayoutClass.current
    val isSplitActive = LocalIsSplitLayoutActive.current
    val activeJournalId = if (isSplitActive) LocalEditorSwitchCoordinator.current?.activeJournalId else null
    val platformLocale = LocalLocale.current.platformLocale

    val pageModifier = if (isYearView) {
        Modifier.fillMaxSize()
    } else {
        Modifier
            .fillMaxSize()
            .nestedScroll(nestedScrollConnection)
    }

    Column(
        modifier = pageModifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val monthStripAlpha by animateFloatAsState(
            targetValue = if (isYearView) 0f else 1f,
            animationSpec = tween(durationMillis = 150),
            label = "month_strip_alpha"
        )
        Box(modifier = Modifier.fillMaxWidth()) {
            InfiniteMonthStrip(
                currentMonth = currentMonth,
                listState = monthStripState,
                modifier = Modifier
                    .padding(vertical = 12.dp)
                    .graphicsLayer { alpha = monthStripAlpha }
                    .then(if (isYearView) Modifier.clearAndSetSemantics {} else Modifier),
                yearContent = { year ->
                    TimelineYearTrigger(
                        year = year,
                        onClick = {
                            if (!isYearView) {
                                year.toIntOrNull()?.let { selectedYear ->
                                    viewModel.openYearView(selectedYear)
                                }
                            }
                        }
                    )
                },
                monthContent = { ym, isSelected ->
                    val isExpanded = isSelected && calendarHeightPx > 0
                    val rotation by animateFloatAsState(
                        targetValue = if (isExpanded) -180f else 0f,
                        label = "Chevron Rotation"
                    )
                    JuneSelectablePill(
                        label = ym.month.getDisplayName(TextStyle.SHORT, platformLocale),
                        selected = isSelected,
                        onClick = {
                            if (!isYearView) {
                                if (isSelected) {
                                    viewModel.setCalendarExpanded(!isCalendarExpanded)
                                } else {
                                    viewModel.onMonthChange(ym)
                                }
                            }
                        },
                        trailingIcon = if (isSelected) painterResource(R.drawable.keyboard_arrow_down_24px) else null,
                        trailingIconDescription = if (isExpanded) "Collapse" else "Expand",
                        trailingIconRotation = rotation
                    )
                }
            )

            TimelineYearStripOverlay(
                visible = isYearView,
                selectedYear = displayedYear,
                onYearClick = viewModel::onYearViewYearChange,
                onCloseClick = viewModel::closeYearView
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (isYearView) {
                            Modifier.clearAndSetSemantics {}
                        } else {
                            Modifier
                        }
                    ),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .widthIn(max = 460.dp)
                        .fillMaxWidth()
                        .height(with(density) { calendarHeightPx.toDp() })
                        .clipToBounds()
                        .graphicsLayer {
                            alpha = (calendarHeightPx / maxCalendarHeightPx).coerceIn(0f, 1f)
                        }
                ) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp)
                            .padding(top = 12.dp),
                        verticalAlignment = Alignment.Top
                    ) { page ->
                        val monthForPage = viewModel.getMonthForPage(page)
                        if (abs(pagerState.currentPage - page) <= 1) {
                            val pageJournals =
                                if (monthForPage == currentMonth) nonDraftJournalsInMonth else emptyList()
                            TimelineCalendarPage(
                                yearMonth = monthForPage,
                                selectedDate = selectedDate,
                                journals = pageJournals,
                                startOfWeek = startOfWeek,
                                onDateClick = { clickedDate, dayJournals ->
                                    selectedDate = clickedDate
                                    if (dayJournals.isEmpty()) {
                                        val dateMillis = combineDateAndTime(clickedDate, null)
                                        navigator.navigateTo(Route.Editor(initialDate = dateMillis))
                                    } else {
                                        viewModel.onTabChange(TimelineTab.Journals)
                                        targetScrollDate = clickedDate
                                    }
                                },
                                onDateLongClick = { clickedDate ->
                                    selectedDate = clickedDate
                                    val dateMillis = combineDateAndTime(clickedDate, null)
                                    navigator.navigateTo(Route.Editor(initialDate = dateMillis))
                                }
                            )
                        }
                    }
                }

                TimelineTabs(
                    selectedTab = selectedTab,
                    journals = nonDraftJournalsInMonth,
                    onTabSelected = { viewModel.onTabChange(it) },
                    modifier = Modifier
                        .then(
                            if (layoutClass == JuneLayoutClass.Medium) Modifier.widthIn(max = 760.dp)
                            else Modifier
                        )
                        .fillMaxWidth()
                        .weight(1f),
                    bottomPadding = UiUtils.BOTTOM_BAR_PADDING,
                    is24Hour = is24Hour,
                    activeJournalId = activeJournalId,
                    targetScrollDate = targetScrollDate,
                    onScrollConsumed = { targetScrollDate = null },
                    onToggleBookmark = { id -> viewModel.toggleBookmark(id) },
                    onLongClickJournal = { journal -> selectedJournalForOptions = journal }
                )
            }

            TimelineYearOverlay(
                visible = isYearView,
                displayedYear = displayedYear,
                currentMonth = currentMonth,
                journalsInYear = journalsInYear,
                startOfWeek = startOfWeek,
                yearTextCache = yearTextCache,
                getYearForPage = viewModel::getYearForPage,
                getPageForYear = viewModel::getPageForYear,
                onYearChange = viewModel::onYearViewYearChange,
                onMonthClick = viewModel::selectMonthFromYearView
            )
        }
    }
}

@Composable
private fun TimelineYearStripOverlay(
    visible: Boolean,
    selectedYear: Int,
    onYearClick: (Int) -> Unit,
    onCloseClick: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(130))
    ) {
        TimelineYearStrip(
            selectedYear = selectedYear,
            onYearClick = onYearClick,
            onCloseClick = onCloseClick,
            modifier = Modifier
                .background(MaterialTheme.colorScheme.surface)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(vertical = 12.dp)
        )
    }
}

@Composable
private fun TimelineYearOverlay(
    visible: Boolean,
    displayedYear: Int,
    currentMonth: YearMonth,
    journalsInYear: List<Journal>,
    startOfWeek: DayOfWeek,
    yearTextCache: YearCalendarTextCache,
    getYearForPage: (Int) -> Int,
    getPageForYear: (Int) -> Int,
    onYearChange: (Int) -> Unit,
    onMonthClick: (YearMonth) -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.97f, animationSpec = tween(220)),
        exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.97f, animationSpec = tween(150))
    ) {
        val haptic = LocalHapticFeedback.current
        val currentDisplayedYear by rememberUpdatedState(displayedYear)
        val currentIsActive by rememberUpdatedState(visible)
        val yearPagerState = rememberPagerState(
            initialPage = remember { getPageForYear(displayedYear) },
            pageCount = { Int.MAX_VALUE }
        )
        var isProgrammaticYearScroll by remember { mutableStateOf(false) }

        LaunchedEffect(yearPagerState) {
            snapshotFlow { yearPagerState.currentPage }.collectLatest { page ->
                if (currentIsActive && !isProgrammaticYearScroll) {
                    val newYear = getYearForPage(page)
                    if (newYear != currentDisplayedYear) {
                        haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                        onYearChange(newYear)
                    }
                }
            }
        }

        LaunchedEffect(displayedYear, visible) {
            if (visible) {
                val targetPage = getPageForYear(displayedYear)
                if (targetPage != yearPagerState.currentPage) {
                    isProgrammaticYearScroll = true
                    try {
                        if (abs(targetPage - yearPagerState.currentPage) > 3) {
                            yearPagerState.scrollToPage(targetPage)
                        } else {
                            yearPagerState.animateScrollToPage(targetPage)
                        }
                    } finally {
                        isProgrammaticYearScroll = false
                    }
                }
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            HorizontalPager(
                state = yearPagerState,
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.Top
            ) { page ->
                val yearForPage = getYearForPage(page)
                if (abs(yearPagerState.currentPage - page) <= 1) {
                    val pageJournals =
                        if (yearForPage == displayedYear) journalsInYear else emptyList()
                    TimelineYearCalendarPage(
                        year = yearForPage,
                        currentMonth = currentMonth,
                        journals = pageJournals,
                        startOfWeek = startOfWeek,
                        bottomPadding = UiUtils.BOTTOM_BAR_PADDING,
                        textCache = yearTextCache,
                        onMonthClick = onMonthClick
                    )
                }
            }
        }
    }
}