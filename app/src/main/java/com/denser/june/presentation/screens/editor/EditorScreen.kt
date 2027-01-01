package com.denser.june.presentation.screens.editor

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.*
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.*
import com.denser.hyphen.model.MarkupStyle
import com.denser.hyphen.state.HyphenTextState
import com.denser.hyphen.state.mentions
import com.denser.june.core.R
import com.denser.june.core.domain.model.*
import com.denser.june.core.domain.model.enums.*
import com.denser.june.core.media.color.*
import com.denser.june.core.media.exif.ExifUtils
import com.denser.june.core.media.storage.SongMediaStorage
import com.denser.june.core.utils.*
import com.denser.june.presentation.components.*
import com.denser.june.presentation.components.color.*
import com.denser.june.presentation.components.font.FontPanel
import com.denser.june.presentation.components.tags.rememberResolvedTags
import com.denser.june.presentation.navigation.*
import com.denser.june.presentation.plus.LocalIsPlus
import com.denser.june.presentation.screens.editor.components.*
import com.denser.june.presentation.screens.editor.components.items.*
import com.denser.june.presentation.theme.*
import com.denser.june.presentation.utils.rememberJuneHaptics
import kotlinx.coroutines.flow.first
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

    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val contentFocusRequester = remember { FocusRequester() }
    val dismissInput: () -> Unit = {
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
    }

    var isEditorFocused by remember { mutableStateOf(false) }
    var activeStylePanel by remember { mutableStateOf<EditorStylePanel?>(null) }
    var editorColorTab by rememberSaveable { mutableStateOf(ColorTab.COLOR) }
    var previewSlideKey by rememberSaveable { mutableStateOf<String?>(null) }
    var lastLoadedJournalId by remember { mutableStateOf(state.journalId) }

    LaunchedEffect(state.journalId) {
        val prevId = lastLoadedJournalId
        val nextId = state.journalId
        if (prevId != null && nextId != null && prevId != nextId) {
            scrollState.scrollTo(0)
            previewSlideKey = null
            dialogState.previewTag = null
            dialogState.infoSong = null
            dialogState.infoAudio = null
            dialogState.infoMediaPath = null
        }
        lastLoadedJournalId = nextId
    }

    val isFontMode = activeStylePanel == EditorStylePanel.Font
    val isColorMode = activeStylePanel == EditorStylePanel.Theme
    val isCustomizing = activeStylePanel != null

    val suggestedInlineTags = rememberInlineTagSuggestions(
        state = state,
        hyphenState = hyphenState,
        plainTextState = plainTextState,
        isBodyFocused = isEditorFocused,
        enabled = !state.isReadMode && !isCustomizing
    )

    val exitStyleMode = {
        if (activeStylePanel != null) {
            activeStylePanel = null
            viewModel.onAction(EditorAction.CommitStyleCustomization)
        }
    }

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

    LaunchedEffect(state.isReadMode) {
        if (state.isReadMode) {
            exitStyleMode()
            dismissInput()
        }
    }

    val switchCoordinator = LocalEditorSwitchCoordinator.current
    LaunchedEffect(switchCoordinator) {
        if (switchCoordinator?.consumeFocusNextEditor() == true && !state.isReadMode) {
            snapshotFlow { state.isLoading }.first { !it }
            if (!state.isReadMode) {
                contentFocusRequester.requestFocus()
                keyboardController?.show()
            }
        }
        switchCoordinator?.focusRequests?.collect {
            if (!state.isReadMode) {
                snapshotFlow { state.isLoading }.first { !it }
                if (!state.isReadMode) {
                    contentFocusRequester.requestFocus()
                    keyboardController?.show()
                }
            }
        }
    }
    LaunchedEffect(switchCoordinator?.showUnsavedSwitchPrompt) {
        if (switchCoordinator?.showUnsavedSwitchPrompt == true) {
            dismissInput()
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
        dismissInput()
        if (!state.isReadMode && !state.isDraft && state.isDirty) {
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
        enabled = (isEditorTop && (!isDockedSecondaryPane || !isPristineBlank)) || isCustomizing
    ) {
        if (isCustomizing) exitStyleMode() else onBack()
    }

    val resolvedBlocks = remember(state.images, state.audios, state.songDetails, state.location, state.mediaLayout) {
        reconcileMediaLayout(
            images = state.images,
            audios = state.audios,
            songDetails = state.songDetails,
            location = state.location,
            savedLayout = state.mediaLayout
        )
    }
    val orderedMediaPaths = remember(resolvedBlocks) { flattenMediaPaths(resolvedBlocks) }

    val isPlus = LocalIsPlus.current
    val showCloseButton = !isDockedSecondaryPane || !isPristineBlank || isCustomizing || state.isReadMode

    val triggerSave: () -> Unit = {
        dismissInput()
        exitStyleMode()
        if (!state.isLoading) {
            if (!isPlus && state.isPlusStylingActive) {
                dialogState.onPlusSaveExitAfter = false
                dialogState.showPlusSaveDialog = true
            } else {
                viewModel.onAction(EditorAction.SaveJournal())
            }
        }
    }

    val openEmojiPicker: (() -> Unit)? = if (!isCustomizing && !state.isReadMode) {
        {
            dismissInput()
            dialogState.showEmojiPicker = true
        }
    } else null

    val openItems: () -> Unit = {
        if (!isCustomizing) {
            navigator.navigateTo(Route.Items(journalId = state.journalId ?: ""), isSingleTop = true)
        }
    }

    val mediaOperations = rememberEditorItemActions(
        state = state,
        orderedMediaPaths = orderedMediaPaths,
        navigator = navigator,
        onAction = viewModel::onAction,
        onOpenItems = openItems,
        onMediaInfo = { dialogState.infoMediaPath = it },
        onLocationDialogOpen = { dialogState.showLocationDialog = true },
        readOnly = isCustomizing
    )

    JuneThemeWrapper(
        theme = state.theme,
        font = state.font,
        fontVariation = state.fontVariation
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            JuneScaffold(
                modifier = Modifier.onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown) {
                        val isMod = event.isCtrlPressed || event.isMetaPressed
                        when {
                            isMod && event.key == Key.Z && event.isShiftPressed -> {
                                if (!state.isReadMode && !isCustomizing && state.canRedo) {
                                    viewModel.onAction(EditorAction.Redo)
                                    true
                                } else false
                            }
                            isMod && event.key == Key.Z -> {
                                if (!state.isReadMode && !isCustomizing && state.canUndo) {
                                    viewModel.onAction(EditorAction.Undo)
                                    true
                                } else false
                            }
                            isMod && event.key == Key.Y -> {
                                if (!state.isReadMode && !isCustomizing && state.canRedo) {
                                    viewModel.onAction(EditorAction.Redo)
                                    true
                                } else false
                            }
                            isMod && event.key == Key.S -> {
                                if (state.showSaveButton) {
                                    triggerSave()
                                }
                                true
                            }
                            event.key == Key.Escape -> {
                                when {
                                    isCustomizing -> exitStyleMode()
                                    isEditorFocused -> dismissInput()
                                    !isDockedSecondaryPane || !isPristineBlank -> onBack()
                                }
                                true
                            }
                            else -> false
                        }
                    } else false
                },
                topBar = {},
                bottomBar = {},
                contentWindowInsets = ScaffoldDefaults.contentWindowInsets.only(WindowInsetsSides.Horizontal),
                containerColor = MaterialTheme.colorScheme.surface
            ) { _ ->
                val density = LocalDensity.current
                val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                var availableHeight by remember { mutableStateOf(0.dp) }
                var fixedContentHeight by remember { mutableStateOf(0.dp) }
                var topBarHeight by remember { mutableStateOf(statusBarTop + 80.dp) }
                val isImeVisible = WindowInsets.isImeVisible
                val imeTargetInsets = WindowInsets.imeAnimationTarget
                val navInsets = WindowInsets.navigationBars
                val isImeDocked by remember(state.isReadMode, density) {
                    derivedStateOf {
                        !state.isReadMode && imeTargetInsets.getBottom(density) > navInsets.getBottom(density)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { size ->
                            availableHeight = with(density) { size.height.toDp() }
                        }
                        .imePadding()
                ) {
                    if (!state.isLoading) {
                        val journalFontFamily = getJournalFontFamily(
                            fontName = state.font,
                            variation = state.fontVariation
                        )

                        val fontAnimDuration = 300
                        val fontEasing = FastOutSlowInEasing
                        val navBarBottom = navInsets.asPaddingValues().calculateBottomPadding()
                        val halfLineOffset = with(density) { (MaterialTheme.typography.bodyLarge.lineHeight / 2).toDp() }
                        val dockedBarInset = if (isImeVisible && !state.isReadMode && !isCustomizing) 52.dp else 0.dp

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = dockedBarInset)
                                .verticalScroll(scrollState),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Column(
                                modifier = Modifier
                                    .widthIn(max = 760.dp)
                                    .fillMaxWidth()
                            ) {
                                Spacer(modifier = Modifier.height((topBarHeight - 16.dp).coerceAtLeast(0.dp)))

                                val hasItems = resolvedBlocks.isNotEmpty()
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onSizeChanged { size ->
                                            fixedContentHeight = with(density) { size.height.toDp() }
                                        }
                                ) {
                                    AnimatedVisibility(
                                        visible = !isFontMode,
                                        enter = expandVertically(tween(fontAnimDuration, easing = fontEasing)) + fadeIn(tween(fontAnimDuration, easing = fontEasing)),
                                        exit = shrinkVertically(tween(fontAnimDuration, easing = fontEasing)) + fadeOut(tween(fontAnimDuration, easing = fontEasing))
                                    ) {
                                        if (hasItems) {
                                            Column {
                                                Spacer(modifier = Modifier.height(8.dp))
                                                ItemsPreview(
                                                    blocks = resolvedBlocks,
                                                    selectedSlideKey = previewSlideKey,
                                                    onSlideKeyChange = { previewSlideKey = it },
                                                    onDotsClick = if (!isCustomizing) openItems else null,
                                                    footer = { dots ->
                                                        EditorCarouselFooter(
                                                            isReadMode = state.isReadMode,
                                                            readOnly = isCustomizing,
                                                            emoji = state.emoji,
                                                            onEmojiClick = openEmojiPicker,
                                                            onShowAllClick = openItems,
                                                            dots = dots
                                                        )
                                                    }
                                                ) { block, cardShape, allowScrub ->
                                                    ItemBlockCard(
                                                        block = block,
                                                        operations = mediaOperations,
                                                        cardShape = cardShape,
                                                        processingMediaPaths = state.processingMediaPaths,
                                                        processingAudioIds = state.processingAudioIds,
                                                        readOnly = isCustomizing,
                                                        isReadMode = state.isReadMode,
                                                        journalId = state.journalId,
                                                        isLocked = state.isLocked,
                                                        allowScrub = allowScrub,
                                                        onAudioInfo = { dialogState.infoAudio = it },
                                                        onSongInfo = { dialogState.infoSong = it },
                                                        librarySongs = state.librarySongs,
                                                        isFetchingSong = state.isFetchingSong,
                                                        onAddSongToLibrary = if (!state.isReadMode && !isCustomizing) {
                                                            { viewModel.onAction(EditorAction.AddSongToLibrary(it)) }
                                                        } else null,
                                                        theme = state.theme
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    val editorDirection = when (state.editorLayoutDirection) {
                                        EditorLayoutDirection.AUTO -> if (LanguageHelper.isCurrentLocaleRtl()) LayoutDirection.Rtl else LayoutDirection.Ltr
                                        EditorLayoutDirection.LTR -> LayoutDirection.Ltr
                                        EditorLayoutDirection.RTL -> LayoutDirection.Rtl
                                    }

                                    val titleTextStyle = MaterialTheme.typography.headlineMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = journalFontFamily ?: MaterialTheme.typography.headlineMedium.fontFamily
                                    )

                                    CompositionLocalProvider(LocalLayoutDirection provides editorDirection) {
                                        Box(
                                            modifier = if (state.isReadMode || isCustomizing) {
                                                Modifier.suppressBringIntoView()
                                            } else {
                                                Modifier
                                            }
                                        ) {
                                            BasicTextField(
                                                value = state.title,
                                                onValueChange = { viewModel.onAction(EditorAction.ChangeTitle(it)) },
                                                readOnly = state.isReadMode || isCustomizing,
                                                textStyle = titleTextStyle.copy(color = MaterialTheme.colorScheme.onSurface),
                                                cursorBrush = SolidColor(
                                                    if (state.isReadMode || isCustomizing) Color.Transparent else MaterialTheme.colorScheme.primary
                                                ),
                                                keyboardOptions = KeyboardOptions(
                                                    capitalization = if (state.isKeyboardCapitalizationEnabled) KeyboardCapitalization.Sentences else KeyboardCapitalization.None
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp),
                                                decorationBox = { innerTextField ->
                                                    Box(contentAlignment = Alignment.CenterStart) {
                                                        if (state.title.isEmpty() && !state.isReadMode) {
                                                            Text(
                                                                text = stringResource(R.string.add_title),
                                                                style = titleTextStyle,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                                            )
                                                        }
                                                        innerTextField()
                                                    }
                                                }
                                            )
                                        }
                                    }

                                    AnimatedVisibility(
                                        visible = !isFontMode,
                                        enter = expandVertically(tween(fontAnimDuration, easing = fontEasing)) + fadeIn(tween(fontAnimDuration, easing = fontEasing)),
                                        exit = shrinkVertically(tween(fontAnimDuration, easing = fontEasing)) + fadeOut(tween(fontAnimDuration, easing = fontEasing))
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
                                            isReadMode = state.isReadMode,
                                            showEmoji = !hasItems,
                                            enabled = !isCustomizing,
                                            onEmojiClick = openEmojiPicker,
                                            onDatePickerOpen = {
                                                if (!isCustomizing && !state.isReadMode) {
                                                    dismissInput()
                                                    dialogState.datePickerInitialTab = 0
                                                    dialogState.showDatePicker = true
                                                }
                                            },
                                            onTimePickerOpen = {
                                                if (!isCustomizing && !state.isReadMode) {
                                                    dismissInput()
                                                    dialogState.datePickerInitialTab = 1
                                                    dialogState.showDatePicker = true
                                                }
                                            },
                                            onTagsClick = {
                                                if (!isCustomizing && !state.isReadMode) {
                                                    dismissInput()
                                                    dialogState.showTagsDialog = true
                                                }
                                            },
                                            onTagClick = { tag ->
                                                if (!isCustomizing) {
                                                    dismissInput()
                                                    dialogState.previewTag = tag
                                                }
                                            }
                                        )
                                    }
                                }

                                val stableBottomClearance = when {
                                    isCustomizing -> 380.dp + navBarBottom + halfLineOffset
                                    isImeVisible -> 16.dp + halfLineOffset
                                    else -> 96.dp + navBarBottom
                                }
                                val stableMinBarSpace = if (isImeVisible) 52.dp else 84.dp + navBarBottom

                                ContentEditor(
                                    state = hyphenState,
                                    plainTextState = plainTextState,
                                    onTextActivity = { hasText ->
                                        if (!hasText && (state.hasEditorText || state.content.isNotEmpty()) && !isEditorFocused) {
                                            return@ContentEditor
                                        }
                                        viewModel.onAction(EditorAction.MarkContentDirty(hasText))
                                    },
                                    onPlainTextChanged = { text, selection ->
                                        viewModel.onAction(EditorAction.OnPlainTextChanged(text, selection))
                                    },
                                    onFocusChanged = { isEditorFocused = it },
                                    focusRequester = contentFocusRequester,
                                    isMarkdownEnabled = state.isMarkdownEnabled,
                                    isKeyboardCapitalizationEnabled = state.isKeyboardCapitalizationEnabled,
                                    editorLayoutDirection = state.editorLayoutDirection,
                                    fontFamily = journalFontFamily,
                                    readOnly = state.isReadMode || isCustomizing,
                                    blockAllTouch = isCustomizing,
                                    isReadMode = state.isReadMode,
                                    availableTags = state.availableTags,
                                    onTagClick = { tag ->
                                        if (!isCustomizing) {
                                            dismissInput()
                                            dialogState.previewTag = tag
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(
                                            minHeight = (availableHeight - fixedContentHeight - topBarHeight - stableMinBarSpace).coerceAtLeast(84.dp)
                                        )
                                        .padding(bottom = stableBottomClearance)
                                )
                            }
                        }

                        EditorTopAppBar(
                            state = state,
                            activeStylePanel = activeStylePanel,
                            showCloseButton = showCloseButton,
                            onCloseClick = {
                                if (isCustomizing) exitStyleMode() else onBack()
                            },
                            onOptionsClick = {
                                dismissInput()
                                viewModel.onAction(EditorAction.SyncContentFromEditor)
                                dialogState.showOptionsSheet = true
                            },
                            onSaveClick = triggerSave,
                            onAction = viewModel::onAction,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .onSizeChanged { size ->
                                    topBarHeight = with(density) { size.height.toDp() }
                                }
                        )

                        EditorBottomBar(
                            state = state,
                            hyphenState = hyphenState,
                            isCustomizing = isCustomizing,
                            isImeVisible = isImeVisible,
                            isImeDocked = isImeDocked,
                            isBodyFocused = isEditorFocused,
                            showAddItemSheet = dialogState.showAddItemSheet,
                            onAttachClick = {
                                dismissInput()
                                dialogState.showAddItemSheet = true
                            },
                            onTagsClick = {
                                dismissInput()
                                dialogState.showTagsDialog = true
                            },
                            onStyleClick = { panel ->
                                dismissInput()
                                viewModel.onAction(EditorAction.BeginStyleCustomization)
                                activeStylePanel = panel
                            },
                            onEditToolbarClick = {
                                dismissInput()
                                dialogState.showToolbarSheet = true
                            },
                            onHideKeyboard = dismissInput,
                            onTagSelect = onTagSelect,
                            onFormatAction = {
                                viewModel.onAction(EditorAction.MarkContentDirty(state.hasEditorText || hyphenState.text.isNotBlank()))
                            },
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )

                        ReadModeBottomControls(
                            visible = state.isReadMode && !isCustomizing,
                            showEntryNav = state.showBottomEntryNav,
                            isDeleted = state.isDeleted,
                            hasPrevious = state.previousJournalId != null,
                            hasNext = state.nextJournalId != null,
                            onPreviousClick = { viewModel.onAction(EditorAction.OpenPreviousJournal) },
                            onNextClick = { viewModel.onAction(EditorAction.OpenNextJournal) },
                            onPrimaryClick = {
                                if (state.isDeleted) {
                                    viewModel.onAction(EditorAction.RestoreJournal)
                                } else {
                                    viewModel.onAction(EditorAction.EnterEditMode)
                                }
                            },
                            modifier = Modifier.align(
                                if (state.showBottomEntryNav) Alignment.BottomCenter else Alignment.BottomEnd
                            )
                        )

                        StylePanelSheet(
                            visible = isFontMode,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        ) {
                            FontPanel(
                                selectedFontName = state.font,
                                currentVariation = state.fontVariation,
                                onFontSelect = { newFont ->
                                    if (isFontMode) {
                                        val defaultVar = newFont?.let { FontPresets.getDefaultVariation(it) }
                                        viewModel.onAction(EditorAction.SetJournalFont(newFont, defaultVar))
                                    }
                                },
                                onVariationChange = { newVariation ->
                                    if (isFontMode) {
                                        viewModel.onAction(EditorAction.SetJournalFont(state.font, newVariation))
                                    }
                                },
                                showAppDefault = true,
                                contentHeight = 360.dp
                            )
                        }

                        StylePanelSheet(
                            visible = isColorMode,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        ) {
                            ThemePanel(
                                journalTheme = state.theme,
                                extractedMediaColors = extractedMediaColors,
                                extractedMediaThemes = extractedMediaThemes,
                                onThemeChange = { newTheme ->
                                    if (isColorMode) {
                                        viewModel.onAction(EditorAction.SetJournalTheme(newTheme))
                                    }
                                },
                                showAppDefault = true,
                                contentHeight = 360.dp,
                                selectedTab = editorColorTab,
                                onTabSelect = { editorColorTab = it }
                            )
                        }
                    }

                    EditorLoadingOverlay(
                        isLoading = state.isLoading,
                        modifier = Modifier.matchParentSize()
                    )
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
private fun rememberInlineTagSuggestions(
    state: EditorState,
    hyphenState: HyphenTextState,
    plainTextState: TextFieldState,
    isBodyFocused: Boolean,
    enabled: Boolean
): List<Tag> {
    val availableNames = remember(state.availableTags) { state.availableTags.map { it.name } }
    var suppressedTags by remember(state.journalId) { mutableStateOf(emptySet<String>()) }
    var previousTags by remember(state.journalId) { mutableStateOf(state.tags) }

    LaunchedEffect(state.tags) {
        val currentLower = state.tags.mapTo(HashSet()) { it.trim().lowercase() }
        val removed = previousTags
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() && it !in currentLower }
        if (removed.isNotEmpty()) {
            suppressedTags = suppressedTags + removed
        }
        previousTags = state.tags
    }

    fun detect(includeActive: Boolean, excluded: Set<String>, maxResults: Int): List<String> =
        if (state.isMarkdownEnabled) {
            TagUtils.findUnassignedMentions(
                mentions = hyphenState.tagMentions(includeActive = includeActive),
                assignedTags = state.tags,
                availableTags = availableNames,
                excludedTags = excluded,
                maxResults = maxResults
            )
        } else {
            TagUtils.findUnassignedInlineTags(
                content = plainTextState.text.toString(),
                assignedTags = state.tags,
                availableTags = availableNames,
                excludedTags = excluded,
                cursorPosition = if (includeActive) null else plainTextState.selection.end,
                maxResults = maxResults
            )
        }

    LaunchedEffect(state.journalId, state.isLoading, state.isDraft, state.isDirty) {
        if (!state.isLoading && !state.isDraft && !state.isDirty) {
            val baseline = detect(includeActive = true, excluded = emptySet(), maxResults = Int.MAX_VALUE)
            if (baseline.isNotEmpty()) {
                suppressedTags = suppressedTags + baseline.map { it.lowercase() }
            }
        }
    }

    val suggestedNames by remember(
        state.isLoading,
        state.isMarkdownEnabled,
        state.tags,
        availableNames,
        suppressedTags,
        isBodyFocused,
        enabled
    ) {
        derivedStateOf {
            if (!enabled || state.isLoading) return@derivedStateOf emptyList()
            detect(
                includeActive = !isBodyFocused,
                excluded = suppressedTags,
                maxResults = TagUtils.MAX_INLINE_TAG_SUGGESTIONS
            )
        }
    }

    return rememberResolvedTags(suggestedNames, state.availableTags)
}

private fun HyphenTextState.tagMentions(includeActive: Boolean): List<Pair<String, TagCategory>> {
    val completed = mentions().mapNotNull { span ->
        val style = span.style as? MarkupStyle.Mention ?: return@mapNotNull null
        val category = when (style.scheme) {
            "person" -> TagCategory.People
            "topic" -> TagCategory.Topics
            else -> return@mapNotNull null
        }
        style.id to category
    }
    if (!includeActive) return completed
    val active = activeTrigger?.let { trigger ->
        val category = when (trigger.config.trigger) {
            "@" -> TagCategory.People
            "#" -> TagCategory.Topics
            else -> return@let null
        }
        if (trigger.query.isBlank()) null else trigger.query to category
    } ?: return completed
    return completed + active
}

@Composable
private fun EditorCarouselFooter(
    isReadMode: Boolean,
    readOnly: Boolean,
    emoji: String?,
    onEmojiClick: (() -> Unit)?,
    onShowAllClick: () -> Unit,
    dots: (@Composable () -> Unit)?
) {
    val showEmoji = !isReadMode || emoji != null
    val showItems = !readOnly
    if (!showEmoji && !showItems && dots == null) return

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 6.dp)
    ) {
        if (showEmoji) {
            EditorEmojiPill(
                emoji = emoji,
                isReadMode = isReadMode,
                enabled = !readOnly,
                onClick = onEmojiClick,
                modifier = Modifier.align(Alignment.CenterStart)
            )
        }

        if (dots != null) {
            Box(modifier = Modifier.align(Alignment.Center)) {
                dots()
            }
        }

        if (showItems) {
            Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                JuneTooltip(text = stringResource(R.string.items)) {
                    Surface(
                        onClick = onShowAllClick,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.size(width = 48.dp, height = 32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(R.drawable.view_carousel_24px),
                                contentDescription = stringResource(R.string.items),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StylePanelSheet(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val duration = 300
    val easing = FastOutSlowInEasing
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(tween(duration, easing = easing)) { it } + fadeIn(tween(duration, easing = easing)),
        exit = slideOutVertically(tween(duration, easing = easing)) { it } + fadeOut(tween(duration, easing = easing)),
        modifier = modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth()
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            content()
            if (!visible) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clearAndSetSemantics {}
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                                }
                            }
                        }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ReadModeBottomControls(
    visible: Boolean,
    showEntryNav: Boolean,
    isDeleted: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onPreviousClick: () -> Unit,
    onNextClick: () -> Unit,
    onPrimaryClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberJuneHaptics()
    val fabSpatial = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val fabEffects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val primaryDesc = stringResource(if (isDeleted) R.string.action_restore else R.string.action_edit)
    val prevDesc = stringResource(R.string.previous)
    val nextDesc = stringResource(R.string.next)
    val interactionSources = remember { List(3) { MutableInteractionSource() } }

    AnimatedVisibility(
        visible = visible,
        enter = scaleIn(fabSpatial, initialScale = 0.7f) + fadeIn(fabEffects),
        exit = scaleOut(fabSpatial, targetScale = 0.7f) + fadeOut(fabEffects),
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        if (showEntryNav) {
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val compact = maxWidth < 340.dp || LocalDensity.current.fontScale >= 1.5f
                val navColors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.4f),
                    disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
                )

                ButtonGroup(
                    overflowIndicator = {},
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .widthIn(max = 360.dp)
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    entryNavButton(
                        iconRes = R.drawable.chevron_left_24px,
                        contentDescription = prevDesc,
                        enabled = hasPrevious,
                        interactionSource = interactionSources[0],
                        colors = navColors,
                        onClick = {
                            haptics.tick()
                            onPreviousClick()
                        }
                    )

                    customItem(
                        buttonGroupContent = {
                            Button(
                                onClick = {
                                    haptics.confirm()
                                    onPrimaryClick()
                                },
                                interactionSource = interactionSources[1],
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                elevation = null,
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier
                                    .weight(if (compact) 1.4f else 1.8f)
                                    .fillMaxHeight()
                                    .animateWidth(interactionSources[1])
                            ) {
                                if (compact) {
                                    Icon(
                                        painter = painterResource(R.drawable.edit_square_24px),
                                        contentDescription = primaryDesc,
                                        modifier = Modifier.size(24.dp)
                                    )
                                } else {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.edit_square_24px),
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = primaryDesc,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        },
                        menuContent = {}
                    )

                    entryNavButton(
                        iconRes = R.drawable.chevron_right_24px,
                        contentDescription = nextDesc,
                        enabled = hasNext,
                        interactionSource = interactionSources[2],
                        colors = navColors,
                        onClick = {
                            haptics.tick()
                            onNextClick()
                        }
                    )
                }
            }
        } else {
            JuneTooltip(text = primaryDesc) {
                FloatingActionButton(
                    onClick = {
                        haptics.confirm()
                        onPrimaryClick()
                    },
                    shape = MaterialShapes.Square.toShape(),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ) {
                    Icon(
                        painter = painterResource(
                            if (isDeleted) R.drawable.replay_24px else R.drawable.edit_square_24px
                        ),
                        contentDescription = primaryDesc,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun ButtonGroupScope.entryNavButton(
    iconRes: Int,
    contentDescription: String,
    enabled: Boolean,
    interactionSource: MutableInteractionSource,
    colors: ButtonColors,
    onClick: () -> Unit
) {
    customItem(
        buttonGroupContent = {
            FilledTonalButton(
                onClick = onClick,
                enabled = enabled,
                interactionSource = interactionSource,
                shape = CircleShape,
                colors = colors,
                elevation = null,
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .animateWidth(interactionSource)
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = contentDescription,
                    modifier = Modifier.size(24.dp)
                )
            }
        },
        menuContent = {}
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EditorLoadingOverlay(
    isLoading: Boolean,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = isLoading,
        enter = EnterTransition.None,
        exit = fadeOut(animationSpec = tween(180)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.Center
        ) {
            ContainedLoadingIndicator(
                modifier = Modifier.size(100.dp)
            )
        }
    }
}
