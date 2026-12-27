package com.denser.june.presentation.screens.editor.components

import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.*
import com.denser.june.core.domain.model.enums.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

@Stable
internal class ToolbarDragState(
    val listState: LazyListState,
    private val scope: CoroutineScope,
    private val getConfig: () -> EditorToolbarConfig,
    private val onMoveInSection: (group: EditorToolbarGroup, fromIndex: Int, toIndex: Int) -> Unit,
    private val onDragFinished: () -> Unit,
    private val onStartHaptic: () -> Unit,
    private val onSwapHaptic: () -> Unit,
) {
    var draggingItem by mutableStateOf<EditorToolbarItem?>(null)
        private set

    val isDragging: Boolean get() = draggingItem != null

    private var fingerTopY by mutableFloatStateOf(0f)
    private var draggedSizePx by mutableFloatStateOf(0f)
    private var lastWindowY by mutableFloatStateOf(0f)
    private var swapInFlight = false
    private var swapLockJob: Job? = null
    private var autoScrollJob: Job? = null
    private var autoScrollSpeed by mutableFloatStateOf(0f)

    fun startDrag(item: EditorToolbarItem, startWindowY: Float) {
        val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == item.name } ?: return
        draggingItem = item
        fingerTopY = info.offset.toFloat()
        draggedSizePx = info.size.toFloat()
        lastWindowY = startWindowY
        swapInFlight = false
        onStartHaptic()
    }

    fun dragTo(currentWindowY: Float) {
        if (draggingItem == null) return
        fingerTopY += currentWindowY - lastWindowY
        lastWindowY = currentWindowY
        checkForSwap()
        updateAutoScroll()
    }

    fun endDrag() {
        if (draggingItem == null) return
        clearDragJobs()
        draggingItem = null
        onDragFinished()
    }

    fun cancel() {
        clearDragJobs()
        draggingItem = null
    }

    fun translationYFor(item: EditorToolbarItem): Float {
        if (draggingItem != item) return 0f
        val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == item.name } ?: return 0f
        return fingerTopY - info.offset.toFloat()
    }

    private fun clearDragJobs() {
        autoScrollJob?.cancel()
        autoScrollJob = null
        autoScrollSpeed = 0f
        swapLockJob?.cancel()
        swapLockJob = null
        swapInFlight = false
    }

    private fun checkForSwap() {
        if (swapInFlight) return
        val item = draggingItem ?: return
        val section = getConfig().itemsIn(item.group)
        val index = section.indexOfFirst { it.item == item }
        if (index == -1) return

        val center = fingerTopY + draggedSizePx / 2f
        val visible = listState.layoutInfo.visibleItemsInfo

        section.getOrNull(index + 1)?.let { next ->
            val info = visible.firstOrNull { it.key == next.item.name }
            if (info != null && center > info.offset + info.size / 2f) {
                performSwap(item, index, index + 1, info.index)
                return
            }
        }
        section.getOrNull(index - 1)?.let { prev ->
            val info = visible.firstOrNull { it.key == prev.item.name }
            if (info != null && center < info.offset + info.size / 2f) {
                performSwap(item, index, index - 1, info.index)
            }
        }
    }

    private fun performSwap(item: EditorToolbarItem, fromIndex: Int, toIndex: Int, targetLazyIdx: Int) {
        val fromLazyIdx = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == item.name }?.index
        val firstIdx = listState.firstVisibleItemIndex
        val firstOffset = listState.firstVisibleItemScrollOffset

        swapInFlight = true
        onMoveInSection(item.group, fromIndex, toIndex)
        if (fromLazyIdx == firstIdx || targetLazyIdx == firstIdx) {
            listState.requestScrollToItem(firstIdx, firstOffset)
        }
        onSwapHaptic()

        swapLockJob?.cancel()
        swapLockJob = scope.launch {
            withTimeoutOrNull(120L) {
                snapshotFlow {
                    listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == item.name }?.index
                }.first { it == targetLazyIdx }
            }
            swapInFlight = false
        }
    }

    private fun updateAutoScroll() {
        val info = listState.layoutInfo
        val threshold = (draggedSizePx * 1.4f).coerceAtLeast(120f)
        val topDist = fingerTopY - info.viewportStartOffset
        val bottomDist = info.viewportEndOffset - (fingerTopY + draggedSizePx)
        val maxSpeed = 28f

        autoScrollSpeed = when {
            topDist < threshold -> -maxSpeed * ((threshold - topDist) / threshold).coerceIn(0f, 1f)
            bottomDist < threshold -> maxSpeed * ((threshold - bottomDist) / threshold).coerceIn(0f, 1f)
            else -> 0f
        }

        if (autoScrollSpeed != 0f && autoScrollJob?.isActive != true) {
            autoScrollJob = scope.launch {
                while (isActive && draggingItem != null && autoScrollSpeed != 0f) {
                    if (listState.scrollBy(autoScrollSpeed) != 0f) checkForSwap()
                    withFrameNanos { }
                }
            }
        } else if (autoScrollSpeed == 0f) {
            autoScrollJob?.cancel()
            autoScrollJob = null
        }
    }
}

internal fun Modifier.toolbarDragTarget(
    item: EditorToolbarItem,
    coords: () -> LayoutCoordinates?,
    onCoords: (LayoutCoordinates) -> Unit,
    dragState: () -> ToolbarDragState,
    longPress: Boolean,
): Modifier = onGloballyPositioned(onCoords).pointerInput(item, longPress) {
    if (longPress) {
        detectDragGesturesAfterLongPress(
            onDragStart = { offset ->
                coords()?.localToWindow(offset)?.y?.let { dragState().startDrag(item, it) }
            },
            onDragEnd = { dragState().endDrag() },
            onDragCancel = { dragState().endDrag() },
            onDrag = { change, _ ->
                change.consume()
                coords()?.localToWindow(change.position)?.y?.let { dragState().dragTo(it) }
            }
        )
    } else {
        detectDragGestures(
            onDragStart = { offset ->
                coords()?.localToWindow(offset)?.y?.let { dragState().startDrag(item, it) }
            },
            onDragEnd = { dragState().endDrag() },
            onDragCancel = { dragState().endDrag() },
            onDrag = { change, _ ->
                change.consume()
                coords()?.localToWindow(change.position)?.y?.let { dragState().dragTo(it) }
            }
        )
    }
}
