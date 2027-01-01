package com.denser.june.presentation.screens.editor.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.denser.june.core.R
import com.denser.june.core.domain.model.*
import com.denser.june.presentation.components.*
import com.denser.june.presentation.components.sheets.*
import com.denser.june.presentation.navigation.*
import com.denser.june.presentation.screens.editor.*
import com.denser.june.presentation.screens.editor.components.EditorUndoRedoBar
import com.denser.june.presentation.screens.editor.components.dialogs.AddLocationDialog
import com.denser.june.presentation.screens.editor.components.items.*
import com.denser.june.presentation.utils.rememberJuneHaptics
import kotlinx.coroutines.*
import org.koin.compose.koinInject

private val CardShape = RoundedCornerShape(32.dp)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ItemsScreen(
    viewModel: EditorVM
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val navigator = koinInject<AppNavigator>()
    val context = LocalContext.current
    val haptics = rememberJuneHaptics()
    val scope = rememberCoroutineScope()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    LaunchedEffect(Unit) {
        viewModel.uiEvent.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    var isArrangeMode by rememberSaveable { mutableStateOf(false) }
    var showLocationDialog by remember { mutableStateOf(false) }
    var infoSong by remember { mutableStateOf<SongDetails?>(null) }
    var infoAudio by remember { mutableStateOf<JournalAudio?>(null) }
    var infoMediaPath by remember { mutableStateOf<String?>(null) }

    val resolvedBlocks = remember(state.images, state.audios, state.songDetails, state.location, state.mediaLayout) {
        reconcileMediaLayout(
            images = state.images,
            audios = state.audios,
            songDetails = state.songDetails,
            location = state.location,
            savedLayout = state.mediaLayout
        )
    }
    val orderedMediaPaths = remember(resolvedBlocks) { flattenMediaPaths(resolvedBlocks) }
    val isReadMode = state.isReadMode
    val canRearrange = !isReadMode && (resolvedBlocks.size > 1 || resolvedBlocks.any { block ->
        block is ResolvedMediaBlock.MediaGroup && block.paths.size > 1
    })

    val currentBlocksState = rememberUpdatedState(resolvedBlocks)
    val currentProcessingMedia = rememberUpdatedState(state.processingMediaPaths)
    val currentProcessingAudio = rememberUpdatedState(state.processingAudioIds)
    val currentIsRtl = rememberUpdatedState(isRtl)

    val listState = rememberLazyListState()
    val dragState = remember(listState, scope) {
        ItemDragState(
            listState = listState,
            scope = scope,
            getBlocks = { currentBlocksState.value },
            isBlockProcessing = { it.hasProcessing(currentProcessingMedia.value, currentProcessingAudio.value) },
            isRtl = { currentIsRtl.value },
            onCommitLayout = { viewModel.onAction(EditorAction.UpdateMediaLayout(it)) },
            onStartHaptic = { haptics.longPress() },
            onZoneChangeHaptic = { haptics.throttledSegmentTick(40L) },
            onEnterStackHaptic = { haptics.gestureThreshold() },
            onCommitHaptic = { haptics.confirm() },
            onRejectHaptic = { haptics.reject() }
        )
    }

    DisposableEffect(dragState) {
        onDispose { dragState.cancel() }
    }

    LaunchedEffect(isArrangeMode) {
        if (!isArrangeMode) dragState.cancel()
    }

    LaunchedEffect(canRearrange, isReadMode) {
        if ((!canRearrange || isReadMode) && isArrangeMode) isArrangeMode = false
    }

    BackHandler(enabled = dragState.isDragging || isArrangeMode) {
        if (dragState.isDragging) {
            dragState.cancel()
        } else {
            haptics.toggle(false)
            isArrangeMode = false
        }
    }

    val enterArrange = {
        if (canRearrange) {
            haptics.toggle(true)
            isArrangeMode = true
        }
    }
    val exitArrange = {
        haptics.toggle(false)
        isArrangeMode = false
    }

    val mediaOperations = rememberEditorItemActions(
        state = state,
        orderedMediaPaths = orderedMediaPaths,
        navigator = navigator,
        onAction = viewModel::onAction,
        onOpenItems = if (!isReadMode && !isArrangeMode && canRearrange) enterArrange else null,
        onMediaInfo = { infoMediaPath = it },
        onLocationDialogOpen = { showLocationDialog = true },
        itemsLabelRes = R.string.rearrange,
        itemsIconRes = R.drawable.swap_vert_24px
    )
    val currentOperations = rememberUpdatedState(mediaOperations)

    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    val fastEffects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val fastSpatial = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val fastSpatialOffset = MaterialTheme.motionScheme.fastSpatialSpec<IntOffset>()

    JuneScaffold(
        modifier = Modifier
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && !isReadMode) {
                    val isMod = event.isCtrlPressed || event.isMetaPressed
                    when {
                        isMod && event.key == Key.Z && event.isShiftPressed && state.canRedoItems -> {
                            dragState.cancel()
                            viewModel.onAction(EditorAction.RedoItems)
                            true
                        }
                        isMod && event.key == Key.Z && state.canUndoItems -> {
                            dragState.cancel()
                            viewModel.onAction(EditorAction.UndoItems)
                            true
                        }
                        isMod && event.key == Key.Y && state.canRedoItems -> {
                            dragState.cancel()
                            viewModel.onAction(EditorAction.RedoItems)
                            true
                        }
                        else -> false
                    }
                } else false
            },
        topBar = {
            JuneTopAppBar(
                scrollBehavior = scrollBehavior,
                title = { Text(stringResource(R.string.items)) },
                navigationIcon = {
                    JuneBackButton(onClick = {
                        if (isArrangeMode) exitArrange() else navigator.navigateBack()
                    })
                },
                actions = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!isReadMode) {
                            AnimatedVisibility(
                                visible = state.canUndoItems || state.canRedoItems,
                                enter = fadeIn(fastEffects) +
                                    scaleIn(fastSpatial, initialScale = 0.85f, transformOrigin = TransformOrigin(1f, 0.5f)) +
                                    slideInHorizontally(fastSpatialOffset) { it / 3 },
                                exit = fadeOut(fastEffects) +
                                    scaleOut(fastSpatial, targetScale = 0.85f, transformOrigin = TransformOrigin(1f, 0.5f)) +
                                    slideOutHorizontally(fastSpatialOffset) { it / 3 }
                            ) {
                                EditorUndoRedoBar(
                                    canUndo = state.canUndoItems,
                                    canRedo = state.canRedoItems,
                                    onUndoClick = {
                                        dragState.cancel()
                                        viewModel.onAction(EditorAction.UndoItems)
                                    },
                                    onRedoClick = {
                                        dragState.cancel()
                                        viewModel.onAction(EditorAction.RedoItems)
                                    }
                                )
                            }
                        }
                        if (isArrangeMode && !isReadMode) {
                            val doneDesc = stringResource(R.string.action_done)
                            JuneTooltip(text = doneDesc) {
                                FilledIconButton(
                                    onClick = exitArrange,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.check_24px),
                                        contentDescription = doneDesc
                                    )
                                }
                            }
                        } else if (canRearrange) {
                            val rearrangeDesc = stringResource(R.string.rearrange)
                            JuneTooltip(text = rearrangeDesc) {
                                FilledIconButton(
                                    onClick = enterArrange,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.swap_vert_24px),
                                        contentDescription = rearrangeDesc
                                    )
                                }
                            }
                        }
                    }
                }
            )
        }
    ) { padding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { dragState.rootCoords = it }
        ) {
            val contentMaxWidth = maxWidth.coerceAtMost(600.dp)
            val cardHeight = ((contentMaxWidth - 32.dp) / 1.7f).coerceIn(208.dp, 310.dp)

            if (resolvedBlocks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.items),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val defaultSpatial = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
                val defaultSizeSpatial = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()

                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        top = 12.dp,
                        end = 16.dp,
                        bottom = 24.dp + padding.calculateBottomPadding()
                    ),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    itemsIndexed(
                        items = resolvedBlocks,
                        key = { _, block -> block.stableKey }
                    ) { index, block ->
                        DisposableEffect(block.stableKey) {
                            onDispose { dragState.unregisterCardCoords(block.stableKey) }
                        }

                        val isSourceWholeCard = dragState.dragSource is MediaDragSource.WholeCard &&
                            dragState.draggedBlock?.stableKey == block.stableKey
                        val hasProcessing = block.hasProcessing(state.processingMediaPaths, state.processingAudioIds)

                        val sourceAlpha by animateFloatAsState(
                            targetValue = if (isSourceWholeCard) 0.38f else 1f,
                            animationSpec = fastEffects,
                            label = "cardAlpha"
                        )
                        val sourceScale by animateFloatAsState(
                            targetValue = if (isSourceWholeCard) 0.97f else 1f,
                            animationSpec = fastSpatial,
                            label = "cardScale"
                        )

                        Column(
                            modifier = Modifier
                                .widthIn(max = 600.dp)
                                .fillMaxWidth()
                                .animateItem(
                                    fadeInSpec = fastEffects,
                                    placementSpec = defaultSpatial,
                                    fadeOutSpec = fastEffects
                                )
                                .onGloballyPositioned { dragState.registerSlotCoords(block.stableKey, it) }
                                .graphicsLayer {
                                    alpha = sourceAlpha
                                    scaleX = sourceScale
                                    scaleY = sourceScale
                                },
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(cardHeight)
                                    .onGloballyPositioned { dragState.registerCardCoords(block.stableKey, it) }
                            ) {
                                ItemBlockCard(
                                    block = block,
                                    operations = mediaOperations,
                                    cardShape = CardShape,
                                    processingMediaPaths = state.processingMediaPaths,
                                    processingAudioIds = state.processingAudioIds,
                                    isReadMode = isReadMode,
                                    journalId = state.journalId,
                                    isLocked = state.isLocked,
                                    allowScrub = true,
                                    enableContextMenu = !isArrangeMode,
                                    captureTileTouch = !(isArrangeMode && !hasProcessing),
                                    tileOverlay = if (isArrangeMode && !hasProcessing && block is ResolvedMediaBlock.MediaGroup) {
                                        { tileIdx, tilePath ->
                                            PhotoTileDragOverlay(
                                                block = block,
                                                tileIdx = tileIdx,
                                                tilePath = tilePath,
                                                dragState = dragState,
                                                onTap = { currentOperations.value.onMediaClick?.invoke(it) }
                                            )
                                        }
                                    } else null,
                                    onAudioInfo = { infoAudio = it },
                                    onSongInfo = { infoSong = it },
                                    librarySongs = state.librarySongs,
                                    isFetchingSong = state.isFetchingSong,
                                    onAddSongToLibrary = if (!isReadMode) { { viewModel.onAction(EditorAction.AddSongToLibrary(it)) } } else null,
                                    theme = state.theme
                                )

                                androidx.compose.animation.AnimatedVisibility(
                                    visible = isArrangeMode && resolvedBlocks.size > 1,
                                    enter = fadeIn(fastEffects) + scaleIn(initialScale = 0.85f, animationSpec = fastSpatial),
                                    exit = fadeOut(fastEffects) + scaleOut(targetScale = 0.85f, animationSpec = fastSpatial),
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = 8.dp)
                                ) {
                                    DragHandlePill(
                                        blockKey = block.stableKey,
                                        enabled = !hasProcessing,
                                        dragState = dragState
                                    )
                                }
                            }

                            AnimatedVisibility(
                                visible = isArrangeMode && block is ResolvedMediaBlock.MediaGroup && block.paths.size > 1,
                                enter = expandVertically(defaultSizeSpatial) + fadeIn(fastEffects),
                                exit = shrinkVertically(defaultSizeSpatial) + fadeOut(fastEffects)
                            ) {
                                if (block is ResolvedMediaBlock.MediaGroup && block.paths.size > 1) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        LayoutChips(
                                            itemCount = block.paths.size,
                                            selectedLayout = block.layout,
                                            enabled = !hasProcessing,
                                            onSelectLayout = { newLayout ->
                                                haptics.segmentTick()
                                                viewModel.onAction(
                                                    EditorAction.UpdateMediaLayout(
                                                        setGroupLayout(resolvedBlocks.toLayoutBlocks(), index, newLayout)
                                                    )
                                                )
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (!hasProcessing) {
                                            SplitPill(
                                                onClick = {
                                                    haptics.tick()
                                                    viewModel.onAction(
                                                        EditorAction.UpdateMediaLayout(
                                                            splitBlock(resolvedBlocks.toLayoutBlocks(), index)
                                                        )
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            SnapOverlay(
                dragState = dragState,
                isRtl = isRtl,
                modifier = Modifier.matchParentSize()
            )
        }
    }

    ItemsModals(
        state = state,
        showLocationDialog = showLocationDialog,
        infoSong = infoSong,
        infoAudio = infoAudio,
        infoMediaPath = infoMediaPath,
        onDismissLocation = { showLocationDialog = false },
        onDismissSong = { infoSong = null },
        onDismissAudio = { infoAudio = null },
        onDismissMedia = { infoMediaPath = null },
        onAction = viewModel::onAction
    )
}

@Composable
private fun ItemsModals(
    state: EditorState,
    showLocationDialog: Boolean,
    infoSong: SongDetails?,
    infoAudio: JournalAudio?,
    infoMediaPath: String?,
    onDismissLocation: () -> Unit,
    onDismissSong: () -> Unit,
    onDismissAudio: () -> Unit,
    onDismissMedia: () -> Unit,
    onAction: (EditorAction) -> Unit,
) {
    if (showLocationDialog) {
        AddLocationDialog(
            existingLocation = state.location,
            journalTheme = state.theme,
            readOnly = state.isReadMode,
            onLocationSelected = { onAction(EditorAction.SetLocation(it)) },
            onRemoveLocation = { onAction(EditorAction.RemoveLocation) },
            onDismiss = onDismissLocation
        )
    }

    infoSong?.let { song ->
        val journalSnapshot = remember(state) { state.toJournal() }
        SongInfoSheet(
            song = song,
            journal = journalSnapshot,
            showParentJournal = false,
            onDismiss = onDismissSong
        )
    }

    infoAudio?.let { audio ->
        val journalSnapshot = remember(state) { state.toJournal() }
        AudioInfoSheet(
            audio = audio,
            journal = journalSnapshot,
            showParentJournal = false,
            onDismiss = onDismissAudio
        )
    }

    infoMediaPath?.let { path ->
        EditorMediaInfoSheet(
            path = path,
            dateTime = state.dateTime,
            title = state.title,
            onDismiss = onDismissMedia
        )
    }
}
