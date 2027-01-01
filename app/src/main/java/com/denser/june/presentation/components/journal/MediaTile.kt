package com.denser.june.presentation.components.journal

import android.net.Uri
import android.util.LruCache
import android.view.LayoutInflater
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.denser.june.core.R
import com.denser.june.core.media.exif.ExifUtils
import com.denser.june.core.media.storage.MediaStorageManager
import com.denser.june.core.utils.toHoursMinutesSeconds
import com.denser.june.presentation.components.*
import com.denser.june.presentation.utils.rememberManagedExoPlayer
import kotlinx.coroutines.*
import java.io.File

private data class ResolvedMediaEntry(
    val file: File,
    val lastModified: Long,
    val length: Long
)

private val resolvedMediaCache = LruCache<String, ResolvedMediaEntry>(256)

@Composable
fun rememberMediaModel(path: String, crossfade: Boolean = false): Any? {
    val context = LocalContext.current
    val isUriPath = remember(path) { path.startsWith("content://") || path.startsWith("file://") }
    val resolvedEntry by produceState<ResolvedMediaEntry?>(
        initialValue = if (isUriPath) null else resolvedMediaCache.get(path),
        key1 = path
    ) {
        if (!isUriPath) {
            val fresh = withContext(Dispatchers.IO) {
                val file = MediaStorageManager.resolveMediaFile(context, path)
                ResolvedMediaEntry(file, file.lastModified(), file.length())
            }
            resolvedMediaCache.put(path, fresh)
            if (value != fresh) value = fresh
        }
    }

    return remember(path, resolvedEntry, crossfade, isUriPath) {
        if (isUriPath) {
            Uri.parse(path)
        } else {
            resolvedEntry?.let { entry ->
                val cacheKey = "${entry.file.absolutePath}_${entry.lastModified}_${entry.length}"
                ImageRequest.Builder(context)
                    .data(entry.file)
                    .memoryCacheKey(cacheKey)
                    .diskCacheKey(cacheKey)
                    .crossfade(crossfade)
                    .build()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MediaTile(
    path: String,
    modifier: Modifier,
    operations: ItemActions,
    isLargeItem: Boolean,
    enablePlayback: Boolean = true,
    enableContextMenu: Boolean = true,
    showRemove: Boolean = true,
    captureTouch: Boolean = true,
    isProcessing: Boolean = false,
) {
    val context = LocalContext.current
    val isVideo = remember(path) {
        if (path.startsWith("content://")) {
            context.contentResolver.getType(Uri.parse(path))?.startsWith("video") == true
        } else {
            ExifUtils.isVideoPath(path)
        }
    }
    var isPlaying by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(true) }
    var currentTimestamp by remember { mutableLongStateOf(0L) }

    val showVideoPlayer = isVideo && enablePlayback && !isProcessing
    val shouldCaptureTouch = captureTouch && !isProcessing && (enablePlayback || operations.onMediaClick != null || operations.onMediaLongClick != null)
    val imageModel = rememberMediaModel(path = path, crossfade = enablePlayback)

    val hasMenuItems = showRemove || operations.onMediaInfo != null || operations.onOpenItems != null
    ContextMenuBox(
        modifier = modifier.clip(RoundedCornerShape(4.dp)),
        captureTouch = shouldCaptureTouch,
        onTap = operations.onMediaClick?.let { callback -> { callback(path) } },
        menuEnabled = enableContextMenu && hasMenuItems,
        onLongPressFallback = operations.onMediaLongClick?.let { callback -> { callback(path) } },
        menuContent = { dismiss ->
            if (operations.onMediaInfo != null) {
                JuneDropdownMenuItem(
                    text = { Text(stringResource(R.string.info)) },
                    onClick = {
                        dismiss()
                        operations.onMediaInfo.invoke(path)
                    },
                    leadingIcon = { Icon(painterResource(R.drawable.info_24px), null) }
                )
            }
            if (operations.onOpenItems != null) {
                JuneDropdownMenuItem(
                    text = { Text(stringResource(operations.itemsLabelRes)) },
                    onClick = {
                        dismiss()
                        operations.onOpenItems.invoke()
                    },
                    leadingIcon = { Icon(painterResource(operations.itemsIconRes), null) }
                )
            }
            if (showRemove) {
                JuneDropdownMenuItem(
                    text = { Text(stringResource(R.string.action_remove)) },
                    onClick = {
                        dismiss()
                        isPlaying = false
                        operations.onRemoveMedia(path)
                    },
                    leadingIcon = {
                        Icon(
                            painterResource(R.drawable.delete_24px),
                            null,
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                )
            }
        }
    ) {
        if (showVideoPlayer) {
            val videoUri = remember(path, context) {
                if (path.startsWith("content://") || path.startsWith("file://")) {
                    Uri.parse(path)
                } else {
                    Uri.fromFile(MediaStorageManager.resolveMediaFile(context, path))
                }
            }
            VideoPlayer(
                uri = videoUri,
                isMuted = isMuted,
                isPlaying = isPlaying,
                onPlayingChanged = { isPlaying = it },
                onTimestampChanged = { currentTimestamp = it },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            AsyncImage(
                model = imageModel,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentScale = ContentScale.Crop
            )

            if (isVideo && !isProcessing) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.play_arrow_24px),
                        contentDescription = "Video",
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier
                            .size(32.dp)
                            .background(Color.Black.copy(alpha = 0.3f), CircleShape)
                            .padding(4.dp)
                    )
                }
            }
        }

        if (isProcessing) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center
            ) {
                ContainedLoadingIndicator(
                    modifier = Modifier.size(if (isLargeItem) 56.dp else 44.dp)
                )
            }
        }

        if (showVideoPlayer) {
            PlayPauseOverlay(
                isPlaying = isPlaying,
                onClick = { isPlaying = !isPlaying }
            )
        }

        if (showVideoPlayer && isLargeItem) {
            MuteTimeChip(
                isMuted = isMuted,
                timestamp = currentTimestamp.toHoursMinutesSeconds(),
                onToggleMute = { isMuted = !isMuted },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(horizontal = 8.dp)
            )
        }
    }
}

@Composable
private fun PlayPauseOverlay(isPlaying: Boolean, onClick: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(48.dp)
                .background(Color.Black.copy(0.4f), CircleShape)
        ) {
            Icon(
                painter = painterResource(if (isPlaying) R.drawable.pause_24px else R.drawable.play_arrow_24px),
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = Color.White
            )
        }
    }
}

@Composable
private fun MuteTimeChip(
    isMuted: Boolean,
    timestamp: String,
    onToggleMute: () -> Unit,
    modifier: Modifier
) {
    Surface(
        onClick = onToggleMute,
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        shape = CircleShape
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                painter = painterResource(if (isMuted) R.drawable.volume_off_24px else R.drawable.volume_up_24px),
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Text(
                timestamp,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayer(
    uri: Uri,
    isMuted: Boolean,
    isPlaying: Boolean,
    onPlayingChanged: (Boolean) -> Unit,
    onTimestampChanged: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val exoPlayer = rememberManagedExoPlayer(
        uri = uri,
        onIsPlayingChanged = onPlayingChanged
    )

    LaunchedEffect(exoPlayer, isPlaying) { if (isPlaying) exoPlayer.play() else exoPlayer.pause() }
    LaunchedEffect(exoPlayer, isMuted) { exoPlayer.volume = if (isMuted) 0f else 1f }
    LaunchedEffect(exoPlayer) {
        while (true) {
            if (exoPlayer.isPlaying) onTimestampChanged(exoPlayer.currentPosition)
            delay(500)
        }
    }

    AndroidView(
        factory = { ctx ->
            val playerView = LayoutInflater.from(ctx)
                .inflate(R.layout.custom_player_view, null, false) as PlayerView
            playerView.player = exoPlayer
            playerView
        },
        modifier = modifier
    )
}
