package com.denser.june.presentation.screens.editor.components.items

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.*
import com.denser.june.core.R
import kotlin.math.*

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CarouselDots(
    currentIndex: Int,
    totalCount: Int,
    onClick: (() -> Unit)? = null,
    onScrubToIndex: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val latestIndex by rememberUpdatedState(currentIndex)
    val latestOnScrub by rememberUpdatedState(onScrubToIndex)
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val horizontalPad = 12.dp
    val padPx = with(LocalDensity.current) { horizontalPad.toPx() }
    var isScrubbing by remember { mutableStateOf(false) }
    val scrubScale by animateFloatAsState(
        targetValue = if (isScrubbing) 1.08f else 1f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "carouselDotsScale"
    )

    fun indexForX(x: Float, width: Float): Int {
        val innerWidth = (width - padPx * 2f).coerceAtLeast(1f)
        val raw = ((x - padPx) / innerWidth).coerceIn(0f, 1f)
        val fraction = if (isRtl) 1f - raw else raw
        return (fraction * (totalCount - 1)).roundToInt().coerceIn(0, totalCount - 1)
    }

    Box(
        modifier = modifier
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = stringResource(R.string.items),
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            )
            .pointerInput(totalCount, isRtl, padPx) {
                if (totalCount <= 1) return@pointerInput
                var lastIdx = -1
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isScrubbing = true
                        lastIdx = latestIndex
                        val target = indexForX(offset.x, size.width.toFloat())
                        if (target != lastIdx) {
                            lastIdx = target
                            latestOnScrub(target)
                        }
                    },
                    onDragEnd = { isScrubbing = false },
                    onDragCancel = { isScrubbing = false },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val target = indexForX(change.position.x, size.width.toFloat())
                        if (target != lastIdx) {
                            lastIdx = target
                            latestOnScrub(target)
                        }
                    }
                )
            }
            .padding(horizontal = horizontalPad),
        contentAlignment = Alignment.Center
    ) {
        val pillModifier = Modifier
            .graphicsLayer {
                scaleX = scrubScale
                scaleY = scrubScale
            }
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .padding(horizontal = 12.dp, vertical = 7.dp)

        if (totalCount <= 7) {
            val spatialDp = MaterialTheme.motionScheme.fastSpatialSpec<Dp>()
            val colorSpec = MaterialTheme.motionScheme.fastEffectsSpec<Color>()
            Row(
                modifier = pillModifier,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                repeat(totalCount) { idx ->
                    val isActive = idx == currentIndex
                    val width by animateDpAsState(if (isActive) 16.dp else 6.dp, spatialDp, label = "carouselDotW")
                    val color by animateColorAsState(
                        if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
                        colorSpec,
                        label = "carouselDotC"
                    )
                    Box(
                        modifier = Modifier
                            .size(width = width, height = 6.dp)
                            .background(color, CircleShape)
                    )
                }
            }
        } else {
            val maxVisible = 7
            val dotSize = 6.dp
            val activeExtra = 10.dp
            val gap = 6.dp
            val maxStart = (totalCount - maxVisible).coerceAtLeast(0)
            var windowStart by remember(totalCount) {
                mutableIntStateOf((currentIndex - maxVisible / 2).coerceIn(0, maxStart))
            }
            LaunchedEffect(currentIndex, totalCount) {
                val minVisible = windowStart + 2
                val maxKeep = windowStart + maxVisible - 3
                windowStart = when {
                    currentIndex < minVisible -> (currentIndex - 2).coerceAtLeast(0)
                    currentIndex > maxKeep -> (currentIndex - (maxVisible - 3)).coerceAtMost(maxStart)
                    else -> windowStart
                }.coerceIn(0, maxStart)
            }
            val spatialFloat = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
            val animStart by animateFloatAsState(windowStart.toFloat(), spatialFloat, label = "carouselWinStart")
            val animActive by animateFloatAsState(currentIndex.toFloat(), spatialFloat, label = "carouselActiveIdx")
            val activeColor = MaterialTheme.colorScheme.primary
            val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
            val windowWidth = dotSize * maxVisible + gap * (maxVisible - 1) + activeExtra
            val xPositions = remember(totalCount) { FloatArray(totalCount) }
            val widths = remember(totalCount) { FloatArray(totalCount) }
            val weights = remember(totalCount) { FloatArray(totalCount) }

            Canvas(
                modifier = pillModifier
                    .width(windowWidth)
                    .height(dotSize)
            ) {
                val dotPx = dotSize.toPx()
                val extraPx = activeExtra.toPx()
                val gapPx = gap.toPx()
                var cursor = 0f
                for (i in 0 until totalCount) {
                    val w = (1f - abs(i - animActive)).coerceIn(0f, 1f)
                    weights[i] = w
                    xPositions[i] = cursor
                    val itemW = dotPx + extraPx * w
                    widths[i] = itemW
                    cursor += itemW + gapPx
                }
                val totalRowWidth = (cursor - gapPx).coerceAtLeast(0f)
                val maxOrigin = (totalRowWidth - size.width).coerceAtLeast(0f)
                val leftIdx = floor(animStart).toInt().coerceIn(0, totalCount - 1)
                val rightIdx = (leftIdx + 1).coerceIn(0, totalCount - 1)
                val t = (animStart - leftIdx).coerceIn(0f, 1f)
                val originX = (xPositions[leftIdx] + (xPositions[rightIdx] - xPositions[leftIdx]) * t)
                    .coerceIn(0f, maxOrigin)
                val hasLeft = animStart > 0.05f
                val hasRight = animStart < maxStart - 0.05f
                val visibleFrom = (floor(animStart).toInt() - 2).coerceAtLeast(0)
                val visibleTo = (floor(animStart).toInt() + maxVisible + 2).coerceAtMost(totalCount - 1)

                for (i in visibleFrom..visibleTo) {
                    val distLeft = i - animStart
                    val distRight = (animStart + maxVisible - 1) - i
                    val edgeScale = when {
                        distLeft < -0.5f || distRight < -0.5f -> 0f
                        hasLeft && distLeft < 1f -> (0.45f + 0.27f * distLeft).coerceIn(0f, 0.72f)
                        hasLeft && distLeft < 2f -> (0.72f + 0.28f * (distLeft - 1f)).coerceIn(0.72f, 1f)
                        hasRight && distRight < 1f -> (0.45f + 0.27f * distRight).coerceIn(0f, 0.72f)
                        hasRight && distRight < 2f -> (0.72f + 0.28f * (distRight - 1f)).coerceIn(0.72f, 1f)
                        else -> 1f
                    }
                    if (edgeScale <= 0f) continue
                    val rawW = widths[i]
                    val drawW = rawW * edgeScale
                    val drawH = dotPx * edgeScale
                    val localX = (xPositions[i] - originX) + (rawW - drawW) / 2f
                    val drawX = if (isRtl) size.width - localX - drawW else localX
                    val drawY = (size.height - drawH) / 2f
                    val color = lerp(inactiveColor, activeColor, weights[i])
                    val alpha = edgeScale.coerceIn(0.35f, 1f)
                    drawRoundRect(
                        color = color.copy(alpha = color.alpha * alpha),
                        topLeft = Offset(drawX, drawY),
                        size = Size(drawW, drawH),
                        cornerRadius = CornerRadius(drawH / 2f, drawH / 2f)
                    )
                }
            }
        }
    }
}
