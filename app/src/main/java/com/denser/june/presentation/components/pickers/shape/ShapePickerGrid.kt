// Adapted from https://github.com/nsh07/Tomato/blob/main/shared/src/commonMain/kotlin/org/nsh07/pomodoro/ui/settingsScreen/components/TopicShapeColorPicker.kt
package com.denser.june.presentation.components.pickers.shape

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEachIndexed
import com.denser.june.core.domain.model.enums.TagShape
import com.denser.june.presentation.components.plus.PlusDivider
import com.denser.june.presentation.utils.TagUiUtils.toComposeShape

private const val SHAPE_GRID_COLUMNS = 5
private val SHAPE_GRID_GAP = 3.dp
private val SHAPE_GRID_ROWS = TagShape.entries.chunked(SHAPE_GRID_COLUMNS)
private val FREE_SHAPE_GRID_ROWS = TagShape.entries.filter { it.isFree }.chunked(SHAPE_GRID_COLUMNS)
private val PLUS_SHAPE_GRID_ROWS = TagShape.entries.filterNot { it.isFree }.chunked(SHAPE_GRID_COLUMNS)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ShapePickerGrid(
    selectedShape: TagShape,
    isPlus: Boolean,
    dividerBackgroundColor: Color,
    onShapeSelect: (TagShape) -> Unit,
    onPlusClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
        BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
            val totalGap = SHAPE_GRID_GAP * (SHAPE_GRID_COLUMNS - 1)
            val rawCellSize = (maxWidth - totalGap) / SHAPE_GRID_COLUMNS
            if (maxWidth >= 100.dp && rawCellSize > 0.dp) {
                val cellSize = rawCellSize.coerceIn(36.dp, 68.dp)
                Column(verticalArrangement = Arrangement.spacedBy(SHAPE_GRID_GAP)) {
                    if (isPlus) {
                        ShapeGridSection(
                            rows = SHAPE_GRID_ROWS,
                            cellSize = cellSize,
                            selectedShape = selectedShape,
                            onShapeSelect = onShapeSelect
                        )
                    } else {
                        ShapeGridSection(
                            rows = FREE_SHAPE_GRID_ROWS,
                            cellSize = cellSize,
                            selectedShape = selectedShape,
                            onShapeSelect = onShapeSelect
                        )
                        PlusDivider(
                            onClick = onPlusClick,
                            backgroundColor = dividerBackgroundColor,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                        ShapeGridSection(
                            rows = PLUS_SHAPE_GRID_ROWS,
                            cellSize = cellSize,
                            selectedShape = selectedShape,
                            onShapeSelect = onShapeSelect
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ShapeGridSection(
    rows: List<List<TagShape>>,
    cellSize: Dp,
    selectedShape: TagShape,
    onShapeSelect: (TagShape) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp)),
        verticalArrangement = Arrangement.spacedBy(SHAPE_GRID_GAP)
    ) {
        rows.forEach { rowShapes ->
            val interactionSources = remember(rowShapes) {
                List(rowShapes.size) { MutableInteractionSource() }
            }
            ButtonGroup(
                overflowIndicator = {},
                horizontalArrangement = Arrangement.spacedBy(SHAPE_GRID_GAP),
                modifier = Modifier.fillMaxWidth()
            ) {
                rowShapes.fastForEachIndexed { index, tagShape ->
                    customItem(
                        buttonGroupContent = {
                            ShapeGridButton(
                                tagShape = tagShape,
                                checked = selectedShape == tagShape,
                                interactionSource = interactionSources[index],
                                onClick = { onShapeSelect(tagShape) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(cellSize)
                                    .animateWidth(interactionSources[index])
                            )
                        },
                        menuContent = {}
                    )
                }
                val emptyCells = SHAPE_GRID_COLUMNS - rowShapes.size
                if (emptyCells > 0) {
                    customItem(
                        buttonGroupContent = { Spacer(Modifier.weight(emptyCells.toFloat())) },
                        menuContent = {}
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ShapeGridButton(
    tagShape: TagShape,
    checked: Boolean,
    interactionSource: MutableInteractionSource,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val pressed by interactionSource.collectIsPressedAsState()

    val rotationState = animateFloatAsState(
        targetValue = (if (checked) 360f else 0f) + (if (pressed) 90f else 0f),
        animationSpec = if (pressed) MaterialTheme.motionScheme.fastSpatialSpec()
        else MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "shape_rotation"
    )
    val checkedFractionState = animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.slowEffectsSpec(),
        label = "shape_checked"
    )

    val containerColor = if (checked) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = if (checked) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val strokeColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    val shapeFill = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.14f)
    val checkedFill = MaterialTheme.colorScheme.onPrimary
    val cellShape = tagShape.toComposeShape()

    FilledIconToggleButton(
        checked = checked,
        onCheckedChange = {
            if (!checked) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        shapes = IconButtonDefaults.toggleableShapes(
            shape = MaterialTheme.shapes.small,
            pressedShape = MaterialTheme.shapes.large,
            checkedShape = CircleShape
        ),
        colors = IconButtonDefaults.filledIconToggleButtonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            checkedContainerColor = containerColor,
            checkedContentColor = contentColor
        ),
        interactionSource = interactionSource,
        modifier = modifier
    ) {
        Box(
            Modifier
                .padding(vertical = 12.dp)
                .aspectRatio(1f)
                .fillMaxHeight()
                .graphicsLayer { rotationZ = rotationState.value }
                .drawWithCache {
                    val strokeWidth = 2.dp.toPx()
                    val outline = cellShape.createOutline(
                        Size(size.width - strokeWidth, size.height - strokeWidth),
                        layoutDirection,
                        this
                    )
                    val stroke = Stroke(
                        width = strokeWidth,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                    onDrawBehind {
                        val fraction = checkedFractionState.value
                        translate(strokeWidth / 2f, strokeWidth / 2f) {
                            drawOutline(outline, lerp(shapeFill, checkedFill, fraction))
                            drawOutline(
                                outline,
                                lerp(strokeColor, Color.Transparent, fraction),
                                style = stroke
                            )
                        }
                    }
                }
        )
    }
}
