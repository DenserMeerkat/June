package com.denser.june.presentation.screens.editor

import android.net.Uri
import androidx.compose.ui.text.TextRange
import com.denser.june.core.domain.model.*
import com.denser.june.core.domain.model.enums.*

sealed interface EditorAction {
    data class ChangeTitle(val title: String) : EditorAction
    data class OnPlainTextChanged(val text: String, val selection: TextRange) : EditorAction
    data class MarkContentDirty(val hasText: Boolean) : EditorAction
    data object SyncContentFromEditor : EditorAction
    data class ChangeEmoji(val emoji: String?) : EditorAction
    data class ChangeDateTime(val dateTime: Long) : EditorAction

    data object Undo : EditorAction
    data object Redo : EditorAction
    data object UndoItems : EditorAction
    data object RedoItems : EditorAction
    data object EnterEditMode : EditorAction
    data object ExitEditToRead : EditorAction
    data object BeginStyleCustomization : EditorAction
    data object CommitStyleCustomization : EditorAction
    data class UpdateToolbarConfig(val config: EditorToolbarConfig) : EditorAction
    data object ResetToolbarConfig : EditorAction

    data class ImportMedia(val uris: List<Uri>, val isVideoHint: Boolean? = null) : EditorAction
    data class RemoveImage(val uri: String) : EditorAction
    data class UpdateMediaLayout(val layout: List<MediaLayoutBlock>?) : EditorAction
    data object Refresh : EditorAction

    data class UpdateTags(val tags: List<String>) : EditorAction
    data class SearchTags(val query: String) : EditorAction
    data class SaveTagCustomization(
        val existingTag: Tag?,
        val canonicalName: String,
        val category: TagCategory,
        val displayName: String?,
        val icon: String?,
        val imageFileName: String?,
        val shape: TagShape?
    ) : EditorAction

    data class SetJournalFont(val fontName: String?, val variation: FontVariationConfig? = null) : EditorAction
    data class SetJournalTheme(val theme: JournalTheme?) : EditorAction

    data class FetchSong(val url: String) : EditorAction
    data class AttachLocalSong(val uri: Uri) : EditorAction
    data class SelectLibrarySong(val song: SongDetails) : EditorAction
    data class AddSongToLibrary(val song: SongDetails) : EditorAction
    data class AddAllSongsToLibrary(val songs: List<SongDetails>) : EditorAction
    data class RemoveLibrarySong(val song: SongDetails) : EditorAction
    data class SaveLibrarySongMeta(val original: SongDetails, val updated: SongDetails) : EditorAction
    data class OpenClipTrimmer(val songDetails: SongDetails) : EditorAction
    data object OpenJournalSongEdit : EditorAction
    data object DismissJournalSongEdit : EditorAction
    data class SaveJournalSongMeta(val updated: SongDetails) : EditorAction
    data object DismissClipTrimmer : EditorAction
    data class SaveClip(val startMs: Long, val endMs: Long?, val songDetails: SongDetails? = null) : EditorAction
    data object RemoveSong : EditorAction

    data class SetLocation(val location: JournalLocation) : EditorAction
    data object RemoveLocation : EditorAction

    data class AddAudio(val audio: JournalAudio) : EditorAction
    data class ImportAudio(val uri: Uri, val placeholderAudio: JournalAudio) : EditorAction
    data class RemoveAudio(val id: String) : EditorAction
    data class UpdateAudioTitle(val id: String, val title: String) : EditorAction
    data class ReorderAudios(val audios: List<JournalAudio>) : EditorAction

    data object ToggleBookmark : EditorAction
    data object ToggleLock : EditorAction

    data class SaveJournal(
        val onComplete: (() -> Unit)? = null,
        val stripPlusStyling: Boolean = false
    ) : EditorAction
    data object DiscardChanges : EditorAction
    data object NavigateBack : EditorAction
    data object OpenPreviousJournal : EditorAction
    data object OpenNextJournal : EditorAction
    data object DeleteJournal : EditorAction
    data object RestoreJournal : EditorAction
}
