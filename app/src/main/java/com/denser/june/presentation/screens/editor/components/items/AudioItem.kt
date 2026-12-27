package com.denser.june.presentation.screens.editor.components.items

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.denser.june.core.R
import com.denser.june.core.domain.model.*
import com.denser.june.core.media.storage.AudioStorageManager
import com.denser.june.presentation.components.*
import com.denser.june.presentation.screens.editor.components.audio.*
import com.denser.june.presentation.utils.rememberAudioPlayerState

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AudioItem(
    audio: JournalAudio,
    allowScrub: Boolean = true,
    onOpenStudio: ((String) -> Unit)? = null,
    onInfo: ((JournalAudio) -> Unit)? = null,
    onOpenItems: (() -> Unit)? = null,
    itemsLabelRes: Int = R.string.items,
    itemsIconRes: Int = R.drawable.view_carousel_24px,
    onRemove: ((String) -> Unit)? = null,
    processingAudioIds: Set<String> = emptySet(),
    modifier: Modifier = Modifier.fillMaxWidth().aspectRatio(1.7f)
) {
    val context = LocalContext.current
    var showMenu by remember { mutableStateOf(false) }
    val isProcessing = processingAudioIds.contains(audio.id)

    val audioFile = remember(audio.path) {
        AudioStorageManager.resolveAudioFile(context, audio.path)
    }

    val playerState = rememberAudioPlayerState(
        file = audioFile,
        initialDurationMs = audio.durationMs
    )

    val isMenuEnabled = onOpenStudio != null || onInfo != null || onOpenItems != null || onRemove != null
    val menuItems: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit = { dismiss ->
        if (onOpenStudio != null) {
            JuneDropdownMenuItem(
                text = { Text(stringResource(R.string.studio)) },
                onClick = {
                    dismiss()
                    onOpenStudio(audio.id)
                },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.playlist_play_24px),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                }
            )
        }
        if (onInfo != null) {
            JuneDropdownMenuItem(
                text = { Text(stringResource(R.string.info)) },
                onClick = {
                    dismiss()
                    onInfo(audio)
                },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.info_24px),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                }
            )
        }
        if (onOpenItems != null) {
            JuneDropdownMenuItem(
                text = { Text(stringResource(itemsLabelRes)) },
                onClick = {
                    dismiss()
                    onOpenItems()
                },
                leadingIcon = {
                    Icon(
                        painter = painterResource(itemsIconRes),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                }
            )
        }
        if (onRemove != null) {
            JuneDropdownMenuItem(
                text = { Text(stringResource(R.string.action_remove)) },
                onClick = {
                    dismiss()
                    onRemove(audio.id)
                },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.delete_24px),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            )
        }
    }

    ContextMenuBox(
        modifier = modifier.clip(RoundedCornerShape(32.dp)),
        captureTouch = onOpenStudio != null || isMenuEnabled,
        overlayTouch = false,
        onTap = onOpenStudio?.let { cb -> { cb(audio.id) } },
        menuEnabled = isMenuEnabled,
        menuContent = menuItems
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(32.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (isProcessing) {
                                stringResource(R.string.importing_audio)
                            } else {
                                audio.title.orEmpty().ifBlank { stringResource(R.string.untitled) }
                            },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )

                        if (isMenuEnabled) {
                            Box {
                                FilledIconButton(
                                    onClick = { showMenu = true },
                                    shape = CircleShape,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.more_vert_24px),
                                        contentDescription = stringResource(R.string.cd_more_options),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                JuneDropdownMenu(
                                    modifier = Modifier.defaultMinSize(minWidth = 180.dp),
                                    expanded = showMenu,
                                    onDismissRequest = { showMenu = false }
                                ) {
                                    menuItems { showMenu = false }
                                }
                            }
                        }
                    }

                    AudioWaveformScrubber(
                        waveform = audio.waveform,
                        sliderValue = playerState.sliderValue,
                        onSeek = playerState.onSeek,
                        onSeekFinished = playerState.onSeekFinished,
                        isInteractive = allowScrub && !isProcessing,
                        barWidth = 3.dp,
                        barSpacing = 3.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    )

                    AudioSpeedTimeRow(
                        playerState = playerState,
                        isProcessing = isProcessing,
                        modifier = Modifier.fillMaxWidth()
                    )

                    AudioControlBar(
                        playerState = playerState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    )
                }

                if (isProcessing) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) {
                        ContainedLoadingIndicator(
                            modifier = Modifier.size(44.dp)
                        )
                    }
                }
            }
        }
    }
}
