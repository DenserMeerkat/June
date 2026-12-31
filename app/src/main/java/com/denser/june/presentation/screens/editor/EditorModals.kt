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
import com.denser.june.core.domain.model.*
import com.denser.june.core.domain.model.enums.TimeFormat
import com.denser.june.core.media.exif.MediaMetadataReader
import com.denser.june.core.media.exif.model.MediaMetadata
import com.denser.june.core.media.storage.MediaStorageManager
import com.denser.june.presentation.components.*
import com.denser.june.presentation.components.journal.*
import com.denser.june.presentation.components.pickers.emoji.EmojiPickerSheet
import com.denser.june.presentation.components.sheets.*
import com.denser.june.presentation.navigation.*
import com.denser.june.presentation.plus.*
import com.denser.june.presentation.screens.editor.components.toolbar.ToolbarSheet
import com.denser.june.presentation.screens.editor.components.dialogs.*
import com.denser.june.presentation.screens.editor.components.tags.*
import kotlinx.coroutines.*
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
    var showToolbarSheet by mutableStateOf(false)
    var previewTag by mutableStateOf<Tag?>(null)
    var pendingTagRoute by mutableStateOf<String?>(null)
    var infoSong by mutableStateOf<SongDetails?>(null)
    var infoAudio by mutableStateOf<JournalAudio?>(null)
    var infoMediaPath by mutableStateOf<String?>(null)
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
    val isPlus = LocalIsPlus.current
    val plusSheetController = LocalPlusSheetController.current

    val entrySavedMessage = stringResource(R.string.entry_saved_default_theme)
    val switchCoordinator = LocalEditorSwitchCoordinator.current

    fun finishNavigation(discarded: Boolean = false) {
        val tagName = dialogState.pendingTagRoute
        if (tagName != null) {
            dialogState.pendingTagRoute = null
            if (discarded) {
                navigator.navigateBack()
            }
            navigator.navigateTo(Route.TagDetail(tagName), isSingleTop = true)
        } else if (switchCoordinator?.showUnsavedSwitchPrompt == true) {
            switchCoordinator.completePendingSwitch()
        } else {
            onAction(EditorAction.NavigateBack)
        }
    }

    var tempCameraUri by remember { mutableStateOf<Uri?>(null) }
    var tempVideoUri by remember { mutableStateOf<Uri?>(null) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onAction(EditorAction.ImportMedia(uris))
        }
    }

    val photoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success && tempCameraUri != null) {
            onAction(EditorAction.ImportMedia(listOf(tempCameraUri!!), isVideoHint = false))
        }
    }

    val videoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CaptureVideo()
    ) { success ->
        if (success && tempVideoUri != null) {
            onAction(EditorAction.ImportMedia(listOf(tempVideoUri!!), isVideoHint = true))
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
                dialogState.pendingTagRoute = null
                switchCoordinator?.cancelPendingSwitch()
            },
            onConfirm = {
                if (!isPlus && editorState.isPlusStylingActive) {
                    dialogState.showExitDialog = false
                    dialogState.onPlusSaveExitAfter = true
                    dialogState.showPlusSaveDialog = true
                } else {
                    dialogState.showExitDialog = false
                    onAction(EditorAction.SaveJournal(onComplete = { finishNavigation(discarded = false) }))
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
                onAction(EditorAction.DiscardChanges)
                finishNavigation(discarded = true)
            },
            icon = R.drawable.file_save_24px
        )
    }

    if (dialogState.showPlusSaveDialog) {
        JunePlusSaveDialog(
            onDismissRequest = {
                dialogState.showPlusSaveDialog = false
                dialogState.pendingTagRoute = null
                switchCoordinator?.cancelPendingSwitch()
            },
            onUnlockPlus = {
                dialogState.showPlusSaveDialog = false
                plusSheetController.show(
                    onPlusUnlocked = {
                        val onComplete = if (dialogState.onPlusSaveExitAfter) ({ finishNavigation() }) else null
                        onAction(EditorAction.SaveJournal(onComplete = onComplete))
                    },
                    onDismiss = {
                        dialogState.pendingTagRoute = null
                        switchCoordinator?.cancelPendingSwitch()
                    }
                )
            },
            onSaveWithoutPlusStyling = {
                dialogState.showPlusSaveDialog = false
                val shouldExit = dialogState.onPlusSaveExitAfter
                onAction(
                    EditorAction.SaveJournal(
                        onComplete = {
                            Toast.makeText(context, entrySavedMessage, Toast.LENGTH_SHORT).show()
                            if (shouldExit) finishNavigation()
                        },
                        stripPlusStyling = true
                    )
                )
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
            readOnly = editorState.isReadMode,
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

    dialogState.previewTag?.let { tag ->
        TagPreviewSheet(
            tag = tag,
            onViewJournals = {
                if (!editorState.isReadMode && !editorState.isDraft && editorState.isDirty) {
                    dialogState.previewTag = null
                    dialogState.pendingTagRoute = tag.name
                    dialogState.showExitDialog = true
                } else {
                    dialogState.previewTag = null
                    navigator.navigateTo(Route.TagDetail(tag.name), isSingleTop = true)
                }
            },
            onDismiss = { dialogState.previewTag = null }
        )
    }

    dialogState.infoSong?.let { song ->
        val journalSnapshot = remember(editorState) { editorState.toJournal() }
        SongInfoSheet(
            song = song,
            journal = journalSnapshot,
            showParentJournal = false,
            onDismiss = { dialogState.infoSong = null }
        )
    }

    dialogState.infoAudio?.let { audio ->
        val journalSnapshot = remember(editorState) { editorState.toJournal() }
        AudioInfoSheet(
            audio = audio,
            journal = journalSnapshot,
            showParentJournal = false,
            onDismiss = { dialogState.infoAudio = null }
        )
    }

    dialogState.infoMediaPath?.let { path ->
        EditorMediaInfoSheet(
            path = path,
            dateTime = editorState.dateTime,
            title = editorState.title,
            onDismiss = { dialogState.infoMediaPath = null }
        )
    }

    ExportJournalSheet(
        journal = dialogState.journalToExport,
        onDismiss = { dialogState.journalToExport = null }
    )

    if (dialogState.showToolbarSheet) {
        ToolbarSheet(
            config = editorState.editorToolbarConfig,
            onConfigChange = { onAction(EditorAction.UpdateToolbarConfig(it)) },
            onReset = { onAction(EditorAction.ResetToolbarConfig) },
            onDismiss = { dialogState.showToolbarSheet = false }
        )
    }

    if (dialogState.showOptionsSheet) {
        val journalPreview = remember(editorState) { editorState.toJournal() }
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

@Composable
internal fun EditorMediaInfoSheet(
    path: String,
    dateTime: Long,
    title: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val metadata by produceState<MediaMetadata?>(initialValue = null, key1 = path, key2 = dateTime, key3 = title) {
        value = withContext(Dispatchers.IO) {
            MediaMetadataReader.readMediaMetadata(
                context = context,
                path = path,
                fallbackDateTime = dateTime.takeIf { it > 946684800000L } ?: System.currentTimeMillis(),
                journalTitle = title
            )
        }
    }
    metadata?.let { meta ->
        MediaInfoSheet(
            metadata = meta,
            dateTime = dateTime,
            isJournalNavigationEnabled = false,
            onDismiss = onDismiss
        )
    }
}
