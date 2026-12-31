package com.denser.june.presentation.components.journal

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.denser.june.core.domain.model.MediaGroupLayout

@Composable
fun MediaGridLayout(
    layout: MediaGroupLayout,
    itemCount: Int,
    gap: Dp = 4.dp,
    modifier: Modifier = Modifier.fillMaxSize(),
    slot: @Composable BoxScope.(index: Int, isLargeItem: Boolean) -> Unit,
) {
    val resolvedLayout = layout.normalizedFor(itemCount)
    Box(modifier = modifier) {
        when (resolvedLayout) {
            MediaGroupLayout.SINGLE -> {
                Box(Modifier.fillMaxSize()) { slot(0, true) }
            }

            MediaGroupLayout.COLUMNS -> {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(gap)
                ) {
                    repeat(if (itemCount >= 3) 3 else 2) { idx ->
                        Box(Modifier.weight(1f).fillMaxHeight()) { slot(idx, false) }
                    }
                }
            }

            MediaGroupLayout.ROWS -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(gap)
                ) {
                    Box(Modifier.weight(1f).fillMaxWidth()) { slot(0, false) }
                    Box(Modifier.weight(1f).fillMaxWidth()) { slot(1, false) }
                }
            }

            MediaGroupLayout.HERO_START -> {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(gap)
                ) {
                    Box(Modifier.weight(0.66f).fillMaxHeight()) { slot(0, true) }
                    Column(
                        modifier = Modifier.weight(0.34f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(gap)
                    ) {
                        Box(Modifier.weight(1f).fillMaxWidth()) { slot(1, false) }
                        Box(Modifier.weight(1f).fillMaxWidth()) { slot(2, false) }
                    }
                }
            }

            MediaGroupLayout.HERO_END -> {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(gap)
                ) {
                    Column(
                        modifier = Modifier.weight(0.34f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(gap)
                    ) {
                        Box(Modifier.weight(1f).fillMaxWidth()) { slot(1, false) }
                        Box(Modifier.weight(1f).fillMaxWidth()) { slot(2, false) }
                    }
                    Box(Modifier.weight(0.66f).fillMaxHeight()) { slot(0, true) }
                }
            }

            MediaGroupLayout.HERO_TOP -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(gap)
                ) {
                    Box(Modifier.weight(0.58f).fillMaxWidth()) { slot(0, true) }
                    Row(
                        modifier = Modifier.weight(0.42f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(gap)
                    ) {
                        Box(Modifier.weight(1f).fillMaxHeight()) { slot(1, false) }
                        Box(Modifier.weight(1f).fillMaxHeight()) { slot(2, false) }
                    }
                }
            }

            MediaGroupLayout.HERO_BOTTOM -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(gap)
                ) {
                    Row(
                        modifier = Modifier.weight(0.42f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(gap)
                    ) {
                        Box(Modifier.weight(1f).fillMaxHeight()) { slot(1, false) }
                        Box(Modifier.weight(1f).fillMaxHeight()) { slot(2, false) }
                    }
                    Box(Modifier.weight(0.58f).fillMaxWidth()) { slot(0, true) }
                }
            }

            MediaGroupLayout.AUTO -> Unit
        }
    }
}

@Composable
fun MosaicCard(
    modifier: Modifier = Modifier,
    mediaList: List<String>,
    layout: MediaGroupLayout = MediaGroupLayout.AUTO,
    enablePlayback: Boolean = false,
    operations: ItemActions,
    roundedCornerShape: RoundedCornerShape = RoundedCornerShape(24.dp),
    processingMediaPaths: Set<String> = emptySet(),
    enableContextMenu: Boolean = true,
    showRemove: Boolean = true,
    captureTileTouch: Boolean = true,
    tileOverlay: (@Composable BoxScope.(index: Int, path: String) -> Unit)? = null,
) {
    if (mediaList.isEmpty()) return

    MediaGridLayout(
        layout = layout,
        itemCount = mediaList.size,
        gap = 4.dp,
        modifier = modifier
            .fillMaxHeight()
            .clip(roundedCornerShape)
    ) { index, isLargeItem ->
        val path = mediaList[index]
        MediaTile(
            path = path,
            modifier = Modifier.fillMaxSize(),
            isLargeItem = isLargeItem,
            enablePlayback = enablePlayback,
            enableContextMenu = enableContextMenu,
            showRemove = showRemove,
            captureTouch = captureTileTouch,
            operations = operations,
            isProcessing = processingMediaPaths.contains(path),
        )
        tileOverlay?.invoke(this, index, path)
    }
}
