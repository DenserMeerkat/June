package com.denser.june.presentation.screens.editor.components.items

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.denser.june.core.R
import com.denser.june.core.domain.model.*
import com.denser.june.presentation.components.journal.*
import com.denser.june.presentation.navigation.*
import com.denser.june.presentation.screens.editor.*

@Composable
internal fun rememberEditorItemActions(
    state: EditorState,
    orderedMediaPaths: List<String>,
    navigator: AppNavigator,
    onAction: (EditorAction) -> Unit,
    onOpenItems: (() -> Unit)?,
    onMediaInfo: (String) -> Unit,
    onLocationDialogOpen: () -> Unit,
    readOnly: Boolean = false,
    itemsLabelRes: Int = R.string.items,
    itemsIconRes: Int = R.drawable.view_carousel_24px,
): ItemActions = remember(
    state.journalId,
    state.dateTime,
    state.isReadMode,
    state.songDetails,
    orderedMediaPaths,
    onOpenItems,
    readOnly,
    itemsLabelRes,
    itemsIconRes
) {
    val canEdit = !readOnly && !state.isReadMode
    ItemActions(
        onRemoveMedia = { if (canEdit) onAction(EditorAction.RemoveImage(it)) },
        onOpenItems = onOpenItems,
        itemsLabelRes = itemsLabelRes,
        itemsIconRes = itemsIconRes,
        onMediaClick = { path ->
            if (!readOnly && !path.startsWith("content://")) {
                val idx = orderedMediaPaths.indexOf(path).coerceAtLeast(0)
                navigator.navigateTo(
                    Route.JournalMediaDetail(
                        journalId = state.journalId ?: "",
                        initialIndex = idx,
                        dateTime = state.dateTime
                    ),
                    isSingleTop = true
                )
            }
        },
        onMediaInfo = { path -> if (!readOnly) onMediaInfo(path) },
        onRemoveSong = { if (canEdit) onAction(EditorAction.RemoveSong) },
        onSongSheetToggle = {
            if (canEdit) navigator.navigateTo(Route.AddSong, isSingleTop = true)
        },
        onTrimSong = {
            if (canEdit) {
                val song = state.songDetails ?: return@ItemActions
                onAction(EditorAction.OpenClipTrimmer(song))
                navigator.navigateTo(Route.AddSong, isSingleTop = true)
            }
        },
        onEditJournalSong = {
            if (canEdit) {
                onAction(EditorAction.OpenJournalSongEdit)
                navigator.navigateTo(Route.AddSong, isSingleTop = true)
            }
        },
        onRemoveLocation = { if (canEdit) onAction(EditorAction.RemoveLocation) },
        onLocationDialogToggle = { if (!readOnly) onLocationDialogOpen() },
        onAudioClick = { initialAudioId ->
            if (!readOnly) navigator.navigateTo(Route.RecordAudio(initialAudioId), isSingleTop = true)
        },
        onRemoveAudio = { if (canEdit) onAction(EditorAction.RemoveAudio(it)) }
    )
}

private val DefaultItemCardShape = RoundedCornerShape(32.dp)

@Composable
fun ItemBlockCard(
    block: ResolvedMediaBlock,
    operations: ItemActions,
    modifier: Modifier = Modifier,
    cardShape: RoundedCornerShape = DefaultItemCardShape,
    processingMediaPaths: Set<String> = emptySet(),
    processingAudioIds: Set<String> = emptySet(),
    readOnly: Boolean = false,
    isReadMode: Boolean = false,
    journalId: String? = null,
    isLocked: Boolean = false,
    allowScrub: Boolean = true,
    enableContextMenu: Boolean = !readOnly,
    captureTileTouch: Boolean = true,
    tileOverlay: (@Composable BoxScope.(index: Int, path: String) -> Unit)? = null,
    onAudioClick: ((String?) -> Unit)? = null,
    onAudioInfo: ((JournalAudio) -> Unit)? = null,
    onSongInfo: ((SongDetails) -> Unit)? = null,
    librarySongs: List<SongDetails>? = null,
    isFetchingSong: Boolean = false,
    onAddSongToLibrary: ((SongDetails) -> Unit)? = null,
    theme: JournalTheme? = null,
) {
    val openItems = if (!readOnly) operations.onOpenItems else null
    val canMutate = !readOnly && !isReadMode
    when (block) {
        is ResolvedMediaBlock.MediaGroup -> {
            MosaicCard(
                modifier = modifier.fillMaxSize(),
                mediaList = block.paths,
                layout = block.layout,
                operations = if (canMutate) operations else operations.copy(onRemoveMedia = {}, onOpenItems = openItems),
                roundedCornerShape = cardShape,
                processingMediaPaths = processingMediaPaths,
                enableContextMenu = enableContextMenu && (canMutate || operations.onMediaInfo != null || openItems != null),
                showRemove = canMutate,
                captureTileTouch = captureTileTouch,
                tileOverlay = tileOverlay
            )
        }
        is ResolvedMediaBlock.Audio -> {
            AudioItem(
                audio = block.audios.first(),
                allowScrub = allowScrub,
                onOpenStudio = if (!readOnly) (onAudioClick ?: operations.onAudioClick) else null,
                onInfo = onAudioInfo,
                onOpenItems = openItems,
                itemsLabelRes = operations.itemsLabelRes,
                itemsIconRes = operations.itemsIconRes,
                onRemove = if (canMutate) operations.onRemoveAudio else null,
                processingAudioIds = processingAudioIds,
                journalId = journalId,
                isLocked = isLocked,
                modifier = modifier.fillMaxSize()
            )
        }
        is ResolvedMediaBlock.Song -> {
            val isInLibrary = remember(block.details, librarySongs) {
                librarySongs == null || librarySongs.any {
                    it.title.equals(block.details.title, ignoreCase = true) &&
                        it.artistName.equals(block.details.artistName, ignoreCase = true)
                }
            }
            SongItem(
                details = block.details,
                isFetching = isFetchingSong,
                onRemove = if (canMutate) operations.onRemoveSong else null,
                onEditJournal = if (canMutate) operations.onEditJournalSong else null,
                onOpenLibrary = if (canMutate) { { operations.onSongSheetToggle(true) } } else null,
                onTrim = if (canMutate) operations.onTrimSong else null,
                onInfo = onSongInfo?.let { cb -> { cb(block.details) } },
                onOpenItems = openItems,
                itemsLabelRes = operations.itemsLabelRes,
                itemsIconRes = operations.itemsIconRes,
                isInLibrary = isInLibrary,
                onAddToLibrary = if (canMutate) onAddSongToLibrary?.let { cb -> { cb(block.details) } } else null,
                theme = theme,
                journalId = journalId,
                isLocked = isLocked,
                onCardClick = if (isReadMode) onSongInfo?.let { cb -> { cb(block.details) } } else null,
                modifier = modifier.fillMaxSize()
            )
        }
        is ResolvedMediaBlock.Map -> {
            MapItem(
                location = block.location,
                onMapClick = if (!readOnly) { { operations.onLocationDialogToggle(true) } } else null,
                onRemove = if (canMutate) operations.onRemoveLocation else null,
                onOpenItems = openItems,
                itemsLabelRes = operations.itemsLabelRes,
                itemsIconRes = operations.itemsIconRes,
                modifier = modifier.fillMaxSize()
            )
        }
    }
}
