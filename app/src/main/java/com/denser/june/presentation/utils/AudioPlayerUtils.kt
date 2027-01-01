package com.denser.june.presentation.utils

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.denser.june.core.domain.model.JournalAudio
import com.denser.june.core.utils.toAudioTimestamp
import com.denser.june.playback.*
import kotlinx.coroutines.flow.*
import org.koin.compose.koinInject
import java.io.File

private data class TrackAudioSnapshot(
    val isActive: Boolean = false,
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val progress: Float = 0f,
    val currentPositionMs: Long = 0L,
    val totalDurationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f
)

data class AudioPlayerState(
    val isPlaying: Boolean,
    val isLoading: Boolean,
    val sliderValue: Float,
    val currentPositionMs: Long,
    val totalDurationMs: Long,
    val remainingMs: Long,
    val playbackSpeed: Float,
    val onPlayPause: () -> Unit,
    val onSeek: (Float) -> Unit,
    val onSeekFinished: () -> Unit,
    val onRewind5s: () -> Unit,
    val onForward10s: () -> Unit,
    val onToggleSpeed: () -> Unit
)

@Composable
fun rememberAudioPlayerState(
    audio: JournalAudio?,
    file: File?,
    initialDurationMs: Long = 0L,
    journalId: String? = null,
    isLocked: Boolean = false
): AudioPlayerState {
    val context = LocalContext.current
    val controller = koinInject<PlaybackController>()

    val track = remember(audio?.id, audio?.path, audio?.title, audio?.durationMs, file?.absolutePath, journalId, isLocked) {
        if (audio != null && file != null && file.exists() && file.length() > 0L) {
            audio.toPlaybackTrack(context, journalId = journalId, isLocked = isLocked)
        } else {
            null
        }
    }

    val trackId = track?.trackId
    val trackSnapshotFlow = remember(controller, trackId) {
        if (trackId == null) {
            flowOf(TrackAudioSnapshot())
        } else {
            controller.state
                .map { pb ->
                    if (pb.activeTrack?.trackId == trackId) {
                        TrackAudioSnapshot(
                            isActive = true,
                            isPlaying = pb.isPlaying,
                            isLoading = pb.isLoading,
                            progress = pb.progress,
                            currentPositionMs = pb.currentPositionMs,
                            totalDurationMs = pb.totalDurationMs,
                            playbackSpeed = pb.playbackSpeed
                        )
                    } else {
                        TrackAudioSnapshot()
                    }
                }
                .distinctUntilChanged()
        }
    }
    val snap by trackSnapshotFlow.collectAsStateWithLifecycle(initialValue = TrackAudioSnapshot())

    val isActive = snap.isActive
    var isSeeking by remember(trackId) { mutableStateOf(false) }
    var draftFraction by remember(trackId) { mutableFloatStateOf(0f) }

    val totalDurationMs = if (isActive && snap.totalDurationMs > 0L) {
        snap.totalDurationMs
    } else {
        initialDurationMs
    }
    val sliderValue = when {
        isSeeking -> draftFraction
        isActive -> snap.progress
        else -> 0f
    }
    val currentPositionMs = when {
        isSeeking -> (draftFraction * totalDurationMs).toLong()
        isActive -> snap.currentPositionMs
        else -> 0L
    }
    val remainingMs = (totalDurationMs - currentPositionMs).coerceAtLeast(0L)
    val playbackSpeed = if (isActive) snap.playbackSpeed else 1.0f

    return AudioPlayerState(
        isPlaying = isActive && snap.isPlaying,
        isLoading = isActive && snap.isLoading,
        sliderValue = sliderValue,
        currentPositionMs = currentPositionMs,
        totalDurationMs = totalDurationMs,
        remainingMs = remainingMs,
        playbackSpeed = playbackSpeed,
        onPlayPause = {
            if (track != null) controller.playOrToggle(track)
        },
        onSeek = { fraction ->
            isSeeking = true
            draftFraction = fraction.coerceIn(0f, 1f)
        },
        onSeekFinished = {
            if (isActive) {
                controller.seekToFraction(draftFraction)
            }
            isSeeking = false
        },
        onRewind5s = {
            if (isActive) controller.rewind5s()
        },
        onForward10s = {
            if (isActive) controller.forward10s()
        },
        onToggleSpeed = {
            if (isActive) controller.cycleSpeed()
        }
    )
}

fun formatRemainingTimestamp(ms: Long): String = "-${ms.toAudioTimestamp()}"
