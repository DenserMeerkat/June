package com.denser.june.presentation.utils

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.denser.june.core.domain.model.SongDetails
import com.denser.june.core.utils.toAudioTimestamp
import com.denser.june.playback.*
import com.denser.june.presentation.theme.LocalInternetAllowed
import kotlinx.coroutines.flow.*
import org.koin.compose.koinInject

private data class TrackSongSnapshot(
    val isActive: Boolean = false,
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val progress: Float = 0f,
    val isRepeatEnabled: Boolean = false,
    val totalDurationMs: Long = 0L
)

data class SongPlayerState(
    val isPlaying: Boolean,
    val isLoading: Boolean,
    val sliderValue: Float,
    val isSeeking: Boolean,
    val isRepeatEnabled: Boolean,
    val totalDurationMs: Long,
    val onPlayPause: () -> Unit,
    val onSeek: (Float) -> Unit,
    val onSeekFinished: () -> Unit,
    val onSeekToMs: (Long) -> Unit,
    val onPause: () -> Unit,
    val onToggleRepeat: () -> Unit
)

@Composable
fun rememberSongPlayerState(
    song: SongDetails?,
    clipStartMs: Long? = null,
    clipEndMs: Long? = null,
    autoRepeat: Boolean = false,
    journalId: String? = null,
    isLocked: Boolean = false,
    isLibrary: Boolean = false
): SongPlayerState {
    val context = LocalContext.current
    val isInternetAllowed = LocalInternetAllowed.current
    val controller = koinInject<PlaybackController>()

    val effectiveStartMs = (clipStartMs ?: song?.clipStartMs ?: 0L).coerceAtLeast(0L)
    val effectiveEndMs = clipEndMs ?: song?.clipEndMs

    val track = remember(
        song?.localPreviewPath,
        song?.previewUrl,
        song?.title,
        song?.artistName,
        song?.albumName,
        song?.localThumbnailPath,
        song?.thumbnailUrl,
        effectiveStartMs,
        effectiveEndMs,
        isInternetAllowed,
        journalId,
        isLocked,
        isLibrary
    ) {
        song?.toPlaybackTrack(
            context = context,
            isInternetAllowed = isInternetAllowed,
            journalId = journalId,
            isLocked = isLocked,
            overrideClipStartMs = effectiveStartMs,
            overrideClipEndMs = effectiveEndMs,
            isLibrary = isLibrary
        )
    }

    val trackId = track?.trackId
    val trackSnapshotFlow = remember(controller, trackId) {
        if (trackId == null) {
            flowOf(TrackSongSnapshot())
        } else {
            controller.state
                .map { pb ->
                    if (pb.activeTrack?.trackId == trackId) {
                        TrackSongSnapshot(
                            isActive = true,
                            isPlaying = pb.isPlaying,
                            isLoading = pb.isLoading,
                            progress = pb.progress,
                            isRepeatEnabled = pb.isRepeatEnabled,
                            totalDurationMs = pb.totalDurationMs
                        )
                    } else {
                        TrackSongSnapshot()
                    }
                }
                .distinctUntilChanged()
        }
    }
    val snap by trackSnapshotFlow.collectAsStateWithLifecycle(initialValue = TrackSongSnapshot())

    val isActive = snap.isActive
    var isSeeking by remember(trackId) { mutableStateOf(false) }
    var draftFraction by remember(trackId) { mutableFloatStateOf(0f) }
    var localRepeat by remember(trackId, autoRepeat) { mutableStateOf(autoRepeat) }

    LaunchedEffect(isActive, trackId, effectiveStartMs, effectiveEndMs) {
        if (isActive && trackId != null) {
            controller.updateActiveSongClip(trackId, effectiveStartMs, effectiveEndMs)
        }
    }

    val sliderValue = when {
        isSeeking -> draftFraction
        isActive -> snap.progress
        else -> 0f
    }

    return SongPlayerState(
        isPlaying = isActive && snap.isPlaying,
        isLoading = isActive && snap.isLoading,
        sliderValue = sliderValue,
        isSeeking = isSeeking,
        isRepeatEnabled = if (isActive) snap.isRepeatEnabled else localRepeat,
        totalDurationMs = if (isActive) snap.totalDurationMs else 0L,
        onPlayPause = {
            if (track != null) {
                controller.playOrToggle(track, autoRepeat = if (isActive) null else localRepeat)
            }
        },
        onSeek = { newVal ->
            isSeeking = true
            draftFraction = newVal.coerceIn(0f, 1f)
        },
        onSeekFinished = {
            if (isActive) {
                controller.seekToFraction(draftFraction)
            }
            isSeeking = false
        },
        onSeekToMs = { targetMs ->
            if (isActive) {
                controller.seekToMs(targetMs)
            }
        },
        onPause = {
            if (isActive) {
                controller.pause()
            }
        },
        onToggleRepeat = {
            if (isActive) {
                localRepeat = !snap.isRepeatEnabled
                controller.toggleRepeat()
            } else {
                localRepeat = !localRepeat
            }
        }
    )
}

fun formatAudioTimestamp(ms: Long): String = ms.toAudioTimestamp()
