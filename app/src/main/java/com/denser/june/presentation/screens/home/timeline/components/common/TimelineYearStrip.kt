package com.denser.june.presentation.screens.home.timeline.components.common

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.denser.june.core.R
import com.denser.june.presentation.components.JuneSelectablePill

private val StickyYearWidth = 60.dp

private enum class StickyEdge {
    NONE,
    LEFT,
    RIGHT
}

@Composable
fun TimelineYearTrigger(
    year: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(36.dp)
            .width(StickyYearWidth)
            .background(MaterialTheme.colorScheme.surface)
            .clickable(role = Role.Button) {
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onClick()
            }
    ) {
        Text(
            text = year,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun TimelineYearStrip(
    selectedYear: Int,
    onYearClick: (Int) -> Unit,
    onCloseClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    val minYear = minOf(1900, selectedYear - 50)
    val maxYear = maxOf(2100, selectedYear + 50)
    val yearCount = maxYear - minYear + 1
    val selectedIndex = (selectedYear - minYear).coerceIn(0, yearCount - 1)
    val peekOffsetPx = remember(density) { with(density) { -64.dp.roundToPx() } }

    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = (selectedIndex - 1).coerceAtLeast(0),
        initialFirstVisibleItemScrollOffset = 0
    )

    var isProgrammaticScroll by remember { mutableStateOf(false) }
    var hasSettledInitial by remember { mutableStateOf(false) }
    var lastHapticIndex by remember { mutableIntStateOf(-1) }
    var lastHapticTime by remember { mutableLongStateOf(0L) }

    LaunchedEffect(selectedIndex) {
        if (!hasSettledInitial) {
            hasSettledInitial = true
            return@LaunchedEffect
        }
        val targetOffset = if (selectedIndex > 0) peekOffsetPx else 0
        isProgrammaticScroll = true
        try {
            listState.animateScrollToItem(selectedIndex, scrollOffset = targetOffset)
        } finally {
            isProgrammaticScroll = false
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.isScrollInProgress }
            .collect { (firstIndex, isScrolling) ->
                if (isScrolling && !isProgrammaticScroll && firstIndex != lastHapticIndex) {
                    val now = System.currentTimeMillis()
                    if (now - lastHapticTime >= 35L) {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        lastHapticTime = now
                        lastHapticIndex = firstIndex
                    }
                }
            }
    }

    val stickyEdge by remember(selectedIndex) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val visibleItems = layoutInfo.visibleItemsInfo
            if (visibleItems.isEmpty()) {
                StickyEdge.NONE
            } else {
                val selectedInfo = visibleItems.firstOrNull { it.index == selectedIndex }
                if (selectedInfo != null) {
                    val maxRight = layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding
                    when {
                        selectedInfo.offset < 0 -> StickyEdge.LEFT
                        selectedInfo.offset + selectedInfo.size > maxRight -> StickyEdge.RIGHT
                        else -> StickyEdge.NONE
                    }
                } else {
                    when {
                        visibleItems.first().index > selectedIndex -> StickyEdge.LEFT
                        visibleItems.last().index < selectedIndex -> StickyEdge.RIGHT
                        else -> StickyEdge.NONE
                    }
                }
            }
        }
    }

    val surfaceColor = MaterialTheme.colorScheme.surface
    val reverseDirection = ScrollableDefaults.reverseDirection(
        LocalLayoutDirection.current,
        Orientation.Horizontal,
        reverseScrolling = false
    )
    val flingBehavior = ScrollableDefaults.flingBehavior()
    val closeIcon = painterResource(R.drawable.close_24px)
    val tertiaryContainer = MaterialTheme.colorScheme.tertiaryContainer
    val onTertiaryContainer = MaterialTheme.colorScheme.onTertiaryContainer

    Box(modifier = modifier.fillMaxWidth()) {
        LazyRow(
            state = listState,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(
                count = yearCount,
                key = { index -> minYear + index }
            ) { index ->
                val year = minYear + index
                val isSelected = year == selectedYear
                val hideInlineForEdgeStick = isSelected && stickyEdge != StickyEdge.NONE

                JuneSelectablePill(
                    label = year.toString(),
                    selected = isSelected,
                    onClick = {
                        if (isSelected) onCloseClick() else onYearClick(year)
                    },
                    trailingIcon = if (isSelected) closeIcon else null,
                    trailingIconDescription = if (isSelected) "Close year view" else null,
                    selectedContainerColor = tertiaryContainer,
                    selectedContentColor = onTertiaryContainer,
                    modifier = if (hideInlineForEdgeStick) {
                        Modifier.graphicsLayer { alpha = 0f }
                    } else {
                        Modifier
                    }
                )
            }
        }

        if (stickyEdge != StickyEdge.NONE) {
            val isLeft = stickyEdge == StickyEdge.LEFT
            Box(
                modifier = Modifier
                    .align(if (isLeft) Alignment.CenterStart else Alignment.CenterEnd)
                    .scrollable(
                        state = listState,
                        orientation = Orientation.Horizontal,
                        reverseDirection = reverseDirection,
                        flingBehavior = flingBehavior
                    )
                    .background(
                        Brush.horizontalGradient(
                            colorStops = if (isLeft) {
                                arrayOf(0f to surfaceColor, 0.78f to surfaceColor, 1f to Color.Transparent)
                            } else {
                                arrayOf(0f to Color.Transparent, 0.22f to surfaceColor, 1f to surfaceColor)
                            }
                        )
                    )
                    .padding(
                        start = if (isLeft) 16.dp else 14.dp,
                        end = if (isLeft) 14.dp else 16.dp
                    )
            ) {
                JuneSelectablePill(
                    label = selectedYear.toString(),
                    selected = true,
                    onClick = onCloseClick,
                    trailingIcon = closeIcon,
                    trailingIconDescription = "Close year view",
                    selectedContainerColor = tertiaryContainer,
                    selectedContentColor = onTertiaryContainer
                )
            }
        }
    }
}
