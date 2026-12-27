package com.denser.june.presentation.screens.editor.components.items

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import com.denser.june.core.R
import com.denser.june.core.domain.model.*
import com.denser.june.presentation.components.drag.*
import com.denser.june.presentation.components.journal.rememberMediaModel
import kotlinx.coroutines.*
import kotlin.math.roundToInt

sealed interface DropTarget {
    data class Gap(val gapIndex: Int, val lineWindowY: Float) : DropTarget
    data class MediaSnap(
        val targetBlockIndex: Int,
        val zone: MediaSnapZone,
        val targetWindowRect: Rect,
        val sourceCount: Int,
        val targetCount: Int,
    ) : DropTarget
    data class MediaSwap(
        val targetBlockIndex: Int,
        val sourceItemIndex: Int,
        val targetItemIndex: Int,
        val targetTileRect: Rect,
        val targetCardRect: Rect,
    ) : DropTarget
    data class MediaFull(val targetBlockIndex: Int, val targetWindowRect: Rect) : DropTarget

    fun sameKind(other: DropTarget?): Boolean = when {
        this is Gap && other is Gap -> gapIndex == other.gapIndex
        this is MediaSnap && other is MediaSnap -> targetBlockIndex == other.targetBlockIndex && zone == other.zone
        this is MediaSwap && other is MediaSwap -> targetBlockIndex == other.targetBlockIndex && targetItemIndex == other.targetItemIndex
        this is MediaFull && other is MediaFull -> targetBlockIndex == other.targetBlockIndex
        else -> false
    }
}

@Stable
class ItemDragState(
    val listState: LazyListState,
    private val scope: CoroutineScope,
    private val getBlocks: () -> List<ResolvedMediaBlock>,
    private val isBlockProcessing: (ResolvedMediaBlock) -> Boolean,
    private val isRtl: () -> Boolean,
    private val onCommitLayout: (List<MediaLayoutBlock>) -> Unit,
    private val onStartHaptic: () -> Unit,
    private val onZoneChangeHaptic: () -> Unit,
    private val onEnterStackHaptic: () -> Unit = {},
    private val onCommitHaptic: () -> Unit = {},
    private val onRejectHaptic: () -> Unit,
) {
    var dragSource by mutableStateOf<MediaDragSource?>(null)
        private set
    var draggedBlock by mutableStateOf<ResolvedMediaBlock?>(null)
        private set
    var draggedTilePath by mutableStateOf<String?>(null)
        private set
    var pointerWindow by mutableStateOf(Offset.Zero)
        private set
    var hoveredTarget by mutableStateOf<DropTarget?>(null)
        private set

    var rootCoords: LayoutCoordinates? = null
    private val cardCoords = mutableMapOf<String, LayoutCoordinates>()
    private val slotCoords = mutableMapOf<String, LayoutCoordinates>()
    private val tileCoords = mutableMapOf<String, LayoutCoordinates>()
    private val autoScroller = ListAutoScroller(listState, scope)

    val isDragging: Boolean get() = dragSource != null

    fun registerCardCoords(stableKey: String, coords: LayoutCoordinates) {
        if (coords.isAttached) cardCoords[stableKey] = coords
    }

    fun registerSlotCoords(stableKey: String, coords: LayoutCoordinates) {
        if (coords.isAttached) slotCoords[stableKey] = coords
    }

    fun registerTileCoords(stableKey: String, tileIndex: Int, coords: LayoutCoordinates) {
        if (coords.isAttached) tileCoords["$stableKey#$tileIndex"] = coords
    }

    fun unregisterCardCoords(stableKey: String) {
        cardCoords.remove(stableKey)
        slotCoords.remove(stableKey)
        tileCoords.keys.removeAll { it.startsWith("$stableKey#") }
    }

    fun startWholeCardDrag(blockKey: String, startWindow: Offset) {
        val blocks = getBlocks()
        val blockIndex = blocks.indexOfFirst { it.stableKey == blockKey }
        val block = blocks.getOrNull(blockIndex) ?: return
        if (isBlockProcessing(block)) return
        clearJobs()
        dragSource = MediaDragSource.WholeCard(blockIndex)
        draggedBlock = block
        draggedTilePath = (block as? ResolvedMediaBlock.MediaGroup)?.paths?.firstOrNull()
        pointerWindow = startWindow
        hoveredTarget = null
        onStartHaptic()
        evaluateDropTarget()
    }

    fun startTileDrag(blockKey: String, tileKey: String, fallbackItemIndex: Int, path: String, startWindow: Offset) {
        val blocks = getBlocks()
        val blockIndex = blocks.indexOfFirst { it.stableKey == blockKey }
        val block = blocks.getOrNull(blockIndex) as? ResolvedMediaBlock.MediaGroup ?: return
        if (isBlockProcessing(block)) return
        if (block.paths.size <= 1) {
            startWholeCardDrag(blockKey, startWindow)
            return
        }
        val itemIndex = if (block.keys.getOrNull(fallbackItemIndex) == tileKey) {
            fallbackItemIndex
        } else {
            block.keys.indexOf(tileKey).takeIf { it >= 0 } ?: return
        }
        clearJobs()
        dragSource = MediaDragSource.PhotoTile(blockIndex, itemIndex, tileKey)
        draggedBlock = block
        draggedTilePath = path
        pointerWindow = startWindow
        hoveredTarget = null
        onStartHaptic()
        evaluateDropTarget()
    }

    fun dragTo(currentWindow: Offset) {
        if (!isDragging) return
        pointerWindow = currentWindow
        evaluateDropTarget()
        val root = rootCoords?.takeIf { it.isAttached } ?: return
        val topWindow = root.positionInWindow().y
        autoScroller.update(
            pointerWindowY = currentWindow.y,
            viewportTopWindowY = topWindow,
            viewportBottomWindowY = topWindow + root.size.height,
            thresholdPx = 220f,
            maxSpeedPx = 28f,
            onScrolled = ::evaluateDropTarget
        )
    }

    fun endDrag() {
        val source = dragSource ?: return
        val target = hoveredTarget
        val blocks = getBlocks()
        clearJobs()
        dragSource = null
        draggedBlock = null
        draggedTilePath = null
        hoveredTarget = null

        if (target == null || blocks.isEmpty()) return
        val originalLayout = blocks.toLayoutBlocks()
        val updatedLayout = when (target) {
            is DropTarget.Gap -> when (source) {
                is MediaDragSource.WholeCard -> moveBlock(originalLayout, source.blockIndex, target.gapIndex)
                is MediaDragSource.PhotoTile -> extractMediaItem(originalLayout, source.blockIndex, source.itemIndex, target.gapIndex)
            }
            is DropTarget.MediaSnap -> snapMergeMedia(originalLayout, source, target.targetBlockIndex, target.zone)
            is DropTarget.MediaSwap -> swapMediaItems(originalLayout, target.targetBlockIndex, target.sourceItemIndex, target.targetItemIndex)
            is DropTarget.MediaFull -> originalLayout
        }
        if (updatedLayout !== originalLayout && updatedLayout != originalLayout) {
            onCommitHaptic()
            onCommitLayout(updatedLayout)
        }
    }

    fun cancel() {
        clearJobs()
        dragSource = null
        draggedBlock = null
        draggedTilePath = null
        hoveredTarget = null
    }

    private fun clearJobs() {
        autoScroller.stop()
    }

    private fun evaluateDropTarget() {
        val source = dragSource ?: return
        val blocks = getBlocks()
        if (blocks.isEmpty()) {
            setHovered(null)
            return
        }

        val entries = listState.layoutInfo.visibleItemsInfo.mapNotNull { info ->
            val key = info.key as? String ?: return@mapNotNull null
            val cardRect = cardCoords[key]?.takeIf { it.isAttached }?.boundsInWindow() ?: return@mapNotNull null
            val slotRect = slotCoords[key]?.takeIf { it.isAttached }?.boundsInWindow() ?: cardRect
            val blockIndex = blocks.indexOfFirst { it.stableKey == key }
            if (blockIndex == -1) return@mapNotNull null
            ItemBounds(blockIndex, blocks[blockIndex], cardRect, slotRect)
        }.sortedBy { it.slotRect.top }

        if (entries.isEmpty()) return

        fun gapTarget(gapIndex: Int): DropTarget.Gap {
            val prev = entries.firstOrNull { it.index == gapIndex - 1 }?.slotRect
            val next = entries.firstOrNull { it.index == gapIndex }?.slotRect
            val lineY = when {
                prev != null && next != null -> (prev.bottom + next.top) / 2f
                prev != null -> prev.bottom + 14f
                next != null -> next.top - 14f
                else -> pointerWindow.y
            }
            return DropTarget.Gap(gapIndex, lineY)
        }

        val hit = entries.firstOrNull { pointerWindow.y in it.slotRect.top..it.slotRect.bottom }
        val candidate: DropTarget? = if (hit != null) {
            val targetIndex = hit.index
            val targetBlock = hit.block
            val cardRect = hit.cardRect
            val insideCard = pointerWindow.y in cardRect.top..cardRect.bottom
            val xFrac = ((pointerWindow.x - cardRect.left) / cardRect.width.coerceAtLeast(1f)).coerceIn(0f, 1f)
            val yFrac = ((pointerWindow.y - cardRect.top) / cardRect.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
            val cardAspect = (cardRect.width / cardRect.height.coerceAtLeast(1f)).coerceAtLeast(0.5f)
            val inMiddleBand = yFrac in 0.16f..0.84f
            val targetProcessing = isBlockProcessing(targetBlock)
            val gapForY = gapTarget(if (insideCard && yFrac < 0.5f) targetIndex else targetIndex + 1)

            val sourcePhotoCount = when (source) {
                is MediaDragSource.WholeCard -> (blocks.getOrNull(source.blockIndex) as? ResolvedMediaBlock.MediaGroup)?.paths?.size ?: 0
                is MediaDragSource.PhotoTile -> 1
            }
            val isSelfPhotoCard = when (source) {
                is MediaDragSource.WholeCard -> source.blockIndex == targetIndex
                is MediaDragSource.PhotoTile -> source.blockIndex == targetIndex
            }
            val isSelfTile = source is MediaDragSource.PhotoTile && source.blockIndex == targetIndex

            when {
                isSelfTile && insideCard && targetBlock is ResolvedMediaBlock.MediaGroup -> {
                    var swapTarget: DropTarget.MediaSwap? = null
                    for (tileIdx in targetBlock.paths.indices) {
                        val rect = tileCoords["${targetBlock.stableKey}#$tileIdx"]?.takeIf { it.isAttached }?.boundsInWindow()
                            ?: continue
                        if (rect.contains(pointerWindow)) {
                            if (tileIdx != source.itemIndex) {
                                swapTarget = DropTarget.MediaSwap(targetIndex, source.itemIndex, tileIdx, rect, cardRect)
                            }
                            break
                        }
                    }
                    swapTarget
                }
                !insideCard -> gapTarget(targetIndex + 1)
                !targetProcessing && targetBlock is ResolvedMediaBlock.MediaGroup && !isSelfPhotoCard && isPhotoCompatible(source, blocks, targetBlock) -> {
                    val zone = computeSnapZone(
                        xFraction = xFrac,
                        yFraction = yFrac,
                        sourceCount = sourcePhotoCount,
                        targetCount = targetBlock.paths.size,
                        isRtl = isRtl(),
                        cardAspect = cardAspect
                    )
                    if (zone != null) DropTarget.MediaSnap(targetIndex, zone, cardRect, sourcePhotoCount, targetBlock.paths.size) else gapForY
                }
                !targetProcessing &&
                    targetBlock is ResolvedMediaBlock.MediaGroup &&
                    sourcePhotoCount > 0 &&
                    !isSelfPhotoCard &&
                    sourcePhotoCount + targetBlock.paths.size > MAX_MEDIA_GROUP_SIZE -> {
                    if (inMiddleBand) DropTarget.MediaFull(targetIndex, cardRect) else gapForY
                }
                else -> gapForY
            }
        } else {
            val firstBelow = entries.firstOrNull { it.slotRect.center.y > pointerWindow.y }
            if (firstBelow != null) gapTarget(firstBelow.index)
            else gapTarget(entries.last().index + 1)
        }

        setHovered(candidate)
    }

    private fun isPhotoCompatible(
        source: MediaDragSource,
        blocks: List<ResolvedMediaBlock>,
        target: ResolvedMediaBlock.MediaGroup
    ): Boolean = when (source) {
        is MediaDragSource.WholeCard -> {
            val srcBlock = blocks.getOrNull(source.blockIndex) as? ResolvedMediaBlock.MediaGroup ?: return false
            srcBlock.paths.size + target.paths.size <= MAX_MEDIA_GROUP_SIZE
        }
        is MediaDragSource.PhotoTile -> target.paths.size + 1 <= MAX_MEDIA_GROUP_SIZE
    }

    private fun setHovered(next: DropTarget?) {
        val prev = hoveredTarget
        val changed = when {
            prev == null && next == null -> false
            prev == null || next == null -> true
            else -> !prev.sameKind(next)
        }
        val enteredDock = (prev == null || prev is DropTarget.Gap) && next is DropTarget.MediaSnap
        hoveredTarget = next
        if (changed && next != null) {
            when {
                next is DropTarget.MediaFull -> onRejectHaptic()
                enteredDock -> onEnterStackHaptic()
                else -> onZoneChangeHaptic()
            }
        }
    }

    private data class ItemBounds(
        val index: Int,
        val block: ResolvedMediaBlock,
        val cardRect: Rect,
        val slotRect: Rect,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SnapOverlay(
    dragState: ItemDragState,
    isRtl: Boolean,
    modifier: Modifier = Modifier
) {
    if (!dragState.isDragging) return
    val root = dragState.rootCoords?.takeIf { it.isAttached } ?: return
    val rootOrigin = root.positionInWindow()
    val density = LocalDensity.current
    val fastSpatial = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val fastDpSpatial = MaterialTheme.motionScheme.fastSpatialSpec<Dp>()
    val fastColorEffects = MaterialTheme.motionScheme.fastEffectsSpec<Color>()
    val ghostScale = remember { Animatable(0.92f) }
    LaunchedEffect(Unit) { ghostScale.animateTo(1.03f, fastSpatial) }

    Box(modifier = modifier.fillMaxSize()) {
        when (val target = dragState.hoveredTarget) {
            is DropTarget.Gap -> {
                val yPx = (target.lineWindowY - rootOrigin.y).roundToInt()
                Box(
                    modifier = Modifier
                        .offset { IntOffset(0, yPx - with(density) { 3.5.dp.roundToPx() }) }
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier
                            .widthIn(max = 632.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape)
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(1.5.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.90f))
                        )
                    }
                }
            }
            is DropTarget.MediaSnap -> {
                val rect = target.targetWindowRect
                val localLeft = rect.left - rootOrigin.x
                val localTop = rect.top - rootOrigin.y
                val resultCount = target.sourceCount + target.targetCount
                val slotPreviews = remember(target.sourceCount, target.targetCount) {
                    snapDockSlots(resultCount).mapNotNull { slot ->
                        previewSnapMerge(target.sourceCount, target.targetCount, slot.zone)?.let { slot to it }
                    }
                }
                val activePreview = remember(slotPreviews, target.zone) {
                    slotPreviews.firstOrNull { it.first.zone == target.zone }?.second
                }
                val scrimColor = MaterialTheme.colorScheme.scrim
                val dockEnter = remember(target.targetBlockIndex, resultCount) { Animatable(0f) }
                LaunchedEffect(target.targetBlockIndex, resultCount) {
                    dockEnter.animateTo(1f, fastSpatial)
                }

                Box(
                    modifier = Modifier
                        .offset { IntOffset(localLeft.roundToInt(), localTop.roundToInt()) }
                        .size(with(density) { rect.width.toDp() }, with(density) { rect.height.toDp() })
                        .clip(RoundedCornerShape(32.dp))
                        .drawBehind {
                            drawRect(scrimColor.copy(alpha = 0.16f * dockEnter.value.coerceIn(0f, 1f)))
                        }
                ) {
                    if (activePreview != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = dockEnter.value.coerceIn(0f, 1f) }
                        ) {
                            LayoutWireframe(
                                layout = activePreview.layout,
                                itemCount = resultCount,
                                heroColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                secondaryColor = Color.Transparent,
                                primaryIndices = activePreview.sourceSlotIndices,
                                gap = 4.dp,
                                cornerRadius = 4.dp,
                            )
                        }
                    }

                    slotPreviews.forEach { (slot, preview) ->
                        key(slot.zone) {
                            val isActive = slot.zone == target.zone
                            val pillLeft = if (isRtl) (1f - slot.right) * rect.width else slot.left * rect.width
                            val pillTop = slot.top * rect.height
                            val pillWidth = (slot.right - slot.left) * rect.width
                            val pillHeight = (slot.bottom - slot.top) * rect.height
                            val pillScale by animateFloatAsState(
                                targetValue = if (isActive) 1.07f else 1f,
                                animationSpec = fastSpatial,
                                label = "pillScale"
                            )
                            val pillCorner by animateDpAsState(
                                targetValue = if (isActive) 18.dp else 12.dp,
                                animationSpec = fastDpSpatial,
                                label = "pillCorner"
                            )
                            val bg by animateColorAsState(
                                targetValue = if (isActive) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.96f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.78f)
                                },
                                animationSpec = fastColorEffects,
                                label = "pillBg"
                            )
                            val borderColor by animateColorAsState(
                                targetValue = if (isActive) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.70f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                                },
                                animationSpec = fastColorEffects,
                                label = "pillBorder"
                            )
                            val heroColor by animateColorAsState(
                                targetValue = if (isActive) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                                },
                                animationSpec = fastColorEffects,
                                label = "pillHero"
                            )
                            val secondaryColor by animateColorAsState(
                                targetValue = if (isActive) {
                                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.45f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                                },
                                animationSpec = fastColorEffects,
                                label = "pillSecondary"
                            )

                            Surface(
                                modifier = Modifier
                                    .offset { IntOffset(pillLeft.roundToInt(), pillTop.roundToInt()) }
                                    .size(with(density) { pillWidth.toDp() }, with(density) { pillHeight.toDp() })
                                    .graphicsLayer {
                                        val s = pillScale * (0.90f + 0.10f * dockEnter.value)
                                        scaleX = s
                                        scaleY = s
                                        alpha = dockEnter.value.coerceIn(0f, 1f)
                                    },
                                shape = RoundedCornerShape(pillCorner),
                                color = bg,
                                border = BorderStroke(if (isActive) 1.5.dp else 0.75.dp, borderColor),
                                shadowElevation = if (isActive) 2.dp else 0.dp
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(Modifier.size(width = 36.dp, height = 22.dp)) {
                                        LayoutWireframe(
                                            layout = preview.layout,
                                            itemCount = resultCount,
                                            heroColor = heroColor,
                                            secondaryColor = secondaryColor,
                                            primaryIndices = preview.sourceSlotIndices
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            is DropTarget.MediaSwap -> {
                val rect = target.targetTileRect
                val shape = tileCornerShape(target.targetCardRect, rect)
                val swapScale = remember(target.targetBlockIndex, target.targetItemIndex) { Animatable(0.96f) }
                LaunchedEffect(target.targetBlockIndex, target.targetItemIndex) {
                    swapScale.animateTo(1f, fastSpatial)
                }
                Box(
                    modifier = Modifier
                        .offset { IntOffset((rect.left - rootOrigin.x).roundToInt(), (rect.top - rootOrigin.y).roundToInt()) }
                        .size(with(density) { rect.width.toDp() }, with(density) { rect.height.toDp() })
                        .graphicsLayer {
                            scaleX = swapScale.value
                            scaleY = swapScale.value
                        }
                        .clip(shape)
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.26f))
                        .border(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.80f), shape)
                )
            }
            is DropTarget.MediaFull -> {
                val rect = target.targetWindowRect
                val nudge = remember(target.targetBlockIndex) { Animatable(0f) }
                LaunchedEffect(target.targetBlockIndex) {
                    nudge.snapTo(1f)
                    nudge.animateTo(0f, spring(dampingRatio = 0.35f, stiffness = 700f))
                }
                Box(
                    modifier = Modifier
                        .offset { IntOffset((rect.left - rootOrigin.x).roundToInt(), (rect.top - rootOrigin.y).roundToInt()) }
                        .size(with(density) { rect.width.toDp() }, with(density) { rect.height.toDp() })
                        .clip(RoundedCornerShape(32.dp))
                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.42f))
                        .border(1.5.dp, MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.55f), RoundedCornerShape(32.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier
                            .offset { IntOffset((nudge.value * 7.dp.toPx()).roundToInt(), 0) }
                            .size(52.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.inverseSurface,
                        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                        shadowElevation = 4.dp
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(R.drawable.lock_24px),
                                contentDescription = null,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }
            null -> Unit
        }

        val ghostHalfW = with(density) { 56.dp.roundToPx() }
        val ghostHalfH = with(density) { 42.dp.roundToPx() }
        Surface(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (dragState.pointerWindow.x - rootOrigin.x).roundToInt() - ghostHalfW,
                        (dragState.pointerWindow.y - rootOrigin.y).roundToInt() - ghostHalfH
                    )
                }
                .size(width = 112.dp, height = 84.dp)
                .graphicsLayer {
                    alpha = 0.90f
                    scaleX = ghostScale.value
                    scaleY = ghostScale.value
                },
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            shadowElevation = 8.dp
        ) {
            val tilePath = dragState.draggedTilePath
            val block = dragState.draggedBlock
            if (tilePath != null && block is ResolvedMediaBlock.MediaGroup) {
                Box(Modifier.fillMaxSize()) {
                    AsyncImage(
                        model = rememberMediaModel(tilePath),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (dragState.dragSource is MediaDragSource.WholeCard && block.paths.size > 1) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Black.copy(alpha = 0.6f),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(6.dp)
                        ) {
                            Text(
                                text = "${block.paths.size}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            } else {
                val iconRes = when (block) {
                    is ResolvedMediaBlock.Audio -> R.drawable.mic_24px_fill
                    is ResolvedMediaBlock.Song -> R.drawable.music_video_24px_fill
                    is ResolvedMediaBlock.Map -> R.drawable.location_on_24px_fill
                    else -> R.drawable.art_track_24px_fill
                }
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
        }
    }
}

private fun tileCornerShape(
    cardRect: Rect,
    tileRect: Rect,
    outer: Dp = 32.dp,
    inner: Dp = 4.dp,
    tolerancePx: Float = 6f,
): AbsoluteRoundedCornerShape {
    val atLeft = kotlin.math.abs(tileRect.left - cardRect.left) <= tolerancePx
    val atTop = kotlin.math.abs(tileRect.top - cardRect.top) <= tolerancePx
    val atRight = kotlin.math.abs(tileRect.right - cardRect.right) <= tolerancePx
    val atBottom = kotlin.math.abs(tileRect.bottom - cardRect.bottom) <= tolerancePx
    return AbsoluteRoundedCornerShape(
        topLeft = if (atLeft && atTop) outer else inner,
        topRight = if (atRight && atTop) outer else inner,
        bottomRight = if (atRight && atBottom) outer else inner,
        bottomLeft = if (atLeft && atBottom) outer else inner,
    )
}

internal fun ResolvedMediaBlock.hasProcessing(
    mediaPaths: Set<String>,
    audioIds: Set<String>,
): Boolean = when (this) {
    is ResolvedMediaBlock.MediaGroup -> paths.any { it in mediaPaths }
    is ResolvedMediaBlock.Audio -> audios.any { it.id in audioIds }
    is ResolvedMediaBlock.Song, is ResolvedMediaBlock.Map -> false
}

@Composable
internal fun PhotoTileDragOverlay(
    block: ResolvedMediaBlock.MediaGroup,
    tileIdx: Int,
    tilePath: String,
    dragState: ItemDragState,
    onTap: (String) -> Unit,
) {
    val tileKey = block.keys.getOrNull(tileIdx) ?: tilePath
    val isSinglePhoto = block.paths.size == 1
    val isDraggedTile = !isSinglePhoto &&
        (dragState.dragSource as? MediaDragSource.PhotoTile)
            ?.let { dragState.draggedBlock?.stableKey == block.stableKey && it.itemIndex == tileIdx } == true
    var tileCoords by remember(block.stableKey, tileKey, tileIdx) { mutableStateOf<LayoutCoordinates?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (isDraggedTile) Modifier.background(MaterialTheme.colorScheme.surface.copy(alpha = 0.42f))
                else Modifier
            )
            .dragTarget(
                key = Triple(block.stableKey, tileIdx, tileKey),
                longPress = true,
                coords = { tileCoords },
                onCoords = { coords ->
                    tileCoords = coords
                    if (!isSinglePhoto) {
                        dragState.registerTileCoords(block.stableKey, tileIdx, coords)
                    }
                },
                onTap = { onTap(tilePath) },
                onStart = { startWin ->
                    if (isSinglePhoto) {
                        dragState.startWholeCardDrag(block.stableKey, startWin)
                    } else {
                        dragState.startTileDrag(block.stableKey, tileKey, tileIdx, tilePath, startWin)
                    }
                },
                onDrag = { dragState.dragTo(it) },
                onEnd = { dragState.endDrag() },
                onCancel = { dragState.cancel() }
            )
    )
}

@Composable
internal fun DragHandlePill(
    blockKey: String,
    enabled: Boolean,
    dragState: ItemDragState,
    modifier: Modifier = Modifier
) {
    var handleCoords by remember(blockKey) { mutableStateOf<LayoutCoordinates?>(null) }

    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f),
        shadowElevation = 3.dp
    ) {
        Box(
            modifier = Modifier
                .size(width = 48.dp, height = 26.dp)
                .dragTarget(
                    key = blockKey,
                    enabled = enabled,
                    longPress = false,
                    coords = { handleCoords },
                    onCoords = { handleCoords = it },
                    onStart = { dragState.startWholeCardDrag(blockKey, it) },
                    onDrag = { dragState.dragTo(it) },
                    onEnd = { dragState.endDrag() },
                    onCancel = { dragState.cancel() }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.drag_indicator_24px),
                contentDescription = stringResource(R.string.rearrange),
                tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                modifier = Modifier
                    .size(18.dp)
                    .graphicsLayer { rotationZ = 90f }
            )
        }
    }
}

@Composable
internal fun SplitPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FilledIconButton(
        onClick = onClick,
        modifier = modifier.size(34.dp),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.primary
        )
    ) {
        Icon(
            painter = painterResource(R.drawable.call_split_24px),
            contentDescription = stringResource(R.string.split),
            modifier = Modifier.size(18.dp)
        )
    }
}
