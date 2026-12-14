package com.denser.june.presentation.utils

import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

class GatedHapticFeedback(
    private val delegate: HapticFeedback,
    private val isEnabled: () -> Boolean
) : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        if (isEnabled()) delegate.performHapticFeedback(hapticFeedbackType)
    }
}

@Composable
fun rememberGatedHapticFeedback(enabled: Boolean): HapticFeedback {
    val delegate = LocalHapticFeedback.current
    val enabledState by rememberUpdatedState(enabled)
    return remember(delegate) { GatedHapticFeedback(delegate) { enabledState } }
}

@Stable
class JuneHaptics(
    private val hapticFeedback: HapticFeedback,
    private val clockMs: () -> Long = System::currentTimeMillis
) {
    private var lastTickTimeMs by mutableLongStateOf(0L)

    fun segmentTick() = hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick)

    fun throttledSegmentTick(minIntervalMs: Long = 35L) {
        val now = clockMs()
        if (now - lastTickTimeMs >= minIntervalMs) {
            lastTickTimeMs = now
            hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
    }

    fun toggle(checked: Boolean) = hapticFeedback.performHapticFeedback(
        if (checked) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff
    )

    fun confirm() = hapticFeedback.performHapticFeedback(HapticFeedbackType.Confirm)

    fun reject() = hapticFeedback.performHapticFeedback(HapticFeedbackType.Reject)

    fun longPress() = hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)

    fun tick() = hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)

    fun gestureThreshold() =
        hapticFeedback.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)

    fun throttledTick(minIntervalMs: Long = 35L) {
        val now = clockMs()
        if (now - lastTickTimeMs >= minIntervalMs) {
            lastTickTimeMs = now
            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
}

@Composable
fun rememberJuneHaptics(): JuneHaptics {
    val hapticFeedback = LocalHapticFeedback.current
    return remember(hapticFeedback) { JuneHaptics(hapticFeedback) }
}

@Composable
fun PagerSwipeHapticEffect(pagerState: PagerState, onSwipe: () -> Unit) {
    val currentOnSwipe by rememberUpdatedState(onSwipe)
    var swipePending by remember(pagerState) { mutableStateOf(false) }
    var previousPage by remember(pagerState) { mutableIntStateOf(pagerState.currentPage) }

    LaunchedEffect(pagerState) {
        pagerState.interactionSource.interactions.collect {
            if (it is DragInteraction.Start) swipePending = true
        }
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { page ->
            if (page != previousPage) {
                previousPage = page
                if (swipePending) {
                    currentOnSwipe()
                    swipePending = false
                }
            }
        }
    }
}
