package com.denser.june.presentation.screens.editor

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.denser.june.core.R
import com.denser.june.core.domain.model.enums.EditorLayoutDirection
import com.denser.june.core.domain.model.enums.TimeFormat
import com.denser.june.core.media.color.*
import com.denser.june.core.media.compress.CompressUtils
import com.denser.june.core.media.exif.ExifUtils
import com.denser.june.core.media.storage.SongMediaStorage
import com.denser.june.core.utils.*
import com.denser.june.presentation.components.JuneScaffold
import com.denser.june.presentation.components.color.*
import com.denser.june.presentation.components.font.FontPanel
import com.denser.june.presentation.navigation.*
import com.denser.june.presentation.screens.editor.components.*
import com.denser.june.presentation.theme.*
import com.denser.june.presentation.utils.UiUtils
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import java.time.LocalTime

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class
)
@Composable
fun EditorScreen(
    viewModel: EditorVM = koinViewModel()
) {

    val navigator = koinInject<AppNavigator>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isMarkdownEnabled = state.isMarkdownEnabled
    val isKeyboardAutocorrectEnabled = state.isKeyboardAutocorrectEnabled
    val isKeyboardCapitalizationEnabled = state.isKeyboardCapitalizationEnabled
    val editorLayoutDirection = state.editorLayoutDirection
    val scrollState = rememberScrollState()
    val context = LocalContext.current

    val dialogState = rememberEditorDialogState()
    val hyphenState = viewModel.hyphenState
    val plainTextState = viewModel.plainTextState

    val activeTrigger = hyphenState.activeTrigger
    val activeTagQuery = activeTrigger
        ?.takeIf { it.config.trigger == "@" || it.config.trigger == "#" }
        ?.let { it.config.trigger + it.query }
    LaunchedEffect(activeTagQuery) {
        viewModel.onAction(EditorAction.SearchTags(activeTagQuery ?: ""))
    }

    val onTagSelect: (String) -> Unit = { tag ->
        val trimmed = tag.trim()
        if (trimmed.isNotBlank() && state.tags.none { it.equals(trimmed, ignoreCase = true) }) {
            viewModel.onAction(EditorAction.UpdateTags(state.tags + trimmed))
        }
    }
    val suggestedInlineTags = remember(state.content, state.tags) {
        TagUtils.findUnassignedInlineTags(state.content, state.tags)
    }

    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val contentFocusRequester = remember { FocusRequester() }


    var isEditorFocused by remember { mutableStateOf(false) }
    val showSaveButton = if (state.isDraft) state.hasContent else state.isDirty

    var isFontMode by remember { mutableStateOf(false) }
    var isColorMode by remember { mutableStateOf(false) }
    var editorColorTab by rememberSaveable { mutableStateOf(ColorTab.COLOR) }
    var previewSlideIndex by rememberSaveable { mutableIntStateOf(0) }

    var extractedMediaColors by remember { mutableStateOf<List<ExtractedMediaColor>>(emptyList()) }
    var extractedMediaThemes by remember { mutableStateOf<List<ExtractedMediaTheme>>(emptyList()) }
    var lastExtractedKey by remember { mutableStateOf<Pair<List<String>, Any?>?>(null) }
    val isInternetAllowed = LocalInternetAllowed.current

    LaunchedEffect(
        isColorMode,
        state.images,
        state.songDetails?.localThumbnailPath,
        state.songDetails?.thumbnailUrl,
        isInternetAllowed
    ) {
        if (!isColorMode) return@LaunchedEffect
        val songThumbnail: Any? = state.songDetails?.let { song ->
            SongMediaStorage.resolveSongMedia(context, song.localThumbnailPath, "art")
                ?: if (isInternetAllowed) song.thumbnailUrl else null
        }
        val photoPathsOnly = state.images.filterNot { ExifUtils.isVideoPath(it) }
        val key = photoPathsOnly to songThumbnail
        if (lastExtractedKey == key) return@LaunchedEffect
        val (colors, themes) = MediaColorExtractor.extractAll(
            context = context,
            imagePaths = photoPathsOnly,
            songThumbnail = songThumbnail
        )
        extractedMediaColors = colors
        extractedMediaThemes = themes
        lastExtractedKey = key
    }

    val isDockedSecondaryPane = LocalIsDockedSecondaryPane.current
    val isPristineBlank = state.isPristineBlank

    val switchCoordinator = LocalEditorSwitchCoordinator.current
    LaunchedEffect(switchCoordinator) {
        if (switchCoordinator?.consumeFocusNextEditor() == true) {
            contentFocusRequester.requestFocus()
            keyboardController?.show()
        }
        switchCoordinator?.focusRequests?.collect {
            contentFocusRequester.requestFocus()
            keyboardController?.show()
        }
    }
    LaunchedEffect(switchCoordinator?.showUnsavedSwitchPrompt) {
        if (switchCoordinator?.showUnsavedSwitchPrompt == true) {
            keyboardController?.hide()
            focusManager.clearFocus(force = true)
            dialogState.showExitDialog = true
        }
    }

    val formattedDate = remember(state.dateTime) { state.dateTime.toDateWithDay() }
    val compactFormattedDate = remember(state.dateTime) { state.dateTime.toMediumDate() }
    val formattedTime = remember(state.dateTime, state.timeFormat) {
        val time = state.dateTime.toLocalTime()
        if (time != LocalTime.MIDNIGHT) time.toFullTime(is24Hour = state.timeFormat == TimeFormat.TWENTY_FOUR_HOUR) else null
    }

    val onBack = {
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
        if (!state.isDraft && state.isDirty) {
            dialogState.showExitDialog = true
        } else {
            viewModel.onAction(EditorAction.NavigateBack)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.uiEvent.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onAction(EditorAction.Refresh)
    }

    val isEditorTop = LocalTopRoute.current is Route.Editor
    BackHandler(
        enabled = (isEditorTop && (!isDockedSecondaryPane || !isPristineBlank)) || isFontMode || isColorMode
    ) {
        if (isFontMode) {
            isFontMode = false
        } else if (isColorMode) {
            isColorMode = false
        } else {
            onBack()
        }
    }

    val isCustomizing = isFontMode || isColorMode

    val mediaOperations = remember(state.images, isCustomizing) {
        MediaOperations(
            onItemSheetToggle = { if (!isCustomizing) dialogState.showAddItemSheet = it },
            onRemoveMedia = {
                if (!isCustomizing) {
                    CompressUtils.cleanUncompressedOriginalFile(context, it)
                    viewModel.onAction(EditorAction.RemoveImage(it))
                }
            },
            onMoveToFront = {
                if (!isCustomizing) viewModel.onAction(
                    EditorAction.MoveImageToFront(
                        it
                    )
                )
            },
            onMediaClick = { path ->
                if (!isCustomizing) {
                    navigator.navigateTo(
                        Route.JournalMediaDetail(
                            journalId = state.journalId ?: "",
                            initialIndex = state.images.reversed().indexOf(path),
                            dateTime = state.dateTime
                        ),
                        isSingleTop = true
                    )
                }
            },
            frontMediaPath = state.images.lastOrNull(),
            onRemoveSong = { if (!isCustomizing) viewModel.onAction(EditorAction.RemoveSong) },
            onSongSheetToggle = {
                if (!isCustomizing) navigator.navigateTo(
                    Route.AddSong,
                    isSingleTop = true
                )
            },
            onTrimSong = {
                if (!isCustomizing) {
                    val song = state.songDetails ?: return@MediaOperations
                    viewModel.onAction(EditorAction.OpenClipTrimmer(song))
                    navigator.navigateTo(Route.AddSong, isSingleTop = true)
                }
            },
            onEditJournalSong = {
                if (!isCustomizing) {
                    viewModel.onAction(EditorAction.OpenJournalSongEdit)
                    navigator.navigateTo(Route.AddSong, isSingleTop = true)
                }
            },
            onRemoveLocation = { if (!isCustomizing) viewModel.onAction(EditorAction.RemoveLocation) },
            onLocationDialogToggle = { if (!isCustomizing) dialogState.showLocationDialog = true },
            onAudioClick = { initialAudioId ->
                if (!isCustomizing) navigator.navigateTo(
                    Route.RecordAudio(initialAudioId),
                    isSingleTop = true
                )
            },
            onRemoveAudio = { if (!isCustomizing) viewModel.onAction(EditorAction.RemoveAudio(it)) }
        )
    }

    val isPlus = com.denser.june.presentation.plus.LocalIsPlus.current
    val isPlusStylingActive =
        (state.font != null || state.fontVariation != null || state.theme != null)
    val showCloseButton = !isDockedSecondaryPane || !isPristineBlank || isFontMode || isColorMode

    JuneThemeWrapper(
        theme = state.theme,
        font = state.font,
        fontVariation = state.fontVariation
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            JuneScaffold(
                modifier = Modifier.onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown) {
                        val isModifierPressed = event.isCtrlPressed || event.isMetaPressed
                        when {
                            isModifierPressed && event.key == Key.S -> {
                                if (showSaveButton && !state.isLoading) {
                                    keyboardController?.hide()
                                    focusManager.clearFocus(force = true)
                                    if (!isPlus && isPlusStylingActive) {
                                        dialogState.onPlusSaveExitAfter = false
                                        dialogState.showPlusSaveDialog = true
                                    } else {
                                        state.images.forEach {
                                            CompressUtils.cleanUncompressedOriginalFile(
                                                context,
                                                it
                                            )
                                        }
                                        viewModel.onAction(EditorAction.SaveJournal)
                                    }
                                }
                                true
                            }

                            event.key == Key.Escape -> {
                                when {
                                    isFontMode -> isFontMode = false
                                    isColorMode -> isColorMode = false
                                    isEditorFocused -> {
                                        keyboardController?.hide()
                                        focusManager.clearFocus(force = true)
                                    }

                                    else -> onBack()
                                }
                                true
                            }

                            else -> false
                        }
                    } else {
                        false
                    }
                },
                topBar = {
                    EditorTopAppBar(
                        isFontMode = isFontMode,
                        isColorMode = isColorMode,
                        showAddItemSheet = dialogState.showAddItemSheet,
                        showSaveButton = showSaveButton,
                        isLoading = state.isLoading,
                        isPlusStylingActive = isPlusStylingActive,
                        showCloseButton = showCloseButton,
                        onCloseClick = {
                            if (isFontMode) isFontMode = false
                            else if (isColorMode) isColorMode = false
                            else onBack()
                        },
                        isFontDirty = state.isFontDirty,
                        onResetFont = {
                            viewModel.onAction(
                                EditorAction.SetJournalFont(
                                    state.initialFont,
                                    state.initialFontVariation
                                )
                            )
                        },
                        isThemeDirty = state.isThemeDirty,
                        onResetTheme = {
                            viewModel.onAction(EditorAction.SetJournalTheme(state.initialTheme))
                        },
                        onFontModeToggle = {
                            keyboardController?.hide()
                            focusManager.clearFocus(force = true)
                            isColorMode = false
                            isFontMode = !isFontMode
                        },
                        onColorModeToggle = {
                            keyboardController?.hide()
                            focusManager.clearFocus(force = true)
                            isFontMode = false
                            isColorMode = !isColorMode
                        },
                        onAddItemClick = {
                            keyboardController?.hide()
                            focusManager.clearFocus(force = true)
                            dialogState.showAddItemSheet = true
                        },
                        onSaveClick = {
                            keyboardController?.hide()
                            focusManager.clearFocus(force = true)
                            if (!state.isLoading) {
                                if (!isPlus && isPlusStylingActive) {
                                    dialogState.onPlusSaveExitAfter = false
                                    dialogState.showPlusSaveDialog = true
                                } else {
                                    state.images.forEach {
                                        CompressUtils.cleanUncompressedOriginalFile(
                                            context,
                                            it
                                        )
                                    }
                                    viewModel.onAction(EditorAction.SaveJournal)
                                }
                            }
                        },
                        onOptionsClick = {
                            keyboardController?.hide()
                            focusManager.clearFocus(force = true)
                            dialogState.showOptionsSheet = true
                        }
                    )
                },
                bottomBar = {},
                containerColor = MaterialTheme.colorScheme.surface
            ) { _ ->
                val density = LocalDensity.current
                var availableHeight by remember { mutableStateOf(0.dp) }
                var fixedContentHeight by remember { mutableStateOf(0.dp) }
                var toolbarHeight by remember { mutableStateOf(0.dp) }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding()
                        .onSizeChanged { size ->
                            availableHeight = with(density) { size.height.toDp() }
                        }
                ) {

                    val journalFontFamily = getJournalFontFamily(
                        fontName = state.font,
                        variation = state.fontVariation
                    )

                    val fontAnimDuration = 300
                    val fontEasing = FastOutSlowInEasing
                    val fontEnterTransition = remember {
                        slideInVertically(
                            animationSpec = tween(fontAnimDuration, easing = fontEasing),
                            initialOffsetY = { it }
                        ) + fadeIn(animationSpec = tween(fontAnimDuration, easing = fontEasing))
                    }
                    val fontExitTransition = remember {
                        slideOutVertically(
                            animationSpec = tween(fontAnimDuration, easing = fontEasing),
                            targetOffsetY = { it }
                        ) + fadeOut(animationSpec = tween(fontAnimDuration, easing = fontEasing))
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .verticalScroll(scrollState),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                Column(
                                    modifier = Modifier
                                        .widthIn(max = 760.dp)
                                        .fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onSizeChanged { size ->
                                                fixedContentHeight =
                                                    with(density) { size.height.toDp() }
                                            }
                                    ) {
                                        AnimatedVisibility(
                                            visible = !isFontMode,
                                            enter = expandVertically(
                                                animationSpec = tween(
                                                    fontAnimDuration,
                                                    easing = fontEasing
                                                )
                                            ) + fadeIn(
                                                animationSpec = tween(
                                                    fontAnimDuration,
                                                    easing = fontEasing
                                                )
                                            ),
                                            exit = shrinkVertically(
                                                animationSpec = tween(
                                                    fontAnimDuration,
                                                    easing = fontEasing
                                                )
                                            ) + fadeOut(
                                                animationSpec = tween(
                                                    fontAnimDuration,
                                                    easing = fontEasing
                                                )
                                            )
                                        ) {
                                            if (state.images.isNotEmpty() || state.audios.isNotEmpty() || state.songDetails != null || state.location != null) {
                                                Spacer(modifier = Modifier.height(8.dp))
                                                JournalItemsPreview(
                                                    mediaPaths = state.images,
                                                    audios = state.audios,
                                                    mediaOperations = mediaOperations,
                                                    songDetails = state.songDetails,
                                                    location = state.location,
                                                    processingMediaPaths = state.processingMediaPaths,
                                                    processingAudioIds = state.processingAudioIds,
                                                    readOnly = isCustomizing,
                                                    selectedSlideIndex = previewSlideIndex,
                                                    onSlideIndexChange = { previewSlideIndex = it },
                                                    theme = state.theme,
                                                    onAudioClick = { initialAudioId ->
                                                        if (!isCustomizing) {
                                                            navigator.navigateTo(
                                                                Route.RecordAudio(
                                                                    initialAudioId
                                                                ), isSingleTop = true
                                                            )
                                                        }
                                                    },
                                                    onShowAllClick = {
                                                        if (!isCustomizing) {
                                                            navigator.navigateTo(
                                                                Route.JournalMedia(
                                                                    journalId = state.journalId
                                                                        ?: ""
                                                                ),
                                                                isSingleTop = true
                                                            )
                                                        }
                                                    }
                                                )
                                            }
                                        }

                                        val editorDirection = when (editorLayoutDirection) {
                                            EditorLayoutDirection.AUTO -> if (LanguageHelper.isCurrentLocaleRtl()) LayoutDirection.Rtl else LayoutDirection.Ltr
                                            EditorLayoutDirection.LTR -> LayoutDirection.Ltr
                                            EditorLayoutDirection.RTL -> LayoutDirection.Rtl
                                        }

                                        val titleTextStyle =
                                            MaterialTheme.typography.headlineMedium.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontFamily = journalFontFamily
                                                    ?: MaterialTheme.typography.headlineMedium.fontFamily
                                            )

                                        CompositionLocalProvider(LocalLayoutDirection provides editorDirection) {
                                            TextField(
                                                value = state.title,
                                                onValueChange = {
                                                    viewModel.onAction(
                                                        EditorAction.ChangeTitle(
                                                            it
                                                        )
                                                    )
                                                },
                                                readOnly = isCustomizing,
                                                modifier = Modifier.fillMaxWidth(),
                                                placeholder = {
                                                    Text(
                                                        stringResource(R.string.add_title),
                                                        style = titleTextStyle,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                                            alpha = 0.5f
                                                        )
                                                    )
                                                },
                                                keyboardOptions = KeyboardOptions(
                                                    capitalization = if (isKeyboardCapitalizationEnabled) KeyboardCapitalization.Sentences else KeyboardCapitalization.None,
                                                    autoCorrectEnabled = isKeyboardAutocorrectEnabled
                                                ),
                                                textStyle = titleTextStyle,
                                                colors = UiUtils.getTransparentTextFieldColors()
                                            )
                                        }

                                        AnimatedVisibility(
                                            visible = !isFontMode,
                                            enter = expandVertically(
                                                animationSpec = tween(
                                                    fontAnimDuration,
                                                    easing = fontEasing
                                                )
                                            ) + fadeIn(
                                                animationSpec = tween(
                                                    fontAnimDuration,
                                                    easing = fontEasing
                                                )
                                            ),
                                            exit = shrinkVertically(
                                                animationSpec = tween(
                                                    fontAnimDuration,
                                                    easing = fontEasing
                                                )
                                            ) + fadeOut(
                                                animationSpec = tween(
                                                    fontAnimDuration,
                                                    easing = fontEasing
                                                )
                                            )
                                        ) {
                                            EditorMetadataBar(
                                                emoji = state.emoji,
                                                formattedDate = formattedDate,
                                                compactFormattedDate = compactFormattedDate,
                                                formattedTime = formattedTime,
                                                tags = state.tags,
                                                availableTags = state.availableTags,
                                                suggestedTags = suggestedInlineTags,
                                                onTagSuggestionClick = onTagSelect,
                                                enabled = !isCustomizing,
                                                onEmojiClick = {
                                                    if (!isCustomizing) {
                                                        keyboardController?.hide()
                                                        focusManager.clearFocus()
                                                        dialogState.showEmojiPicker = true
                                                    }
                                                },
                                                onDatePickerOpen = {
                                                    if (!isCustomizing) {
                                                        keyboardController?.hide()
                                                        focusManager.clearFocus()
                                                        dialogState.datePickerInitialTab = 0
                                                        dialogState.showDatePicker = true
                                                    }
                                                },
                                                onTimePickerOpen = {
                                                    if (!isCustomizing) {
                                                        keyboardController?.hide()
                                                        focusManager.clearFocus()
                                                        dialogState.datePickerInitialTab = 1
                                                        dialogState.showDatePicker = true
                                                    }
                                                },
                                                onTagsClick = {
                                                    if (!isCustomizing) {
                                                        keyboardController?.hide()
                                                        focusManager.clearFocus()
                                                        dialogState.showTagsDialog = true
                                                    }
                                                }
                                            )
                                        }
                                    }

                                    JournalContentEditor(
                                        state = hyphenState,
                                        plainTextState = plainTextState,
                                        onContentChange = { newContent ->
                                            if (newContent != state.content) {
                                                if (newContent.isEmpty() && state.content.isNotEmpty() && !isEditorFocused) {
                                                    return@JournalContentEditor
                                                }
                                                viewModel.onAction(
                                                    EditorAction.ChangeContent(
                                                        newContent
                                                    )
                                                )
                                            }
                                        },
                                        onFocusChanged = { isEditorFocused = it },
                                        focusRequester = contentFocusRequester,
                                        isMarkdownEnabled = isMarkdownEnabled,
                                        isKeyboardAutocorrectEnabled = isKeyboardAutocorrectEnabled,
                                        isKeyboardCapitalizationEnabled = isKeyboardCapitalizationEnabled,
                                        editorLayoutDirection = editorLayoutDirection,
                                        fontFamily = journalFontFamily,
                                        readOnly = isFontMode || isColorMode,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(
                                                minHeight = (availableHeight - fixedContentHeight - toolbarHeight).coerceAtLeast(
                                                    84.dp
                                                )
                                            )
                                            .padding(
                                                bottom = with(density) {
                                                    val halfLineOffset =
                                                        (MaterialTheme.typography.bodyLarge.lineHeight / 2).toDp()
                                                    val navBarBottom =
                                                        WindowInsets.navigationBars.asPaddingValues()
                                                            .calculateBottomPadding()
                                                    when {
                                                        isFontMode || isColorMode -> 380.dp + navBarBottom + halfLineOffset
                                                        WindowInsets.isImeVisible -> 16.dp + halfLineOffset
                                                        else -> 16.dp + navBarBottom
                                                    }
                                                }
                                            )
                                    )
                                }
                            }

                            if (!isFontMode && !isColorMode && isEditorFocused && isMarkdownEnabled) {
                                EditorToolbar(
                                    state = hyphenState,
                                    activeTrigger = activeTrigger,
                                    tagSuggestions = state.tagSuggestions,
                                    currentTags = state.tags,
                                    availableTags = state.availableTags,
                                    onTagSelect = onTagSelect,
                                    modifier = Modifier
                                        .widthIn(max = 760.dp)
                                        .fillMaxWidth()
                                        .onSizeChanged { size ->
                                            toolbarHeight = with(density) { size.height.toDp() }
                                        }
                                )
                            }
                        }

                        EditorLoadingOverlay(
                            isLoading = state.isLoading,
                            modifier = Modifier.matchParentSize()
                        )

                        AnimatedVisibility(
                            visible = isFontMode,
                            enter = fontEnterTransition,
                            exit = fontExitTransition,
                            modifier = Modifier
                                .widthIn(max = 560.dp)
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                        ) {
                            FontPanel(
                                selectedFontName = state.font,
                                currentVariation = state.fontVariation,
                                onFontSelect = { newFont ->
                                    val defaultVar =
                                        newFont?.let { FontPresets.getDefaultVariation(it) }
                                    viewModel.onAction(
                                        EditorAction.SetJournalFont(
                                            newFont,
                                            defaultVar
                                        )
                                    )
                                },
                                onVariationChange = { newVariation ->
                                    viewModel.onAction(
                                        EditorAction.SetJournalFont(
                                            state.font,
                                            newVariation
                                        )
                                    )
                                },
                                showAppDefault = true,
                                contentHeight = 360.dp
                            )
                        }

                        AnimatedVisibility(
                            visible = isColorMode,
                            enter = fontEnterTransition,
                            exit = fontExitTransition,
                            modifier = Modifier
                                .widthIn(max = 560.dp)
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                        ) {
                            ThemePanel(
                                journalTheme = state.theme,
                                extractedMediaColors = extractedMediaColors,
                                extractedMediaThemes = extractedMediaThemes,
                                onThemeChange = { newTheme ->
                                    viewModel.onAction(EditorAction.SetJournalTheme(newTheme))
                                },
                                showAppDefault = true,
                                contentHeight = 360.dp,
                                selectedTab = editorColorTab,
                                onTabSelect = { editorColorTab = it }
                            )
                        }
                    }
                }
            }

            EditorModals(
                dialogState = dialogState,
                editorState = state,
                onAction = viewModel::onAction
            )
        }
    }
}

@Composable
private fun EditorLoadingOverlay(
    isLoading: Boolean,
    modifier: Modifier = Modifier,
) {
    var showSpinner by remember { mutableStateOf(false) }

    LaunchedEffect(isLoading) {
        if (isLoading) {
            kotlinx.coroutines.delay(120L)
            showSpinner = true
        } else {
            showSpinner = false
        }
    }

    if (isLoading) {
        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.Center
        ) {
            AnimatedVisibility(
                visible = showSpinner,
                enter = fadeIn(animationSpec = tween(150)),
                exit = fadeOut(animationSpec = tween(150))
            ) {
                Surface(
                    modifier = Modifier.size(64.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 3.dp,
                        )
                    }
                }
            }
        }
    }
}