package com.denser.june.presentation.screens.search

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.denser.june.core.R
import com.denser.june.core.domain.model.Journal
import com.denser.june.core.domain.model.enums.TimeFormat
import com.denser.june.core.domain.preferences.JournalPreferences
import com.denser.june.presentation.components.*
import com.denser.june.presentation.components.journal.*
import com.denser.june.presentation.navigation.*
import com.denser.june.presentation.screens.home.components.dayJournalGroup
import com.denser.june.presentation.screens.home.journals.SectionHeader
import com.denser.june.presentation.screens.search.components.*
import com.denser.june.presentation.utils.UiUtils
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import java.time.DayOfWeek

@OptIn(
    ExperimentalFoundationApi::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalMaterial3Api::class
)
@Composable
fun SearchScreen(
    viewModel: SearchVM = koinViewModel()
) {
    val navigator = koinInject<AppNavigator>()
    val journalPrefs = koinInject<JournalPreferences>()
    val startOfWeek by journalPrefs.startOfWeek().collectAsStateWithLifecycle(initialValue = DayOfWeek.SUNDAY)

    val timeFormat by viewModel.timeFormat.collectAsStateWithLifecycle()
    val is24Hour = timeFormat == TimeFormat.TWENTY_FOUR_HOUR

    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val hasActiveFilters by viewModel.hasActiveFilters.collectAsStateWithLifecycle()
    val feedState by viewModel.feedUiState.collectAsStateWithLifecycle()
    val smartSuggestions by viewModel.smartSuggestions.collectAsStateWithLifecycle()
    val allTags by viewModel.allTags.collectAsStateWithLifecycle()
    val tagMetadataMap by viewModel.tagMetadataMap.collectAsStateWithLifecycle()

    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()

    var showFilterSheet by remember { mutableStateOf(false) }
    var selectedJournalForOptions by remember { mutableStateOf<Journal?>(null) }
    var journalToExport by remember { mutableStateOf<Journal?>(null) }

    val isSearchRouteActive = LocalActivePrimaryHomeRoute.current == Route.Search
    val hasActiveModal = showFilterSheet || selectedJournalForOptions != null || journalToExport != null

    val onClose: () -> Unit = {
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
        navigator.navigateBack()
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    LaunchedEffect(filters, searchQuery, feedState.isFiltered) {
        listState.scrollToItem(0)
    }

    BackHandler(enabled = isSearchRouteActive && !hasActiveModal) {
        onClose()
    }

    ExportJournalSheet(
        journal = journalToExport,
        onDismiss = { journalToExport = null }
    )

    val currentJournalForOptions = remember(selectedJournalForOptions, feedState.journals) {
        val id = selectedJournalForOptions?.id ?: return@remember null
        feedState.journals.find { it.id == id }
    }

    JournalOptionsSheet(
        journal = currentJournalForOptions,
        is24Hour = is24Hour,
        onDismiss = { selectedJournalForOptions = null },
        onToggleBookmark = {
            currentJournalForOptions?.id?.let { viewModel.toggleBookmark(it) }
        },
        onToggleLock = {
            currentJournalForOptions?.id?.let { viewModel.toggleLock(it) }
        },
        onExportMarkdown = {
            journalToExport = currentJournalForOptions
            selectedJournalForOptions = null
        },
        onDeleteOrRestore = {
            currentJournalForOptions?.let {
                if (it.isDeleted) {
                    viewModel.restoreJournal(it.id)
                } else {
                    viewModel.deleteJournal(it.id)
                }
            }
        }
    )

    val isSplitActive = LocalIsSplitLayoutActive.current
    val activeJournalId = if (isSplitActive) LocalEditorSwitchCoordinator.current?.activeJournalId else null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Escape && !hasActiveModal) {
                    onClose()
                    true
                } else {
                    false
                }
            }
    ) {
        JuneScaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                JuneTopAppBar(
                    type = JuneAppBarType.Small,
                    title = {
                        TextField(
                            value = searchQuery,
                            onValueChange = viewModel::onQueryChange,
                            placeholder = { Text(stringResource(R.string.search_your_journal)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester),
                            colors = UiUtils.getTransparentTextFieldColors(),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = viewModel::clearSearch) {
                                        Icon(
                                            painterResource(R.drawable.close_24px),
                                            contentDescription = stringResource(R.string.action_clear)
                                        )
                                    }
                                }
                            }
                        )
                    },
                    navigationIcon = {
                        JuneBackButton(onClick = onClose)
                    },
                    actions = {
                        SearchFilterButton(
                            activeCount = filters.activeFilterCount,
                            onClick = {
                                keyboardController?.hide()
                                focusManager.clearFocus(force = true)
                                showFilterSheet = true
                            }
                        )
                    }
                )
            }
        ) { _ ->
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                SearchFilterStrip(
                    suggestions = smartSuggestions,
                    filters = filters,
                    tagMetadataMap = tagMetadataMap,
                    onApplySuggestion = viewModel::applySuggestion,
                    onRemoveFilter = viewModel::removeActiveFilter,
                    modifier = Modifier.widthIn(max = 760.dp)
                )

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (feedState.isLoading) {
                        item {
                            JunePlaceholderPage(
                                modifier = Modifier.fillParentMaxHeight(0.8f),
                                isLoading = true
                            )
                        }
                    } else if (feedState.journals.isEmpty()) {
                        item {
                            JunePlaceholderPage(
                                modifier = Modifier.fillParentMaxHeight(0.7f),
                                icon = if (hasActiveFilters) R.drawable.search_off_24px else R.drawable.auto_stories_off_24px,
                                title = stringResource(
                                    if (hasActiveFilters) R.string.no_matches_found else R.string.no_journals_yet
                                ),
                                subtitle = stringResource(
                                    if (hasActiveFilters) R.string.no_matches_found_desc else R.string.no_journals_yet_desc
                                ),
                                action = if (hasActiveFilters) {
                                    {
                                        Button(onClick = viewModel::resetAllFilters) {
                                            Text(stringResource(R.string.clear_filters))
                                        }
                                    }
                                } else null
                            )
                        }
                    } else {
                        item(key = "header_search_count", contentType = "section_header") {
                            AnimatedVisibility(
                                visible = feedState.isFiltered,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                SectionHeader(
                                    title = pluralStringResource(
                                        R.plurals.entries_count,
                                        feedState.totalCount,
                                        feedState.totalCount
                                    ),
                                    modifier = Modifier.padding(bottom = 4.dp)
                                )
                            }
                        }

                        feedState.dayGroups.forEach { dayGroup ->
                            dayJournalGroup(
                                date = dayGroup.date,
                                journals = dayGroup.journals,
                                is24Hour = is24Hour,
                                recentJournalId = null,
                                activeJournalId = activeJournalId,
                                onToggleBookmark = viewModel::toggleBookmark,
                                onJournalClick = { journal ->
                                    keyboardController?.hide()
                                    focusManager.clearFocus(force = true)
                                    navigator.navigateTo(Route.Editor(journal.id), isSingleTop = true)
                                },
                                onLongClick = { journal -> selectedJournalForOptions = journal },
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }

        if (showFilterSheet) {
            val usedEmojis by viewModel.usedEmojis.collectAsStateWithLifecycle()
            SearchFilterSheet(
                initialFilters = filters,
                allTags = allTags,
                tagMetadataMap = tagMetadataMap,
                usedEmojis = usedEmojis,
                emojiMetadataLookup = viewModel::emojiMetadata,
                countMatches = viewModel::countMatchesForPreview,
                onApply = viewModel::applyFilters,
                onDismiss = { showFilterSheet = false },
                startOfWeek = startOfWeek,
                is24Hour = is24Hour
            )
        }
    }
}
