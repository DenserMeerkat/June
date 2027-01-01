package com.denser.june.presentation.screens.editor.components.toolbar

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.denser.june.core.R
import com.denser.june.core.domain.model.enums.EditorToolbarItemState
import com.denser.june.presentation.components.*

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ToolbarSectionHeader(
    title: String,
    activeCount: Int,
    totalCount: Int,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(8.dp))
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)) {
            Text(
                text = "$activeCount/$totalCount",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
            )
        }
        Spacer(Modifier.weight(1f))
        JuneConnectedActionBar(
            actions = listOf(
                ConnectedBarAction(
                    iconRes = R.drawable.arrow_drop_up_24px,
                    contentDescription = "Move $title section up",
                    enabled = canMoveUp,
                    onClick = onMoveUp
                ),
                ConnectedBarAction(
                    iconRes = R.drawable.arrow_drop_down_24px,
                    contentDescription = "Move $title section down",
                    enabled = canMoveDown,
                    onClick = onMoveDown
                )
            ),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            buttonHeight = 32.dp,
            iconOnlyWidth = 52.dp,
            iconSize = 22.dp
        )
    }
}

@Composable
internal fun ToolbarItemRow(
    entry: EditorToolbarItemState,
    index: Int,
    count: Int,
    isDragging: Boolean,
    dragState: ToolbarDragState,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val item = entry.item
    val currentDrag by rememberUpdatedState(dragState)
    var rowCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var handleCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    val alpha by animateFloatAsState(
        targetValue = if (entry.enabled || isDragging) 1f else 0.45f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "toolbarRowAlpha"
    )
    val scale by animateFloatAsState(
        targetValue = if (isDragging) 1.02f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "toolbarRowScale"
    )
    val elevation by animateDpAsState(
        targetValue = if (isDragging) 8.dp else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "toolbarRowElevation"
    )
    val containerColor by animateColorAsState(
        targetValue = when {
            isDragging -> MaterialTheme.colorScheme.surfaceContainerHigh
            entry.enabled -> MaterialTheme.colorScheme.surfaceContainer
            else -> MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.5f)
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "toolbarRowColor"
    )

    JuneConnectedRowItem(
        index = index,
        count = count,
        shape = if (isDragging) RoundedCornerShape(20.dp) else null,
        containerColor = containerColor,
        shadowElevation = elevation,
        contentPadding = PaddingValues(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        onClick = { onToggle(!entry.enabled) },
        leadingContent = {
            Icon(
                painter = painterResource(item.iconRes),
                contentDescription = null,
                tint = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary.copy(alpha = alpha),
                modifier = Modifier.size(22.dp)
            )
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = entry.enabled,
                    onCheckedChange = onToggle,
                    modifier = Modifier.scale(0.8f).padding(end = 2.dp)
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .semantics { contentDescription = "Drag to reorder ${item.label}" }
                        .toolbarDragTarget(item, { handleCoords }, { handleCoords = it }, { currentDrag }, longPress = false)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.drag_handle_24px),
                        contentDescription = null,
                        tint = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        },
        modifier = modifier
            .zIndex(if (isDragging) 1f else 0f)
            .graphicsLayer {
                translationY = currentDrag.translationYFor(item)
                scaleX = scale
                scaleY = scale
            }
            .toolbarDragTarget(item, { rowCoords }, { rowCoords = it }, { currentDrag }, longPress = true)
    ) {
        Text(
            text = item.label,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha)
        )
    }
}
