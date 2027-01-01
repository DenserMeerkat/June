package com.denser.june.presentation.screens.editor.components.items

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.carousel.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import com.denser.june.core.R
import com.denser.june.core.domain.model.ResolvedMediaBlock
import com.denser.june.presentation.components.RestrictedAsyncImage
import com.denser.june.presentation.components.journal.rememberMediaModel
import com.denser.june.presentation.utils.rememberJuneHaptics
import kotlinx.coroutines.launch

private val CarouselCardShape = RoundedCornerShape(32.dp)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ItemsPreview(
    blocks: List<ResolvedMediaBlock>,
    selectedSlideKey: String? = null,
    onSlideKeyChange: ((String) -> Unit)? = null,
    onDotsClick: (() -> Unit)? = null,
    footer: (@Composable (dots: (@Composable () -> Unit)?) -> Unit)? = null,
    modifier: Modifier = Modifier,
    itemContent: @Composable (block: ResolvedMediaBlock, cardShape: RoundedCornerShape, allowScrub: Boolean) -> Unit
) {
    if (blocks.isEmpty()) return

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val horizontalPadding = 12.dp
        val availableWidth = (maxWidth - horizontalPadding * 2).coerceAtLeast(240.dp)
        val preferredWidth = if (availableWidth > 620.dp) {
            360.dp
        } else {
            (availableWidth - 48.dp).coerceAtLeast(240.dp)
        }
        val cardHeight = if (blocks.size == 1) {
            (availableWidth / 1.7f).coerceIn(208.dp, 310.dp)
        } else {
            (preferredWidth / 1.7f).coerceIn(216.dp, 260.dp)
        }

        if (blocks.size == 1) {
            val single = blocks.first()
            LaunchedEffect(single.stableKey) {
                onSlideKeyChange?.invoke(single.stableKey)
            }
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPadding)
                        .height(cardHeight)
                        .clip(CarouselCardShape)
                ) {
                    key(single.stableKey) {
                        itemContent(single, CarouselCardShape, true)
                    }
                }
                footer?.invoke(null)
            }
        } else {
            val scope = rememberCoroutineScope()
            val haptics = rememberJuneHaptics()
            var localSlideKey by rememberSaveable { mutableStateOf<String?>(null) }
            val desiredKey = selectedSlideKey ?: localSlideKey
            val carouselState = rememberCarouselState(
                initialItem = desiredKey
                    ?.let { key -> blocks.indexOfFirst { it.stableKey == key }.takeIf { it >= 0 } }
                    ?: 0,
                itemCount = { blocks.size }
            )
            var lastHapticItem by remember(carouselState) { mutableIntStateOf(carouselState.currentItem) }
            var programmaticScroll by remember(carouselState) { mutableStateOf(false) }

            LaunchedEffect(desiredKey, blocks) {
                val targetIndex = desiredKey
                    ?.let { key -> blocks.indexOfFirst { it.stableKey == key }.takeIf { it >= 0 } }
                    ?: carouselState.currentItem.coerceIn(0, blocks.lastIndex)
                if (!carouselState.isScrollInProgress && carouselState.currentItem != targetIndex) {
                    programmaticScroll = true
                    try {
                        carouselState.scrollToItem(targetIndex)
                        lastHapticItem = targetIndex
                    } finally {
                        programmaticScroll = false
                    }
                }
            }

            LaunchedEffect(carouselState.currentItem) {
                val current = carouselState.currentItem
                if (current != lastHapticItem) {
                    lastHapticItem = current
                    if (!programmaticScroll) {
                        haptics.segmentTick()
                    }
                }
            }

            LaunchedEffect(carouselState.currentItem, blocks) {
                val safeIndex = carouselState.currentItem.coerceIn(0, blocks.lastIndex)
                val key = blocks[safeIndex].stableKey
                if (localSlideKey != key) localSlideKey = key
                onSlideKeyChange?.invoke(key)
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                HorizontalMultiBrowseCarousel(
                    state = carouselState,
                    preferredItemWidth = preferredWidth,
                    itemSpacing = 8.dp,
                    minSmallItemWidth = 40.dp,
                    maxSmallItemWidth = 44.dp,
                    flingBehavior = CarouselDefaults.singleAdvanceFlingBehavior(state = carouselState),
                    contentPadding = PaddingValues(horizontal = horizontalPadding),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(cardHeight)
                ) { index ->
                    val block = blocks.getOrNull(index) ?: return@HorizontalMultiBrowseCarousel
                    val isFocal = carouselState.currentItem == index

                    key(block.stableKey) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .maskClip(CarouselCardShape)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val range = (carouselItemDrawInfo.maxSize - carouselItemDrawInfo.minSize)
                                            .coerceAtLeast(1f)
                                        val progress = ((carouselItemDrawInfo.size - carouselItemDrawInfo.minSize) / range)
                                            .coerceIn(0f, 1f)
                                        alpha = ((progress - 0.35f) / 0.65f).coerceIn(0f, 1f)
                                    }
                            ) {
                                itemContent(block, CarouselCardShape, false)
                            }

                            if (!isFocal) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clickable {
                                            scope.launch {
                                                programmaticScroll = true
                                                try {
                                                    carouselState.animateScrollToItem(index)
                                                    lastHapticItem = index
                                                } finally {
                                                    programmaticScroll = false
                                                }
                                            }
                                        }
                                )
                            }

                            CollapsedPeekPill(
                                block = block,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val range = (carouselItemDrawInfo.maxSize - carouselItemDrawInfo.minSize)
                                            .coerceAtLeast(1f)
                                        val progress = ((carouselItemDrawInfo.size - carouselItemDrawInfo.minSize) / range)
                                            .coerceIn(0f, 1f)
                                        alpha = (1f - (progress / 0.45f)).coerceIn(0f, 1f)
                                    }
                            )
                        }
                    }
                }

                footer?.invoke {
                    CarouselDots(
                        currentIndex = carouselState.currentItem.coerceIn(0, blocks.lastIndex),
                        totalCount = blocks.size,
                        onClick = onDotsClick,
                        onScrubToIndex = { target ->
                            lastHapticItem = target
                            haptics.throttledSegmentTick(25L)
                            scope.launch {
                                programmaticScroll = true
                                try {
                                    carouselState.scrollToItem(target)
                                } finally {
                                    programmaticScroll = false
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CollapsedPeekPill(
    block: ResolvedMediaBlock,
    modifier: Modifier = Modifier
) {
    val containerColor = when (block) {
        is ResolvedMediaBlock.MediaGroup -> MaterialTheme.colorScheme.surfaceContainerHighest
        is ResolvedMediaBlock.Audio -> MaterialTheme.colorScheme.surfaceContainerHigh
        is ResolvedMediaBlock.Song -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        is ResolvedMediaBlock.Map -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val iconRes = when (block) {
        is ResolvedMediaBlock.MediaGroup -> R.drawable.art_track_24px_fill
        is ResolvedMediaBlock.Audio -> R.drawable.mic_24px_fill
        is ResolvedMediaBlock.Song -> R.drawable.music_video_24px_fill
        is ResolvedMediaBlock.Map -> R.drawable.location_on_24px_fill
    }

    Box(modifier = modifier.background(containerColor)) {
        when (block) {
            is ResolvedMediaBlock.MediaGroup -> {
                val leadPath = block.paths.firstOrNull()
                if (leadPath != null) {
                    AsyncImage(
                        model = rememberMediaModel(leadPath),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.35f))
                    )
                }
            }
            is ResolvedMediaBlock.Song -> {
                RestrictedAsyncImage(
                    imageUrl = block.details.thumbnailUrl,
                    localPath = block.details.localThumbnailPath,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.38f))
                )
            }
            is ResolvedMediaBlock.Audio,
            is ResolvedMediaBlock.Map -> Unit
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 4.dp)
                .size(40.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.45f),
                            Color.Black.copy(alpha = 0.16f),
                            Color.Transparent
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
