package com.denser.june.presentation.screens.settings.tiles

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.denser.june.core.R
import com.denser.june.core.domain.BulkPhotoCompressionPhase
import com.denser.june.presentation.components.JuneConnectedButtonGroup
import com.denser.june.presentation.screens.settings.SettingsAction
import com.denser.june.presentation.screens.settings.SettingsVM
import com.denser.june.presentation.screens.settings.components.SettingsItem
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompressPhotosTile() {
    val viewModel: SettingsVM = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val compression = state.bulkPhotoCompression
    val isCompressionActive = compression.phase == BulkPhotoCompressionPhase.ENQUEUED ||
        compression.phase == BulkPhotoCompressionPhase.RUNNING
    var showConfirmationDialog by remember { mutableStateOf(false) }

    SettingsItem(
        title = stringResource(R.string.compress_photos),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
        leadingContent = {
            Icon(
                painter = painterResource(R.drawable.photo_24px),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary
            )
        },
        trailingContent = {
            Switch(
                checked = state.isCompressPhotosEnabled,
                onCheckedChange = { viewModel.onAction(SettingsAction.OnCompressPhotosToggle(it)) }
            )
        },
        onClick = { viewModel.onAction(SettingsAction.OnCompressPhotosToggle(!state.isCompressPhotosEnabled)) },
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AnimatedVisibility(
                    visible = state.isCompressPhotosEnabled,
                    enter = expandVertically(),
                    exit = shrinkVertically()
                ) {
                    Column {
                        Spacer(modifier = Modifier.height(8.dp))
                        JuneConnectedButtonGroup(
                            options = listOf("Low" to 68, "Medium" to 76, "High" to 84),
                            selected = { (_, quality) ->
                                when (quality) {
                                    68 -> state.photoCompressionQuality <= 70
                                    76 -> state.photoCompressionQuality in 71..80
                                    else -> state.photoCompressionQuality > 80
                                }
                            },
                            onSelect = { (_, quality) ->
                                viewModel.onAction(SettingsAction.OnPhotoQualityChange(quality))
                            },
                            label = { (name, _) -> name },
                            equalWeight = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.bulk_photo_compression_description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    when (compression.phase) {
                        BulkPhotoCompressionPhase.IDLE -> Unit
                        BulkPhotoCompressionPhase.ENQUEUED -> Text(
                            text = stringResource(R.string.bulk_photo_compression_waiting),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        BulkPhotoCompressionPhase.RUNNING -> Text(
                            text = stringResource(R.string.bulk_photo_compression_running),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        BulkPhotoCompressionPhase.SUCCEEDED -> {
                            if (compression.total == 0) {
                                Text(
                                    text = stringResource(R.string.bulk_photo_compression_no_photos),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            } else {
                                Text(
                                    text = stringResource(
                                        R.string.bulk_photo_compression_finished,
                                        compression.compressed,
                                        compression.skipped,
                                        compression.failed
                                    ),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                        BulkPhotoCompressionPhase.FAILED -> Text(
                            text = stringResource(R.string.bulk_photo_compression_failed),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                        BulkPhotoCompressionPhase.CANCELLED -> Text(
                            text = stringResource(R.string.bulk_photo_compression_cancelled),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    if (isCompressionActive) {
                        if (compression.total > 0) {
                            val progress = (compression.completed.toFloat() / compression.total)
                                .coerceIn(0f, 1f)
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        Text(
                            text = stringResource(
                                R.string.bulk_photo_compression_progress,
                                compression.completed,
                                compression.total
                            ),
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = stringResource(
                                R.string.bulk_photo_compression_counts,
                                compression.compressed,
                                compression.skipped,
                                compression.failed
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = {
                                viewModel.onAction(SettingsAction.OnCancelExistingPhotoCompression)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.bulk_photo_compression_cancel))
                        }
                    } else {
                        Button(
                            onClick = { showConfirmationDialog = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.bulk_photo_compression_start))
                        }
                    }
                }
            }

            if (showConfirmationDialog) {
                AlertDialog(
                    onDismissRequest = { showConfirmationDialog = false },
                    title = {
                        Text(stringResource(R.string.bulk_photo_compression_confirm_title))
                    },
                    text = {
                        Text(stringResource(R.string.bulk_photo_compression_confirm_message))
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                showConfirmationDialog = false
                                viewModel.onAction(SettingsAction.OnCompressExistingPhotos)
                            }
                        ) {
                            Text(stringResource(R.string.bulk_photo_compression_confirm_action))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showConfirmationDialog = false }) {
                            Text(stringResource(android.R.string.cancel))
                        }
                    }
                )
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompressVideosTile() {
    val viewModel: SettingsVM = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()

    SettingsItem(
        title = stringResource(R.string.compress_videos),
        contentPadding = if (state.isCompressVideosEnabled) {
            PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)
        } else {
            PaddingValues(horizontal = 16.dp, vertical = 8.dp)
        },
        leadingContent = {
            Icon(
                painter = painterResource(R.drawable.videocam_24px),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary
            )
        },
        trailingContent = {
            Switch(
                checked = state.isCompressVideosEnabled,
                onCheckedChange = { viewModel.onAction(SettingsAction.OnCompressVideosToggle(it)) }
            )
        },
        onClick = { viewModel.onAction(SettingsAction.OnCompressVideosToggle(!state.isCompressVideosEnabled)) },
        content = {
            AnimatedVisibility(
                visible = state.isCompressVideosEnabled,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column {
                    Spacer(modifier = Modifier.height(8.dp))
                    JuneConnectedButtonGroup(
                        options = listOf("480p" to 480, "720p" to 720, "1080p" to 1080),
                        selected = { (_, target) -> state.videoCompressionQuality == target },
                        onSelect = { (_, target) ->
                            viewModel.onAction(SettingsAction.OnVideoQualityChange(target))
                        },
                        label = { (name, _) -> name },
                        equalWeight = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompressAudioTile() {
    val viewModel: SettingsVM = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()

    SettingsItem(
        title = stringResource(R.string.compress_audio),
        contentPadding = if (state.isCompressAudioEnabled) {
            PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)
        } else {
            PaddingValues(horizontal = 16.dp, vertical = 8.dp)
        },
        leadingContent = {
            Icon(
                painter = painterResource(R.drawable.mic_24px),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary
            )
        },
        trailingContent = {
            Switch(
                checked = state.isCompressAudioEnabled,
                onCheckedChange = { viewModel.onAction(SettingsAction.OnCompressAudioToggle(it)) }
            )
        },
        onClick = { viewModel.onAction(SettingsAction.OnCompressAudioToggle(!state.isCompressAudioEnabled)) },
        content = {
            AnimatedVisibility(
                visible = state.isCompressAudioEnabled,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column {
                    Spacer(modifier = Modifier.height(8.dp))
                    JuneConnectedButtonGroup(
                        options = listOf("64 kbps" to 64, "128 kbps" to 128, "192 kbps" to 192),
                        selected = { (_, target) -> state.audioCompressionQuality == target },
                        onSelect = { (_, target) ->
                            viewModel.onAction(SettingsAction.OnAudioQualityChange(target))
                        },
                        label = { (name, _) -> name },
                        equalWeight = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    )
}
