package com.denser.june.presentation.screens.editor.components.items

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.*
import androidx.compose.ui.unit.dp
import com.denser.june.core.R
import com.denser.june.core.domain.model.*
import com.denser.june.core.media.storage.SongMediaStorage
import com.denser.june.presentation.components.*
import com.denser.june.presentation.utils.rememberSongPlayerState

@Composable
fun SongItem(
    details: SongDetails?,
    isFetching: Boolean,
    onRemove: (() -> Unit)? = null,
    onEditJournal: (() -> Unit)? = null,
    onOpenLibrary: (() -> Unit)? = null,
    onTrim: (() -> Unit)? = null,
    onAddToLibrary: (() -> Unit)? = null,
    onInfo: (() -> Unit)? = null,
    onOpenItems: (() -> Unit)? = null,
    itemsLabelRes: Int = R.string.items,
    itemsIconRes: Int = R.drawable.view_carousel_24px,
    isInLibrary: Boolean = true,
    theme: JournalTheme? = null,
    journalId: String? = null,
    isLocked: Boolean = false,
    onCardClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier.fillMaxWidth().aspectRatio(1.7f)
) {
    val context = LocalContext.current
    val playerState = rememberSongPlayerState(
        song = details,
        clipStartMs = details?.clipStartMs,
        clipEndMs = details?.clipEndMs,
        journalId = journalId,
        isLocked = isLocked
    )
    val hasLocalAudio = remember(details?.localPreviewPath) {
        SongMediaStorage.resolveSongMedia(context, details?.localPreviewPath, "library") != null
    }

    when {
        isFetching -> SongCardPlaceholder(isLoading = true, modifier = modifier)
        details != null -> {
            val isMenuEnabled = onEditJournal != null || onOpenLibrary != null || onTrim != null ||
                onAddToLibrary != null || onInfo != null || onOpenItems != null || onRemove != null
            val tapAction = onCardClick ?: onOpenLibrary
            ContextMenuBox(
                modifier = modifier.clip(RoundedCornerShape(32.dp)),
                captureTouch = tapAction != null || isMenuEnabled,
                overlayTouch = false,
                onTap = tapAction,
                menuEnabled = isMenuEnabled,
                menuContent = { dismiss ->
                    if (onEditJournal != null) {
                        JuneDropdownMenuItem(
                            text = { Text(stringResource(R.string.action_edit)) },
                            onClick = {
                                dismiss()
                                onEditJournal()
                            },
                            leadingIcon = { Icon(painterResource(R.drawable.edit_24px), null) }
                        )
                    }
                    if (onOpenLibrary != null) {
                        JuneDropdownMenuItem(
                            text = { Text(stringResource(R.string.library)) },
                            onClick = {
                                dismiss()
                                onOpenLibrary()
                            },
                            leadingIcon = { Icon(painterResource(R.drawable.library_music_24px), null) }
                        )
                    }
                    if (onTrim != null && hasLocalAudio) {
                        JuneDropdownMenuItem(
                            text = { Text(stringResource(R.string.trim)) },
                            onClick = {
                                dismiss()
                                onTrim()
                            },
                            leadingIcon = { Icon(painterResource(R.drawable.content_cut_24px), null) }
                        )
                    }
                    if (onAddToLibrary != null && !isInLibrary) {
                        JuneDropdownMenuItem(
                            text = { Text(stringResource(R.string.action_save)) },
                            onClick = {
                                dismiss()
                                onAddToLibrary()
                            },
                            leadingIcon = { Icon(painterResource(R.drawable.music_note_add_24px), null) }
                        )
                    }
                    if (onInfo != null) {
                        JuneDropdownMenuItem(
                            text = { Text(stringResource(R.string.info)) },
                            onClick = {
                                dismiss()
                                onInfo()
                            },
                            leadingIcon = { Icon(painterResource(R.drawable.info_24px), null) }
                        )
                    }
                    if (onOpenItems != null) {
                        JuneDropdownMenuItem(
                            text = { Text(stringResource(itemsLabelRes)) },
                            onClick = {
                                dismiss()
                                onOpenItems()
                            },
                            leadingIcon = { Icon(painterResource(itemsIconRes), null) }
                        )
                    }
                    if (onRemove != null) {
                        JuneDropdownMenuItem(
                            text = { Text(stringResource(R.string.action_remove)) },
                            onClick = {
                                dismiss()
                                onRemove()
                            },
                            leadingIcon = {
                                Icon(
                                    painterResource(R.drawable.delete_24px),
                                    null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        )
                    }
                }
            ) {
                SongPlayerCard(
                    details = details,
                    isPlaying = playerState.isPlaying,
                    isLoading = playerState.isLoading,
                    sliderValue = playerState.sliderValue,
                    isRepeatEnabled = playerState.isRepeatEnabled,
                    onPlayPause = playerState.onPlayPause,
                    onSeek = playerState.onSeek,
                    onSeekFinished = playerState.onSeekFinished,
                    onToggleRepeat = playerState.onToggleRepeat,
                    theme = theme,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        else -> SongCardPlaceholder(isLoading = false, modifier = modifier)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SongCardPlaceholder(
    isLoading: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = RoundedCornerShape(32.dp),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            if (isLoading) {
                ContainedLoadingIndicator(
                    modifier = Modifier.size(64.dp),
                    indicatorColor = MaterialTheme.colorScheme.primary
                )
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        painter = painterResource(R.drawable.music_note_2_24px),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "No song attached",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    )
                }
            }
        }
    }
}
