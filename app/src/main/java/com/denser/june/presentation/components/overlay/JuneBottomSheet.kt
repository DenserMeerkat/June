package com.denser.june.presentation.components.overlay

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.*
import androidx.compose.ui.unit.*
import com.denser.june.core.R
import com.denser.june.presentation.components.JuneTooltip
import com.denser.june.presentation.utils.UiUtils
import com.denser.june.presentation.utils.safeHorizontalInsetsPadding
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

interface JuneBottomSheetScope {
    fun dismiss()
}

@Composable
fun JuneDragHandle(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(top = 16.dp, bottom = 12.dp)
) {
    Box(
        modifier = modifier
            .padding(padding)
            .width(36.dp)
            .height(4.dp)
            .background(
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                shape = CircleShape
            )
    )
}

@Composable
fun JuneSheetCloseButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val closeLabel = stringResource(R.string.action_close)
    JuneTooltip(text = closeLabel, modifier = modifier) {
        FilledIconButton(
            onClick = onClick,
            shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            ),
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.close_24px),
                contentDescription = closeLabel,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun JuneBottomSheet(
    modifier: Modifier = Modifier,
    onDismiss: () -> Unit,
    visible: Boolean = true,
    maxWidth: Dp = UiUtils.SHEET_MAX_WIDTH,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    isFullHeight: Boolean = false,
    showCloseButton: Boolean = false,
    dragHandle: (@Composable () -> Unit)? = if (isFullHeight) null else {
        { BottomSheetDefaults.DragHandle() }
    },
    content: @Composable JuneBottomSheetScope.() -> Unit,
) {
    PaneOverlay(
        visible = visible,
        dismissOnBackPress = true,
        onDismiss = onDismiss
    ) { isVisible, requestDismiss ->
        val coroutineScope = rememberCoroutineScope()
        val density = LocalDensity.current
        val spatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
        val floatSpatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
        val effectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
        val backProgress = LocalPaneOverlayBackProgress.current
        val transitionState = LocalPaneOverlayTransitionState.current
            ?: remember { MutableTransitionState(false) }.apply { targetState = isVisible }

        val dragOffset = remember { Animatable(0f) }
        val dismissThresholdPx = with(density) { 100.dp.toPx() }
        val velocityThresholdPx = with(density) { 600.dp.toPx() }

        val sheetScope = remember(requestDismiss) {
            object : JuneBottomSheetScope {
                override fun dismiss() = requestDismiss()
            }
        }

        val settleDrag: (Float) -> Unit = { velocityY ->
            coroutineScope.launch {
                val shouldDismiss = dragOffset.value > dismissThresholdPx ||
                    (dragOffset.value > 0f && velocityY > velocityThresholdPx)
                if (shouldDismiss) {
                    requestDismiss()
                } else {
                    dragOffset.animateTo(0f, animationSpec = floatSpatialSpec)
                }
            }
        }

        val nestedScrollConnection = remember(dismissThresholdPx, velocityThresholdPx) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (available.y < 0f && dragOffset.value > 0f) {
                        val nextOffset = (dragOffset.value + available.y).coerceAtLeast(0f)
                        val consumed = nextOffset - dragOffset.value
                        coroutineScope.launch { dragOffset.snapTo(nextOffset) }
                        return Offset(0f, consumed)
                    }
                    return Offset.Zero
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource
                ): Offset {
                    if (source == NestedScrollSource.UserInput && available.y > 0f) {
                        val nextOffset = (dragOffset.value + available.y).coerceAtLeast(0f)
                        val consumedY = nextOffset - dragOffset.value
                        coroutineScope.launch { dragOffset.snapTo(nextOffset) }
                        return Offset(0f, consumedY)
                    }
                    return Offset.Zero
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (dragOffset.value <= 0f) return Velocity.Zero
                    settleDrag(available.y)
                    return available
                }
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            val scrimColor = BottomSheetDefaults.ScrimColor
            AnimatedVisibility(
                visibleState = transitionState,
                enter = fadeIn(animationSpec = effectsSpec),
                exit = fadeOut(animationSpec = effectsSpec)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(scrimColor.copy(alpha = scrimColor.alpha * (1f - 0.5f * backProgress)))
                        .pointerInput(Unit) {
                            detectTapGestures { requestDismiss() }
                        }
                )
            }

            AnimatedVisibility(
                visibleState = transitionState,
                enter = slideInVertically(animationSpec = spatialSpec) { it } +
                    fadeIn(animationSpec = effectsSpec),
                exit = slideOutVertically(animationSpec = spatialSpec) { it } +
                    fadeOut(animationSpec = effectsSpec),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                val sheetShape = if (isFullHeight) {
                    RectangleShape
                } else {
                    RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                }

                Surface(
                    modifier = modifier
                        .safeHorizontalInsetsPadding()
                        .then(if (isFullHeight) Modifier.fillMaxHeight() else Modifier.statusBarsPadding())
                        .widthIn(max = maxWidth)
                        .fillMaxWidth()
                        .offset { IntOffset(0, dragOffset.value.roundToInt()) }
                        .graphicsLayer {
                            val scale = 1f - 0.1f * backProgress
                            scaleX = scale
                            scaleY = scale
                            transformOrigin = TransformOrigin(0.5f, 1f)
                        }
                        .nestedScroll(nestedScrollConnection)
                        .draggable(
                            orientation = Orientation.Vertical,
                            state = rememberDraggableState { delta ->
                                val nextOffset = (dragOffset.value + delta).coerceAtLeast(0f)
                                coroutineScope.launch { dragOffset.snapTo(nextOffset) }
                            },
                            onDragStopped = { velocity -> settleDrag(velocity) }
                        )
                        .pointerInput(Unit) { detectTapGestures { } },
                    shape = sheetShape,
                    color = containerColor,
                    contentColor = contentColorFor(containerColor),
                    tonalElevation = 1.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (isFullHeight) Modifier
                                else Modifier.navigationBarsPadding()
                            )
                            .imePadding()
                    ) {
                        if (dragHandle != null || showCloseButton) {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                if (dragHandle != null) {
                                    Box(modifier = Modifier.align(Alignment.TopCenter)) {
                                        dragHandle()
                                    }
                                }
                                if (showCloseButton) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(top = 12.dp, end = 12.dp)
                                    ) {
                                        JuneSheetCloseButton(onClick = requestDismiss)
                                    }
                                }
                            }
                        }
                        sheetScope.content()
                    }
                }
            }
        }
    }
}
