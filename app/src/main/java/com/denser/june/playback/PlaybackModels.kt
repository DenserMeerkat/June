package com.denser.june.playback

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import com.denser.june.core.R
import com.denser.june.core.domain.model.*
import com.denser.june.core.media.storage.*

sealed interface PlaybackTrack {
    val trackId: String
    val uri: Uri
    val title: String
    val subtitle: String?
    val localArtPath: String?
    val remoteArtUrl: String?
    val journalId: String?
    val isLocked: Boolean

    data class Song(
        override val trackId: String,
        override val uri: Uri,
        override val title: String,
        override val subtitle: String?,
        val album: String? = null,
        override val localArtPath: String? = null,
        override val remoteArtUrl: String? = null,
        val clipStartMs: Long = 0L,
        val clipEndMs: Long? = null,
        override val journalId: String? = null,
        override val isLocked: Boolean = false
    ) : PlaybackTrack

    data class Audio(
        override val trackId: String,
        val audioId: String,
        override val uri: Uri,
        override val title: String,
        override val subtitle: String? = null,
        val durationMs: Long = 0L,
        override val localArtPath: String? = null,
        override val remoteArtUrl: String? = null,
        override val journalId: String? = null,
        override val isLocked: Boolean = false
    ) : PlaybackTrack
}

data class PlaybackState(
    val activeTrack: PlaybackTrack? = null,
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val currentPositionMs: Long = 0L,
    val totalDurationMs: Long = 0L,
    val progress: Float = 0f,
    val playbackSpeed: Float = 1.0f,
    val isRepeatEnabled: Boolean = false
)

object PlaybackIds {
    fun songId(
        localPreviewPath: String?,
        previewUrl: String?,
        journalId: String? = null,
        isLibrary: Boolean = false
    ): String {
        val scope = when {
            isLibrary -> "lib"
            journalId.isNullOrBlank() -> "draft"
            else -> journalId
        }
        return "song:$scope:${localPreviewPath ?: previewUrl.orEmpty()}"
    }

    fun audioId(audioId: String, path: String): String =
        "audio:$audioId:$path"
}

fun SongDetails.toPlaybackTrack(
    context: Context,
    isInternetAllowed: Boolean,
    journalId: String? = null,
    isLocked: Boolean = false,
    overrideClipStartMs: Long? = null,
    overrideClipEndMs: Long? = null,
    isLibrary: Boolean = false
): PlaybackTrack.Song? {
    val localFile = SongMediaStorage.resolveSongMedia(context, localPreviewPath, "library")
    val uri = when {
        localFile != null -> localFile.toUri()
        isInternetAllowed && !previewUrl.isNullOrBlank() -> previewUrl?.toUri()
        else -> null
    } ?: return null

    return PlaybackTrack.Song(
        trackId = PlaybackIds.songId(localPreviewPath, previewUrl, journalId, isLibrary = isLibrary),
        uri = uri,
        title = title,
        subtitle = artistName,
        album = albumName,
        localArtPath = localThumbnailPath,
        remoteArtUrl = thumbnailUrl,
        clipStartMs = (overrideClipStartMs ?: clipStartMs).coerceAtLeast(0L),
        clipEndMs = overrideClipEndMs ?: clipEndMs,
        journalId = journalId,
        isLocked = isLocked
    )
}

fun JournalAudio.toPlaybackTrack(
    context: Context,
    journalId: String? = null,
    isLocked: Boolean = false,
    subtitle: String? = null
): PlaybackTrack.Audio? {
    val file = AudioStorageManager.resolveAudioFile(context, path)
    if (!file.exists() || file.length() <= 0L) return null
    val displayTitle = title.orEmpty().ifBlank { context.getString(R.string.untitled) }
    return PlaybackTrack.Audio(
        trackId = PlaybackIds.audioId(id, path),
        audioId = id,
        uri = Uri.fromFile(file),
        title = displayTitle,
        subtitle = subtitle ?: context.getString(R.string.audio_notes),
        durationMs = durationMs,
        journalId = journalId,
        isLocked = isLocked
    )
}
