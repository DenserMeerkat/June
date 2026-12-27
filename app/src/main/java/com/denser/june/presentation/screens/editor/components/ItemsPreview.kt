package com.denser.june.presentation.screens.editor.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.material3.carousel.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.*
import androidx.compose.ui.unit.*
import kotlin.math.roundToInt
import coil.compose.AsyncImage
import com.denser.june.core.R
import com.denser.june.core.domain.model.*
import com.denser.june.presentation.components.RestrictedAsyncImage
import com.denser.june.presentation.components.journal.*
import com.denser.june.presentation.screens.editor.components.items.*
import com.denser.june.presentation.utils.rememberJuneHaptics
import kotlinx.coroutines.*

private val CarouselCardShape = RoundedCornerShape(32.dp)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ItemsPreview(
    mediaPaths: List<String>,
    audios: List<JournalAudio> = emptyList(),
    songDetails: SongDetails?,
    location: JournalLocation?,
    mediaLayout: List<MediaLayoutBlock>? = null,
    mediaOperations: ItemActions,
    processingMediaPaths: Set<String> = emptySet(),
    processingAudioIds: Set<String> = emptySet(),
    readOnly: Boolean = false,
    allowMediaPreview: Boolean = !readOnly,
    selectedSlideKey: String? = null,
    onSlideKeyChange: ((String) -> Unit)? = null,
    onAudioClick: ((String?) -> Unit)? = null,
    onShowAllClick: () -> Unit = {},
    theme: JournalTheme? = null
) {
    val resolvedBlocks = remember(mediaPaths, audios, songDetails, location, mediaLayout) {
        reconcileMediaLayout(
            images = mediaPaths,
            audios = audios,
            songDetails = songDetails,
            location = location,
            savedLayout = mediaLayout
        )
    }

    if (resolvedBlocks.isEmpty()) return

    val effectiveOperations = remember(mediaOperations, readOnly, allowMediaPreview, onShowAllClick) {
        if (readOnly) {
            mediaOperations.copy(
                onMediaClick = if (allowMediaPreview) mediaOperations.onMediaClick else null,
                onRemoveMedia = {},
                onOpenItems = null
            )
        } else {
            mediaOperations.copy(
                onOpenItems = onShowAllClick,
                itemsLabelRes = R.string.items,
                itemsIconRes = R.drawable.view_carousel_24px
            )
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val horizontalPadding = 12.dp
        val availableWidth = (maxWidth - horizontalPadding * 2).coerceAtLeast(240.dp)
        val preferredWidth = if (availableWidth > 620.dp) {
            360.dp
        } else {
            (availableWidth - 48.dp).coerceAtLeast(240.dp)
        }
        val cardHeight = if (resolvedBlocks.size == 1) {
            (availableWidth / 1.7f).coerceIn(208.dp, 310.dp)
        } else {
            (preferredWidth / 1.7f).coerceIn(216.dp, 260.dp)
        }

        if (resolvedBlocks.size == 1) {
            val single = resolvedBlocks.first()
            LaunchedEffect(single.stableKey) {
                onSlideKeyChange?.invoke(single.stableKey)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPadding)
                    .height(cardHeight)
                    .clip(CarouselCardShape)
            ) {
                key(single.stableKey) {
                    ItemBlockCard(
                        block = single,
                        operations = effectiveOperations,
                        cardShape = CarouselCardShape,
                        processingMediaPaths = processingMediaPaths,
                        processingAudioIds = processingAudioIds,
                        readOnly = readOnly,
                        allowScrub = true,
                        onAudioClick = onAudioClick,
                        theme = theme
                    )
                }
            }
        } else {
            val scope = rememberCoroutineScope()
            val haptics = rememberJuneHaptics()
            var localSlideKey by rememberSaveable { mutableStateOf<String?>(null) }
            val desiredKey = selectedSlideKey ?: localSlideKey
            val carouselState = rememberCarouselState(
                initialItem = desiredKey
                    ?.let { key -> resolvedBlocks.indexOfFirst { it.stableKey == key }.takeIf { it >= 0 } }
                    ?: 0,
                itemCount = { resolvedBlocks.size }
            )
            var lastHapticItem by remember(carouselState) { mutableIntStateOf(carouselState.currentItem) }
            var programmaticScroll by remember(carouselState) { mutableStateOf(false) }

            LaunchedEffect(desiredKey, resolvedBlocks) {
                val targetIndex = desiredKey
                    ?.let { key -> resolvedBlocks.indexOfFirst { it.stableKey == key }.takeIf { it >= 0 } }
                    ?: carouselState.currentItem.coerceIn(0, resolvedBlocks.lastIndex)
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

            LaunchedEffect(carouselState.currentItem, resolvedBlocks) {
                val safeIndex = carouselState.currentItem.coerceIn(0, resolvedBlocks.lastIndex)
                val key = resolvedBlocks[safeIndex].stableKey
                if (localSlideKey != key) localSlideKey = key
                onSlideKeyChange?.invoke(key)
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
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
                    val block = resolvedBlocks.getOrNull(index) ?: return@HorizontalMultiBrowseCarousel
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
                                ItemBlockCard(
                                    block = block,
                                    operations = effectiveOperations,
                                    cardShape = CarouselCardShape,
                                    processingMediaPaths = processingMediaPaths,
                                    processingAudioIds = processingAudioIds,
                                    readOnly = readOnly,
                                    allowScrub = false,
                                    onAudioClick = onAudioClick,
                                    theme = theme
                                )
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

                CarouselDots(
                    currentIndex = carouselState.currentItem.coerceIn(0, resolvedBlocks.lastIndex),
                    totalCount = resolvedBlocks.size,
                    onClick = if (!readOnly) onShowAllClick else null,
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CarouselDots(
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
            .padding(start = horizontalPad, end = horizontalPad, top = 8.dp),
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

        if (totalCount <= 8) {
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
            Text(
                text = "${currentIndex + 1}/$totalCount",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = pillModifier
            )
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
