package com.denser.june.presentation.screens.editor

import com.denser.june.core.domain.model.*
import com.denser.june.core.domain.model.enums.*
import com.denser.june.core.utils.getTodayAtMidnight
import java.time.DayOfWeek

enum class EditorStylePanel {
    Font,
    Theme
}

data class EditorState(
    val journalId: String? = null,
    val title: String = "",
    val content: String = "",
    val hasEditorText: Boolean = false,
    val emoji: String? = null,
    val images: List<String> = emptyList(),
    val location: JournalLocation? = null,
    val songDetails: SongDetails? = null,
    val audios: List<JournalAudio> = emptyList(),
    val mediaLayout: List<MediaLayoutBlock>? = null,
    val tags: List<String> = emptyList(),
    val availableTags: List<Tag> = emptyList(),
    val tagSuggestions: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long? = null,
    val dateTime: Long = getTodayAtMidnight(),
    val isBookmarked: Boolean = false,
    val isLocked: Boolean = false,
    val isArchived: Boolean = false,
    val isLoading: Boolean = false,
    val isDirty: Boolean = false,
    val isDraft: Boolean = true,
    val isReadMode: Boolean = false,
    val previousJournalId: String? = null,
    val nextJournalId: String? = null,
    val enteredEditFromRead: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val canUndoItems: Boolean = false,
    val canRedoItems: Boolean = false,
    val isFetchingSong: Boolean = false,
    val songFetchProgress: SongFetchProgress? = null,
    val deletedAt: Long? = null,
    val syncedAt: Long? = null,
    val cloudId: String? = null,
    val startOfWeek: DayOfWeek = DayOfWeek.SUNDAY,
    val timeFormat: TimeFormat = TimeFormat.TWELVE_HOUR,
    val isMarkdownEnabled: Boolean = true,
    val isKeyboardCapitalizationEnabled: Boolean = true,
    val editorLayoutDirection: EditorLayoutDirection = EditorLayoutDirection.AUTO,
    val editorToolbarConfig: EditorToolbarConfig = EditorToolbarConfig.DEFAULT,
    val librarySongs: List<SongDetails> = emptyList(),
    val unimportedJournalSongs: List<SongDetails> = emptyList(),
    val importingSongKeys: Set<String> = emptySet(),
    val clipTrimmerSong: SongDetails? = null,
    val journalEditSongPending: Boolean = false,
    val processingMediaPaths: Set<String> = emptySet(),
    val processingAudioIds: Set<String> = emptySet(),
    val font: String? = null,
    val fontVariation: FontVariationConfig? = null,
    val initialFont: String? = null,
    val initialFontVariation: FontVariationConfig? = null,
    val theme: JournalTheme? = null,
    val initialTheme: JournalTheme? = null
) {
    val isDeleted: Boolean get() = deletedAt != null
    val isFontDirty: Boolean get() = font != initialFont || fontVariation != initialFontVariation
    val isThemeDirty: Boolean get() = theme != initialTheme
    val isPlusStylingActive: Boolean get() = font != null || fontVariation != null || theme != null
    val showBottomEntryNav: Boolean
        get() = isReadMode &&
            !isDeleted &&
            (previousJournalId != null || nextJournalId != null)
    val showSaveButton: Boolean get() = !isReadMode && !isLoading && if (isDraft) hasContent else isDirty
    val showEditDoneButton: Boolean
        get() = !isReadMode &&
            enteredEditFromRead &&
            !isDraft &&
            !isDirty &&
            !canUndo &&
            !canRedo &&
            !isLoading &&
            !isDeleted
    val hasContent: Boolean
        get() = title.isNotBlank() ||
            hasEditorText ||
            content.isNotBlank() ||
            emoji != null ||
            images.isNotEmpty() ||
            songDetails != null ||
            audios.isNotEmpty() ||
            location != null ||
            tags.isNotEmpty()
    val isPristineBlank: Boolean
        get() = journalId == null && !isDirty && !hasContent

    fun toJournal(): Journal = Journal(
        id = journalId ?: "",
        title = title,
        content = content,
        emoji = emoji,
        images = images,
        audios = audios,
        mediaLayout = mediaLayout,
        location = location,
        locations = listOfNotNull(location),
        songDetails = songDetails,
        songs = listOfNotNull(songDetails),
        tags = tags,
        createdAt = createdAt,
        updatedAt = updatedAt,
        dateTime = dateTime,
        isBookmarked = isBookmarked,
        isArchived = isArchived,
        isDraft = isDraft,
        isLocked = isLocked,
        theme = theme,
        font = font,
        fontVariation = fontVariation,
        deletedAt = deletedAt,
        syncedAt = syncedAt,
        cloudId = cloudId
    )
}
