package com.denser.june.presentation.screens.editor

import android.content.Context
import android.net.Uri
import android.util.Patterns
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.lifecycle.*
import com.denser.june.core.domain.billing.BillingHandler
import com.denser.june.core.domain.model.*
import com.denser.june.core.domain.preferences.JournalPreferences
import com.denser.june.core.domain.repository.JournalRepository
import com.denser.june.core.domain.repository.SongRepository
import com.denser.june.core.media.compress.AudioCompressor
import com.denser.june.core.media.compress.CompressUtils
import com.denser.june.core.media.storage.AudioStorageManager
import com.denser.june.core.media.storage.MediaStorageManager
import com.denser.june.core.media.storage.SongMediaStorage
import com.denser.june.core.utils.getTodayAtMidnight
import com.denser.hyphen.model.TriggerConfig
import com.denser.hyphen.state.HyphenTextState
import com.denser.june.presentation.navigation.AppNavigator
import com.denser.june.presentation.navigation.Route
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*

@OptIn(FlowPreview::class)
class EditorVM(
    initialRoute: Route.Editor? = null,
    savedStateHandle: SavedStateHandle = SavedStateHandle(),
    private val context: Context,
    private val journalRepo: JournalRepository,
    private val journalPrefs: JournalPreferences,
    private val songRepo: SongRepository,
    private val navigator: AppNavigator,
    private val billingHandler: BillingHandler
) : ViewModel() {
    private val editorRoute = initialRoute
    private val journalId = editorRoute?.journalId



    val hyphenState = HyphenTextState(
        initialText = editorRoute?.initialContent ?: "",
        initialTriggerConfigs = listOf(
            TriggerConfig(trigger = "@", scheme = "person"),
            TriggerConfig(trigger = "#", scheme = "topic")
        )
    )
    val plainTextState = TextFieldState(initialText = editorRoute?.initialContent ?: "")

    private var existingJournal: Journal? = null
    private val sessionCreatedAudioPaths = mutableSetOf<String>()

    private var searchTagsJob: Job? = null
    private var unimportedSongsJob: Job? = null

    private val _state = MutableStateFlow(
        run {
            val routeDate = editorRoute?.initialDate
            val initialTitle = editorRoute?.initialTitle ?: ""
            val initialContent = editorRoute?.initialContent ?: ""
            val initialEmoji = editorRoute?.initialEmoji
            EditorState(
                journalId = journalId,
                title = initialTitle,
                content = initialContent,
                hasEditorText = initialContent.isNotBlank(),
                emoji = initialEmoji,
                dateTime = routeDate ?: getTodayAtMidnight(),
                tags = editorRoute?.initialTags ?: emptyList(),
                isDraft = true,
                isLoading = journalId != null,
                isDirty = initialTitle.isNotBlank() || initialContent.isNotBlank() || initialEmoji != null
            )
        }
    )
    val state = _state.asStateFlow()

    private val _uiEvent = Channel<String>()
    val uiEvent = _uiEvent.receiveAsFlow()

    private val _saveTrigger = MutableSharedFlow<EditorState>(
        replay = 0,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    init {
        viewModelScope.launch {
            combine(
                combine(
                    journalPrefs.startOfWeek(),
                    journalPrefs.timeFormat(),
                    journalPrefs.isMarkdownEnabled()
                ) { startDay, format, markdown -> Triple(startDay, format, markdown) },
                combine(
                    journalPrefs.isKeyboardCapitalizationEnabled(),
                    journalPrefs.editorLayoutDirection(),
                    journalPrefs.editorToolbarConfig()
                ) { capitalization, direction, toolbarConfig -> Triple(capitalization, direction, toolbarConfig) }
            ) { (startDay, format, markdown), (capitalization, direction, toolbarConfig) ->
                { current: EditorState ->
                    current.copy(
                        startOfWeek = startDay,
                        timeFormat = format,
                        isMarkdownEnabled = markdown,
                        isKeyboardCapitalizationEnabled = capitalization,
                        editorLayoutDirection = direction,
                        editorToolbarConfig = toolbarConfig
                    )
                }
            }.collect { updater ->
                _state.update(updater)
            }
        }

        viewModelScope.launch {
            _saveTrigger
                .debounce(5000L)
                .collect {
                    saveDraftInternal(_state.value)
                }
        }

        viewModelScope.launch {
            journalPrefs.isMarkdownEnabled().collect { enabled ->
                val currentContent = _state.value.content
                if (enabled) {
                    if (hyphenState.toMarkdown() != currentContent) {
                        hyphenState.setMarkdown(currentContent)
                    }
                } else {
                    if (plainTextState.text.toString() != currentContent) {
                        plainTextState.setTextAndPlaceCursorAtEnd(currentContent)
                    }
                }
                _state.update { it.copy(isMarkdownEnabled = enabled) }
            }
        }

        viewModelScope.launch {
            journalRepo.observeTagMetadata().collect { tags ->
                _state.update { it.copy(availableTags = tags) }
            }
        }

        if (journalId != null) {
            loadJournal(journalId)
        }
    }

    fun loadUnimportedSongs() {
        if (unimportedSongsJob != null) return
        unimportedSongsJob = viewModelScope.launch {
            combine(
                songRepo.getLibrarySongs(),
                journalRepo.getJournals()
            ) { libSongs, journals ->
                val libKeys = libSongs.map { "${it.title.trim().lowercase()}_${it.artistName.trim().lowercase()}" }.toSet()
                val distinctUnimported = journals
                    .mapNotNull { it.songDetails }
                    .filter { song ->
                        val key = "${song.title.trim().lowercase()}_${song.artistName.trim().lowercase()}"
                        key !in libKeys && (song.title.isNotBlank() || song.artistName.isNotBlank())
                    }
                    .distinctBy { "${it.title.trim().lowercase()}_${it.artistName.trim().lowercase()}" }
                libSongs to distinctUnimported
            }.collect { (libSongs, unimported) ->
                val activeDetails = _state.value.songDetails
                val resolvedDetails = if (activeDetails != null) {
                    withContext(Dispatchers.IO) {
                        healSongMediaFromLibrary(activeDetails, libSongs)
                    } ?: activeDetails
                } else null

                _state.update { current ->
                    current.copy(
                        librarySongs = libSongs,
                        unimportedJournalSongs = unimported,
                        songDetails = resolvedDetails ?: current.songDetails
                    )
                }
            }
        }
    }

    fun onAction(action: EditorAction) {
        when (action) {
            is EditorAction.ChangeTitle -> updateState { it.copy(title = action.title) }
            is EditorAction.ChangeContent -> updateState {
                it.copy(content = action.content, hasEditorText = action.content.isNotBlank())
            }
            is EditorAction.MarkContentDirty -> markContentDirty(action.hasText)
            is EditorAction.SyncContentFromEditor -> syncContentFromEditor()
            is EditorAction.SnapContentBaseline -> {
                _state.update { it.copy(content = action.content, hasEditorText = action.content.isNotBlank()) }
                existingJournal = existingJournal?.copy(content = action.content)
            }
            is EditorAction.ChangeDateTime -> updateState { it.copy(dateTime = action.dateTime) }
            is EditorAction.ChangeEmoji -> updateState { it.copy(emoji = action.emoji) }

            is EditorAction.AddImage -> updateState { it.copy(images = it.images + action.uri) }
            is EditorAction.AddImages -> updateState { it.copy(images = it.images + action.uris) }
            is EditorAction.ReplaceImage -> {
                updateState { current ->
                    val newImages = current.images.map { if (it == action.oldUri) action.newPath else it }
                    val newProcessing = current.processingMediaPaths.toMutableSet().apply {
                        if (remove(action.oldUri)) {
                            add(action.newPath)
                        }
                    }
                    val newLayout = replaceMediaKey(current.mediaLayout, action.oldUri, action.newPath)
                    current.copy(
                        images = newImages,
                        processingMediaPaths = newProcessing,
                        mediaLayout = newLayout
                    )
                }
            }
            is EditorAction.SetMediaProcessing -> {
                _state.update { current ->
                    val updated = if (action.isProcessing) {
                        current.processingMediaPaths + action.path
                    } else {
                        current.processingMediaPaths - action.path
                    }
                    current.copy(processingMediaPaths = updated)
                }
            }

            is EditorAction.RemoveImage -> {
                updateState {
                    it.copy(
                        images = it.images - action.uri,
                        processingMediaPaths = it.processingMediaPaths - action.uri,
                        mediaLayout = pruneRemovedMedia(it.mediaLayout, action.uri)
                    )
                }
            }
            is EditorAction.UpdateMediaLayout -> {
                updateState { current ->
                    val sanitized = action.layout?.ifEmpty { null }
                    if (sanitized == current.mediaLayout) return@updateState current
                    val reorderedAudios = if (sanitized != null && current.audios.size > 1) {
                        val resolved = reconcileMediaLayout(
                            images = current.images,
                            audios = current.audios,
                            songDetails = current.songDetails,
                            location = current.location,
                            savedLayout = sanitized
                        )
                        val audioById = current.audios.associateBy { it.id }
                        flattenAudioIds(resolved).mapNotNull { audioById[it] }
                            .takeIf { it.size == current.audios.size } ?: current.audios
                    } else {
                        current.audios
                    }
                    current.copy(mediaLayout = sanitized, audios = reorderedAudios)
                }
            }
            is EditorAction.Refresh -> updateState { it }

            is EditorAction.UpdateTags -> updateState { it.copy(tags = action.tags) }
            is EditorAction.SetJournalFont -> {
                updateState { it.copy(font = action.fontName, fontVariation = action.variation) }
            }
            is EditorAction.SetJournalTheme -> {
                updateState { it.copy(theme = action.theme) }
            }
            is EditorAction.SearchTags -> {
                searchTagsJob?.cancel()
                searchTagsJob = viewModelScope.launch {
                    journalRepo.getTagSuggestions(action.query).collect { suggestions ->
                        _state.update { it.copy(tagSuggestions = suggestions) }
                    }
                }
            }
            is EditorAction.SaveTagCustomization -> {
                viewModelScope.launch {
                    val existing = action.existingTag
                    if (existing != null) {
                        if (existing.name != action.canonicalName) {
                            journalRepo.renameTag(existing.name, action.canonicalName)
                            val updatedLocal = _state.value.tags.map {
                                if (it == existing.name) action.canonicalName else it
                            }.distinct()
                            if (updatedLocal != _state.value.tags) {
                                updateState { it.copy(tags = updatedLocal) }
                            }
                        }
                        journalRepo.updateTagCustomization(
                            name = action.canonicalName,
                            displayName = action.displayName,
                            icon = action.icon,
                            imageFileName = action.imageFileName,
                            shape = action.shape
                        )
                    } else {
                        journalRepo.upsertTag(
                            Tag(
                                name = action.canonicalName,
                                category = action.category,
                                displayName = action.displayName,
                                icon = action.icon,
                                imageFileName = action.imageFileName,
                                shape = action.shape
                            )
                        )
                    }
                }
            }

            is EditorAction.FetchSong -> fetchSongDetails(action.url)
            is EditorAction.AttachLocalSong -> attachLocalSong(action.uri)
            is EditorAction.SelectLibrarySong -> {
                _state.update { it.copy(clipTrimmerSong = action.song, pendingStagedSong = action.song) }
            }
            is EditorAction.RemoveLibrarySong -> {
                viewModelScope.launch {
                    songRepo.removeFromLibrary(action.song)
                }
            }
            is EditorAction.AddSongToLibrary -> {
                viewModelScope.launch {
                    val songKey = "${action.song.title.trim().lowercase()}_${action.song.artistName.trim().lowercase()}"
                    _state.update { it.copy(importingSongKeys = it.importingSongKeys + songKey) }
                    try {
                        val result = songRepo.addToLibrary(action.song)
                        if (result.isSuccess) {
                            val updated = result.getOrThrow()
                            if (_state.value.songDetails?.title == updated.title && _state.value.songDetails?.artistName == updated.artistName) {
                                updateState { it.copy(songDetails = updated) }
                            }
                            _uiEvent.send("Added \"${updated.title}\" to library")
                        } else {
                            _uiEvent.send(result.exceptionOrNull()?.message ?: "Failed to add to library")
                        }
                    } finally {
                        _state.update { it.copy(importingSongKeys = it.importingSongKeys - songKey) }
                    }
                }
            }
            is EditorAction.AddAllSongsToLibrary -> {
                viewModelScope.launch {
                    val allKeys = action.songs.map { "${it.title.trim().lowercase()}_${it.artistName.trim().lowercase()}" }.toSet()
                    _state.update { it.copy(importingSongKeys = it.importingSongKeys + allKeys) }
                    try {
                        var successCount = 0
                        var failureCount = 0
                        for (song in action.songs) {
                            val songKey = "${song.title.trim().lowercase()}_${song.artistName.trim().lowercase()}"
                            try {
                                val result = songRepo.addToLibrary(song)
                                if (result.isSuccess) {
                                    successCount++
                                    val updated = result.getOrThrow()
                                    if (_state.value.songDetails?.title == updated.title && _state.value.songDetails?.artistName == updated.artistName) {
                                        updateState { it.copy(songDetails = updated) }
                                    }
                                } else {
                                    failureCount++
                                }
                            } finally {
                                _state.update { it.copy(importingSongKeys = it.importingSongKeys - songKey) }
                            }
                        }
                        if (successCount > 0 && failureCount == 0) {
                            _uiEvent.send("Added $successCount ${if (successCount == 1) "song" else "songs"} to library")
                        } else if (successCount > 0 && failureCount > 0) {
                            _uiEvent.send("Added $successCount ${if (successCount == 1) "song" else "songs"}, $failureCount failed")
                        } else if (failureCount > 0) {
                            _uiEvent.send("Failed to add songs: no working preview found")
                        }
                    } finally {
                        _state.update { it.copy(importingSongKeys = it.importingSongKeys - allKeys) }
                    }
                }
            }
            is EditorAction.EditLibrarySong -> Unit
            is EditorAction.SaveLibrarySongMeta -> {
                viewModelScope.launch {
                    songRepo.updateLibrarySongMeta(action.original, action.updated)
                    val currentSong = _state.value.songDetails
                    if (currentSong?.localPreviewPath != null && currentSong.localPreviewPath == action.original.localPreviewPath) {
                        updateState { state ->
                            val existing = state.songDetails ?: return@updateState state
                            state.copy(
                                songDetails = existing.copy(
                                    title = if (existing.title == action.original.title) action.updated.title else existing.title,
                                    artistName = if (existing.artistName == action.original.artistName) action.updated.artistName else existing.artistName,
                                    albumName = if (existing.albumName == action.original.albumName) action.updated.albumName else existing.albumName,
                                    genre = if (existing.genre == action.original.genre) action.updated.genre else existing.genre,
                                    localThumbnailPath = if (existing.localThumbnailPath == action.original.localThumbnailPath) action.updated.localThumbnailPath else existing.localThumbnailPath,
                                    thumbnailUrl = if (existing.thumbnailUrl == action.original.thumbnailUrl) action.updated.thumbnailUrl else existing.thumbnailUrl
                                )
                            )
                        }
                    }
                }
            }
            is EditorAction.OpenClipTrimmer -> _state.update { it.copy(clipTrimmerSong = action.songDetails, pendingStagedSong = action.songDetails) }
            is EditorAction.DismissClipTrimmer -> _state.update { it.copy(clipTrimmerSong = null, pendingStagedSong = null) }
            is EditorAction.OpenJournalSongEdit -> _state.update { it.copy(journalEditSongPending = true) }
            is EditorAction.DismissJournalSongEdit -> _state.update { it.copy(journalEditSongPending = false) }
            is EditorAction.SaveJournalSongMeta -> updateState { it.copy(songDetails = action.updated) }
            is EditorAction.SaveClip -> saveClip(action.startMs, action.endMs, action.songDetails)
            is EditorAction.RemoveSong -> updateState {
                it.copy(
                    songDetails = null,
                    mediaLayout = pruneRemovedSong(it.mediaLayout)
                )
            }

            is EditorAction.SetLocation -> updateState { it.copy(location = action.location) }
            is EditorAction.RemoveLocation -> updateState {
                it.copy(
                    location = null,
                    mediaLayout = pruneRemovedLocation(it.mediaLayout)
                )
            }

            is EditorAction.AddAudio -> {
                sessionCreatedAudioPaths.add(action.audio.path)
                updateState { it.copy(audios = it.audios + action.audio) }
            }
            is EditorAction.ImportAudio -> {
                val placeholder = action.placeholderAudio
                updateState {
                    it.copy(
                        audios = it.audios + placeholder,
                        processingAudioIds = it.processingAudioIds + placeholder.id
                    )
                }
                viewModelScope.launch {
                    val isCompressEnabled = journalPrefs.isCompressAudioEnabled().first()
                    val targetQuality = journalPrefs.getAudioCompressionQuality().first()
                    val targetBitrate = if (isCompressEnabled) {
                        AudioCompressor.getBitrateForQuality(targetQuality)
                    } else null

                    val result = AudioStorageManager.persistAudio(
                        context = context,
                        sourceUri = action.uri,
                        title = placeholder.title,
                        targetBitrate = targetBitrate,
                        existingId = placeholder.id,
                        fallbackDateTime = placeholder.createdAt
                    )

                    if (result != null) {
                        sessionCreatedAudioPaths.add(result.path)
                        updateState { state ->
                            state.copy(
                                audios = state.audios.map { if (it.id == placeholder.id) result else it },
                                processingAudioIds = state.processingAudioIds - placeholder.id,
                                mediaLayout = replaceAudioId(state.mediaLayout, placeholder.id, result.id)
                            )
                        }
                    } else {
                        updateState { state ->
                            state.copy(
                                audios = state.audios.filterNot { it.id == placeholder.id },
                                processingAudioIds = state.processingAudioIds - placeholder.id,
                                mediaLayout = pruneRemovedAudio(state.mediaLayout, placeholder.id)
                            )
                        }
                        _uiEvent.send("Failed to import audio")
                    }
                }
            }
            is EditorAction.ReplaceAudio -> {
                updateState { state ->
                    state.copy(
                        audios = state.audios.map { if (it.id == action.oldId) action.audio else it },
                        processingAudioIds = state.processingAudioIds - action.oldId,
                        mediaLayout = replaceAudioId(state.mediaLayout, action.oldId, action.audio.id)
                    )
                }
            }
            is EditorAction.SetAudioProcessing -> {
                updateState { state ->
                    val updated = if (action.isProcessing) {
                        state.processingAudioIds + action.audioId
                    } else {
                        state.processingAudioIds - action.audioId
                    }
                    state.copy(processingAudioIds = updated)
                }
            }
            is EditorAction.RemoveAudio -> {
                val target = _state.value.audios.firstOrNull { it.id == action.id }
                if (target != null) {
                    val isNewlyCreatedInSession = target.path in sessionCreatedAudioPaths
                    val wasInExistingJournal = existingJournal?.audios.orEmpty().any { it.path == target.path }
                    if (isNewlyCreatedInSession && !wasInExistingJournal) {
                        AudioStorageManager.deleteAudio(target.path)
                        sessionCreatedAudioPaths.remove(target.path)
                    }
                }
                updateState { it.copy(
                    audios = it.audios.filterNot { a -> a.id == action.id },
                    processingAudioIds = it.processingAudioIds - action.id,
                    mediaLayout = pruneRemovedAudio(it.mediaLayout, action.id)
                ) }
            }
            is EditorAction.UpdateAudioTitle -> {
                updateState { state ->
                    state.copy(audios = state.audios.map {
                        if (it.id == action.id) it.copy(title = action.title.trim().takeIf { t -> t.isNotBlank() }) else it
                    })
                }
            }
            is EditorAction.ReorderAudios -> updateState {
                it.copy(
                    audios = action.audios,
                    mediaLayout = applyAudioOrder(it.mediaLayout, action.audios.map { a -> a.id })
                )
            }

            is EditorAction.ToggleBookmark -> toggleBookmark()
            is EditorAction.ToggleLock -> toggleLock()
            is EditorAction.ToggleArchive -> toggleArchive()
            is EditorAction.SaveJournal -> saveJournal()
            is EditorAction.DiscardChanges -> discardChanges()
            is EditorAction.NavigateBack -> {
                viewModelScope.launch {
                    if (_state.value.isDraft && _state.value.isDirty) {
                        saveDraftInternal(_state.value)
                    }
                    navigator.navigateBack()
                }
            }
            is EditorAction.DeleteJournal -> deleteJournal()
            is EditorAction.RestoreJournal -> restoreJournal()
        }
    }

    private fun markContentDirty(hasText: Boolean) {
        val current = _state.value
        if (current.isLoading) return
        val existing = existingJournal
        if (!current.isDirty && existing != null && !current.isDraft) {
            if (readCurrentContent(current).trim() == existing.content.trim()) {
                if (current.hasEditorText == hasText) return
                _state.update { it.copy(hasEditorText = hasText) }
                return
            }
        }
        if (current.isDraft) {
            _saveTrigger.tryEmit(current)
        }
        if (current.isDirty && current.hasEditorText == hasText) return
        _state.update { state ->
            if (state.isDirty && state.hasEditorText == hasText) state
            else state.copy(isDirty = true, hasEditorText = hasText)
        }
    }

    private fun readCurrentContent(currentState: EditorState): String =
        if (currentState.isMarkdownEnabled) {
            if (hyphenState.text.isEmpty() && currentState.content.isNotEmpty() && !currentState.isDirty) {
                currentState.content
            } else {
                hyphenState.toMarkdown()
            }
        } else {
            plainTextState.text.toString()
        }

    private fun syncContentFromEditor() {
        val current = _state.value
        if (current.isLoading) return
        val latest = readCurrentContent(current)
        if (latest != current.content || latest.isNotBlank() != current.hasEditorText) {
            _state.update {
                it.copy(content = latest, hasEditorText = latest.isNotBlank())
            }
        }
    }

    private fun updateState(update: (EditorState) -> EditorState) {
        _state.update { currentState ->
            val newState = update(currentState)
            val dirty = isDirtyCheck(newState)
            if (dirty && newState.isDraft) {
                _saveTrigger.tryEmit(newState)
            }
            newState.copy(isDirty = dirty)
        }
    }

    private fun isDirtyCheck(currentState: EditorState): Boolean {
        val hasMediaModified = currentState.images.any {
            CompressUtils.getUncompressedOriginalFile(context, it) != null
        }
        if (hasMediaModified) return true

        val original = existingJournal ?: return currentState.title.isNotBlank() ||
                currentState.content.isNotBlank() ||
                currentState.images.isNotEmpty() ||
                currentState.audios.isNotEmpty() ||
                currentState.emoji != null ||
                currentState.tags.isNotEmpty() ||
                currentState.songDetails != null ||
                currentState.location != null ||
                currentState.font != null ||
                currentState.fontVariation != null ||
                currentState.theme != null

        val layoutDirty = when {
            original.mediaLayout == null && currentState.mediaLayout == null -> false
            original.mediaLayout == null && currentState.mediaLayout != null -> !isEquivalentToDefault(
                images = currentState.images,
                audios = currentState.audios,
                songDetails = currentState.songDetails,
                location = currentState.location,
                candidateLayout = currentState.mediaLayout
            )
            original.mediaLayout != null && currentState.mediaLayout == null -> true
            else -> canonicalForComparison(
                original.images, original.audios, original.songDetails, original.location, original.mediaLayout
            ) != canonicalForComparison(
                currentState.images, currentState.audios, currentState.songDetails, currentState.location, currentState.mediaLayout
            )
        }

        return original.title.trim() != currentState.title.trim() ||
                original.content.trim() != currentState.content.trim() ||
                original.tags != currentState.tags ||
                original.emoji != currentState.emoji ||
                original.images != currentState.images ||
                original.audios != currentState.audios ||
                layoutDirty ||
                original.location != currentState.location ||
                original.dateTime != currentState.dateTime ||
                original.songDetails != currentState.songDetails ||
                currentState.isFontDirty ||
                currentState.isThemeDirty ||
                original.isLocked != currentState.isLocked
    }

    private fun toggleBookmark() {
        viewModelScope.launch {
            val currentState = _state.value
            val newBookmarkState = !currentState.isBookmarked
            _state.update { it.copy(isBookmarked = newBookmarkState) }

            existingJournal?.let {
                val updatedJournal = it.copy(
                    isBookmarked = newBookmarkState,
                    updatedAt = System.currentTimeMillis()
                )
                journalRepo.updateJournal(updatedJournal)
                existingJournal = updatedJournal
            }
        }
    }

    private fun toggleLock() {
        viewModelScope.launch {
            val currentState = _state.value
            val newLockState = !currentState.isLocked
            _state.update { it.copy(isLocked = newLockState) }

            existingJournal?.let {
                val updatedJournal = if (newLockState) {
                    it.copy(
                        isLocked = true,
                        cloudId = null,
                        syncedAt = null,
                        updatedAt = System.currentTimeMillis()
                    )
                } else {
                    it.copy(
                        isLocked = false,
                        updatedAt = System.currentTimeMillis()
                    )
                }
                journalRepo.updateJournal(updatedJournal)
                existingJournal = updatedJournal
            }
        }
    }

    private fun toggleArchive() {
        viewModelScope.launch {
            val currentState = _state.value
            val newArchiveState = !currentState.isArchived
            _state.update { it.copy(isArchived = newArchiveState) }

            existingJournal?.let {
                val updatedJournal = it.copy(
                    isArchived = newArchiveState,
                    updatedAt = System.currentTimeMillis()
                )
                journalRepo.updateJournal(updatedJournal)
                existingJournal = updatedJournal
                if (newArchiveState) navigator.navigateBack()
            }
        }
    }

    private fun loadJournal(id: String) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            val journal = withContext(Dispatchers.IO) {
                journalRepo.getJournalById(id)
            }

            if (journal != null) {
                existingJournal = journal
                if (journal.content.isNotBlank()) {
                    hyphenState.setMarkdown(journal.content)
                    plainTextState.setTextAndPlaceCursorAtEnd(journal.content)
                }
                val parsedContent = journal.content
                val isPlus = billingHandler.isPlus.value
                val loadedFont = if (isPlus) journal.font else null
                val loadedFontVariation = if (isPlus) journal.fontVariation else null
                val loadedTheme = if (isPlus) journal.theme else null

                existingJournal = journal.copy(
                    content = parsedContent,
                    font = loadedFont,
                    fontVariation = loadedFontVariation,
                    theme = loadedTheme
                )
                _state.update {
                    it.copy(
                        journalId = journal.id,
                        title = journal.title,
                        content = parsedContent,
                        hasEditorText = parsedContent.isNotBlank(),
                        emoji = journal.emoji,
                        images = journal.images,
                        audios = journal.audios,
                        mediaLayout = journal.mediaLayout,
                        location = journal.location,
                        songDetails = journal.songDetails,
                        tags = journal.tags,
                        createdAt = journal.createdAt,
                        updatedAt = journal.updatedAt,
                        dateTime = journal.dateTime,
                        isBookmarked = journal.isBookmarked,
                        isLocked = journal.isLocked,
                        isArchived = journal.isArchived,
                        isDraft = journal.isDraft,
                        font = loadedFont,
                        fontVariation = loadedFontVariation,
                        initialFont = loadedFont,
                        initialFontVariation = loadedFontVariation,
                        theme = loadedTheme,
                        initialTheme = loadedTheme,
                        deletedAt = journal.deletedAt,
                        syncedAt = journal.syncedAt,
                        cloudId = journal.cloudId,
                        isLoading = false,
                        isDirty = false
                    )
                }
                if (journal.songDetails != null) {
                    healSongPreviewIfNeeded(journal)
                }
            } else {
                _state.update { it.copy(isLoading = false) }
            }
        }
    }

    private fun healSongPreviewIfNeeded(journal: Journal) {
        val details = journal.songDetails ?: return
        viewModelScope.launch {
            val libSongs = songRepo.getLibrarySongs().first()
            val healed = withContext(Dispatchers.IO) {
                healSongMediaFromLibrary(details, libSongs)
            } ?: return@launch

            val updatedJournal = journal.copy(songDetails = healed, updatedAt = System.currentTimeMillis())
            withContext(Dispatchers.IO) {
                journalRepo.updateJournal(updatedJournal)
            }
            if (_state.value.journalId == journal.id) {
                existingJournal = existingJournal?.copy(songDetails = healed)
                _state.update { it.copy(songDetails = healed) }
            }
        }
    }

    /** Resolves legacy/relative local song media paths and backfills missing files from [libSongs]. */
    private fun healSongMediaFromLibrary(
        details: SongDetails,
        libSongs: List<SongDetails>
    ): SongDetails? {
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
            details.copy(
                localPreviewPath = newPreview,
                localThumbnailPath = newArt
            )
        } else null
    }

    suspend fun flushDraftAndWait() {
        saveDraftInternal(_state.value)
    }

    private fun saveDraft(currentState: EditorState) {
        viewModelScope.launch {
            saveDraftInternal(currentState)
        }
    }

    private suspend fun saveDraftInternal(currentState: EditorState) {
            if (existingJournal != null && !existingJournal!!.isDraft) return

            val currentMarkdown = readCurrentContent(currentState)

            if (currentMarkdown.isBlank() && existingJournal?.content?.isNotBlank() == true) {
                return
            }

            val existing = existingJournal
            if (existing != null && !existing.isDraft) {
                val stateWithMarkdown = currentState.copy(content = currentMarkdown)
                if (!isDirtyCheck(stateWithMarkdown)) {
                    _state.update {
                        it.copy(
                            isDirty = false,
                            isDraft = false,
                            initialFont = it.font,
                            initialFontVariation = it.fontVariation,
                            initialTheme = it.theme
                        )
                    }
                    return
                }
            }

            if (currentState.images.any { it.startsWith("content://") } || currentState.processingAudioIds.isNotEmpty()) return

            if (currentState.title.isBlank() &&
                currentMarkdown.isBlank() &&
                currentState.emoji == null &&
                currentState.images.isEmpty() &&
                currentState.audios.isEmpty() &&
                currentState.songDetails == null &&
                currentState.location == null &&
                currentState.tags.isEmpty()
            ) return

            val currentTime = System.currentTimeMillis()
            val isNewEntry = existingJournal == null

            val layoutToPersist = currentState.mediaLayout?.takeUnless {
                isEquivalentToDefault(currentState.images, currentState.audios, currentState.songDetails, currentState.location, it)
            }
            val journalToSave = Journal(
                id = existingJournal?.id ?: "",
                title = currentState.title,
                content = currentMarkdown,
                emoji = currentState.emoji,
                images = currentState.images,
                audios = currentState.audios,
                mediaLayout = layoutToPersist,
                location = currentState.location,
                songDetails = currentState.songDetails,
                tags = currentState.tags,
                createdAt = existingJournal?.createdAt ?: currentTime,
                updatedAt = currentTime,
                dateTime = currentState.dateTime,
                isBookmarked = currentState.isBookmarked,
                isLocked = currentState.isLocked,
                isArchived = currentState.isArchived,
                isDraft = true,
                theme = currentState.theme,
                font = currentState.font,
                fontVariation = currentState.fontVariation
            )

            if (isNewEntry) {
                val newId = journalRepo.insertJournal(journalToSave)
                val savedDraft = journalToSave.copy(id = newId)
                existingJournal = savedDraft
                sessionCreatedAudioPaths.clear()
                _state.update {
                    it.copy(
                        journalId = newId,
                        content = currentMarkdown,
                        hasEditorText = currentMarkdown.isNotBlank(),
                        isDirty = false,
                        isDraft = true
                    )
                }
            } else {
                val imagesToDelete = existingJournal?.images.orEmpty().toSet() - currentState.images.toSet()
                imagesToDelete.forEach { MediaStorageManager.deleteMedia(it) }
                val audiosToDelete = existingJournal?.audios.orEmpty().map { it.path }.toSet() - currentState.audios.map { it.path }.toSet()
                audiosToDelete.forEach { AudioStorageManager.deleteAudio(it) }
                journalRepo.updateJournal(journalToSave)
                existingJournal = journalToSave
                sessionCreatedAudioPaths.clear()
                _state.update {
                    it.copy(
                        content = currentMarkdown,
                        hasEditorText = currentMarkdown.isNotBlank(),
                        isDirty = false
                    )
                }
            }
    }

    private fun saveJournal() {
        viewModelScope.launch {
            if (_state.value.processingMediaPaths.any { it.startsWith("content://") } || _state.value.processingAudioIds.isNotEmpty()) {
                _state.first { current -> current.processingMediaPaths.none { it.startsWith("content://") } && current.processingAudioIds.isEmpty() }
            }
            val currentState = _state.value
            val currentTime = System.currentTimeMillis()
            val currentMarkdown = readCurrentContent(currentState)

            val existing = existingJournal
            if (existing != null && !existing.isDraft) {
                val stateWithMarkdown = currentState.copy(content = currentMarkdown)
                if (!isDirtyCheck(stateWithMarkdown)) {
                    _state.update {
                        it.copy(
                            isDirty = false,
                            isDraft = false,
                            initialFont = it.font,
                            initialFontVariation = it.fontVariation,
                            initialTheme = it.theme
                        )
                    }
                    return@launch
                }
            }

            val layoutToPersist = currentState.mediaLayout?.takeUnless {
                isEquivalentToDefault(currentState.images, currentState.audios, currentState.songDetails, currentState.location, it)
            }
            val journalToSave = Journal(
                id = existingJournal?.id ?: "",
                title = currentState.title,
                content = currentMarkdown,
                emoji = currentState.emoji,
                images = currentState.images,
                audios = currentState.audios,
                mediaLayout = layoutToPersist,
                location = currentState.location,
                songDetails = currentState.songDetails,
                tags = currentState.tags,
                createdAt = existingJournal?.createdAt ?: currentTime,
                updatedAt = currentTime,
                dateTime = currentState.dateTime,
                isBookmarked = currentState.isBookmarked,
                isLocked = currentState.isLocked,
                isArchived = currentState.isArchived,
                isDraft = false,
                theme = currentState.theme,
                font = currentState.font,
                fontVariation = currentState.fontVariation,
                syncedAt = if (currentState.isLocked) null else existingJournal?.syncedAt,
                cloudId = if (currentState.isLocked) null else existingJournal?.cloudId
            )

            if (existingJournal != null) {
                val audiosToDelete = existingJournal?.audios.orEmpty().map { it.path }.toSet() - currentState.audios.map { it.path }.toSet()
                audiosToDelete.forEach { AudioStorageManager.deleteAudio(it) }
                journalRepo.updateJournal(journalToSave)
                existingJournal = journalToSave
            } else {
                val newId = journalRepo.insertJournal(journalToSave)
                existingJournal = journalToSave.copy(id = newId)
                _state.update { it.copy(journalId = newId) }
            }
            sessionCreatedAudioPaths.clear()

            _state.update {
                it.copy(
                    content = currentMarkdown,
                    hasEditorText = currentMarkdown.isNotBlank(),
                    isDirty = false,
                    isDraft = false,
                    initialFont = it.font,
                    initialFontVariation = it.fontVariation,
                    initialTheme = it.theme
                )
            }
        }
    }

    private fun deleteJournal() {
        viewModelScope.launch {
            existingJournal?.let { journal ->
                journalRepo.softDeleteJournal(journal.id)
            }
            navigator.navigateBack()
        }
    }

    private fun restoreJournal() {
        viewModelScope.launch {
            existingJournal?.let { journal ->
                journalRepo.restoreJournal(journal.id)
            }
            navigator.navigateBack()
        }
    }

    fun fetchSongDetails(url: String) {
        viewModelScope.launch {
            val trimmedUrl = url.trim()
            if (trimmedUrl.isBlank()) {
                _uiEvent.send("Link cannot be empty")
                return@launch
            }
            if (!Patterns.WEB_URL.matcher(trimmedUrl).matches()) {
                _uiEvent.send("Invalid URL format")
                return@launch
            }
            _state.update { it.copy(isFetchingSong = true, songFetchProgress = SongFetchProgress(1, 4, "Resolving song link…")) }
            songRepo.fetchSongDetailsWithProgress(trimmedUrl).collect { event ->
                when (event) {
                    is SongFetchEvent.Progress -> {
                        _state.update { it.copy(songFetchProgress = SongFetchProgress(event.step, event.totalSteps, event.label)) }
                    }
                    is SongFetchEvent.Success -> {
                        _state.update {
                            it.copy(
                                isFetchingSong = false,
                                songFetchProgress = null,
                                pendingStagedSong = event.details,
                                clipTrimmerSong = event.details
                            )
                        }
                    }
                    is SongFetchEvent.Error -> {
                        val error = event.exception
                        val msg = if (error.message?.contains("restricted") == true) {
                            "Internet access is restricted in settings"
                        } else {
                            "Failed to fetch song details"
                        }
                        _state.update {
                            it.copy(
                                isFetchingSong = false,
                                songFetchProgress = SongFetchProgress(0, 4, msg, isError = true, errorMessage = msg)
                            )
                        }
                        _uiEvent.send(msg)
                    }
                }
            }
        }
    }

    fun attachLocalSong(uri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(isFetchingSong = true, songFetchProgress = SongFetchProgress(1, 2, "Importing audio file…")) }
            songRepo.attachLocalAudioWithProgress(uri).collect { event ->
                when (event) {
                    is SongFetchEvent.Progress -> {
                        _state.update { it.copy(songFetchProgress = SongFetchProgress(event.step, event.totalSteps, event.label)) }
                    }
                    is SongFetchEvent.Success -> {
                        _state.update {
                            it.copy(
                                isFetchingSong = false,
                                songFetchProgress = null,
                                pendingStagedSong = event.details,
                                clipTrimmerSong = event.details
                            )
                        }
                    }
                    is SongFetchEvent.Error -> {
                        val msg = "Failed to attach audio: ${event.exception.message ?: "Unknown error"}"
                        _state.update {
                            it.copy(
                                isFetchingSong = false,
                                songFetchProgress = SongFetchProgress(0, 2, msg, isError = true, errorMessage = msg)
                            )
                        }
                        _uiEvent.send(msg)
                    }
                }
            }
        }
    }

    private fun saveClip(startMs: Long, endMs: Long?, songDetails: SongDetails? = null) {
        val currentSong = songDetails ?: _state.value.clipTrimmerSong ?: _state.value.pendingStagedSong ?: _state.value.songDetails ?: return
        val updatedSong = currentSong.copy(clipStartMs = startMs, clipEndMs = endMs)
        updateState { it.copy(songDetails = updatedSong, clipTrimmerSong = null, pendingStagedSong = null) }
    }

    private fun discardChanges() {
        val existingAudioPaths = existingJournal?.audios.orEmpty().map { it.path }.toSet()
        val toDelete = sessionCreatedAudioPaths - existingAudioPaths
        toDelete.forEach { AudioStorageManager.deleteAudio(it) }
        sessionCreatedAudioPaths.clear()
    }

    override fun onCleared() {
        super.onCleared()
        if (_state.value.isDirty && !_state.value.isDraft) {
            discardChanges()
        }
    }
}