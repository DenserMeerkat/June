package com.denser.june.presentation.screens.editor

import android.content.Context
import androidx.compose.foundation.text.input.*
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.*
import com.denser.june.core.domain.billing.BillingHandler
import com.denser.june.core.domain.model.*
import com.denser.june.core.domain.model.enums.*
import com.denser.june.core.domain.preferences.JournalPreferences
import com.denser.june.core.domain.repository.*
import com.denser.june.core.utils.getTodayAtMidnight
import com.denser.hyphen.model.TriggerConfig
import com.denser.hyphen.state.HyphenTextState
import com.denser.june.playback.*
import com.denser.june.presentation.navigation.*
import com.denser.june.presentation.screens.editor.state.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import kotlin.math.abs

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class EditorVM(
    initialRoute: Route.Editor? = null,
    private val context: Context,
    private val journalRepo: JournalRepository,
    private val journalPrefs: JournalPreferences,
    private val songRepo: SongRepository,
    private val navigator: AppNavigator,
    private val billingHandler: BillingHandler,
    private val playbackController: PlaybackController
) : ViewModel() {

    private val journalId = initialRoute?.journalId

    val hyphenState = HyphenTextState(
        initialText = initialRoute?.initialContent ?: "",
        initialTriggerConfigs = listOf(
            TriggerConfig(trigger = "@", scheme = "person"),
            TriggerConfig(trigger = "#", scheme = "topic")
        )
    )
    val plainTextState = TextFieldState(initialText = initialRoute?.initialContent ?: "")

    private val history = EditorHistory()
    private val persistence = EditorPersistence(context, journalRepo)
    private val media = EditorMedia(context, viewModelScope, journalPrefs)
    private val _uiEvent = Channel<String>(capacity = Channel.BUFFERED)
    val uiEvent = _uiEvent.receiveAsFlow()
    private val songs = EditorSongs(context, viewModelScope, songRepo, journalRepo) { _uiEvent.trySend(it) }
    private val saveMutex = Mutex()

    private var isRestoringHistory = false
    private var styleModifiedByUser = false
    private var preStyleSnapshot: EditorSnapshot? = null
    private var lastPlainBody = BodySnapshot.PlainText(
        initialRoute?.initialContent ?: "",
        TextRange((initialRoute?.initialContent ?: "").length)
    )
    private var searchTagsJob: Job? = null
    private var loadJournalJob: Job? = null
    private var inFlightSwitchId: String? = null

    private val _state = MutableStateFlow(
        run {
            val initialTitle = initialRoute?.initialTitle ?: ""
            val initialContent = initialRoute?.initialContent ?: ""
            val initialEmoji = initialRoute?.initialEmoji
            EditorState(
                journalId = journalId,
                title = initialTitle,
                content = initialContent,
                hasEditorText = initialContent.isNotBlank(),
                emoji = initialEmoji,
                dateTime = initialRoute?.initialDate ?: getTodayAtMidnight(),
                tags = initialRoute?.initialTags ?: emptyList(),
                isDraft = true,
                isLoading = journalId != null,
                isDirty = initialTitle.isNotBlank() ||
                    initialContent.isNotBlank() ||
                    initialEmoji != null ||
                    initialRoute?.initialTags?.isNotEmpty() == true
            )
        }
    )
    val state = _state.asStateFlow()

    private val _saveTrigger = MutableSharedFlow<Unit>(
        replay = 0,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    init {
        hyphenState.historyEnabled = false
        hyphenState.onCheckpoint = { preEditHyphen, force ->
            if (!isRestoringHistory && !_state.value.isLoading && !_state.value.isReadMode) {
                recordCheckpoint(captureSnapshot(BodySnapshot.RichText(preEditHyphen)), force)
            }
        }
        hyphenState.onUndo = { onAction(EditorAction.Undo) }
        hyphenState.onRedo = { onAction(EditorAction.Redo) }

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
                Triple(startDay, format, markdown) to Triple(capitalization, direction, toolbarConfig)
            }.collect { (first, second) ->
                val (startDay, format, markdown) = first
                val (capitalization, direction, toolbarConfig) = second
                val prevMarkdown = _state.value.isMarkdownEnabled
                if (prevMarkdown != markdown && !_state.value.isLoading) {
                    val currentContent = readCurrentContent(_state.value)
                    syncBuffersForMode(markdown, currentContent)
                }
                _state.update {
                    it.copy(
                        startOfWeek = startDay,
                        timeFormat = format,
                        isMarkdownEnabled = markdown,
                        isKeyboardCapitalizationEnabled = capitalization,
                        editorLayoutDirection = direction,
                        editorToolbarConfig = toolbarConfig
                    )
                }
            }
        }

        viewModelScope.launch {
            _state
                .map { s ->
                    if (s.journalId.isNullOrBlank() || s.isDraft || s.isDeleted) {
                        null
                    } else {
                        AdjacentQueryKey(s.journalId, s.dateTime, s.createdAt, s.isLocked)
                    }
                }
                .distinctUntilChanged()
                .flatMapLatest { key ->
                    if (key == null) {
                        flowOf(null to null)
                    } else {
                        combine(
                            journalRepo.observePreviousJournalId(key.id, key.dateTime, key.createdAt, key.isLocked),
                            journalRepo.observeNextJournalId(key.id, key.dateTime, key.createdAt, key.isLocked)
                        ) { prev, next -> prev to next }
                    }
                }
                .collect { (prev, next) ->
                    _state.update {
                        if (it.previousJournalId == prev && it.nextJournalId == next) it
                        else it.copy(previousJournalId = prev, nextJournalId = next)
                    }
                }
        }

        viewModelScope.launch {
            _saveTrigger.debounce(5000L).collect {
                saveDraftInternal()
            }
        }

        viewModelScope.launch {
            journalRepo.observeTagMetadata().collect { tags ->
                _state.update { it.copy(availableTags = tags) }
            }
        }

        viewModelScope.launch {
            billingHandler.isPlus.collect { isPlus ->
                val existing = persistence.existingJournal ?: return@collect
                if (isPlus && !styleModifiedByUser && !_state.value.isLoading) {
                    _state.update {
                        it.copy(
                            font = existing.font,
                            fontVariation = existing.fontVariation,
                            theme = existing.theme,
                            initialFont = existing.font,
                            initialFontVariation = existing.fontVariation,
                            initialTheme = existing.theme
                        )
                    }
                }
            }
        }

        if (journalId != null) {
            loadJournal(journalId)
        }
    }

    fun loadUnimportedSongs() {
        songs.loadUnimportedSongs(
            getActiveSong = { _state.value.songDetails },
            onUpdate = { libSongs, unimported, healed ->
                if (healed != null) {
                    persistence.updateBaselineSong(healed)
                }
                _state.update { current ->
                    current.copy(
                        librarySongs = libSongs,
                        unimportedJournalSongs = unimported,
                        songDetails = healed ?: current.songDetails
                    )
                }
            }
        )
    }

    fun onAction(action: EditorAction) {
        if (_state.value.isReadMode && isMutatingAction(action)) return

        when (action) {
            is EditorAction.ChangeTitle -> {
                val current = _state.value
                if (current.title == action.title) return
                recordCheckpoint(captureSnapshot(), isDiscreteBoundary(current.title, action.title))
                updateDirtyState { it.copy(title = action.title) }
            }
            is EditorAction.OnPlainTextChanged -> handlePlainTextChanged(action.text, action.selection)
            is EditorAction.MarkContentDirty -> markContentDirty(action.hasText)
            is EditorAction.SyncContentFromEditor -> syncContentFromEditor()
            is EditorAction.ChangeEmoji -> {
                if (_state.value.emoji == action.emoji) return
                recordCheckpoint(captureSnapshot(), true)
                updateDirtyState { it.copy(emoji = action.emoji) }
            }
            is EditorAction.ChangeDateTime -> {
                if (_state.value.dateTime == action.dateTime) return
                recordCheckpoint(captureSnapshot(), true)
                updateDirtyState { it.copy(dateTime = action.dateTime) }
            }

            is EditorAction.Undo -> applyHistoryStep(isUndo = true, itemsOnly = false)
            is EditorAction.Redo -> applyHistoryStep(isUndo = false, itemsOnly = false)
            is EditorAction.UndoItems -> applyHistoryStep(isUndo = true, itemsOnly = true)
            is EditorAction.RedoItems -> applyHistoryStep(isUndo = false, itemsOnly = true)
            is EditorAction.EnterEditMode -> {
                if (_state.value.isReadMode && !_state.value.isDeleted) {
                    _state.update { it.copy(isReadMode = false, enteredEditFromRead = true) }
                }
            }
            is EditorAction.ExitEditToRead -> {
                if (_state.value.showEditDoneButton) {
                    _state.update { it.copy(isReadMode = true, enteredEditFromRead = false) }
                }
            }
            is EditorAction.UpdateToolbarConfig -> {
                viewModelScope.launch { journalPrefs.setEditorToolbarConfig(action.config) }
            }
            EditorAction.ResetToolbarConfig -> {
                viewModelScope.launch { journalPrefs.setEditorToolbarConfig(EditorToolbarConfig.DEFAULT) }
            }
            is EditorAction.BeginStyleCustomization -> {
                if (preStyleSnapshot == null) {
                    preStyleSnapshot = captureSnapshot()
                }
            }
            is EditorAction.CommitStyleCustomization -> {
                val before = preStyleSnapshot
                preStyleSnapshot = null
                if (before != null) {
                    val cur = _state.value
                    if (before.font != cur.font || before.fontVariation != cur.fontVariation || before.theme != cur.theme) {
                        recordCheckpoint(before, true)
                    }
                }
            }

            is EditorAction.ImportMedia -> handleImportMedia(action)
            is EditorAction.RemoveImage -> {
                recordCheckpoint(captureSnapshot(), true, HistoryScope.Items)
                persistence.markMediaRemoved(action.uri)
                updateDirtyState {
                    it.copy(
                        images = it.images - action.uri,
                        processingMediaPaths = it.processingMediaPaths - action.uri,
                        mediaLayout = pruneRemovedMedia(it.mediaLayout, action.uri)
                    )
                }
            }
            is EditorAction.UpdateMediaLayout -> updateMediaLayout(action.layout)
            is EditorAction.Refresh -> updateDirtyState { it }

            is EditorAction.UpdateTags -> {
                if (_state.value.tags == action.tags) return
                recordCheckpoint(captureSnapshot(), true)
                updateDirtyState { it.copy(tags = action.tags) }
            }
            is EditorAction.SearchTags -> searchTags(action.query)
            is EditorAction.SaveTagCustomization -> saveTagCustomization(action)

            is EditorAction.SetJournalFont -> {
                styleModifiedByUser = true
                updateDirtyState { it.copy(font = action.fontName, fontVariation = action.variation) }
            }
            is EditorAction.SetJournalTheme -> {
                styleModifiedByUser = true
                updateDirtyState { it.copy(theme = action.theme) }
            }

            is EditorAction.FetchSong -> songs.fetchSongDetails(
                url = action.url,
                onProgress = { p -> _state.update { it.copy(isFetchingSong = true, songFetchProgress = p) } },
                onSuccess = { details -> _state.update { it.copy(isFetchingSong = false, songFetchProgress = null, clipTrimmerSong = details) } },
                onError = { p -> _state.update { it.copy(isFetchingSong = false, songFetchProgress = p) } }
            )
            is EditorAction.AttachLocalSong -> songs.attachLocalSong(
                uri = action.uri,
                onProgress = { p -> _state.update { it.copy(isFetchingSong = true, songFetchProgress = p) } },
                onSuccess = { details -> _state.update { it.copy(isFetchingSong = false, songFetchProgress = null, clipTrimmerSong = details) } },
                onError = { p -> _state.update { it.copy(isFetchingSong = false, songFetchProgress = p) } }
            )
            is EditorAction.SelectLibrarySong -> _state.update { it.copy(clipTrimmerSong = action.song) }
            is EditorAction.RemoveLibrarySong -> songs.removeFromLibrary(action.song)
            is EditorAction.AddSongToLibrary -> songs.addToLibrary(
                song = action.song,
                onSetImporting = ::updateImportingKeys,
                onActiveUpdated = ::syncActiveSongFromLibrary
            )
            is EditorAction.AddAllSongsToLibrary -> songs.addAllToLibrary(
                songs = action.songs,
                onSetImporting = ::updateImportingKeys,
                onActiveUpdated = ::syncActiveSongFromLibrary
            )
            is EditorAction.SaveLibrarySongMeta -> songs.updateLibrarySongMeta(action.original, action.updated) {
                val currentSong = _state.value.songDetails
                if (currentSong?.localPreviewPath != null && currentSong.localPreviewPath == action.original.localPreviewPath) {
                    recordCheckpoint(captureSnapshot(), true, HistoryScope.Items)
                    updateDirtyState { state ->
                        val existing = state.songDetails ?: return@updateDirtyState state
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
            is EditorAction.OpenClipTrimmer -> _state.update { it.copy(clipTrimmerSong = action.songDetails) }
            is EditorAction.DismissClipTrimmer -> _state.update { it.copy(clipTrimmerSong = null) }
            is EditorAction.OpenJournalSongEdit -> _state.update { it.copy(journalEditSongPending = true) }
            is EditorAction.DismissJournalSongEdit -> _state.update { it.copy(journalEditSongPending = false) }
            is EditorAction.SaveJournalSongMeta -> {
                if (_state.value.songDetails == action.updated) return
                recordCheckpoint(captureSnapshot(), true, HistoryScope.Items)
                updateDirtyState { it.copy(songDetails = action.updated) }
            }
            is EditorAction.SaveClip -> saveClip(action.startMs, action.endMs, action.songDetails)
            is EditorAction.RemoveSong -> {
                if (_state.value.songDetails == null) return
                recordCheckpoint(captureSnapshot(), true, HistoryScope.Items)
                playbackController.stopIfPlayingJournalSong(_state.value.journalId)
                updateDirtyState { it.copy(songDetails = null, mediaLayout = pruneRemovedSong(it.mediaLayout)) }
            }

            is EditorAction.SetLocation -> {
                if (_state.value.location == action.location) return
                recordCheckpoint(captureSnapshot(), true, HistoryScope.Items)
                updateDirtyState { it.copy(location = action.location) }
            }
            is EditorAction.RemoveLocation -> {
                if (_state.value.location == null) return
                recordCheckpoint(captureSnapshot(), true, HistoryScope.Items)
                updateDirtyState { it.copy(location = null, mediaLayout = pruneRemovedLocation(it.mediaLayout)) }
            }

            is EditorAction.AddAudio -> {
                recordCheckpoint(captureSnapshot(), true, HistoryScope.Items)
                persistence.trackCreatedAudio(action.audio.path)
                updateDirtyState { it.copy(audios = it.audios + action.audio) }
            }
            is EditorAction.ImportAudio -> handleImportAudio(action)
            is EditorAction.RemoveAudio -> removeAudio(action.id)
            is EditorAction.UpdateAudioTitle -> {
                val target = _state.value.audios.firstOrNull { it.id == action.id } ?: return
                val nextTitle = action.title.trim().takeIf { it.isNotBlank() }
                if (target.title == nextTitle) return
                recordCheckpoint(captureSnapshot(), true, HistoryScope.Items)
                updateDirtyState { state ->
                    state.copy(audios = state.audios.map { if (it.id == action.id) it.copy(title = nextTitle) else it })
                }
            }
            is EditorAction.ReorderAudios -> {
                if (_state.value.audios == action.audios) return
                recordCheckpoint(captureSnapshot(), true, HistoryScope.Items)
                updateDirtyState {
                    it.copy(
                        audios = action.audios,
                        mediaLayout = applyAudioOrder(it.mediaLayout, action.audios.map { a -> a.id })
                    )
                }
            }

            is EditorAction.ToggleBookmark -> toggleBookmark()
            is EditorAction.ToggleLock -> toggleLock()
            is EditorAction.SaveJournal -> saveJournal(action.onComplete, action.stripPlusStyling)
            is EditorAction.DiscardChanges -> persistence.discardUnsavedFiles(_state.value.images)
            is EditorAction.NavigateBack -> {
                viewModelScope.launch {
                    if (_state.value.isDraft && _state.value.isDirty) {
                        saveDraftInternal()
                    }
                    navigator.navigateBack()
                }
            }
            is EditorAction.OpenPreviousJournal -> switchAdjacentJournal(_state.value.previousJournalId)
            is EditorAction.OpenNextJournal -> switchAdjacentJournal(_state.value.nextJournalId)
            is EditorAction.DeleteJournal -> viewModelScope.launch {
                persistence.softDelete()
                navigator.navigateBack()
            }
            is EditorAction.RestoreJournal -> viewModelScope.launch {
                persistence.restore()
                navigator.navigateBack()
            }
        }
    }

    suspend fun flushDraftAndWait() {
        saveDraftInternal()
    }

    private fun handleImportMedia(action: EditorAction.ImportMedia) {
        if (action.uris.isEmpty()) return
        recordCheckpoint(captureSnapshot(), true, HistoryScope.Items)
        media.importMedia(
            uris = action.uris,
            isVideoHint = action.isVideoHint,
            onStart = { tempKey ->
                _state.update { current ->
                    current.copy(
                        images = current.images + tempKey,
                        processingMediaPaths = current.processingMediaPaths + tempKey,
                        isDirty = true
                    ).withHistoryFlags()
                }
            },
            onReplaced = { tempKey, persistedPath ->
                persistence.trackCreatedMedia(persistedPath)
                history.replaceMediaKey(tempKey, persistedPath)
                val wasStillPresent = tempKey in _state.value.images
                if (!wasStillPresent) {
                    persistence.markMediaRemoved(persistedPath)
                }
                _state.update { current ->
                    val newProcessing = current.processingMediaPaths.toMutableSet().apply {
                        if (remove(tempKey)) add(persistedPath)
                    }
                    current.copy(
                        images = current.images.map { if (it == tempKey) persistedPath else it },
                        processingMediaPaths = newProcessing,
                        mediaLayout = replaceMediaKey(current.mediaLayout, tempKey, persistedPath)
                    ).withDirtyAndHistory()
                }
                if (!wasStillPresent) {
                    persistence.pruneUnreferencedDeletes(_state.value, history)
                }
                if (_state.value.isDraft && _state.value.isDirty) _saveTrigger.tryEmit(Unit)
            },
            onProcessingFinished = { persistedPath ->
                _state.update { it.copy(processingMediaPaths = it.processingMediaPaths - persistedPath) }
                if (_state.value.isDraft && _state.value.isDirty) _saveTrigger.tryEmit(Unit)
            },
            onFailed = { tempKey ->
                history.pruneFailedMedia(tempKey)
                var dropSnapshot: EditorSnapshot? = null
                _state.update { current ->
                    val next = current.copy(
                        images = current.images - tempKey,
                        processingMediaPaths = current.processingMediaPaths - tempKey,
                        mediaLayout = pruneRemovedMedia(current.mediaLayout, tempKey)
                    )
                    dropSnapshot = captureSnapshotFrom(next)
                    next.withDirtyAndHistory()
                }
                syncTrailingNoOp(dropSnapshot)
            }
        )
    }

    private fun handleImportAudio(action: EditorAction.ImportAudio) {
        recordCheckpoint(captureSnapshot(), true, HistoryScope.Items)
        media.importAudio(
            uri = action.uri,
            placeholder = action.placeholderAudio,
            onStart = { placeholder ->
                _state.update { current ->
                    current.copy(
                        audios = current.audios + placeholder,
                        processingAudioIds = current.processingAudioIds + placeholder.id,
                        isDirty = true
                    ).withHistoryFlags()
                }
            },
            onSuccess = { tempId, resolved ->
                persistence.trackCreatedAudio(resolved.path)
                history.replaceAudioId(tempId, resolved)
                val wasStillPresent = _state.value.audios.any { it.id == tempId }
                if (!wasStillPresent) {
                    persistence.markAudioRemoved(resolved.path)
                }
                _state.update { current ->
                    val existingTitle = current.audios.firstOrNull { it.id == tempId }?.title
                    val mergedAudio = if (existingTitle != null && existingTitle != action.placeholderAudio.title) {
                        resolved.copy(title = existingTitle)
                    } else {
                        resolved
                    }
                    current.copy(
                        audios = current.audios.map { if (it.id == tempId) mergedAudio else it },
                        processingAudioIds = current.processingAudioIds - tempId,
                        mediaLayout = replaceAudioId(current.mediaLayout, tempId, mergedAudio.id)
                    ).withDirtyAndHistory()
                }
                if (!wasStillPresent) {
                    persistence.pruneUnreferencedDeletes(_state.value, history)
                }
                if (_state.value.isDraft && _state.value.isDirty) _saveTrigger.tryEmit(Unit)
            },
            onFailed = { tempId ->
                history.pruneFailedAudio(tempId)
                var dropSnapshot: EditorSnapshot? = null
                _state.update { current ->
                    val next = current.copy(
                        audios = current.audios.filterNot { it.id == tempId },
                        processingAudioIds = current.processingAudioIds - tempId,
                        mediaLayout = pruneRemovedAudio(current.mediaLayout, tempId)
                    )
                    dropSnapshot = captureSnapshotFrom(next)
                    next.withDirtyAndHistory()
                }
                syncTrailingNoOp(dropSnapshot)
                _uiEvent.trySend("Failed to import audio")
            }
        )
    }

    private fun removeAudio(id: String) {
        val target = _state.value.audios.firstOrNull { it.id == id } ?: return
        recordCheckpoint(captureSnapshot(), true, HistoryScope.Items)
        playbackController.stopIfPlaying(setOf(PlaybackIds.audioId(target.id, target.path)))
        persistence.markAudioRemoved(target.path)
        updateDirtyState {
            it.copy(
                audios = it.audios.filterNot { a -> a.id == id },
                processingAudioIds = it.processingAudioIds - id,
                mediaLayout = pruneRemovedAudio(it.mediaLayout, id)
            )
        }
    }

    private fun updateMediaLayout(layout: List<MediaLayoutBlock>?) {
        val current = _state.value
        val sanitized = layout?.ifEmpty { null }
        val currentCanon = canonicalForComparison(
            current.images, current.audios, current.songDetails, current.location, current.mediaLayout
        )
        val nextCanon = canonicalForComparison(
            current.images, current.audios, current.songDetails, current.location, sanitized
        )
        if (currentCanon == nextCanon) return
        val normalized = sanitized?.takeUnless {
            isEquivalentToDefault(current.images, current.audios, current.songDetails, current.location, it)
        }
        recordCheckpoint(captureSnapshot(), true, HistoryScope.Items)
        updateDirtyState { state ->
            val reorderedAudios = if (normalized != null && state.audios.size > 1) {
                val resolved = reconcileMediaLayout(state.images, state.audios, state.songDetails, state.location, normalized)
                val audioById = state.audios.associateBy { it.id }
                flattenAudioIds(resolved).mapNotNull { audioById[it] }
                    .takeIf { it.size == state.audios.size } ?: state.audios
            } else state.audios
            state.copy(mediaLayout = normalized, audios = reorderedAudios)
        }
    }

    private fun handlePlainTextChanged(newText: String, selection: TextRange) {
        if (isRestoringHistory || _state.value.isLoading || _state.value.isReadMode) return
        val prev = lastPlainBody
        if (newText != prev.text) {
            recordCheckpoint(captureSnapshot(prev), isDiscreteBoundary(prev.text, newText))
            lastPlainBody = BodySnapshot.PlainText(newText, selection)
            markContentDirty(newText.isNotBlank())
        } else {
            lastPlainBody = prev.copy(selection = selection)
        }
    }

    private fun applyHistoryStep(isUndo: Boolean, itemsOnly: Boolean) {
        if (_state.value.isReadMode || _state.value.isLoading) return
        val current = captureSnapshot()
        val target = (if (isUndo) history.undo(current, itemsOnly) else history.redo(current, itemsOnly)) ?: return

        val prevImages = _state.value.images
        val prevAudios = _state.value.audios
        val prevSong = _state.value.songDetails

        (prevImages - target.images.toSet()).forEach(persistence::markMediaRemoved)
        prevAudios
            .filter { old -> target.audios.none { it.path == old.path } }
            .forEach { persistence.markAudioRemoved(it.path) }

        isRestoringHistory = true
        try {
            when (val body = target.body) {
                is BodySnapshot.RichText -> {
                    hyphenState.restore(body.hyphen)
                    val md = hyphenState.toMarkdown()
                    if (plainTextState.text.toString() != md) {
                        plainTextState.setTextAndPlaceCursorAtEnd(md)
                    }
                    lastPlainBody = BodySnapshot.PlainText(md, plainTextState.selection)
                }
                is BodySnapshot.PlainText -> {
                    plainTextState.edit {
                        replace(0, length, body.text)
                        val maxLen = length
                        selection = TextRange(
                            body.selection.start.coerceIn(0, maxLen),
                            body.selection.end.coerceIn(0, maxLen)
                        )
                    }
                    lastPlainBody = body
                    if (_state.value.isMarkdownEnabled) {
                        hyphenState.setMarkdown(body.text)
                    }
                }
            }
        } finally {
            isRestoringHistory = false
        }

        val removedAudioTrackIds = prevAudios
            .filter { old -> target.audios.none { it.id == old.id } }
            .map { PlaybackIds.audioId(it.id, it.path) }
            .toSet()
        if (removedAudioTrackIds.isNotEmpty()) {
            playbackController.stopIfPlaying(removedAudioTrackIds)
        }
        val songChanged = prevSong != null && (
            target.songDetails == null ||
                prevSong.localPreviewPath != target.songDetails.localPreviewPath ||
                prevSong.previewUrl != target.songDetails.previewUrl
        )
        if (songChanged) {
            playbackController.stopIfPlayingJournalSong(_state.value.journalId)
        }

        _state.update { state ->
            val restoredContent = readCurrentContent(state)
            val updated = state.copy(
                title = target.title,
                content = restoredContent,
                hasEditorText = restoredContent.isNotBlank(),
                emoji = target.emoji,
                dateTime = target.dateTime,
                tags = target.tags,
                images = target.images,
                audios = target.audios,
                songDetails = target.songDetails,
                location = target.location,
                mediaLayout = target.mediaLayout,
                font = target.font,
                fontVariation = target.fontVariation,
                theme = target.theme
            ).withDirtyAndHistory(restoredContent)
            if (updated.isDirty && updated.isDraft) _saveTrigger.tryEmit(Unit)
            updated
        }
    }

    private fun recordCheckpoint(
        snapshot: EditorSnapshot,
        force: Boolean,
        scope: HistoryScope = HistoryScope.Editor
    ) {
        val evicted = history.record(snapshot, force, scope)
        if (evicted.isNotEmpty()) {
            persistence.pruneUnreferencedDeletes(_state.value, history)
        }
        _state.update { it.withHistoryFlags() }
    }

    private fun captureSnapshot(bodyOverride: BodySnapshot? = null): EditorSnapshot =
        captureSnapshotFrom(_state.value, bodyOverride)

    private fun captureSnapshotFrom(cur: EditorState, bodyOverride: BodySnapshot? = null): EditorSnapshot {
        val body = bodyOverride ?: if (cur.isMarkdownEnabled) {
            BodySnapshot.RichText(hyphenState.snapshot())
        } else {
            BodySnapshot.PlainText(plainTextState.text.toString(), plainTextState.selection)
        }
        return EditorSnapshot(
            title = cur.title,
            body = body,
            emoji = cur.emoji,
            dateTime = cur.dateTime,
            tags = cur.tags,
            images = cur.images,
            audios = cur.audios,
            songDetails = cur.songDetails,
            location = cur.location,
            mediaLayout = cur.mediaLayout,
            font = cur.font,
            fontVariation = cur.fontVariation,
            theme = cur.theme
        )
    }

    private fun markContentDirty(hasText: Boolean) {
        val current = _state.value
        if (current.isLoading || current.isReadMode) return
        val existing = persistence.existingJournal
        if (!current.isDirty && existing != null && !current.isDraft) {
            if (readCurrentContent(current).trim() == existing.content.trim()) {
                if (current.hasEditorText != hasText) {
                    _state.update { it.copy(hasEditorText = hasText) }
                }
                return
            }
        }
        if (current.isDraft) _saveTrigger.tryEmit(Unit)
        if (current.isDirty &&
            current.hasEditorText == hasText &&
            current.canUndo == history.canUndo &&
            current.canRedo == history.canRedo &&
            current.canUndoItems == history.canUndoItems &&
            current.canRedoItems == history.canRedoItems
        ) return
        _state.update {
            it.copy(
                isDirty = true,
                hasEditorText = hasText
            ).withHistoryFlags()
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
            _state.update { it.copy(content = latest, hasEditorText = latest.isNotBlank()) }
        }
    }

    private fun syncBuffersForMode(markdownEnabled: Boolean, content: String) {
        isRestoringHistory = true
        try {
            if (markdownEnabled) {
                if (hyphenState.toMarkdown() != content) {
                    hyphenState.setMarkdown(content)
                }
            } else {
                if (plainTextState.text.toString() != content) {
                    plainTextState.setTextAndPlaceCursorAtEnd(content)
                }
                lastPlainBody = BodySnapshot.PlainText(content, plainTextState.selection)
            }
        } finally {
            isRestoringHistory = false
        }
    }

    private fun EditorState.withHistoryFlags(): EditorState =
        if (canUndo == history.canUndo &&
            canRedo == history.canRedo &&
            canUndoItems == history.canUndoItems &&
            canRedoItems == history.canRedoItems
        ) this
        else copy(
            canUndo = history.canUndo,
            canRedo = history.canRedo,
            canUndoItems = history.canUndoItems,
            canRedoItems = history.canRedoItems
        )

    private fun EditorState.withDirtyAndHistory(contentOverride: String? = null): EditorState {
        val dirty = persistence.isDirty(this, contentOverride ?: readCurrentContent(this))
        return copy(isDirty = dirty).withHistoryFlags()
    }

    private fun syncTrailingNoOp(snapshot: EditorSnapshot?) {
        if (snapshot != null && history.dropTrailingNoOp(snapshot)) {
            _state.update { it.withHistoryFlags() }
        }
    }

    private fun updateDirtyState(update: (EditorState) -> EditorState) {
        _state.update { current ->
            val next = update(current).withDirtyAndHistory()
            if (next.isDirty && next.isDraft) _saveTrigger.tryEmit(Unit)
            next
        }
    }

    private fun saveClip(startMs: Long, endMs: Long?, songDetails: SongDetails?) {
        val currentSong = songDetails ?: _state.value.clipTrimmerSong ?: _state.value.songDetails ?: return
        val updatedSong = currentSong.copy(clipStartMs = startMs, clipEndMs = endMs)
        if (_state.value.songDetails == updatedSong) {
            _state.update { it.copy(clipTrimmerSong = null) }
            return
        }
        recordCheckpoint(captureSnapshot(), true, HistoryScope.Items)
        updateDirtyState { it.copy(songDetails = updatedSong, clipTrimmerSong = null) }
    }

    private fun updateImportingKeys(keys: Set<String>, add: Boolean) {
        _state.update {
            it.copy(importingSongKeys = if (add) it.importingSongKeys + keys else it.importingSongKeys - keys)
        }
    }

    private fun syncActiveSongFromLibrary(updated: SongDetails) {
        val active = _state.value.songDetails ?: return
        if (active.title.trim().equals(updated.title.trim(), ignoreCase = true) &&
            active.artistName.trim().equals(updated.artistName.trim(), ignoreCase = true)
        ) {
            val merged = updated.copy(
                clipStartMs = active.clipStartMs,
                clipEndMs = active.clipEndMs
            )
            persistence.existingJournal?.songDetails?.let { baselineSong ->
                if (baselineSong.title.trim().equals(updated.title.trim(), ignoreCase = true) &&
                    baselineSong.artistName.trim().equals(updated.artistName.trim(), ignoreCase = true)
                ) {
                    persistence.updateBaselineSong(
                        updated.copy(
                            clipStartMs = baselineSong.clipStartMs,
                            clipEndMs = baselineSong.clipEndMs
                        )
                    )
                }
            }
            _state.update { cur ->
                if (cur.songDetails == active) cur.copy(songDetails = merged) else cur
            }
        }
    }

    private fun searchTags(query: String) {
        searchTagsJob?.cancel()
        searchTagsJob = viewModelScope.launch {
            journalRepo.getTagSuggestions(query).collect { suggestions ->
                _state.update { it.copy(tagSuggestions = suggestions) }
            }
        }
    }

    private fun saveTagCustomization(action: EditorAction.SaveTagCustomization) {
        viewModelScope.launch {
            val existing = action.existingTag
            if (existing != null) {
                if (existing.name != action.canonicalName) {
                    journalRepo.renameTag(existing.name, action.canonicalName)
                    persistence.updateBaselineTagRename(existing.name, action.canonicalName)
                    history.renameTag(existing.name, action.canonicalName)
                    val updatedLocal = _state.value.tags.map {
                        if (it == existing.name) action.canonicalName else it
                    }.distinct()
                    if (updatedLocal != _state.value.tags) {
                        updateDirtyState { it.copy(tags = updatedLocal) }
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

    private fun toggleBookmark() {
        viewModelScope.launch {
            saveMutex.withLock {
                val next = !_state.value.isBookmarked
                _state.update { it.copy(isBookmarked = next) }
                persistence.toggleBookmark(next)
            }
        }
    }

    private fun toggleLock() {
        viewModelScope.launch {
            saveMutex.withLock {
                val next = !_state.value.isLocked
                _state.update { it.copy(isLocked = next) }
                persistence.toggleLock(next)
            }
        }
    }

    private fun switchAdjacentJournal(targetId: String?) {
        val current = _state.value
        if (targetId.isNullOrBlank() || !current.isReadMode || current.isDeleted) return
        if (targetId == current.journalId) return
        if (loadJournalJob?.isActive == true && inFlightSwitchId == targetId) return
        loadJournal(id = targetId, isSwitch = true)
    }

    fun reloadJournal(id: String) {
        loadJournal(id = id, isSwitch = false)
    }

    private fun loadJournal(id: String, isSwitch: Boolean = false) {
        searchTagsJob?.cancel()
        loadJournalJob?.cancel()
        inFlightSwitchId = if (isSwitch) id else null
        loadJournalJob = viewModelScope.launch {
            try {
                val prevState = _state.value
                if (isSwitch) {
                    playbackController.stopIfPlayingJournalSong(prevState.journalId)
                    val prevAudioIds = prevState.audios.map { PlaybackIds.audioId(it.id, it.path) }.toSet()
                    if (prevAudioIds.isNotEmpty()) {
                        playbackController.stopIfPlaying(prevAudioIds)
                    }
                } else {
                    _state.update { it.copy(isLoading = true) }
                }

                val journalDeferred = async(Dispatchers.IO) { journalRepo.getJournalById(id) }
                val markdownEnabledDeferred = async { journalPrefs.isMarkdownEnabled().first() }
                val openInReadPrefDeferred = if (isSwitch) null else async { journalPrefs.openInReadMode().first() }
                val isPlusDeferred = async {
                    billingHandler.isInitialized.first { it }
                    billingHandler.isPlus.value
                }
                val journal = journalDeferred.await()
                val markdownEnabled = markdownEnabledDeferred.await()
                val openInReadPref = openInReadPrefDeferred?.await() ?: true
                val isPlus = isPlusDeferred.await()

                if (journal != null && (!isSwitch || (journal.deletedAt == null && !journal.isDraft && journal.isLocked == prevState.isLocked))) {
                    isRestoringHistory = true
                    try {
                        if (journal.content.isNotBlank()) {
                            if (markdownEnabled) {
                                hyphenState.setMarkdownAsync(journal.content)
                            } else {
                                plainTextState.setTextAndPlaceCursorAtEnd(journal.content)
                            }
                        } else {
                            if (markdownEnabled) {
                                hyphenState.setMarkdown("")
                            }
                            plainTextState.setTextAndPlaceCursorAtEnd("")
                        }
                        lastPlainBody = BodySnapshot.PlainText(journal.content, plainTextState.selection)
                    } finally {
                        isRestoringHistory = false
                    }
                    hyphenState.clearHistory()
                    history.clear()
                    preStyleSnapshot = null
                    styleModifiedByUser = false

                    val loadedFont = if (isPlus) journal.font else null
                    val loadedFontVariation = if (isPlus) journal.fontVariation else null
                    val loadedTheme = if (isPlus) journal.theme else null
                    val openInRead = when {
                        isSwitch -> true
                        journal.deletedAt != null -> true
                        journal.isDraft -> false
                        else -> openInReadPref
                    }

                    if (isSwitch) {
                        persistence.cleanupOnClear(prevState)
                    }
                    persistence.setBaseline(journal)
                    _state.update {
                        it.copy(
                            journalId = journal.id,
                            title = journal.title,
                            content = journal.content,
                            hasEditorText = journal.content.isNotBlank(),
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
                            isMarkdownEnabled = markdownEnabled,
                            isReadMode = openInRead,
                            enteredEditFromRead = false,
                            canUndo = false,
                            canRedo = false,
                            canUndoItems = false,
                            canRedoItems = false,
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
                    songs.healSongForJournal(
                        journal = journal,
                        isCurrentJournal = { _state.value.journalId == journal.id },
                        onHealed = { healed, _ ->
                            persistence.updateBaselineSong(healed)
                            _state.update { it.copy(songDetails = healed) }
                        }
                    )
                } else {
                    if (isSwitch) {
                        _uiEvent.trySend("Entry no longer available")
                    }
                    _state.update { it.copy(isLoading = false) }
                }
            } finally {
                if (inFlightSwitchId == id) {
                    inFlightSwitchId = null
                }
            }
        }
    }

    private suspend fun saveDraftInternal() {
        saveMutex.withLock {
            val current = _state.value
            val markdown = readCurrentContent(current)
            val isPlus = billingHandler.isPlus.value
            val saved = persistence.saveDraft(current, markdown, history, isPlus = isPlus) ?: return@withLock
            _state.update {
                val latestContent = readCurrentContent(it)
                val updated = it.copy(
                    journalId = saved.id,
                    content = if (latestContent == markdown) markdown else it.content,
                    hasEditorText = if (latestContent == markdown) markdown.isNotBlank() else it.hasEditorText,
                    initialFont = it.font,
                    initialFontVariation = it.fontVariation,
                    initialTheme = it.theme,
                    isDraft = true
                )
                updated.copy(isDirty = persistence.isDirty(updated, latestContent))
            }
        }
    }

    private fun saveJournal(onComplete: (() -> Unit)? = null, stripPlusStyling: Boolean = false) {
        viewModelScope.launch {
            if (_state.value.processingMediaPaths.isNotEmpty() || _state.value.processingAudioIds.isNotEmpty()) {
                _state.first { cur ->
                    cur.processingMediaPaths.isEmpty() && cur.processingAudioIds.isEmpty()
                }
            }
            val shouldInvokeComplete = saveMutex.withLock {
                if (stripPlusStyling) {
                    recordCheckpoint(captureSnapshot(), true)
                    styleModifiedByUser = true
                    _state.update { it.copy(font = null, fontVariation = null, theme = null) }
                }
                val current = _state.value
                val markdown = readCurrentContent(current)
                val isPlus = billingHandler.isPlus.value
                val saved = persistence.savePublished(
                    state = current,
                    currentMarkdown = markdown,
                    history = history,
                    isPlus = isPlus,
                    stripPlusStyling = stripPlusStyling
                ) ?: return@withLock true
                styleModifiedByUser = false
                var returnedToRead = false
                _state.update {
                    val latestContent = readCurrentContent(it)
                    val updated = it.copy(
                        journalId = saved.id,
                        content = if (latestContent == markdown) markdown else it.content,
                        hasEditorText = if (latestContent == markdown) markdown.isNotBlank() else it.hasEditorText,
                        isDraft = false,
                        initialFont = it.font,
                        initialFontVariation = it.fontVariation,
                        initialTheme = it.theme
                    )
                    val dirty = persistence.isDirty(updated, latestContent)
                    returnedToRead = onComplete == null && updated.enteredEditFromRead && !dirty && updated.deletedAt == null
                    updated.copy(
                        isDirty = dirty,
                        isReadMode = if (returnedToRead) true else updated.isReadMode,
                        enteredEditFromRead = if (returnedToRead) false else updated.enteredEditFromRead
                    )
                }
                if (returnedToRead) {
                    hyphenState.clearHistory()
                    history.clear()
                    _state.update { it.withHistoryFlags() }
                }
                true
            }
            if (shouldInvokeComplete) onComplete?.invoke()
        }
    }

    private fun isDiscreteBoundary(old: String, new: String): Boolean {
        val diff = abs(new.length - old.length)
        if (diff > 1) return true
        val added = new.length > old.length
        return if (added && new.isNotEmpty()) {
            val ch = new.last()
            ch == ' ' || ch == '\n'
        } else false
    }

    private fun isMutatingAction(action: EditorAction): Boolean = when (action) {
        is EditorAction.ChangeTitle,
        is EditorAction.OnPlainTextChanged,
        is EditorAction.MarkContentDirty,
        is EditorAction.ChangeEmoji,
        is EditorAction.ChangeDateTime,
        EditorAction.Undo,
        EditorAction.Redo,
        EditorAction.UndoItems,
        EditorAction.RedoItems,
        EditorAction.BeginStyleCustomization,
        EditorAction.CommitStyleCustomization,
        is EditorAction.ImportMedia,
        is EditorAction.RemoveImage,
        is EditorAction.UpdateMediaLayout,
        is EditorAction.UpdateTags,
        is EditorAction.SaveTagCustomization,
        is EditorAction.SetJournalFont,
        is EditorAction.SetJournalTheme,
        is EditorAction.FetchSong,
        is EditorAction.AttachLocalSong,
        is EditorAction.SelectLibrarySong,
        is EditorAction.AddSongToLibrary,
        is EditorAction.AddAllSongsToLibrary,
        is EditorAction.RemoveLibrarySong,
        is EditorAction.SaveLibrarySongMeta,
        is EditorAction.OpenClipTrimmer,
        EditorAction.OpenJournalSongEdit,
        is EditorAction.SaveJournalSongMeta,
        is EditorAction.SaveClip,
        EditorAction.RemoveSong,
        is EditorAction.SetLocation,
        EditorAction.RemoveLocation,
        is EditorAction.AddAudio,
        is EditorAction.ImportAudio,
        is EditorAction.RemoveAudio,
        is EditorAction.UpdateAudioTitle,
        is EditorAction.ReorderAudios,
        is EditorAction.SaveJournal -> true
        else -> false
    }

    override fun onCleared() {
        loadJournalJob?.cancel()
        history.clear()
        persistence.cleanupOnClear(_state.value)
        super.onCleared()
    }
}

private data class AdjacentQueryKey(
    val id: String,
    val dateTime: Long,
    val createdAt: Long,
    val isLocked: Boolean
)
