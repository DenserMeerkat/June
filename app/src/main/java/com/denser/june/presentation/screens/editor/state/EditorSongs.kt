package com.denser.june.presentation.screens.editor.state

import android.content.Context
import android.net.Uri
import android.util.Patterns
import com.denser.june.core.domain.model.*
import com.denser.june.core.domain.repository.*
import com.denser.june.core.media.storage.SongMediaStorage
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class EditorSongs(
    private val context: Context,
    private val scope: CoroutineScope,
    private val songRepo: SongRepository,
    private val journalRepo: JournalRepository,
    private val emitEvent: (String) -> Unit
) {
    private var unimportedSongsJob: Job? = null

    fun loadUnimportedSongs(
        getActiveSong: () -> SongDetails?,
        onUpdate: (library: List<SongDetails>, unimported: List<SongDetails>, healedActive: SongDetails?) -> Unit
    ) {
        if (unimportedSongsJob != null) return
        unimportedSongsJob = scope.launch {
            combine(
                songRepo.getLibrarySongs(),
                journalRepo.getJournals()
            ) { libSongs, journals ->
                val libKeys = libSongs.map { songKey(it) }.toSet()
                val distinctUnimported = journals
                    .mapNotNull { it.songDetails }
                    .filter { song ->
                        songKey(song) !in libKeys && (song.title.isNotBlank() || song.artistName.isNotBlank())
                    }
                    .distinctBy { songKey(it) }
                libSongs to distinctUnimported
            }.collect { (libSongs, unimported) ->
                val active = getActiveSong()
                val healed = if (active != null) {
                    withContext(Dispatchers.IO) { healFromLibrary(active, libSongs) }
                } else null
                onUpdate(libSongs, unimported, healed)
            }
        }
    }

    fun healSongForJournal(
        journal: Journal,
        isCurrentJournal: () -> Boolean,
        onHealed: (SongDetails, Journal) -> Unit
    ) {
        val details = journal.songDetails ?: return
        scope.launch {
            val libSongs = songRepo.getLibrarySongs().first()
            val healed = withContext(Dispatchers.IO) { healFromLibrary(details, libSongs) } ?: return@launch
            val existing = journalRepo.getJournalById(journal.id)
            if (existing != null && existing.updatedAt != journal.updatedAt) return@launch
            val updated = if (!journal.isDeleted && !journal.isLocked) {
                val persisted = journal.copy(songDetails = healed, updatedAt = System.currentTimeMillis())
                withContext(Dispatchers.IO) { journalRepo.updateJournal(persisted) }
                persisted
            } else {
                journal.copy(songDetails = healed)
            }
            if (isCurrentJournal()) onHealed(healed, updated)
        }
    }

    fun addToLibrary(
        song: SongDetails,
        onSetImporting: (keys: Set<String>, add: Boolean) -> Unit,
        onActiveUpdated: (SongDetails) -> Unit
    ) {
        scope.launch {
            val key = songKey(song)
            onSetImporting(setOf(key), true)
            try {
                val result = songRepo.addToLibrary(song)
                if (result.isSuccess) {
                    val updated = result.getOrThrow()
                    onActiveUpdated(updated)
                    emitEvent("Added \"${updated.title}\" to library")
                } else {
                    emitEvent(result.exceptionOrNull()?.message ?: "Failed to add to library")
                }
            } finally {
                onSetImporting(setOf(key), false)
            }
        }
    }

    fun addAllToLibrary(
        songs: List<SongDetails>,
        onSetImporting: (keys: Set<String>, add: Boolean) -> Unit,
        onActiveUpdated: (SongDetails) -> Unit
    ) {
        scope.launch {
            val allKeys = songs.map { songKey(it) }.toSet()
            onSetImporting(allKeys, true)
            try {
                var successCount = 0
                var failureCount = 0
                for (song in songs) {
                    val key = songKey(song)
                    try {
                        val result = songRepo.addToLibrary(song)
                        if (result.isSuccess) {
                            successCount++
                            onActiveUpdated(result.getOrThrow())
                        } else {
                            failureCount++
                        }
                    } finally {
                        onSetImporting(setOf(key), false)
                    }
                }
                when {
                    successCount > 0 && failureCount == 0 ->
                        emitEvent("Added $successCount ${if (successCount == 1) "song" else "songs"} to library")
                    successCount > 0 && failureCount > 0 ->
                        emitEvent("Added $successCount ${if (successCount == 1) "song" else "songs"}, $failureCount failed")
                    failureCount > 0 ->
                        emitEvent("Failed to add songs: no working preview found")
                }
            } finally {
                onSetImporting(allKeys, false)
            }
        }
    }

    fun removeFromLibrary(song: SongDetails) {
        scope.launch { songRepo.removeFromLibrary(song) }
    }

    fun updateLibrarySongMeta(
        original: SongDetails,
        updated: SongDetails,
        onMatchedActive: () -> Unit
    ) {
        scope.launch {
            songRepo.updateLibrarySongMeta(original, updated)
            onMatchedActive()
        }
    }

    fun fetchSongDetails(
        url: String,
        onProgress: (SongFetchProgress) -> Unit,
        onSuccess: (SongDetails) -> Unit,
        onError: (SongFetchProgress) -> Unit
    ) {
        scope.launch {
            val trimmedUrl = url.trim()
            if (trimmedUrl.isBlank()) {
                emitEvent("Link cannot be empty")
                return@launch
            }
            if (!Patterns.WEB_URL.matcher(trimmedUrl).matches()) {
                emitEvent("Invalid URL format")
                return@launch
            }
            onProgress(SongFetchProgress(1, 4, "Resolving song link…"))
            songRepo.fetchSongDetailsWithProgress(trimmedUrl).collect { event ->
                when (event) {
                    is SongFetchEvent.Progress ->
                        onProgress(SongFetchProgress(event.step, event.totalSteps, event.label))
                    is SongFetchEvent.Success ->
                        onSuccess(event.details)
                    is SongFetchEvent.Error -> {
                        val msg = if (event.exception.message?.contains("restricted") == true) {
                            "Internet access is restricted in settings"
                        } else {
                            "Failed to fetch song details"
                        }
                        onError(SongFetchProgress(0, 4, msg, isError = true, errorMessage = msg))
                        emitEvent(msg)
                    }
                }
            }
        }
    }

    fun attachLocalSong(
        uri: Uri,
        onProgress: (SongFetchProgress) -> Unit,
        onSuccess: (SongDetails) -> Unit,
        onError: (SongFetchProgress) -> Unit
    ) {
        scope.launch {
            onProgress(SongFetchProgress(1, 2, "Importing audio file…"))
            songRepo.attachLocalAudioWithProgress(uri).collect { event ->
                when (event) {
                    is SongFetchEvent.Progress ->
                        onProgress(SongFetchProgress(event.step, event.totalSteps, event.label))
                    is SongFetchEvent.Success ->
                        onSuccess(event.details)
                    is SongFetchEvent.Error -> {
                        val msg = "Failed to attach audio: ${event.exception.message ?: "Unknown error"}"
                        onError(SongFetchProgress(0, 2, msg, isError = true, errorMessage = msg))
                        emitEvent(msg)
                    }
                }
            }
        }
    }

    private fun healFromLibrary(details: SongDetails, libSongs: List<SongDetails>): SongDetails? {
        val resolvedPreview = SongMediaStorage.resolveSongMedia(context, details.localPreviewPath, "library")
        val resolvedArt = SongMediaStorage.resolveSongMedia(context, details.localThumbnailPath, "art")

        val match = if (resolvedPreview == null || resolvedArt == null) {
            libSongs.firstOrNull { libSong ->
                libSong.title.trim().equals(details.title.trim(), ignoreCase = true) &&
                    libSong.artistName.trim().equals(details.artistName.trim(), ignoreCase = true) &&
                    (SongMediaStorage.resolveSongMedia(context, libSong.localPreviewPath, "library") != null ||
                        SongMediaStorage.resolveSongMedia(context, libSong.localThumbnailPath, "art") != null)
            }
        } else null

        val newPreview = (resolvedPreview ?: match?.localPreviewPath?.let {
            SongMediaStorage.resolveSongMedia(context, it, "library")
        })?.absolutePath
        val newArt = (resolvedArt ?: match?.localThumbnailPath?.let {
            SongMediaStorage.resolveSongMedia(context, it, "art")
        })?.absolutePath

        return if (newPreview != details.localPreviewPath || newArt != details.localThumbnailPath) {
            details.copy(localPreviewPath = newPreview, localThumbnailPath = newArt)
        } else null
    }

    private fun songKey(song: SongDetails): String =
        "${song.title.trim().lowercase()}_${song.artistName.trim().lowercase()}"
}
