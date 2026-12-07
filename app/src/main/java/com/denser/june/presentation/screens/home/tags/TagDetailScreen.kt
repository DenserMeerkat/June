package com.denser.june.presentation.screens.home.tags

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.res.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.denser.june.core.R
import com.denser.june.core.domain.model.*
import com.denser.june.core.domain.model.enums.TimeFormat
import com.denser.june.presentation.components.*
import com.denser.june.presentation.components.journal.*
import com.denser.june.presentation.components.tags.TagCustomizationSheet
import com.denser.june.presentation.navigation.*
import com.denser.june.presentation.screens.home.components.dayJournalGroup
import com.denser.june.presentation.screens.home.tags.components.*
import com.denser.june.presentation.utils.*
import kotlinx.coroutines.delay
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TagDetailScreen(
    tagName: String,
    viewModel: TagDetailVM = koinViewModel(key = tagName, parameters = { parametersOf(tagName) })
) {
    val navigator = koinInject<AppNavigator>()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val is24Hour = uiState.timeFormat == TimeFormat.TWENTY_FOUR_HOUR

    val isMultiTagMode = uiState.activeTags.size > 1
    val resolvedTag = uiState.tag ?: Tag(name = uiState.primaryTagName)
    val categorySpec = TagUiUtils.getCategoryUiSpec(resolvedTag.category)

    var showEditSheet by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var selectedJournalForOptions by remember { mutableStateOf<Journal?>(null) }
    var journalToExport by remember { mutableStateOf<Journal?>(null) }

    val isTagDetailActive = LocalActivePrimaryHomeRoute.current == Route.TagDetail(tagName)
    val hasActiveModal = showEditSheet ||
        showDeleteDialog ||
        selectedJournalForOptions != null ||
        journalToExport != null

    BackHandler(enabled = isTagDetailActive && !hasActiveModal) {
        navigator.navigateBack()
    }

    var showLoadingIndicator by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.isInitialLoading) {
        if (uiState.isInitialLoading) {
            delay(100L)
            showLoadingIndicator = true
        } else {
            showLoadingIndicator = false
        }
    }

    val layoutClass = LocalJuneLayoutClass.current
    val isSplitActive = LocalIsSplitLayoutActive.current
    val activeJournalId = if (isSplitActive) LocalEditorSwitchCoordinator.current?.activeJournalId else null
    val onCreateJournal = {
        navigator.navigateTo(
            Route.Editor(
                initialTags = uiState.activeTags,
                sessionNonce = System.nanoTime()
            ),
            isSingleTop = true
        )
    }

    JuneScaffold(
        topBar = {
            TagDetailTopBar(
                activeTags = uiState.activeTags,
                tagMetadataMap = uiState.tagMetadataMap,
                isMultiTagMode = isMultiTagMode,
                onNavigateBack = { navigator.navigateBack() },
                onRemoveActiveTag = viewModel::removeActiveTag,
                onEdit = { showEditSheet = true },
                onDelete = { showDeleteDialog = true },
                onClearFilters = viewModel::clearFilters
            )
        },
        floatingActionButtonPosition = FabPosition.Center,
        floatingActionButton = {
            if (!uiState.isInitialLoading && uiState.journals?.isNotEmpty() == true) {
                ExtendedFloatingActionButton(
                    onClick = onCreateJournal,
                    shape = CircleShape,
                    containerColor = categorySpec.containerColor,
                    contentColor = categorySpec.color,
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.add_2_24px),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    text = {
                        Text(
                            text = stringResource(R.string.new_journal),
                            maxLines = 1
                        )
                    }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            val contentModifier = if (layoutClass == JuneLayoutClass.Medium) {
                Modifier.widthIn(max = 760.dp).fillMaxSize()
            } else {
                Modifier.fillMaxSize()
            }

            if (uiState.isInitialLoading) {
                if (showLoadingIndicator) {
                    JunePlaceholderPage(
                        modifier = contentModifier,
                        isLoading = true
                    )
                } else {
                    Box(modifier = contentModifier)
                }
            } else {
                Column(modifier = contentModifier) {
                    AnimatedVisibility(
                        visible = uiState.availableFilters.isNotEmpty(),
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        CoTagActionBar(
                            availableTags = uiState.availableFilters,
                            tagMetadataMap = uiState.tagMetadataMap,
                            onAddTag = viewModel::toggleFilter
                        )
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 140.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        item(key = "hero_header") {
                            AnimatedVisibility(
                                visible = !isMultiTagMode,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                TagDetailHeroHeader(
                                    tag = resolvedTag,
                                    categorySpec = categorySpec,
                                    entryCount = uiState.journals?.size ?: resolvedTag.entryCount,
                                    onAvatarClick = { showEditSheet = true }
                                )
                            }
                        }

                        if (uiState.journals.isNullOrEmpty()) {
                            item {
                                TagDetailEmptyPlaceholder(
                                    categorySpec = categorySpec,
                                    isFiltered = isMultiTagMode,
                                    onCreateJournal = onCreateJournal,
                                    onClearFilters = viewModel::clearFilters,
                                    modifier = Modifier.fillParentMaxHeight(0.55f)
                                )
                            }
                        } else {
                            uiState.dayGroups?.forEach { dayGroup ->
                                dayJournalGroup(
                                    date = dayGroup.date,
                                    journals = dayGroup.journals,
                                    is24Hour = is24Hour,
                                    activeJournalId = activeJournalId,
                                    onToggleBookmark = { viewModel.toggleBookmark(it) },
                                    onJournalClick = { journal ->
                                        navigator.navigateTo(Route.Editor(journal.id), isSingleTop = true)
                                    },
                                    onLongClick = { selectedJournalForOptions = it },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditSheet) {
        TagCustomizationSheet(
            existingTag = resolvedTag,
            existingTagNames = uiState.tagMetadataMap.keys,
            onDismiss = { showEditSheet = false },
            onSave = { result ->
                viewModel.saveCustomization(
                    canonicalName = result.canonicalName,
                    displayName = result.displayName,
                    icon = result.icon,
                    imageFileName = result.imageFileName,
                    shape = result.shape
                )
                showEditSheet = false
            }
        )
    }

    if (showDeleteDialog) {
        JuneActionSheet(
            onDismiss = { showDeleteDialog = false },
            onConfirm = {
                showDeleteDialog = false
                viewModel.deleteTag { navigator.navigateBack() }
            },
            title = stringResource(R.string.delete_tag_title),
            description = "${stringResource(R.string.about_to_delete)} \"${resolvedTag.effectiveLabel}\".\n\n${stringResource(R.string.delete_tag_warning)}",
            confirmButtonText = stringResource(R.string.action_delete),
            icon = R.drawable.delete_24px,
            isDestructive = true
        )
    }

    val currentJournalForOptions = remember(selectedJournalForOptions, uiState.journals) {
        val id = selectedJournalForOptions?.id ?: return@remember null
        uiState.journals?.find { it.id == id }
    }

    ExportJournalSheet(
        journal = journalToExport,
        onDismiss = { journalToExport = null }
    )

    JournalOptionsSheet(
        journal = currentJournalForOptions,
        is24Hour = is24Hour,
        onDismiss = { selectedJournalForOptions = null },
        onToggleBookmark = { currentJournalForOptions?.id?.let { viewModel.toggleBookmark(it) } },
        onToggleLock = { currentJournalForOptions?.id?.let { viewModel.toggleLock(it) } },
        onExportMarkdown = {
            journalToExport = currentJournalForOptions
            selectedJournalForOptions = null
        },
        onDeleteOrRestore = {
            currentJournalForOptions?.let {
                if (it.isDeleted) viewModel.restoreJournal(it.id)
                else viewModel.softDelete(it.id)
            }
        }
    )
}
