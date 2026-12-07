package com.denser.june.presentation.components.overlay

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.*
import com.denser.june.presentation.utils.*

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun JuneFullPaneOverlay(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    dismissOnBackPress: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    contentColor: Color = contentColorFor(containerColor),
    content: @Composable (requestDismiss: () -> Unit) -> Unit
) {
    PaneOverlay(
        visible = visible,
        dismissOnBackPress = dismissOnBackPress,
        onDismiss = onDismiss
    ) { isVisible, requestDismiss ->
        val spatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
        val effectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
        val backProgress = LocalPaneOverlayBackProgress.current
        val transitionState = LocalPaneOverlayTransitionState.current
            ?: remember { MutableTransitionState(false) }.apply { targetState = isVisible }

        AnimatedVisibility(
            visibleState = transitionState,
            enter = slideInVertically(animationSpec = spatialSpec) { it } + fadeIn(animationSpec = effectsSpec),
            exit = slideOutVertically(animationSpec = tween(durationMillis = 180, easing = FastOutLinearInEasing)) { it } +
                fadeOut(animationSpec = tween(durationMillis = 140)),
            modifier = modifier.fillMaxSize()
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val scale = 1f - 0.08f * backProgress
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
                    .then(
                        if (isVisible) Modifier.pointerInput(Unit) { detectTapGestures { } }
                        else Modifier
                    ),
                color = containerColor,
                contentColor = contentColor
            ) {
                content(requestDismiss)
            }
        }
    }
}

@Composable
fun JuneAdaptiveOverlaySplit(
    isSplitLayoutActive: Boolean,
    modifier: Modifier = Modifier,
    minWidth: Dp = UiUtils.BREAKPOINT_MEDIUM,
    primaryWeight: Float = 0.42f,
    secondaryWeight: Float = 0.58f,
    compactVerticalArrangement: Arrangement.Vertical = Arrangement.Top,
    primaryContent: @Composable (isSideBySide: Boolean, modifier: Modifier) -> Unit,
    secondaryPanel: @Composable (modifier: Modifier, panelShape: Shape, applyNavigationBarsPadding: Boolean) -> Unit
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val useSideBySide = shouldUseSideBySideOverlay(
            width = maxWidth,
            height = maxHeight,
            minWidth = minWidth,
            isSplitLayoutActive = isSplitLayoutActive
        )

        if (useSideBySide) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .safeHorizontalInsetsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                primaryContent(
                    true,
                    Modifier
                        .weight(primaryWeight)
                        .fillMaxHeight()
                )
                secondaryPanel(
                    Modifier
                        .weight(secondaryWeight)
                        .fillMaxHeight(),
                    RoundedCornerShape(28.dp),
                    false
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeHorizontalInsetsPadding(),
                verticalArrangement = compactVerticalArrangement
            ) {
                primaryContent(false, Modifier.fillMaxWidth())
                secondaryPanel(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    true
                )
            }
        }
    }
}
