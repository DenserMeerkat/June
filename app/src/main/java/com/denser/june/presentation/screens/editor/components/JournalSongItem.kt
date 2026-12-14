package com.denser.june.presentation.screens.editor.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.indication
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.denser.june.core.R
import com.denser.june.core.domain.model.SongDetails
import com.denser.june.core.media.storage.SongMediaStorage
import com.denser.june.presentation.components.JuneDropdownMenu
import com.denser.june.presentation.components.JuneDropdownMenuItem
import com.denser.june.presentation.components.JuneSongPlayerCard
import com.denser.june.presentation.utils.rememberJuneHaptics
import com.denser.june.presentation.utils.rememberSongPlayerState

@Composable
fun JournalSongItem(
    details: SongDetails?,
    isFetching: Boolean,
    onRemove: (() -> Unit)? = null,
    onEditJournal: (() -> Unit)? = null,
    onOpenLibrary: (() -> Unit)? = null,
    onTrim: (() -> Unit)? = null,
    onAddToLibrary: (() -> Unit)? = null,
    isInLibrary: Boolean = true,
    theme: com.denser.june.core.domain.model.JournalTheme? = null,
    modifier: Modifier = Modifier.fillMaxWidth().aspectRatio(1.7f)
) {
    val context = LocalContext.current
    val haptics = rememberJuneHaptics()
    val playerState = rememberSongPlayerState(
        previewUrl = details?.previewUrl,
        localPreviewPath = details?.localPreviewPath,
        clipStartMs = details?.clipStartMs,
        clipEndMs = details?.clipEndMs
    )

    var showMenu by remember { mutableStateOf(false) }
    var pressOffset by remember { mutableStateOf(DpOffset.Zero) }
    val interactionSource = remember { MutableInteractionSource() }
    val hasLocalAudio = remember(details?.localPreviewPath) {
        SongMediaStorage.resolveSongMedia(context, details?.localPreviewPath, "library") != null
    }

    when {
        isFetching -> {
            SongCardPlaceholder(isLoading = true, modifier = modifier)
        }

        details != null -> {
            val isClickable = onOpenLibrary != null
            val isMenuEnabled = onEditJournal != null || onOpenLibrary != null || onTrim != null || onAddToLibrary != null || onRemove != null

            Box(
                modifier = modifier
                    .clip(RoundedCornerShape(32.dp))
                    .indication(interactionSource, LocalIndication.current)
                    .pointerInput(isClickable, isMenuEnabled) {
                        detectTapGestures(
                            onTap = { onOpenLibrary?.invoke() },
                            onLongPress = { offset ->
                                if (isMenuEnabled) {
                                    haptics.longPress()
                                    pressOffset = DpOffset(offset.x.toDp(), offset.y.toDp())
                                    showMenu = true
                                }
                            },
                            onPress = { offset ->
                                val press = PressInteraction.Press(offset)
                                interactionSource.emit(press)
                                tryAwaitRelease()
                                interactionSource.emit(PressInteraction.Release(press))
                            }
                        )
                    }
            ) {
                JuneSongPlayerCard(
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

                if (showMenu && isMenuEnabled) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .wrapContentSize(align = Alignment.TopStart)
                            .offset(x = pressOffset.x, y = pressOffset.y)
                            .size(1.dp)
                    ) {
                        JuneDropdownMenu(
                            modifier = Modifier
                                .defaultMinSize(minWidth = 200.dp),
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                        ) {
                            if (onEditJournal != null) {
                                JuneDropdownMenuItem(
                                    text = { Text("Edit Details") },
                                    onClick = {
                                        showMenu = false
                                        onEditJournal()
                                    },
                                    leadingIcon = {
                                        Icon(painterResource(R.drawable.edit_24px), null)
                                    }
                                )
                            }
                            if (onOpenLibrary != null) {
                                JuneDropdownMenuItem(
                                    text = { Text("Open Library") },
                                    onClick = {
                                        showMenu = false
                                        onOpenLibrary()
                                    },
                                    leadingIcon = {
                                        Icon(painterResource(R.drawable.music_note_24px), null)
                                    }
                                )
                            }
                            if (onTrim != null && hasLocalAudio) {
                                JuneDropdownMenuItem(
                                    text = { Text("Trim Clip") },
                                    onClick = {
                                        showMenu = false
                                        onTrim()
                                    },
                                    leadingIcon = {
                                        Icon(painterResource(R.drawable.more_time_24px), null)
                                    }
                                )
                            }
                            if (onAddToLibrary != null && !isInLibrary) {
                                JuneDropdownMenuItem(
                                    text = { Text("Add to Library") },
                                    onClick = {
                                        showMenu = false
                                        onAddToLibrary()
                                    },
                                    leadingIcon = {
                                        Icon(painterResource(R.drawable.music_note_add_24px), null)
                                    }
                                )
                            }
                            if (onRemove != null) {
                                JuneDropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_remove)) },
                                    onClick = {
                                        showMenu = false
                                        onRemove()
                                    },
                                    leadingIcon = {
                                        Icon(painterResource(R.drawable.delete_24px), null)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        else -> {
            SongCardPlaceholder(isLoading = false, modifier = modifier)
        }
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