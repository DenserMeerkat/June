package com.denser.june.presentation.components.lightbox

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.*
import com.denser.june.core.domain.model.Journal
import com.denser.june.core.media.exif.model.MediaMetadata
import com.denser.june.presentation.components.JuneCloseButton
import com.denser.june.presentation.components.sheets.MediaInfoSheetContent
import com.denser.june.presentation.utils.safeHorizontalInsetsPadding

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LightboxInfoBottomSheet(
    isInfoVisible: Boolean,
    onDismiss: () -> Unit,
    metadata: MediaMetadata?,
    dateTime: Long?,
    parentJournal: Journal?,
    isJournalNavigationEnabled: Boolean,
    isMediaBackedUp: Boolean,
    isPendingSync: Boolean,
    syncProvider: String?,
    isCompressing: Boolean,
    canCompressFurther: Boolean,
    allowCompression: Boolean,
    onJournalClick: () -> Unit,
    onCompressClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val windowInfo = LocalWindowInfo.current
    val screenHeight = with(density) { windowInfo.containerSize.height.toDp() }
    val minSheetHeight = screenHeight * 0.65f
    val maxSheetHeight = screenHeight - 56.dp

    var measuredContentHeightPx by remember { mutableIntStateOf(0) }
    val measuredContentHeightDp = if (measuredContentHeightPx > 0) {
        with(density) { measuredContentHeightPx.toDp() }
    } else {
        minSheetHeight
    }

    val targetMaxHeight = minOf(maxSheetHeight, maxOf(minSheetHeight, measuredContentHeightDp))
    val maxExpansionPx = with(density) { (targetMaxHeight - minSheetHeight).toPx() }.coerceAtLeast(0f)

    var sheetExpansionPx by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(maxExpansionPx) {
        if (sheetExpansionPx > maxExpansionPx) {
            sheetExpansionPx = maxExpansionPx
        }
    }

    val infoScrollState = rememberScrollState()

    val nestedScrollConnection = remember(maxExpansionPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val deltaY = available.y
                if (deltaY < 0f && sheetExpansionPx < maxExpansionPx) {
                    val room = maxExpansionPx - sheetExpansionPx
                    val consumed = minOf(-deltaY, room)
                    sheetExpansionPx += consumed
                    return Offset(0f, -consumed)
                } else if (deltaY > 0f && infoScrollState.value == 0 && sheetExpansionPx > 0f) {
                    val consumed = minOf(deltaY, sheetExpansionPx)
                    sheetExpansionPx -= consumed
                    return Offset(0f, consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (available.y > 12f && infoScrollState.value == 0 && sheetExpansionPx <= 0f) {
                    onDismiss()
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }
        }
    }

    LaunchedEffect(isInfoVisible) {
        if (!isInfoVisible) {
            infoScrollState.scrollTo(0)
            sheetExpansionPx = 0f
        }
    }

    val sheetTop = screenHeight - minSheetHeight
    val currentSheetHeight = minSheetHeight + with(density) { sheetExpansionPx.toDp() }

    val sheetOffsetY by animateDpAsState(
        targetValue = if (isInfoVisible) 0.dp else screenHeight,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "sheetOffsetY"
    )

    if (isInfoVisible) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(sheetTop)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(pass = PointerEventPass.Initial)
                        val startY = down.position.y
                        var hasMoved = false
                        while (true) {
                            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (!hasMoved) {
                                    onDismiss()
                                    change.consume()
                                }
                                break
                            }
                            val deltaY = change.position.y - startY
                            if (deltaY > 15f) {
                                onDismiss()
                                change.consume()
                                break
                            }
                            if (deltaY > 8f || deltaY < -8f) {
                                hasMoved = true
                            }
                        }
                    }
                }
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(currentSheetHeight)
            .offset { IntOffset(0, sheetOffsetY.roundToPx()) }
            .background(
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
            )
    ) {
        val handleDrag = remember { floatArrayOf(0f) }
        val sheetDragAccumulator = remember { floatArrayOf(0f) }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(nestedScrollConnection)
                .verticalScroll(infoScrollState)
                .pointerInput(maxExpansionPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(pass = PointerEventPass.Initial)
                        sheetDragAccumulator[0] = 0f
                        while (true) {
                            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            val deltaY = change.position.y - change.previousPosition.y
                            if (infoScrollState.value == 0 && deltaY > 0f) {
                                if (sheetExpansionPx > 0f) {
                                    val toShrink = minOf(deltaY, sheetExpansionPx)
                                    sheetExpansionPx -= toShrink
                                } else {
                                    sheetDragAccumulator[0] += deltaY
                                    if (sheetDragAccumulator[0] > 18f) {
                                        onDismiss()
                                        change.consume()
                                        break
                                    }
                                }
                            } else if (deltaY < 0f && sheetExpansionPx < maxExpansionPx) {
                                val room = maxExpansionPx - sheetExpansionPx
                                sheetExpansionPx += minOf(-deltaY, room)
                            }
                        }
                    }
                }
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(maxExpansionPx) {
                        detectVerticalDragGestures(
                            onDragStart = { handleDrag[0] = 0f },
                            onVerticalDrag = { _, dragAmount ->
                                if (dragAmount < 0f) {
                                    val room = maxExpansionPx - sheetExpansionPx
                                    sheetExpansionPx += minOf(-dragAmount, room)
                                } else if (dragAmount > 0f) {
                                    if (sheetExpansionPx > 0f) {
                                        val toShrink = minOf(dragAmount, sheetExpansionPx)
                                        sheetExpansionPx -= toShrink
                                    } else {
                                        handleDrag[0] += dragAmount
                                        if (handleDrag[0] > 20f) {
                                            onDismiss()
                                        }
                                    }
                                }
                            }
                        )
                    }
            ) {
                BottomSheetDefaults.DragHandle()
                MediaInfoSheetContent(
                    metadata = metadata,
                    dateTime = dateTime,
                    parentJournal = parentJournal,
                    isJournalNavigationEnabled = isJournalNavigationEnabled,
                    isMediaBackedUp = isMediaBackedUp,
                    isPendingSync = isPendingSync,
                    syncProvider = syncProvider,
                    isCompressing = isCompressing,
                    canCompressFurther = canCompressFurther,
                    allowCompression = allowCompression,
                    onJournalClick = onJournalClick,
                    onCompressClick = onCompressClick,
                    modifier = Modifier.onSizeChanged { size ->
                        if (size.height > 0) {
                            measuredContentHeightPx = size.height
                        }
                    }
                )
            }
        }
    }
}

@Composable
fun LightboxInfoSidePanel(
    onDismiss: () -> Unit,
    metadata: MediaMetadata?,
    dateTime: Long?,
    parentJournal: Journal?,
    isJournalNavigationEnabled: Boolean,
    isMediaBackedUp: Boolean,
    isPendingSync: Boolean,
    syncProvider: String?,
    isCompressing: Boolean,
    canCompressFurther: Boolean,
    allowCompression: Boolean,
    onJournalClick: () -> Unit,
    onCompressClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val swipeAccumulator = remember { floatArrayOf(0f) }

    Surface(
        modifier = modifier
            .width(360.dp)
            .fillMaxHeight()
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { swipeAccumulator[0] = 0f },
                    onHorizontalDrag = { _, dragAmount ->
                        if (dragAmount > 0f) {
                            swipeAccumulator[0] += dragAmount
                            if (swipeAccumulator[0] > 64f) {
                                swipeAccumulator[0] = 0f
                                onDismiss()
                            }
                        } else {
                            swipeAccumulator[0] = (swipeAccumulator[0] + dragAmount).coerceAtLeast(0f)
                        }
                    }
                )
            },
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .safeHorizontalInsetsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                JuneCloseButton(onClick = onDismiss)
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                MediaInfoSheetContent(
                    metadata = metadata,
                    dateTime = dateTime,
                    parentJournal = parentJournal,
                    isJournalNavigationEnabled = isJournalNavigationEnabled,
                    isMediaBackedUp = isMediaBackedUp,
                    isPendingSync = isPendingSync,
                    syncProvider = syncProvider,
                    isCompressing = isCompressing,
                    canCompressFurther = canCompressFurther,
                    allowCompression = allowCompression,
                    onJournalClick = onJournalClick,
                    onCompressClick = onCompressClick
                )
            }
        }
    }
}
