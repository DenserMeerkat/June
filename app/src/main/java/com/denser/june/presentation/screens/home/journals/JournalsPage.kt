package com.denser.june.presentation.screens.home.journals

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.denser.june.core.R
import com.denser.june.core.domain.model.Journal
import com.denser.june.core.domain.model.enums.TimeFormat
import com.denser.june.presentation.components.JunePlaceholderPage
import com.denser.june.presentation.components.journal.*
import com.denser.june.presentation.navigation.*
import com.denser.june.presentation.screens.home.components.dayJournalGroup
import com.denser.june.presentation.utils.UiUtils
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@OptIn(
    ExperimentalFoundationApi::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalMaterial3Api::class
)
@Composable
fun JournalsPage(
    viewModel: JournalsVM = koinViewModel()
) {
    val navigator = koinInject<AppNavigator>()
    val timeFormat by viewModel.timeFormat.collectAsStateWithLifecycle()
    val is24Hour = timeFormat == TimeFormat.TWENTY_FOUR_HOUR

    val feedState by viewModel.feedUiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    var selectedJournalForOptions by remember { mutableStateOf<Journal?>(null) }
    var journalToExport by remember { mutableStateOf<Journal?>(null) }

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

    val journals = feedState.journals
    val dayGroups = feedState.dayGroups

    val isSplitActive = LocalIsSplitLayoutActive.current
    val activeJournalId = if (isSplitActive) LocalEditorSwitchCoordinator.current?.activeJournalId else null

    Surface(modifier = Modifier.fillMaxSize()) {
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
            } else if (journals.isEmpty()) {
                item {
                    JunePlaceholderPage(
                        modifier = Modifier.fillParentMaxHeight(0.7f),
                        icon = R.drawable.auto_stories_off_24px,
                        title = stringResource(R.string.no_journals_yet),
                        subtitle = stringResource(R.string.no_journals_yet_desc),
                        action = {
                            Button(
                                onClick = { navigator.navigateTo(Route.Editor()) }
                            ) {
                                Text(stringResource(R.string.new_journal))
                            }
                        }
                    )
                }
            } else {
                val recentJournalId = journals.firstOrNull()?.id

                if (recentJournalId != null) {
                    item(key = "header_recent", contentType = "section_header") {
                        SectionHeader(
                            title = stringResource(R.string.recent),
                            modifier = Modifier
                                .padding(bottom = 6.dp)
                                .animateItem()
                        )
                    }
                }

                var hasShownMoreHeader = false

                dayGroups.forEach { dayGroup ->
                    val containsRecent = recentJournalId != null && dayGroup.journals.firstOrNull()?.id == recentJournalId

                    if (!hasShownMoreHeader && !containsRecent && recentJournalId != null) {
                        item(key = "header_more_${dayGroup.date}", contentType = "section_header") {
                            SectionHeader(
                                title = stringResource(R.string.more_entries),
                                modifier = Modifier
                                    .padding(top = 8.dp, bottom = 6.dp)
                                    .animateItem()
                            )
                        }
                        hasShownMoreHeader = true
                    }

                    dayJournalGroup(
                        date = dayGroup.date,
                        journals = dayGroup.journals,
                        is24Hour = is24Hour,
                        recentJournalId = recentJournalId,
                        activeJournalId = activeJournalId,
                        onToggleBookmark = { id -> viewModel.toggleBookmark(id) },
                        onJournalClick = { journal ->
                            navigator.navigateTo(Route.Editor(journal.id), isSingleTop = true)
                        },
                        onLongClick = { journal -> selectedJournalForOptions = journal },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }
            item {
                Spacer(modifier = Modifier.height(UiUtils.BOTTOM_BAR_PADDING))
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
        modifier = modifier.padding(vertical = 4.dp, horizontal = 24.dp)
    )
}
