package com.denser.june.presentation.screens.editor.components.items

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.denser.june.core.domain.model.*
import com.denser.june.presentation.components.journal.*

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
    when (block) {
        is ResolvedMediaBlock.MediaGroup -> {
            MosaicCard(
                modifier = modifier.fillMaxSize(),
                mediaList = block.paths,
                layout = block.layout,
                operations = operations,
                roundedCornerShape = cardShape,
                processingMediaPaths = processingMediaPaths,
                enableContextMenu = enableContextMenu,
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
                onRemove = if (!readOnly) operations.onRemoveAudio else null,
                processingAudioIds = processingAudioIds,
                modifier = modifier.fillMaxSize()
            )
        }
        is ResolvedMediaBlock.Song -> {
            val isInLibrary = if (librarySongs == null) {
                true
            } else {
                remember(block.details, librarySongs) {
                    librarySongs.any {
                        it.title.equals(block.details.title, ignoreCase = true) &&
                            it.artistName.equals(block.details.artistName, ignoreCase = true)
                    }
                }
            }
            SongItem(
                details = block.details,
                isFetching = isFetchingSong,
                onRemove = if (!readOnly) operations.onRemoveSong else null,
                onEditJournal = if (!readOnly) operations.onEditJournalSong else null,
                onOpenLibrary = if (!readOnly) { { operations.onSongSheetToggle(true) } } else null,
                onTrim = if (!readOnly) operations.onTrimSong else null,
                onInfo = onSongInfo?.let { cb -> { cb(block.details) } },
                onOpenItems = openItems,
                itemsLabelRes = operations.itemsLabelRes,
                itemsIconRes = operations.itemsIconRes,
                isInLibrary = isInLibrary,
                onAddToLibrary = onAddSongToLibrary?.let { cb -> { cb(block.details) } },
                theme = theme,
                modifier = modifier.fillMaxSize()
            )
        }
        is ResolvedMediaBlock.Map -> {
            MapItem(
                location = block.location,
                onMapClick = if (!readOnly) { { operations.onLocationDialogToggle(true) } } else null,
                onRemove = if (!readOnly) operations.onRemoveLocation else null,
                onOpenItems = openItems,
                itemsLabelRes = operations.itemsLabelRes,
                itemsIconRes = operations.itemsIconRes,
                modifier = modifier.fillMaxSize()
            )
        }
    }
}
