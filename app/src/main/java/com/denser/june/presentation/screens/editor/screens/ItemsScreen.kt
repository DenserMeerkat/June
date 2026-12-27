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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.denser.june.core.R
import com.denser.june.core.domain.model.*
import com.denser.june.core.media.exif.MediaMetadataReader
import com.denser.june.core.media.exif.model.MediaMetadata
import com.denser.june.presentation.components.*
import com.denser.june.presentation.components.journal.ItemActions
import com.denser.june.presentation.components.sheets.*
import com.denser.june.presentation.navigation.*
import com.denser.june.presentation.screens.editor.*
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
    val canRearrange = resolvedBlocks.size > 1 || resolvedBlocks.any { block ->
        block is ResolvedMediaBlock.MediaGroup && block.paths.size > 1
    }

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

    LaunchedEffect(canRearrange) {
        if (!canRearrange && isArrangeMode) isArrangeMode = false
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

    val mediaOperations = remember(orderedMediaPaths, state.songDetails, state.audios, state.journalId, state.dateTime, isArrangeMode, canRearrange) {
        ItemActions(
            onRemoveMedia = { viewModel.onAction(EditorAction.RemoveImage(it)) },
            onOpenItems = if (!isArrangeMode && canRearrange) enterArrange else null,
            itemsLabelRes = R.string.rearrange,
            itemsIconRes = R.drawable.swap_vert_24px,
            onMediaClick = { path ->
                val idx = orderedMediaPaths.indexOf(path).coerceAtLeast(0)
                navigator.navigateTo(
                    Route.JournalMediaDetail(
                        journalId = state.journalId ?: "",
                        initialIndex = idx,
                        dateTime = state.dateTime
                    ),
                    isSingleTop = true,
                )
            },
            onMediaInfo = { infoMediaPath = it },
            onRemoveSong = { viewModel.onAction(EditorAction.RemoveSong) },
            onSongSheetToggle = { navigator.navigateTo(Route.AddSong, isSingleTop = true) },
            onTrimSong = {
                val song = state.songDetails ?: return@ItemActions
                viewModel.onAction(EditorAction.OpenClipTrimmer(song))
                navigator.navigateTo(Route.AddSong, isSingleTop = true)
            },
            onEditJournalSong = {
                viewModel.onAction(EditorAction.OpenJournalSongEdit)
                navigator.navigateTo(Route.AddSong, isSingleTop = true)
            },
            onRemoveLocation = { viewModel.onAction(EditorAction.RemoveLocation) },
            onLocationDialogToggle = { showLocationDialog = true },
            onAudioClick = { initialAudioId ->
                navigator.navigateTo(Route.RecordAudio(initialAudioId), isSingleTop = true)
            },
            onRemoveAudio = { viewModel.onAction(EditorAction.RemoveAudio(it)) }
        )
    }
    val currentOperations = rememberUpdatedState(mediaOperations)

    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    JuneScaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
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
                    if (isArrangeMode) {
                        if (state.mediaLayout != null) {
                            IconButton(onClick = {
                                haptics.tick()
                                viewModel.onAction(EditorAction.UpdateMediaLayout(null))
                            }) {
                                Icon(
                                    painter = painterResource(R.drawable.replay_24px),
                                    contentDescription = stringResource(R.string.action_reset)
                                )
                            }
                        }
                        FilledIconButton(
                            onClick = exitArrange,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.check_24px),
                                contentDescription = stringResource(R.string.action_done)
                            )
                        }
                    } else if (canRearrange) {
                        IconButton(onClick = enterArrange) {
                            Icon(
                                painter = painterResource(R.drawable.swap_vert_24px),
                                contentDescription = stringResource(R.string.rearrange)
                            )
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
                val fastEffects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
                val fastSpatial = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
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
                                    onAddSongToLibrary = { viewModel.onAction(EditorAction.AddSongToLibrary(it)) },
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
    val context = LocalContext.current

    if (showLocationDialog) {
        AddLocationDialog(
            existingLocation = state.location,
            journalTheme = state.theme,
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
        val metadata by produceState<MediaMetadata?>(initialValue = null, key1 = path, key2 = state.dateTime, key3 = state.title) {
            value = withContext(Dispatchers.IO) {
                MediaMetadataReader.readMediaMetadata(
                    context = context,
                    path = path,
                    fallbackDateTime = state.dateTime.takeIf { it > 946684800000L } ?: System.currentTimeMillis(),
                    journalTitle = state.title
                )
            }
        }
        metadata?.let { meta ->
            MediaInfoSheet(
                metadata = meta,
                dateTime = state.dateTime,
                isJournalNavigationEnabled = false,
                onDismiss = onDismissMedia
            )
        }
    }
}
