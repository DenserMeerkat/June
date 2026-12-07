package com.denser.june.presentation.components.overlay

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import kotlin.coroutines.cancellation.CancellationException

val LocalPaneOverlayHost = staticCompositionLocalOf<PaneOverlayController?> { null }
val LocalPaneOverlayBackProgress = staticCompositionLocalOf { 0f }
val LocalPaneOverlayTransitionState = staticCompositionLocalOf<MutableTransitionState<Boolean>?> { null }

@Stable
class PaneOverlayController {
    internal val entries = mutableStateListOf<OverlayEntry>()

    internal class OverlayEntry(
        val id: Any,
        compositionLocals: CompositionLocalContext,
        val visibleState: MutableTransitionState<Boolean>,
        var dismissOnBackPress: Boolean,
        var onDismissed: () -> Unit,
        content: @Composable (isVisible: Boolean, onRequestDismiss: () -> Unit) -> Unit
    ) {
        var compositionLocals by mutableStateOf(compositionLocals)
        var content by mutableStateOf(content)
    }

    internal fun upsert(
        id: Any,
        visible: Boolean,
        compositionLocals: CompositionLocalContext,
        dismissOnBackPress: Boolean,
        onDismissed: () -> Unit,
        content: @Composable (isVisible: Boolean, onRequestDismiss: () -> Unit) -> Unit
    ) {
        val existing = entries.firstOrNull { it.id == id }
        if (existing != null) {
            existing.compositionLocals = compositionLocals
            existing.dismissOnBackPress = dismissOnBackPress
            existing.onDismissed = onDismissed
            existing.content = content
            existing.visibleState.targetState = visible
        } else if (visible) {
            entries.add(
                OverlayEntry(
                    id = id,
                    compositionLocals = compositionLocals,
                    visibleState = MutableTransitionState(false).apply { targetState = true },
                    dismissOnBackPress = dismissOnBackPress,
                    onDismissed = onDismissed,
                    content = content
                )
            )
        }
    }

    internal fun requestDismiss(id: Any) {
        entries.firstOrNull { it.id == id }?.visibleState?.targetState = false
    }

    internal fun remove(id: Any) {
        entries.removeAll { it.id == id }
    }
}

@Composable
fun PaneOverlayHost(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val controller = remember { PaneOverlayController() }

    Box(modifier = modifier) {
        CompositionLocalProvider(LocalPaneOverlayHost provides controller) {
            content()
        }

        if (controller.entries.isNotEmpty()) {
            Box(modifier = Modifier.matchParentSize()) {
                controller.entries.forEach { entry ->
                    key(entry.id) {
                        var backProgress by remember { mutableFloatStateOf(0f) }

                        PredictiveBackHandler(
                            enabled = entry.dismissOnBackPress && entry.visibleState.targetState
                        ) { progressFlow ->
                            try {
                                progressFlow.collect { backEvent ->
                                    backProgress = backEvent.progress
                                }
                                backProgress = 0f
                                controller.requestDismiss(entry.id)
                            } catch (_: CancellationException) {
                                backProgress = 0f
                            }
                        }

                        LaunchedEffect(
                            entry.visibleState.isIdle,
                            entry.visibleState.currentState,
                            entry.visibleState.targetState
                        ) {
                            if (
                                entry.visibleState.isIdle &&
                                !entry.visibleState.currentState &&
                                !entry.visibleState.targetState
                            ) {
                                controller.remove(entry.id)
                                entry.onDismissed()
                            }
                        }

                        CompositionLocalProvider(entry.compositionLocals) {
                            CompositionLocalProvider(
                                LocalPaneOverlayHost provides controller,
                                LocalPaneOverlayBackProgress provides backProgress,
                                LocalPaneOverlayTransitionState provides entry.visibleState
                            ) {
                                entry.content(entry.visibleState.targetState) {
                                    controller.requestDismiss(entry.id)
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
fun PaneOverlay(
    visible: Boolean = true,
    dismissOnBackPress: Boolean = true,
    onDismiss: () -> Unit,
    content: @Composable (isVisible: Boolean, onRequestDismiss: () -> Unit) -> Unit
) {
    val controller = LocalPaneOverlayHost.current
    val compositionLocals = currentCompositionLocalContext
    val id = remember { Any() }
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentContent by rememberUpdatedState(content)

    if (controller == null) {
        if (visible) {
            currentContent(true) { currentOnDismiss() }
        }
        return
    }

    DisposableEffect(controller, id) {
        onDispose {
            controller.remove(id)
        }
    }

    SideEffect {
        controller.upsert(
            id = id,
            visible = visible,
            compositionLocals = compositionLocals,
            dismissOnBackPress = dismissOnBackPress,
            onDismissed = { currentOnDismiss() },
            content = currentContent
        )
    }
}
