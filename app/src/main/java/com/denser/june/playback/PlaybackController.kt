package com.denser.june.playback

import android.content.Context
import androidx.media3.common.*
import androidx.media3.exoplayer.*
import com.denser.june.presentation.screens.settings.screens.lock.LockSessionVM
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class PlaybackController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val lockSessionVM: LockSessionVM
) {
    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private var player: ExoPlayer? = null
    private var pollJob: Job? = null
    private var wasAppUnlocked = false
    private var wasVaultUnlocked = false

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) {
                startPolling()
            } else {
                stopPolling()
                syncSnapshot()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _state.update { it.copy(isLoading = playbackState == Player.STATE_BUFFERING) }
            when (playbackState) {
                Player.STATE_READY -> syncSnapshot()
                Player.STATE_ENDED -> handleTrackEnded()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            stopPolling()
            _state.update { it.copy(isPlaying = false, isLoading = false) }
        }
    }

    init {
        scope.launch {
            lockSessionVM.isAppUnlocked.collect { unlocked ->
                if (wasAppUnlocked && !unlocked) stop()
                wasAppUnlocked = unlocked
            }
        }
        scope.launch {
            lockSessionVM.isVaultUnlocked.collect { unlocked ->
                if (wasVaultUnlocked && !unlocked && _state.value.activeTrack?.isLocked == true) stop()
                wasVaultUnlocked = unlocked
            }
        }
    }

    fun playOrToggle(track: PlaybackTrack, autoRepeat: Boolean? = null) {
        onMain {
            val current = _state.value
            val isSameTrack = current.activeTrack?.trackId == track.trackId && current.activeTrack.uri == track.uri
            val exo = ensurePlayer()
            if (isSameTrack) {
                if (autoRepeat != null && autoRepeat != current.isRepeatEnabled) {
                    _state.update { it.copy(isRepeatEnabled = autoRepeat) }
                    applyRepeatMode(exo, current.activeTrack, autoRepeat)
                }
                if (exo.isPlaying) {
                    exo.pause()
                } else {
                    resumeCurrent(exo, current.activeTrack)
                }
                return@onMain
            }
            loadAndPlay(exo, track, autoRepeat ?: false)
        }
    }

    fun pause() {
        onMain {
            player?.pause()
        }
    }

    fun stop() {
        onMain {
            stopPolling()
            player?.let {
                it.stop()
                it.clearMediaItems()
            }
            _state.value = PlaybackState()
        }
    }

    fun stopIfPlaying(trackIds: Set<String>) {
        if (trackIds.isEmpty()) return
        val activeId = _state.value.activeTrack?.trackId ?: return
        if (activeId in trackIds) stop()
    }

    fun stopIfPlayingJournalSong(journalId: String?) {
        val active = _state.value.activeTrack as? PlaybackTrack.Song ?: return
        if (active.trackId.startsWith("song:lib:")) return
        if (journalId != null) {
            if (active.journalId == journalId) stop()
        } else if (active.trackId.startsWith("song:draft:")) {
            stop()
        }
    }

    fun seekToFraction(fraction: Float) {
        onMain {
            val clamped = fraction.coerceIn(0f, 1f)
            val exo = player ?: return@onMain
            val track = _state.value.activeTrack ?: return@onMain
            when (track) {
                is PlaybackTrack.Song -> {
                    val total = exo.duration.takeIf { it > 0L } ?: _state.value.totalDurationMs.coerceAtLeast(1L)
                    val startMs = track.clipStartMs.coerceAtLeast(0L)
                    val endMs = track.clipEndMs?.coerceAtMost(total)?.takeIf { it > startMs } ?: total
                    val span = (endMs - startMs).coerceAtLeast(1L)
                    val targetMs = startMs + (clamped * span).toLong()
                    exo.seekTo(targetMs)
                    _state.update { it.copy(currentPositionMs = targetMs, totalDurationMs = total, progress = clamped) }
                }
                is PlaybackTrack.Audio -> {
                    val total = exo.duration.takeIf { it > 0L } ?: track.durationMs.coerceAtLeast(1L)
                    val targetMs = (clamped * total).toLong()
                    exo.seekTo(targetMs)
                    _state.update { it.copy(currentPositionMs = targetMs, totalDurationMs = total, progress = clamped) }
                }
            }
        }
    }

    fun seekToMs(positionMs: Long) {
        onMain {
            seekToMsInternal(positionMs)
        }
    }

    fun rewind5s() {
        onMain {
            val exo = player ?: return@onMain
            seekToMsInternal((exo.currentPosition - 5_000L).coerceAtLeast(0L))
        }
    }

    fun forward10s() {
        onMain {
            val exo = player ?: return@onMain
            val total = exo.duration.takeIf { it > 0L } ?: _state.value.totalDurationMs
            val target = (exo.currentPosition + 10_000L).let { if (total > 0L) it.coerceAtMost(total) else it }
            seekToMsInternal(target)
        }
    }

    fun cycleSpeed() {
        onMain {
            val current = _state.value
            if (current.activeTrack !is PlaybackTrack.Audio) return@onMain
            val nextSpeed = when (current.playbackSpeed) {
                1.0f -> 1.5f
                1.5f -> 2.0f
                else -> 1.0f
            }
            player?.playbackParameters = PlaybackParameters(nextSpeed)
            _state.update { it.copy(playbackSpeed = nextSpeed) }
        }
    }

    fun toggleRepeat() {
        onMain {
            val nextRepeat = !_state.value.isRepeatEnabled
            _state.update { it.copy(isRepeatEnabled = nextRepeat) }
            player?.let { applyRepeatMode(it, _state.value.activeTrack, nextRepeat) }
        }
    }

    fun updateActiveSongClip(trackId: String, clipStartMs: Long, clipEndMs: Long?) {
        onMain {
            val active = _state.value.activeTrack as? PlaybackTrack.Song ?: return@onMain
            if (active.trackId != trackId) return@onMain
            val updated = active.copy(clipStartMs = clipStartMs.coerceAtLeast(0L), clipEndMs = clipEndMs)
            _state.update { it.copy(activeTrack = updated) }
            player?.let { applyRepeatMode(it, updated, _state.value.isRepeatEnabled) }
        }
    }

    private fun onMain(block: () -> Unit) {
        scope.launch(Dispatchers.Main.immediate) { block() }
    }

    private fun seekToMsInternal(positionMs: Long) {
        val exo = player ?: return
        val total = exo.duration.takeIf { it > 0L } ?: _state.value.totalDurationMs
        val target = if (total > 0L) positionMs.coerceIn(0L, total) else positionMs.coerceAtLeast(0L)
        exo.seekTo(target)
        syncSnapshot(overridePosMs = target)
    }

    private fun applyRepeatMode(exo: ExoPlayer, track: PlaybackTrack?, repeatEnabled: Boolean) {
        exo.repeatMode = if (
            track is PlaybackTrack.Song &&
            track.clipStartMs == 0L &&
            track.clipEndMs == null &&
            repeatEnabled
        ) {
            Player.REPEAT_MODE_ONE
        } else {
            Player.REPEAT_MODE_OFF
        }
    }

    private fun ensurePlayer(): ExoPlayer {
        player?.let { return it }
        val renderersFactory = DefaultRenderersFactory(context)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
            .setEnableDecoderFallback(true)
        val attrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        return ExoPlayer.Builder(context, renderersFactory)
            .setAudioAttributes(attrs, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .also {
                it.addListener(playerListener)
                player = it
            }
    }

    private fun loadAndPlay(exo: ExoPlayer, track: PlaybackTrack, autoRepeat: Boolean) {
        val speed = if (track is PlaybackTrack.Audio) _state.value.playbackSpeed else 1.0f
        val initialDuration = if (track is PlaybackTrack.Audio) track.durationMs else 0L
        _state.value = PlaybackState(
            activeTrack = track,
            isPlaying = false,
            isLoading = true,
            currentPositionMs = if (track is PlaybackTrack.Song) track.clipStartMs else 0L,
            totalDurationMs = initialDuration,
            progress = 0f,
            playbackSpeed = speed,
            isRepeatEnabled = autoRepeat
        )
        exo.stop()
        exo.clearMediaItems()
        exo.playbackParameters = PlaybackParameters(speed)
        applyRepeatMode(exo, track, autoRepeat)
        exo.setMediaItem(MediaItem.fromUri(track.uri))
        exo.prepare()
        if (track is PlaybackTrack.Song && track.clipStartMs > 0L) {
            exo.seekTo(track.clipStartMs)
        }
        exo.play()
    }

    private fun resumeCurrent(exo: ExoPlayer, track: PlaybackTrack?) {
        if (exo.playerError != null || exo.playbackState == Player.STATE_IDLE) {
            exo.prepare()
        }
        when (track) {
            is PlaybackTrack.Song -> {
                val startMs = track.clipStartMs.coerceAtLeast(0L)
                val total = exo.duration.takeIf { it > 0L } ?: _state.value.totalDurationMs
                val endMs = track.clipEndMs?.let { if (total > 0L) it.coerceAtMost(total) else it }?.takeIf { it > startMs }
                val pos = exo.currentPosition
                if (pos < startMs || (endMs != null && pos >= endMs) || exo.playbackState == Player.STATE_ENDED) {
                    exo.seekTo(startMs)
                }
            }
            is PlaybackTrack.Audio -> {
                val total = exo.duration.takeIf { it > 0L } ?: track.durationMs
                if (exo.playbackState == Player.STATE_ENDED || (total > 0L && exo.currentPosition >= total)) {
                    exo.seekTo(0L)
                }
            }
            null -> Unit
        }
        exo.play()
    }

    private fun handleTrackEnded() {
        val current = _state.value
        val track = current.activeTrack
        val exo = player ?: return
        if (track is PlaybackTrack.Song && current.isRepeatEnabled) {
            exo.seekTo(track.clipStartMs.coerceAtLeast(0L))
            exo.play()
        } else {
            val resetPos = if (track is PlaybackTrack.Song) track.clipStartMs.coerceAtLeast(0L) else 0L
            exo.seekTo(resetPos)
            exo.pause()
            stopPolling()
            _state.update { it.copy(isPlaying = false, isLoading = false, currentPositionMs = resetPos, progress = 0f) }
        }
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (isActive) {
                syncSnapshot(enforceClipEnd = true)
                delay(40L)
            }
        }
    }

    private fun stopPolling() {
        pollJob?.cancel()
        pollJob = null
    }

    private fun syncSnapshot(overridePosMs: Long? = null, enforceClipEnd: Boolean = false) {
        val exo = player ?: return
        val current = _state.value
        val track = current.activeTrack ?: return
        val rawDur = exo.duration.takeIf { it > 0L } ?: when (track) {
            is PlaybackTrack.Audio -> track.durationMs
            is PlaybackTrack.Song -> current.totalDurationMs
        }
        val pos = (overridePosMs ?: exo.currentPosition).coerceAtLeast(0L)

        when (track) {
            is PlaybackTrack.Song -> {
                val startMs = track.clipStartMs.coerceAtLeast(0L)
                val endMs = if (rawDur > 0L) {
                    track.clipEndMs?.coerceAtMost(rawDur)?.takeIf { it > startMs } ?: rawDur
                } else {
                    track.clipEndMs
                }
                if (enforceClipEnd && endMs != null && track.clipEndMs != null && pos >= endMs) {
                    if (current.isRepeatEnabled) {
                        exo.seekTo(startMs)
                        _state.update { it.copy(currentPositionMs = startMs, totalDurationMs = rawDur, progress = 0f) }
                    } else {
                        exo.seekTo(startMs)
                        exo.pause()
                        stopPolling()
                        _state.update {
                            it.copy(isPlaying = false, currentPositionMs = startMs, totalDurationMs = rawDur, progress = 0f)
                        }
                    }
                    return
                }
                val span = if (endMs != null) (endMs - startMs).coerceAtLeast(1L) else 1L
                val progress = if (endMs != null) ((pos - startMs).coerceIn(0L, span).toFloat() / span.toFloat()) else 0f
                _state.update { it.copy(currentPositionMs = pos, totalDurationMs = rawDur, progress = progress) }
            }
            is PlaybackTrack.Audio -> {
                val safeDur = rawDur.coerceAtLeast(1L)
                val progress = if (rawDur > 0L) (pos.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f) else 0f
                _state.update { it.copy(currentPositionMs = pos, totalDurationMs = rawDur, progress = progress) }
            }
        }
    }
}
