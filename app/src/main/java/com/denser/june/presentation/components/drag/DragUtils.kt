package com.denser.june.presentation.components.drag

import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.*
import kotlinx.coroutines.*

@Stable
class ListAutoScroller(
    private val listState: LazyListState,
    private val scope: CoroutineScope,
) {
    private var job: Job? = null
    private var speed = 0f

    fun update(
        pointerWindowY: Float,
        viewportTopWindowY: Float,
        viewportBottomWindowY: Float,
        thresholdPx: Float,
        pointerBottomWindowY: Float = pointerWindowY,
        maxSpeedPx: Float = 28f,
        onScrolled: () -> Unit,
    ) {
        val topDist = pointerWindowY - viewportTopWindowY
        val bottomDist = viewportBottomWindowY - pointerBottomWindowY
        speed = when {
            topDist < thresholdPx -> -maxSpeedPx * ((thresholdPx - topDist) / thresholdPx).coerceIn(0f, 1f)
            bottomDist < thresholdPx -> maxSpeedPx * ((thresholdPx - bottomDist) / thresholdPx).coerceIn(0f, 1f)
            else -> 0f
        }
        if (speed != 0f && job?.isActive != true) {
            job = scope.launch {
                while (isActive && speed != 0f) {
                    if (listState.scrollBy(speed) != 0f) {
                        onScrolled()
                    }
                    withFrameNanos { }
                }
            }
        } else if (speed == 0f) {
            stop()
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        speed = 0f
    }
}

fun Modifier.dragTarget(
    key: Any?,
    enabled: Boolean = true,
    longPress: Boolean,
    coords: () -> LayoutCoordinates?,
    onCoords: (LayoutCoordinates) -> Unit,
    onStart: (Offset) -> Unit,
    onDrag: (Offset) -> Unit,
    onEnd: () -> Unit,
    onCancel: () -> Unit = onEnd,
    onTap: (() -> Unit)? = null,
): Modifier = onGloballyPositioned(onCoords).pointerInput(key, enabled, longPress) {
    if (!enabled) return@pointerInput
    if (longPress) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val touchSlop = viewConfiguration.touchSlop
            var cancelled = false
            var released = false
            withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: run {
                        cancelled = true
                        return@withTimeoutOrNull
                    }
                    if (change.isConsumed || (change.position - down.position).getDistance() > touchSlop) {
                        cancelled = true
                        return@withTimeoutOrNull
                    }
                    if (!change.pressed) {
                        released = true
                        return@withTimeoutOrNull
                    }
                }
            }
            if (released && !cancelled) {
                onTap?.invoke()
            } else if (!cancelled) {
                var lastWin = coords()?.takeIf { it.isAttached }?.localToWindow(down.position)
                    ?: return@awaitEachGesture
                onStart(lastWin)
                var completed = false
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        completed = true
                        onEnd()
                        break
                    }
                    val delta = change.positionChange()
                    if (delta != Offset.Zero) change.consume()
                    lastWin = coords()?.takeIf { it.isAttached }?.localToWindow(change.position)
                        ?: (lastWin + delta)
                    onDrag(lastWin)
                }
                if (!completed) onCancel()
            }
        }
    } else {
        var lastWin = Offset.Zero
        detectDragGestures(
            onDragStart = { offset ->
                lastWin = coords()?.takeIf { it.isAttached }?.localToWindow(offset)
                    ?: return@detectDragGestures
                onStart(lastWin)
            },
            onDragEnd = onEnd,
            onDragCancel = onCancel,
            onDrag = { change, dragAmount ->
                change.consume()
                lastWin = coords()?.takeIf { it.isAttached }?.localToWindow(change.position)
                    ?: (lastWin + dragAmount)
                onDrag(lastWin)
            }
        )
    }
}
