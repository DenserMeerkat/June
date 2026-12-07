package com.denser.june.presentation.screens.editor

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.denser.june.core.R
import com.denser.june.core.domain.model.Journal
import com.denser.june.core.domain.model.enums.TimeFormat
import com.denser.june.core.domain.preferences.JournalPreferences
import com.denser.june.core.media.compress.CompressUtils
import com.denser.june.core.media.compress.model.CompressionPreset
import com.denser.june.core.media.exif.ExifUtils
import com.denser.june.core.media.storage.MediaStorageManager
import com.denser.june.presentation.components.*
import com.denser.june.presentation.components.journal.*
import com.denser.june.presentation.navigation.*
import com.denser.june.presentation.plus.*
import com.denser.june.presentation.screens.editor.components.dialogs.*
import com.denser.june.presentation.screens.editor.components.tags.JournalTagsSheet
import com.denser.june.presentation.components.pickers.emoji.EmojiPickerSheet
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.koin.compose.koinInject

class EditorDialogState {
    var showExitDialog by mutableStateOf(false)
    var showDatePicker by mutableStateOf(false)
    var datePickerInitialTab by mutableIntStateOf(0)
    var showAddItemSheet by mutableStateOf(false)
    var showEmojiPicker by mutableStateOf(false)
    var showCameraSelectionDialog by mutableStateOf(false)
    var showLocationDialog by mutableStateOf(false)
    var showTagsDialog by mutableStateOf(false)
    var showPlusSaveDialog by mutableStateOf(false)
    var onPlusSaveExitAfter by mutableStateOf(false)
    var journalToExport by mutableStateOf<Journal?>(null)
    var showOptionsSheet by mutableStateOf(false)
}

@Composable
fun rememberEditorDialogState() = remember { EditorDialogState() }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorModals(
    dialogState: EditorDialogState,
    editorState: EditorState,
    onAction: (EditorAction) -> Unit
) {
    val context = LocalContext.current
    val navigator = koinInject<AppNavigator>()
    val journalPrefs = koinInject<JournalPreferences>()
    val isPlus = LocalIsPlus.current
    val plusSheetController = LocalPlusSheetController.current
    val coroutineScope = rememberCoroutineScope()

    val entrySavedMessage = stringResource(R.string.entry_saved_default_theme)
    val switchCoordinator = LocalEditorSwitchCoordinator.current

    fun finishNavigation() {
        if (switchCoordinator?.pendingSwitchRoute != null) {
            switchCoordinator.completePendingSwitch()
        } else {
            onAction(EditorAction.NavigateBack)
        }
    }

    var tempCameraUri by remember { mutableStateOf<Uri?>(null) }
    var tempVideoUri by remember { mutableStateOf<Uri?>(null) }

    fun processImportedMedia(uri: Uri, isVideoHint: Boolean? = null) {
        val uriString = uri.toString()
        onAction(EditorAction.AddImage(uriString))
        onAction(EditorAction.SetMediaProcessing(uriString, true))
        coroutineScope.launch {
            val persistedPath = withContext(Dispatchers.IO) {
                MediaStorageManager.persistMedia(context, uri)
            }
            if (persistedPath != null) {
                onAction(EditorAction.ReplaceImage(uriString, persistedPath))
                val isVideo = isVideoHint ?: ExifUtils.isVideoPath(persistedPath)
                val isCompressVideosEnabled = if (isVideo) journalPrefs.isCompressVideosEnabled().first() else false
                val videoQuality = if (isVideo && isCompressVideosEnabled) journalPrefs.getVideoCompressionQuality().first() else 1080
                val isCompressPhotosEnabled = if (!isVideo) journalPrefs.isCompressPhotosEnabled().first() else false
                val photoQuality = if (!isVideo && isCompressPhotosEnabled) journalPrefs.getPhotoCompressionQuality().first() else 80
                val needsCompression = ((isVideo && isCompressVideosEnabled) || (!isVideo && isCompressPhotosEnabled)) &&
                    CompressUtils.shouldCompressMedia(context, persistedPath, targetVideoHeight = videoQuality, maxPhotoDimension = 2048)
                if (needsCompression) {
                    withContext(Dispatchers.IO) {
                        try {
                            CompressUtils.saveUncompressedOriginalFile(context, persistedPath)
                            if (isVideo) {
                                val preset = when {
                                    videoQuality <= 480 -> CompressionPreset.LOW
                                    videoQuality <= 720 -> CompressionPreset.MEDIUM
                                    else -> CompressionPreset.HIGH
                                }
                                CompressUtils.compressVideo(context, persistedPath, preset)
                            } else {
                                val preset = when {
                                    photoQuality <= 70 -> CompressionPreset.LOW
                                    photoQuality <= 80 -> CompressionPreset.MEDIUM
                                    else -> CompressionPreset.HIGH
                                }
                                CompressUtils.compressPhoto(context, persistedPath, preset)
                            }
                        } finally {
                            onAction(EditorAction.SetMediaProcessing(persistedPath, false))
                        }
                    }
                } else {
                    onAction(EditorAction.SetMediaProcessing(persistedPath, false))
                }
            } else {
                onAction(EditorAction.RemoveImage(uriString))
                onAction(EditorAction.SetMediaProcessing(uriString, false))
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        uris.forEach { processImportedMedia(it) }
    }

    val photoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success && tempCameraUri != null) {
            processImportedMedia(tempCameraUri!!, isVideoHint = false)
        }
    }

    val videoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CaptureVideo()
    ) { success ->
        if (success && tempVideoUri != null) {
            processImportedMedia(tempVideoUri!!, isVideoHint = true)
        }
    }

    if (dialogState.showCameraSelectionDialog) {
        JuneDialog(
            onDismissRequest = { dialogState.showCameraSelectionDialog = false },
            title = stringResource(R.string.capture_media),
            icon = R.drawable.add_a_photo_24px,
            confirmButton = {
                TextButton(onClick = {
                    dialogState.showCameraSelectionDialog = false
                    val uri = MediaStorageManager.createTempVideoUri(context)
                    tempVideoUri = uri
                    videoLauncher.launch(uri)
                }) { Text(stringResource(R.string.record_video)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    dialogState.showCameraSelectionDialog = false
                    val uri = MediaStorageManager.createTempPictureUri(context)
                    tempCameraUri = uri
                    photoLauncher.launch(uri)
                }) { Text(stringResource(R.string.take_photo)) }
            },
            text = { Text(stringResource(R.string.camera_options_message)) }
        )
    }

    if (dialogState.showExitDialog) {
        JuneActionSheet(
            onDismiss = {
                dialogState.showExitDialog = false
                switchCoordinator?.cancelPendingSwitch()
            },
            onConfirm = {
                val hasPlusStyling = (editorState.font != null || editorState.fontVariation != null || editorState.theme != null)
                if (!isPlus && hasPlusStyling) {
                    dialogState.showExitDialog = false
                    dialogState.onPlusSaveExitAfter = true
                    dialogState.showPlusSaveDialog = true
                } else {
                    dialogState.showExitDialog = false
                    editorState.images.forEach { CompressUtils.cleanUncompressedOriginalFile(context, it) }
                    onAction(EditorAction.SaveJournal)
                    finishNavigation()
                }
            },
            title = stringResource(R.string.save_entry),
            description = stringResource(R.string.save_progress_message),
            confirmButtonText = stringResource(R.string.action_save),
            confirmIcon = R.drawable.file_save_24px,
            dismissButtonText = stringResource(R.string.action_discard),
            dismissIcon = R.drawable.close_24px,
            onDismissAction = {
                dialogState.showExitDialog = false
                editorState.images.forEach { CompressUtils.restoreUncompressedOriginalFile(context, it) }
                onAction(EditorAction.DiscardChanges)
                finishNavigation()
            },
            icon = R.drawable.file_save_24px
        )
    }

    if (dialogState.showPlusSaveDialog) {
        JunePlusSaveDialog(
            onDismissRequest = {
                dialogState.showPlusSaveDialog = false
                switchCoordinator?.cancelPendingSwitch()
            },
            onUnlockPlus = {
                dialogState.showPlusSaveDialog = false
                plusSheetController.show {
                    editorState.images.forEach { CompressUtils.cleanUncompressedOriginalFile(context, it) }
                    onAction(EditorAction.SaveJournal)
                    if (dialogState.onPlusSaveExitAfter) {
                        finishNavigation()
                    }
                }
            },
            onSaveWithoutPlusStyling = {
                dialogState.showPlusSaveDialog = false
                onAction(EditorAction.SetJournalFont(fontName = null, variation = null))
                onAction(EditorAction.SetJournalTheme(theme = null))
                editorState.images.forEach { CompressUtils.cleanUncompressedOriginalFile(context, it) }
                onAction(EditorAction.SaveJournal)
                Toast.makeText(
                    context,
                    entrySavedMessage,
                    Toast.LENGTH_SHORT
                ).show()
                if (dialogState.onPlusSaveExitAfter) {
                    finishNavigation()
                }
            }
        )
    }

    if (dialogState.showDatePicker) {
        JuneDateTimePicker(
            initialDateTimeMillis = editorState.dateTime,
            mode = JuneDateTimePickerMode.BOTH,
            startOfWeek = editorState.startOfWeek,
            is24Hour = editorState.timeFormat == TimeFormat.TWENTY_FOUR_HOUR,
            initialTab = dialogState.datePickerInitialTab,
            onDateTimeSelected = { millis ->
                onAction(EditorAction.ChangeDateTime(millis))
                dialogState.showDatePicker = false
            },
            onDismiss = { dialogState.showDatePicker = false }
        )
    }

    if (dialogState.showLocationDialog) {
        AddLocationDialog(
            existingLocation = editorState.location,
            journalTheme = editorState.theme,
            onLocationSelected = { loc -> onAction(EditorAction.SetLocation(loc)) },
            onRemoveLocation = { onAction(EditorAction.RemoveLocation) },
            onDismiss = { dialogState.showLocationDialog = false }
        )
    }

    if (dialogState.showAddItemSheet) {
        AddItemSheet(
            onDismiss = { dialogState.showAddItemSheet = false },
            onTakePhotoClick = {
                dialogState.showAddItemSheet = false
                dialogState.showCameraSelectionDialog = true
            },
            onAddPhotoClick = {
                dialogState.showAddItemSheet = false
                galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
            },
            onAddAudioClick = {
                dialogState.showAddItemSheet = false
                navigator.navigateTo(Route.RecordAudio(), isSingleTop = true)
            },
            onAddSongClick = {
                dialogState.showAddItemSheet = false
                navigator.navigateTo(Route.AddSong, isSingleTop = true)
            },
            onAddLocationClick = {
                dialogState.showAddItemSheet = false
                dialogState.showLocationDialog = true
            }
        )
    }

    if (dialogState.showEmojiPicker) {
        EmojiPickerSheet(
            initialEmoji = editorState.emoji,
            onEmojiSelected = { emoji ->
                onAction(EditorAction.ChangeEmoji(emoji))
                dialogState.showEmojiPicker = false
            },
            onDismiss = { dialogState.showEmojiPicker = false }
        )
    }

    if (dialogState.showTagsDialog) {
        JournalTagsSheet(
            tags = editorState.tags,
            availableTags = editorState.availableTags,
            onSaveTags = { newTags -> onAction(EditorAction.UpdateTags(newTags)) },
            onSaveTagCustomization = { existing, canonical, cat, display, icon, image, shape ->
                onAction(
                    EditorAction.SaveTagCustomization(
                        existingTag = existing,
                        canonicalName = canonical,
                        category = cat,
                        displayName = display,
                        icon = icon,
                        imageFileName = image,
                        shape = shape
                    )
                )
            },
            onDismiss = { dialogState.showTagsDialog = false }
        )
    }

    ExportJournalSheet(
        journal = dialogState.journalToExport,
        onDismiss = { dialogState.journalToExport = null }
    )

    if (dialogState.showOptionsSheet) {
        val journalPreview = remember(editorState) {
            Journal(
                id = editorState.journalId ?: "",
                title = editorState.title,
                content = editorState.content,
                emoji = editorState.emoji,
                images = editorState.images,
                location = editorState.location,
                songDetails = editorState.songDetails,
                tags = editorState.tags,
                createdAt = editorState.createdAt,
                updatedAt = editorState.updatedAt,
                dateTime = editorState.dateTime,
                isBookmarked = editorState.isBookmarked,
                isArchived = editorState.isArchived,
                isDraft = editorState.isDraft,
                isLocked = editorState.isLocked,
                deletedAt = editorState.deletedAt,
                syncedAt = editorState.syncedAt,
                cloudId = editorState.cloudId
            )
        }
        JournalOptionsSheet(
            journal = journalPreview,
            is24Hour = editorState.timeFormat == TimeFormat.TWENTY_FOUR_HOUR,
            onDismiss = { dialogState.showOptionsSheet = false },
            onToggleBookmark = { onAction(EditorAction.ToggleBookmark) },
            onToggleLock = { onAction(EditorAction.ToggleLock) },
            onExportMarkdown = {
                dialogState.showOptionsSheet = false
                dialogState.journalToExport = journalPreview
            },
            onDeleteOrRestore = {
                if (editorState.isDeleted) {
                    onAction(EditorAction.RestoreJournal)
                } else {
                    onAction(EditorAction.DeleteJournal)
                }
            }
        )
    }
}