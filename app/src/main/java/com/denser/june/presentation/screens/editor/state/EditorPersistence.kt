package com.denser.june.presentation.screens.editor.state

import android.content.Context
import com.denser.june.core.domain.model.*
import com.denser.june.core.domain.repository.JournalRepository
import com.denser.june.core.media.compress.CompressUtils
import com.denser.june.core.media.storage.*
import com.denser.june.presentation.screens.editor.EditorState

class EditorPersistence internal constructor(
    private val journalRepo: JournalRepository,
    private val deleteMediaFile: (String) -> Unit,
    private val deleteAudioFile: (String) -> Unit,
    private val hasUncompressedOriginal: (String) -> Boolean,
    private val restoreUncompressedOriginal: (String) -> Unit,
    private val cleanUncompressedOriginal: (String) -> Unit
) {
    constructor(context: Context, journalRepo: JournalRepository) : this(
        journalRepo = journalRepo,
        deleteMediaFile = { MediaStorageManager.deleteMedia(it) },
        deleteAudioFile = { AudioStorageManager.deleteAudio(it) },
        hasUncompressedOriginal = { CompressUtils.getUncompressedOriginalFile(context, it) != null },
        restoreUncompressedOriginal = { CompressUtils.restoreUncompressedOriginalFile(context, it) },
        cleanUncompressedOriginal = { CompressUtils.cleanUncompressedOriginalFile(context, it) }
    )

    var existingJournal: Journal? = null
        private set

    private val sessionCreatedMediaPaths = mutableSetOf<String>()
    private val sessionCreatedAudioPaths = mutableSetOf<String>()
    private val pendingDeleteMediaPaths = mutableSetOf<String>()
    private val pendingDeleteAudioPaths = mutableSetOf<String>()

    fun setBaseline(journal: Journal?) {
        existingJournal = journal
    }

    fun updateBaselineSong(song: SongDetails) {
        existingJournal = existingJournal?.copy(songDetails = song)
    }

    fun updateBaselineTagRename(oldName: String, newName: String) {
        existingJournal = existingJournal?.let { j ->
            if (oldName !in j.tags) j
            else j.copy(tags = j.tags.map { if (it == oldName) newName else it }.distinct())
        }
    }

    fun trackCreatedMedia(path: String) {
        sessionCreatedMediaPaths.add(path)
    }

    fun trackCreatedAudio(path: String) {
        sessionCreatedAudioPaths.add(path)
    }

    fun markMediaRemoved(path: String) {
        pendingDeleteMediaPaths.add(path)
    }

    fun markAudioRemoved(path: String) {
        pendingDeleteAudioPaths.add(path)
    }

    fun isDirty(state: EditorState, currentMarkdown: String): Boolean {
        val hasMediaModified = state.images.any(hasUncompressedOriginal)
        if (hasMediaModified) return true

        val original = existingJournal ?: return state.title.isNotBlank() ||
            currentMarkdown.isNotBlank() ||
            state.images.isNotEmpty() ||
            state.audios.isNotEmpty() ||
            state.emoji != null ||
            state.tags.isNotEmpty() ||
            state.songDetails != null ||
            state.location != null ||
            state.font != null ||
            state.fontVariation != null ||
            state.theme != null

        val layoutDirty = when {
            original.mediaLayout == null && state.mediaLayout == null -> false
            original.mediaLayout == null && state.mediaLayout != null -> !isEquivalentToDefault(
                images = state.images,
                audios = state.audios,
                songDetails = state.songDetails,
                location = state.location,
                candidateLayout = state.mediaLayout
            )
            original.mediaLayout != null && state.mediaLayout == null -> true
            else -> canonicalForComparison(
                original.images, original.audios, original.songDetails, original.location, original.mediaLayout
            ) != canonicalForComparison(
                state.images, state.audios, state.songDetails, state.location, state.mediaLayout
            )
        }

        return original.title.trim() != state.title.trim() ||
            original.content.trim() != currentMarkdown.trim() ||
            original.tags != state.tags ||
            original.emoji != state.emoji ||
            original.images != state.images ||
            original.audios != state.audios ||
            layoutDirty ||
            original.location != state.location ||
            original.dateTime != state.dateTime ||
            original.songDetails != state.songDetails ||
            state.isFontDirty ||
            state.isThemeDirty ||
            original.isLocked != state.isLocked
    }

    fun pruneUnreferencedDeletes(state: EditorState, history: EditorHistory) {
        val liveMedia = state.images.toSet() + history.referencedMediaPaths()
        val liveAudio = state.audios.map { it.path }.toSet() + history.referencedAudioPaths()
        val existingMedia = existingJournal?.images.orEmpty().toSet()
        val existingAudio = existingJournal?.audios.orEmpty().map { it.path }.toSet()

        val mediaToDelete = pendingDeleteMediaPaths.filter { it !in liveMedia && it !in existingMedia }
        mediaToDelete.forEach {
            deleteMediaFile(it)
            pendingDeleteMediaPaths.remove(it)
            sessionCreatedMediaPaths.remove(it)
        }

        val audioToDelete = pendingDeleteAudioPaths.filter { it !in liveAudio && it !in existingAudio }
        audioToDelete.forEach {
            deleteAudioFile(it)
            pendingDeleteAudioPaths.remove(it)
            sessionCreatedAudioPaths.remove(it)
        }
    }

    suspend fun saveDraft(
        state: EditorState,
        currentMarkdown: String,
        history: EditorHistory,
        isPlus: Boolean = true
    ): Journal? {
        val existing = existingJournal
        if (existing != null && !existing.isDraft) return null
        if (currentMarkdown.isBlank() && existing?.content?.isNotBlank() == true) return null
        if (state.images.any { it.startsWith("content://") } ||
            state.processingMediaPaths.isNotEmpty() ||
            state.processingAudioIds.isNotEmpty()
        ) return null
        if (isCompletelyBlank(state, currentMarkdown)) return null

        val saved = persist(
            state = state,
            currentMarkdown = currentMarkdown,
            isDraft = true,
            isPlus = isPlus,
            stripPlusStyling = false
        )
        deleteCommittedRemovals(state, history)
        return saved
    }

    suspend fun savePublished(
        state: EditorState,
        currentMarkdown: String,
        history: EditorHistory,
        isPlus: Boolean = true,
        stripPlusStyling: Boolean = false
    ): Journal? {
        val existing = existingJournal
        if (existing != null && !existing.isDraft && !isDirty(state, currentMarkdown)) {
            return existing
        }
        val saved = persist(
            state = state,
            currentMarkdown = currentMarkdown,
            isDraft = false,
            isPlus = isPlus,
            stripPlusStyling = stripPlusStyling
        )
        deleteCommittedRemovals(state, history)
        state.images.forEach(cleanUncompressedOriginal)
        return saved
    }

    private suspend fun persist(
        state: EditorState,
        currentMarkdown: String,
        isDraft: Boolean,
        isPlus: Boolean,
        stripPlusStyling: Boolean
    ): Journal {
        val now = System.currentTimeMillis()
        val existing = existingJournal
        val hasCompressedMedia = state.images.any(hasUncompressedOriginal)
        val layoutToPersist = state.mediaLayout?.takeUnless {
            isEquivalentToDefault(state.images, state.audios, state.songDetails, state.location, it)
        }
        val locationsToPersist = if (existing != null && existing.locations.size > 1) {
            existing.locations
        } else {
            listOfNotNull(state.location)
        }
        val songsToPersist = if (existing != null && existing.songs.size > 1) {
            existing.songs
        } else {
            listOfNotNull(state.songDetails)
        }
        val fontToPersist: String?
        val fontVariationToPersist: FontVariationConfig?
        val themeToPersist: JournalTheme?
        when {
            isDraft && !isPlus -> {
                fontToPersist = null
                fontVariationToPersist = null
                themeToPersist = null
            }
            !isDraft && !isPlus && !stripPlusStyling && existing != null -> {
                fontToPersist = existing.font
                fontVariationToPersist = existing.fontVariation
                themeToPersist = existing.theme
            }
            else -> {
                fontToPersist = state.font
                fontVariationToPersist = state.fontVariation
                themeToPersist = state.theme
            }
        }
        val journal = Journal(
            id = existing?.id ?: "",
            title = state.title,
            content = currentMarkdown,
            emoji = state.emoji,
            images = state.images,
            audios = state.audios,
            mediaLayout = layoutToPersist,
            location = state.location,
            locations = locationsToPersist,
            songDetails = state.songDetails,
            songs = songsToPersist,
            tags = state.tags,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
            dateTime = state.dateTime,
            isBookmarked = state.isBookmarked,
            isLocked = state.isLocked,
            isArchived = state.isArchived,
            isDraft = isDraft,
            theme = themeToPersist,
            font = fontToPersist,
            fontVariation = fontVariationToPersist,
            syncedAt = if (!isDraft && !state.isLocked && !hasCompressedMedia) existing?.syncedAt else null,
            cloudId = if (!isDraft && !state.isLocked) existing?.cloudId else null
        )

        val saved = if (existing == null) {
            val newId = journalRepo.insertJournal(journal)
            journal.copy(id = newId)
        } else {
            journalRepo.updateJournal(journal)
            journal
        }

        existingJournal = saved
        sessionCreatedMediaPaths.removeAll(state.images.toSet())
        sessionCreatedAudioPaths.removeAll(state.audios.map { it.path }.toSet())
        return saved
    }

    private fun deleteCommittedRemovals(state: EditorState, history: EditorHistory) {
        val keepMedia = state.images.toSet() + history.referencedMediaPaths()
        val keepAudio = state.audios.map { it.path }.toSet() + history.referencedAudioPaths()

        val purgeMedia = pendingDeleteMediaPaths.filter { it !in keepMedia }
        purgeMedia.forEach {
            deleteMediaFile(it)
            pendingDeleteMediaPaths.remove(it)
        }

        val purgeAudio = pendingDeleteAudioPaths.filter { it !in keepAudio }
        purgeAudio.forEach {
            deleteAudioFile(it)
            pendingDeleteAudioPaths.remove(it)
        }
    }

    suspend fun toggleBookmark(newState: Boolean) {
        existingJournal?.let {
            val updated = it.copy(isBookmarked = newState, updatedAt = System.currentTimeMillis())
            journalRepo.updateJournal(updated)
            existingJournal = updated
        }
    }

    suspend fun toggleLock(newState: Boolean) {
        existingJournal?.let {
            val updated = if (newState) {
                it.copy(isLocked = true, cloudId = null, syncedAt = null, updatedAt = System.currentTimeMillis())
            } else {
                it.copy(isLocked = false, updatedAt = System.currentTimeMillis())
            }
            journalRepo.updateJournal(updated)
            existingJournal = updated
        }
    }

    suspend fun softDelete() {
        existingJournal?.let { journalRepo.softDeleteJournal(it.id) }
    }

    suspend fun restore() {
        existingJournal?.let { journalRepo.restoreJournal(it.id) }
    }

    fun discardUnsavedFiles(currentImages: List<String> = emptyList()) {
        val existingImages = existingJournal?.images.orEmpty()
        val keepMedia = existingImages.toSet()
        val keepAudio = existingJournal?.audios.orEmpty().map { it.path }.toSet()

        (currentImages + existingImages).distinct().forEach(restoreUncompressedOriginal)
        (sessionCreatedMediaPaths - keepMedia).forEach(deleteMediaFile)
        (sessionCreatedAudioPaths - keepAudio).forEach(deleteAudioFile)
        sessionCreatedMediaPaths.clear()
        sessionCreatedAudioPaths.clear()
        pendingDeleteMediaPaths.clear()
        pendingDeleteAudioPaths.clear()
    }

    fun cleanupOnClear(state: EditorState) {
        val keepMedia = existingJournal?.images.orEmpty().toSet() + if (state.isDraft) state.images.toSet() else emptySet()
        val keepAudio = existingJournal?.audios.orEmpty().map { it.path }.toSet() + if (state.isDraft) state.audios.map { it.path }.toSet() else emptySet()

        (pendingDeleteMediaPaths - keepMedia).forEach(deleteMediaFile)
        (pendingDeleteAudioPaths - keepAudio).forEach(deleteAudioFile)
        (sessionCreatedMediaPaths - keepMedia).forEach(deleteMediaFile)
        (sessionCreatedAudioPaths - keepAudio).forEach(deleteAudioFile)
        sessionCreatedMediaPaths.clear()
        sessionCreatedAudioPaths.clear()
        pendingDeleteMediaPaths.clear()
        pendingDeleteAudioPaths.clear()
    }

    private fun isCompletelyBlank(state: EditorState, currentMarkdown: String): Boolean =
        state.title.isBlank() &&
            currentMarkdown.isBlank() &&
            state.emoji == null &&
            state.images.isEmpty() &&
            state.audios.isEmpty() &&
            state.songDetails == null &&
            state.location == null &&
            state.tags.isEmpty()
}
