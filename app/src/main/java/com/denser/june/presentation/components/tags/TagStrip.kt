package com.denser.june.presentation.components.tags

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.res.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import com.denser.june.core.R
import com.denser.june.core.domain.model.Tag
import com.denser.june.core.domain.model.enums.TagCategory
import com.denser.june.presentation.components.JuneTooltip
import com.denser.june.presentation.plus.LocalIsPlus
import com.denser.june.presentation.utils.TagUiUtils.toComposeShape
import com.denser.june.presentation.utils.rememberJuneHaptics
import kotlin.math.roundToInt

private val TAG_STRIP_ROW_HEIGHT = 32.dp
private val TAG_STRIP_CATEGORY_ORDER = listOf(
    TagCategory.People,
    TagCategory.Topics,
    TagCategory.Spaces
)

@Composable
fun TagStrip(
    tags: List<Tag>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    resetKey: Any? = Unit,
    onTagClick: ((Tag) -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
    avatarBorderColor: Color = MaterialTheme.colorScheme.surface,
    chipContainerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    trailingContent: (@Composable RowScope.() -> Unit)? = null
) {
    if (tags.isEmpty() && trailingContent == null) return

    val groupedTags = remember(tags) {
        TAG_STRIP_CATEGORY_ORDER.mapNotNull { category ->
            val items = tags.filter { it.category == category }
            if (items.isNotEmpty()) category to items else null
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = enabled,
                        onClick = {},
                        onLongClick = onLongClick
                    )
                } else {
                    Modifier
                }
            )
            .horizontalScroll(rememberScrollState())
            .padding(contentPadding)
            .height(TAG_STRIP_ROW_HEIGHT),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        groupedTags.forEach { (category, categoryGroup) ->
            if (categoryGroup.size == 1) {
                val singleTag = categoryGroup.first()
                TagPill(
                    tag = singleTag,
                    enabled = enabled,
                    avatarSize = 26.dp,
                    borderWidth = 0.dp,
                    contentPadding = PaddingValues(start = 3.dp, end = 10.dp),
                    containerColor = chipContainerColor,
                    onClick = onTagClick?.let { cb -> { cb(singleTag) } },
                    onLongClick = onLongClick
                )
            } else {
                ExpandableTagGroup(
                    category = category,
                    tags = categoryGroup,
                    enabled = enabled,
                    resetKey = resetKey,
                    onTagClick = onTagClick,
                    onLongClick = onLongClick,
                    avatarBorderColor = avatarBorderColor,
                    chipContainerColor = chipContainerColor
                )
            }
        }
        trailingContent?.invoke(this)
    }
}

@Composable
private fun ExpandableTagGroup(
    category: TagCategory,
    tags: List<Tag>,
    enabled: Boolean,
    resetKey: Any?,
    onTagClick: ((Tag) -> Unit)?,
    onLongClick: (() -> Unit)?,
    avatarBorderColor: Color,
    chipContainerColor: Color
) {
    var isExpanded by rememberSaveable(resetKey, category) { mutableStateOf(false) }

    val expandProgress = animateFloatAsState(
        targetValue = if (isExpanded) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "tag_group_progress"
    )

    val labelColor = MaterialTheme.colorScheme.onSurface
    val isPlus = LocalIsPlus.current

    Layout(
        modifier = Modifier
            .clip(CircleShape)
            .combinedClickable(
                enabled = enabled,
                onClick = { isExpanded = !isExpanded },
                onLongClick = onLongClick
            ),
        content = {
            tags.forEachIndexed { index, tag ->
                val resolvedShape = tag.resolvedShape
                val displayShapeEnum = if (isPlus || resolvedShape.isFree) {
                    resolvedShape
                } else {
                    tag.category.defaultShape()
                }
                val badgeShape = displayShapeEnum.toComposeShape()

                Row(
                    modifier = Modifier
                        .height(TAG_STRIP_ROW_HEIGHT)
                        .zIndex((tags.size - index).toFloat())
                        .then(
                            if (isExpanded && enabled && onTagClick != null) {
                                Modifier.clickable { onTagClick(tag) }
                            } else Modifier
                        )
                        .drawBehind {
                            val p = expandProgress.value.coerceIn(0f, 1f)
                            if (p > 0.01f) {
                                val radius = size.height / 2f
                                drawRoundRect(
                                    color = lerp(Color.Transparent, chipContainerColor, p),
                                    cornerRadius = CornerRadius(radius, radius)
                                )
                            }
                        }
                        .layout { measurable, constraints ->
                            val p = expandProgress.value
                            val startPad = lerp(0f, 3.dp.toPx(), p).roundToInt().coerceAtLeast(0)
                            val endPad = lerp(0f, 10.dp.toPx(), p).roundToInt().coerceAtLeast(0)
                            val totalPad = startPad + endPad
                            val innerMaxW = if (constraints.hasBoundedWidth) {
                                (constraints.maxWidth - totalPad).coerceAtLeast(0)
                            } else constraints.maxWidth
                            val placeable = measurable.measure(
                                constraints.copy(
                                    minWidth = (constraints.minWidth - totalPad).coerceAtLeast(0),
                                    maxWidth = innerMaxW
                                )
                            )
                            layout(placeable.width + totalPad, placeable.height) {
                                placeable.placeRelative(startPad, 0)
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .layout { measurable, constraints ->
                                val p = expandProgress.value
                                val targetSizePx = lerp(30.dp.toPx(), 26.dp.toPx(), p).roundToInt().coerceAtLeast(1)
                                val avatarSizePx = 30.dp.roundToPx()
                                val placeable = measurable.measure(
                                    constraints.copy(
                                        minWidth = avatarSizePx,
                                        maxWidth = avatarSizePx,
                                        minHeight = avatarSizePx,
                                        maxHeight = avatarSizePx
                                    )
                                )
                                layout(targetSizePx, targetSizePx) {
                                    val offset = (targetSizePx - avatarSizePx) / 2
                                    placeable.placeRelative(offset, offset)
                                }
                            }
                            .drawBehind {
                                val p = expandProgress.value.coerceIn(0f, 1f)
                                val borderAlpha = 1f - p
                                if (borderAlpha > 0.01f) {
                                    val outline = badgeShape.createOutline(size, layoutDirection, this)
                                    drawOutline(outline, avatarBorderColor.copy(alpha = borderAlpha))
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        TagAvatar(
                            tag = tag,
                            size = 26.dp
                        )
                    }
                    if (isExpanded || expandProgress.value > 0.005f) {
                        Row(
                            modifier = Modifier
                                .clipToBounds()
                                .layout { measurable, constraints ->
                                    val placeable = measurable.measure(constraints.copy(minWidth = 0))
                                    val widthFactor = expandProgress.value.coerceAtLeast(0f)
                                    val revealWidth = (placeable.width * widthFactor).roundToInt()
                                        .coerceIn(0, constraints.maxWidth)
                                    layout(revealWidth, placeable.height) {
                                        placeable.placeRelative(0, 0)
                                    }
                                }
                                .graphicsLayer {
                                    alpha = expandProgress.value.coerceIn(0f, 1f)
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = tag.effectiveLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium,
                                color = labelColor,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            if (onTagClick != null && (isExpanded || expandProgress.value > 0.005f)) {
                val haptics = rememberJuneHaptics()
                val closeLabel = stringResource(R.string.action_close)
                JuneTooltip(text = closeLabel) {
                    Box(
                        modifier = Modifier
                            .size(TAG_STRIP_ROW_HEIGHT)
                            .graphicsLayer {
                                val p = expandProgress.value.coerceIn(0f, 1f)
                                scaleX = p
                                scaleY = p
                                alpha = p
                            }
                            .clip(CircleShape)
                            .background(chipContainerColor)
                            .clickable(enabled = enabled && isExpanded) {
                                haptics.tick()
                                isExpanded = false
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.close_24px),
                            contentDescription = closeLabel,
                            tint = labelColor.copy(alpha = 0.7f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    ) { measurables, constraints ->
        val p = expandProgress.value
        val spacingPx = lerp((-8).dp.toPx(), 6.dp.toPx(), p).roundToInt()
        val childConstraints = constraints.copy(minWidth = 0)
        val placeables = measurables.map { it.measure(childConstraints) }
        var totalWidth = 0
        var maxHeight = 0
        for (i in placeables.indices) {
            val child = placeables[i]
            totalWidth += child.width
            if (i < placeables.lastIndex) totalWidth += spacingPx
            if (child.height > maxHeight) maxHeight = child.height
        }
        val layoutWidth = totalWidth.coerceIn(constraints.minWidth, constraints.maxWidth)
        val layoutHeight = maxHeight.coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(layoutWidth, layoutHeight) {
            var x = 0
            for (i in placeables.indices) {
                val child = placeables[i]
                val y = (layoutHeight - child.height) / 2
                child.placeRelative(x, y)
                x += child.width + spacingPx
            }
        }
    }
}
