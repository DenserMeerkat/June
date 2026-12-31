package com.denser.june.presentation.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.ImageLoader
import coil.decode.VideoFrameDecoder
import com.denser.june.core.domain.preferences.JournalPreferences
import com.denser.june.core.domain.preferences.SyncPreferences
import com.denser.june.core.domain.repository.JournalRepository
import com.denser.june.core.media.compress.CompressUtils
import com.denser.june.core.media.compress.model.CompressionPreset
import com.denser.june.core.media.exif.ExifUtils
import com.denser.june.core.media.exif.model.PhotoMetadata
import com.denser.june.core.media.exif.model.VideoMetadata
import com.denser.june.presentation.components.lightbox.*
import com.denser.june.presentation.navigation.AppNavigator
import com.denser.june.presentation.navigation.Route
import com.denser.june.presentation.utils.*
import kotlinx.coroutines.*
import org.koin.compose.koinInject
import java.io.File

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun JuneMediaLightbox(
    mediaPaths: List<String>,
    initialIndex: Int,
    dateTime: Long? = null,
    journalId: String? = null,
    allowCompression: Boolean = true,
    onDeleteMedia: ((String) -> Unit)? = null,
    onMediaCompressed: ((String) -> Unit)? = null
) {
    val navigator = koinInject<AppNavigator>()
    val context = LocalContext.current
    val journalRepo = koinInject<JournalRepository>()
    val syncPrefs = koinInject<SyncPreferences>()
    val journalPrefs = koinInject<JournalPreferences>()
    val photoQualityPref by journalPrefs.getPhotoCompressionQuality().collectAsStateWithLifecycle(initialValue = 80)
    val videoQualityPref by journalPrefs.getVideoCompressionQuality().collectAsStateWithLifecycle(initialValue = 1080)
    val scope = rememberCoroutineScope()

    val imageLoader = remember {
        ImageLoader.Builder(context)
            .components { add(VideoFrameDecoder.Factory()) }
            .build()
    }
    DisposableEffect(imageLoader) {
        onDispose {
            imageLoader.shutdown()
        }
    }

    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val scrimColor = if (isDarkTheme) Color.Black else Color.White

    LightboxSystemBarsEffect(context = context, isDarkTheme = isDarkTheme)

    val pagerState = rememberPagerState(initialPage = initialIndex) { mediaPaths.size }
    var showUI by remember { mutableStateOf(true) }
    var isInfoVisible by remember { mutableStateOf(false) }
    var isVideoZoomed by remember { mutableStateOf(false) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var newlyCompressedPaths by remember { mutableStateOf(setOf<String>()) }

    LaunchedEffect(pagerState.currentPage) {
        isVideoZoomed = false
    }

    LaunchedEffect(mediaPaths) {
        if (mediaPaths.isEmpty()) {
            navigator.navigateBack()
        }
    }

    val currentPath = mediaPaths.getOrNull(pagerState.currentPage)

    val metadataState = rememberLightboxMediaMetadataState(
        context = context,
        currentPath = currentPath,
        journalId = journalId,
        fallbackDateTime = dateTime,
        refreshTrigger = refreshTrigger,
        newlyCompressedPaths = newlyCompressedPaths,
        journalRepo = journalRepo,
        syncPrefs = syncPrefs
    )

    val compressionState = rememberLightboxCompressionState(
        currentPath = currentPath,
        context = context,
        refreshTrigger = refreshTrigger,
        photoQualityPref = photoQualityPref,
        videoQualityPref = videoQualityPref
    )

    BackHandler(enabled = compressionState.isCompressing || compressionState.isCompressMode || isInfoVisible) {
        when {
            compressionState.isCompressing -> Unit
            compressionState.isCompressMode -> compressionState.cancelCompression()
            isInfoVisible -> isInfoVisible = false
        }
    }

    val density = LocalDensity.current
    val windowInfo = LocalWindowInfo.current
    val screenHeight = with(density) { windowInfo.containerSize.height.toDp() }
    val screenWidth = with(density) { windowInfo.containerSize.width.toDp() }
    val minSheetHeight = screenHeight * 0.65f
    val sheetTop = screenHeight - minSheetHeight

    val mediaAspect = remember(metadataState.metadata) {
        val meta = metadataState.metadata
        val (w, h) = when (meta) {
            is PhotoMetadata -> Pair(meta.width, meta.height)
            is VideoMetadata -> Pair(meta.width, meta.height)
            else -> Pair(0, 0)
        }
        if (w > 0 && h > 0) w.toFloat() / h.toFloat() else null
    }

    val displayedMediaHeight = remember(mediaAspect, screenWidth) {
        if (mediaAspect != null && mediaAspect > 0f) {
            screenWidth / mediaAspect
        } else {
            screenWidth
        }
    }

    val defaultMediaCenterY = screenHeight / 2
    val mediaBottom = defaultMediaCenterY + (displayedMediaHeight / 2)
    val sheetOverlap = 24.dp
    val computedTranslationY = remember(displayedMediaHeight, mediaBottom, sheetTop) {
        val targetBottom = sheetTop + sheetOverlap
        if (mediaBottom <= targetBottom) {
            0.dp
        } else {
            targetBottom - mediaBottom
        }
    }

    val animatedTranslationY by animateDpAsState(
        targetValue = if (isInfoVisible) computedTranslationY else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "mediaTranslationY"
    )

    val uncompressedOrig = if (currentPath != null) CompressUtils.getUncompressedOriginalFile(context, currentPath) else null
    val canCompressFurther = compressionState.availablePresets.any { it != CompressionPreset.ORIGINAL } || uncompressedOrig != null
    val isWideLayout = shouldUseSideBySideOverlay(screenWidth, screenHeight)
    val isSideBySide = isWideLayout && isInfoVisible && !compressionState.isCompressMode

    val onSaveCompressionClick: () -> Unit = {
        if (currentPath != null) {
            scope.launch {
                compressionState.isCompressing = true
                val isVideo = ExifUtils.isVideoPath(currentPath)
                val preset = compressionState.selectedPreset ?: CompressionPreset.MEDIUM
                val success = withContext(Dispatchers.IO) {
                    if (isVideo) {
                        CompressUtils.compressVideo(context, currentPath, preset)
                    } else {
                        CompressUtils.compressPhoto(context, currentPath, preset)
                    }
                }
                if (success) {
                    newlyCompressedPaths = newlyCompressedPaths + currentPath
                    val fileName = File(currentPath).name
                    imageLoader.memoryCache?.keys?.filter { it.key.contains(fileName) }?.forEach { imageLoader.memoryCache?.remove(it) }
                    val globalCache = coil.Coil.imageLoader(context).memoryCache
                    globalCache?.keys?.filter { it.key.contains(fileName) }?.forEach { globalCache.remove(it) }
                    refreshTrigger++

                    if (onMediaCompressed != null) {
                        onMediaCompressed(currentPath)
                    } else {
                        val journalToUpdate = metadataState.parentJournal ?: withContext(Dispatchers.IO) {
                            journalRepo.getAllJournalsIncludeDeletedSync().firstOrNull { j ->
                                j.images.any { File(it).name == fileName }
                            }
                        }
                        journalToUpdate?.let { j ->
                            val updated = j.copy(
                                updatedAt = System.currentTimeMillis(),
                                syncedAt = null
                            )
                            withContext(Dispatchers.IO) {
                                journalRepo.updateJournal(updated)
                            }
                        }
                    }
                }
                compressionState.cleanup()
                compressionState.isCompressing = false
                compressionState.isCompressMode = false
            }
        }
    }

    val topBarContent: @Composable () -> Unit = {
        LightboxTopBar(
            isCompressMode = compressionState.isCompressMode,
            isInfoVisible = isInfoVisible,
            isDarkTheme = isDarkTheme,
            isGeneratingPreview = compressionState.isGeneratingPreview,
            isCompressing = compressionState.isCompressing,
            selectedPreset = compressionState.selectedPreset,
            appliedPreset = compressionState.appliedPreset,
            availablePresets = compressionState.availablePresets,
            currentPath = currentPath,
            metadata = metadataState.metadata,
            dateTime = dateTime,
            parentJournal = metadataState.parentJournal,
            currentPreview = compressionState.currentPreview,
            hasUncompressedOriginal = uncompressedOrig != null,
            uncompressedOriginalBytes = uncompressedOrig?.length(),
            allowCompression = allowCompression,
            isWideLayout = isWideLayout,
            onBackOrCancel = {
                if (compressionState.isCompressMode) {
                    compressionState.cancelCompression()
                } else if (isInfoVisible) {
                    isInfoVisible = false
                } else {
                    navigator.navigateBack()
                }
            },
            onSaveCompression = onSaveCompressionClick,
            onOpenInfo = {
                isInfoVisible = true
            },
            onToggleInfo = {
                isInfoVisible = !isInfoVisible
            },
            onStartCompression = {
                if (currentPath != null && !compressionState.isCompressing) {
                    isInfoVisible = false
                    compressionState.startCompression()
                }
            },
            onDeleteMedia = onDeleteMedia?.let { callback ->
                {
                    if (currentPath != null) {
                        callback(currentPath)
                    }
                }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(scrimColor)
    ) {
        if (isWideLayout) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .then(
                            if (isSideBySide) Modifier.consumePaneEdgeInsets(WindowInsetsSides.End)
                            else Modifier
                        )
                ) {
                    LightboxMediaPager(
                        pagerState = pagerState,
                        mediaPaths = mediaPaths,
                        context = context,
                        imageLoader = imageLoader,
                        compressionState = compressionState,
                        showUI = showUI,
                        isInfoVisible = isInfoVisible,
                        isSideBySide = isSideBySide,
                        isVideoZoomed = isVideoZoomed,
                        isDarkTheme = isDarkTheme,
                        refreshTrigger = refreshTrigger,
                        onToggleUI = { showUI = !showUI },
                        onSetUIVisibility = { showUI = it },
                        onShowInfo = { isInfoVisible = true },
                        onHideInfo = { isInfoVisible = false },
                        onVideoZoomChanged = { isVideoZoomed = it }
                    )

                    androidx.compose.animation.AnimatedVisibility(
                        visible = showUI || compressionState.isCompressMode,
                        enter = fadeIn() + slideInVertically(),
                        exit = fadeOut() + slideOutVertically(),
                        modifier = Modifier.align(Alignment.TopCenter)
                    ) {
                        topBarContent()
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = compressionState.isCompressMode && compressionState.selectedPreset != null,
                        enter = fadeIn() + slideInVertically(initialOffsetY = { it }),
                        exit = fadeOut() + slideOutVertically(targetOffsetY = { it }),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .safeHorizontalInsetsPadding()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 20.dp)
                    ) {
                        compressionState.selectedPreset?.let { currentPreset ->
                            LightboxCompressionSliderCard(
                                selectedPreset = currentPreset,
                                isDarkTheme = isDarkTheme,
                                onPresetChanged = { preset ->
                                    if (preset != compressionState.selectedPreset) {
                                        compressionState.selectedPreset = preset
                                    }
                                }
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = isSideBySide,
                    enter = expandHorizontally(expandFrom = Alignment.Start) + fadeIn(),
                    exit = shrinkHorizontally(shrinkTowards = Alignment.Start) + fadeOut(),
                    modifier = Modifier.consumePaneEdgeInsets(WindowInsetsSides.Start)
                ) {
                    LightboxInfoSidePanel(
                        onDismiss = { isInfoVisible = false },
                        metadata = metadataState.metadata,
                        dateTime = dateTime,
                        parentJournal = metadataState.parentJournal,
                        isJournalNavigationEnabled = journalId == null,
                        isMediaBackedUp = metadataState.isMediaBackedUp,
                        isPendingSync = metadataState.isPendingSync,
                        syncProvider = metadataState.syncProvider,
                        isCompressing = compressionState.isCompressing,
                        canCompressFurther = canCompressFurther,
                        allowCompression = allowCompression,
                        onJournalClick = {
                            metadataState.parentJournal?.let { navigator.navigateTo(Route.Editor(journalId = it.id)) }
                        },
                        onCompressClick = {
                            if (currentPath != null && !compressionState.isCompressing && allowCompression) {
                                isInfoVisible = false
                                compressionState.startCompression()
                            }
                        }
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationY = animatedTranslationY.toPx()
                    }
            ) {
                LightboxMediaPager(
                    pagerState = pagerState,
                    mediaPaths = mediaPaths,
                    context = context,
                    imageLoader = imageLoader,
                    compressionState = compressionState,
                    showUI = showUI,
                    isInfoVisible = isInfoVisible,
                    isSideBySide = false,
                    isVideoZoomed = isVideoZoomed,
                    isDarkTheme = isDarkTheme,
                    refreshTrigger = refreshTrigger,
                    onToggleUI = { showUI = !showUI },
                    onSetUIVisibility = { showUI = it },
                    onShowInfo = { isInfoVisible = true },
                    onHideInfo = { isInfoVisible = false },
                    onVideoZoomChanged = { isVideoZoomed = it }
                )
            }

            LightboxInfoBottomSheet(
                isInfoVisible = isInfoVisible,
                onDismiss = { isInfoVisible = false },
                metadata = metadataState.metadata,
                dateTime = dateTime,
                parentJournal = metadataState.parentJournal,
                isJournalNavigationEnabled = journalId == null,
                isMediaBackedUp = metadataState.isMediaBackedUp,
                isPendingSync = metadataState.isPendingSync,
                syncProvider = metadataState.syncProvider,
                isCompressing = compressionState.isCompressing,
                canCompressFurther = canCompressFurther,
                allowCompression = allowCompression,
                onJournalClick = {
                    metadataState.parentJournal?.let { navigator.navigateTo(Route.Editor(journalId = it.id)) }
                },
                onCompressClick = {
                    if (currentPath != null && !compressionState.isCompressing && allowCompression) {
                        isInfoVisible = false
                        compressionState.startCompression()
                    }
                },
                modifier = Modifier.align(Alignment.BottomCenter)
            )

            AnimatedVisibility(
                visible = showUI || compressionState.isCompressMode,
                enter = fadeIn() + slideInVertically(),
                exit = fadeOut() + slideOutVertically(),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                topBarContent()
            }

            AnimatedVisibility(
                visible = compressionState.isCompressMode && compressionState.selectedPreset != null,
                enter = fadeIn() + slideInVertically(initialOffsetY = { it }),
                exit = fadeOut() + slideOutVertically(targetOffsetY = { it }),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .safeHorizontalInsetsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 20.dp)
            ) {
                compressionState.selectedPreset?.let { currentPreset ->
                    LightboxCompressionSliderCard(
                        selectedPreset = currentPreset,
                        isDarkTheme = isDarkTheme,
                        onPresetChanged = { preset ->
                            if (preset != compressionState.selectedPreset) {
                                compressionState.selectedPreset = preset
                            }
                        }
                    )
                }
            }
        }

        if (compressionState.isCompressing) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.5f))
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                CircularWavyProgressIndicator(
                    modifier = Modifier.size(56.dp),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}