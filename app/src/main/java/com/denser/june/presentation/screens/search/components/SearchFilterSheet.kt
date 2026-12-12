package com.denser.june.presentation.screens.search.components

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.denser.june.core.R
import com.denser.june.core.domain.model.Tag
import com.denser.june.core.domain.search.*
import com.denser.june.core.utils.toCompactDate
import com.denser.june.presentation.components.*
import com.denser.june.presentation.components.overlay.*
import com.denser.june.presentation.components.pickers.*
import com.denser.june.presentation.components.tags.*
import com.denser.june.presentation.navigation.LocalIsSplitLayoutActive
import com.denser.june.presentation.screens.search.*
import com.denser.june.presentation.theme.LocalSyncEnabled
import com.denser.june.presentation.utils.TagUiUtils
import java.time.DayOfWeek

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SearchFilterSheet(
    initialFilters: JournalSearchFilters,
    allTags: List<Tag>,
    tagMetadataMap: Map<String, Tag>,
    usedEmojis: List<UsedEmojiStat>,
    emojiMetadataLookup: (String) -> EmojiSearchMetadata? = { null },
    countMatches: suspend (JournalSearchFilters) -> Int,
    onApply: (JournalSearchFilters) -> Unit,
    onDismiss: () -> Unit,
    startOfWeek: DayOfWeek = DayOfWeek.SUNDAY,
    is24Hour: Boolean = false
) {
    val isSplitLayoutActive = LocalIsSplitLayoutActive.current
    var stagedFilters by remember { mutableStateOf(initialFilters) }
    var filterQuery by rememberSaveable { mutableStateOf("") }
    var selectedTagTab by rememberSaveable { mutableStateOf(TagPickerTab.ALL) }
    var isDismissing by remember { mutableStateOf(false) }
    var dateRangeInitialTab by remember { mutableStateOf<Int?>(null) }

    val isImeVisible = WindowInsets.isImeVisible
    var imeClosingFromCaller by remember { mutableStateOf(isImeVisible) }
    LaunchedEffect(isImeVisible) {
        if (!isImeVisible) {
            imeClosingFromCaller = false
        }
    }

    val hasChanges = stagedFilters != initialFilters
    val matchCount by produceState(initialValue = 0, stagedFilters) {
        value = countMatches(stagedFilters)
    }
    val activeFilters = remember(stagedFilters) { stagedFilters.toActiveFilters() }

    val sortedTags = remember(allTags) {
        allTags.sortedWith(
            compareByDescending<Tag> { it.entryCount }
                .thenBy { it.effectiveLabel.lowercase() }
        )
    }

    val trimmedQuery = filterQuery.trim()
    val isSearching = trimmedQuery.isNotEmpty()
    val filteredTags = remember(sortedTags, trimmedQuery) {
        if (trimmedQuery.isEmpty()) sortedTags
        else sortedTags.filter {
            it.name.contains(trimmedQuery, ignoreCase = true) ||
                it.cleanName.replace('_', ' ').contains(trimmedQuery, ignoreCase = true) ||
                it.effectiveLabel.contains(trimmedQuery, ignoreCase = true)
        }
    }

    val filteredEmojis = remember(usedEmojis, trimmedQuery) {
        if (trimmedQuery.isEmpty()) usedEmojis
        else usedEmojis.filter { stat ->
            if (stat.emoji.contains(trimmedQuery)) return@filter true
            val meta = emojiMetadataLookup(stat.emoji) ?: return@filter false
            meta.name.contains(trimmedQuery, ignoreCase = true) ||
                meta.keywords.any { it.contains(trimmedQuery, ignoreCase = true) }
        }
    }

    JuneFullPaneOverlay(
        onDismiss = onDismiss,
        visible = !isDismissing,
        dismissOnBackPress = dateRangeInitialTab == null,
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) { requestDismiss ->
        dateRangeInitialTab?.let { initialTab ->
            JuneDateTimePicker(
                mode = JuneDateTimePickerMode.DATE_RANGE,
                startOfWeek = startOfWeek,
                is24Hour = is24Hour,
                initialTab = initialTab,
                initialStartDateMillis = stagedFilters.startDateMillis,
                initialEndDateMillis = stagedFilters.endDateMillis,
                onDateRangeSelected = { startMillis, endMillis ->
                    stagedFilters = if (startMillis == null && endMillis == null) {
                        stagedFilters.copy(
                            datePreset = null,
                            startDateMillis = null,
                            endDateMillis = null
                        )
                    } else {
                        stagedFilters.copy(
                            datePreset = DatePreset.CUSTOM,
                            startDateMillis = startMillis,
                            endDateMillis = endMillis
                        )
                    }
                    dateRangeInitialTab = null
                },
                onDismiss = { dateRangeInitialTab = null }
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (imeClosingFromCaller) Modifier else Modifier.imePadding())
        ) {
            SearchFilterTopBar(
                hasChanges = hasChanges,
                canReset = !stagedFilters.isEmpty,
                matchCount = matchCount,
                onCancel = { requestDismiss() },
                onReset = { stagedFilters = JournalSearchFilters() },
                onConfirm = {
                    onApply(stagedFilters)
                    isDismissing = true
                }
            )

            JuneAdaptiveOverlaySplit(
                isSplitLayoutActive = isSplitLayoutActive,
                primaryWeight = 0.36f,
                secondaryWeight = 0.64f,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                primaryContent = { isSideBySide, paneModifier ->
                    val regionContent: @Composable (Modifier) -> Unit = { regionModifier ->
                        JuneChipGroup(
                            items = activeFilters,
                            key = { it.key },
                            emptyText = stringResource(R.string.no_filters_applied),
                            useFlowLayout = isSideBySide,
                            modifier = regionModifier
                        ) { chip ->
                            SearchChip(
                                filter = chip,
                                tagMetadataMap = tagMetadataMap,
                                onRemove = { stagedFilters = stagedFilters.withoutFilter(chip) }
                            )
                        }
                    }

                    if (isSideBySide) {
                        regionContent(paneModifier)
                    } else {
                        AnimatedVisibility(
                            visible = imeClosingFromCaller || !isImeVisible,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            regionContent(paneModifier.padding(bottom = 12.dp))
                        }
                    }
                },
                secondaryPanel = { panelModifier, panelShape, applyNavPadding ->
                    FilterLibraryPanel(
                        filters = stagedFilters,
                        onUpdateFilters = { stagedFilters = it },
                        filteredEmojis = filteredEmojis,
                        selectedTagTab = selectedTagTab,
                        onSelectTagTab = { selectedTagTab = it },
                        filterQuery = filterQuery,
                        trimmedQuery = trimmedQuery,
                        isSearching = isSearching,
                        filteredTags = filteredTags,
                        onQueryChange = { if (it.length <= 32) filterQuery = it },
                        onOpenDateRangePicker = { tab -> dateRangeInitialTab = tab },
                        panelShape = panelShape,
                        applyNavigationBarsPadding = applyNavPadding,
                        modifier = panelModifier
                    )
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchFilterTopBar(
    hasChanges: Boolean,
    canReset: Boolean,
    matchCount: Int,
    onCancel: () -> Unit,
    onReset: () -> Unit,
    onConfirm: () -> Unit
) {
    JuneTopAppBar(
        type = JuneAppBarType.Small,
        title = {
            Text(
                text = if (canReset) {
                    pluralStringResource(R.plurals.entries_count, matchCount, matchCount)
                } else {
                    stringResource(R.string.filter)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        navigationIcon = {
            JuneCloseButton(
                onClick = onCancel,
                contentDescription = stringResource(R.string.action_cancel)
            )
        },
        actions = {
            if (canReset) {
                JuneTooltip(text = stringResource(R.string.action_reset)) {
                    FilledIconButton(
                        onClick = onReset,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.replay_24px),
                            contentDescription = stringResource(R.string.action_reset)
                        )
                    }
                }
            }
            val emphasizeDone = hasChanges || canReset
            JuneTooltip(text = stringResource(R.string.action_done)) {
                FilledIconButton(
                    onClick = onConfirm,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (emphasizeDone) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        contentColor = if (emphasizeDone) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                ) {
                    Icon(
                        painter = painterResource(R.drawable.check_24px),
                        contentDescription = stringResource(R.string.action_done)
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FilterLibraryPanel(
    filters: JournalSearchFilters,
    onUpdateFilters: (JournalSearchFilters) -> Unit,
    filteredEmojis: List<UsedEmojiStat>,
    selectedTagTab: TagPickerTab,
    onSelectTagTab: (TagPickerTab) -> Unit,
    filterQuery: String,
    trimmedQuery: String,
    isSearching: Boolean,
    filteredTags: List<Tag>,
    onQueryChange: (String) -> Unit,
    onOpenDateRangePicker: (Int) -> Unit,
    panelShape: Shape,
    applyNavigationBarsPadding: Boolean,
    modifier: Modifier = Modifier
) {
    val isSyncEnabled = LocalSyncEnabled.current
    val selectedTagSet = remember(filters.selectedTags) { filters.selectedTags.toHashSet() }
    val activeCategorySpec = selectedTagTab.category?.let { TagUiUtils.getCategoryUiSpec(it) }

    val toggleItems = SearchToggle.entries
        .filter { it != SearchToggle.HAS_EMOJI && (!it.isSyncOnly || isSyncEnabled) }
        .map { type -> type to searchToggleLabel(type) }

    val matchingToggles = if (trimmedQuery.isEmpty()) {
        toggleItems
    } else {
        toggleItems.filter { (type, label) ->
            label.contains(trimmedQuery, ignoreCase = true) ||
                JournalSearchEngine.filterKeywords(type).any { it.contains(trimmedQuery, ignoreCase = true) }
        }
    }

    val emojiToggleLabel = searchToggleLabel(SearchToggle.HAS_EMOJI)
    val showEmojiToggle = !isSearching ||
        emojiToggleLabel.contains(trimmedQuery, ignoreCase = true) ||
        JournalSearchEngine.filterKeywords(SearchToggle.HAS_EMOJI).any { it.contains(trimmedQuery, ignoreCase = true) }

    val allDatePresets = listOf(
        DatePreset.LAST_7_DAYS to stringResource(R.string.last_7_days),
        DatePreset.THIS_MONTH to stringResource(R.string.this_month),
        DatePreset.LAST_30_DAYS to stringResource(R.string.last_30_days),
        DatePreset.THIS_YEAR to stringResource(R.string.this_year),
        DatePreset.LAST_YEAR to stringResource(R.string.last_year)
    )
    val dateLabel = stringResource(R.string.date)
    val fromLabel = stringResource(R.string.from)
    val toLabel = stringResource(R.string.to)
    val dateSectionKeywordMatch = isSearching && (
        dateLabel.contains(trimmedQuery, ignoreCase = true) ||
            fromLabel.contains(trimmedQuery, ignoreCase = true) ||
            toLabel.contains(trimmedQuery, ignoreCase = true) ||
            "custom".contains(trimmedQuery, ignoreCase = true) ||
            "range".contains(trimmedQuery, ignoreCase = true)
        )
    val matchingDatePresets = remember(allDatePresets, trimmedQuery, dateSectionKeywordMatch) {
        when {
            !isSearching -> allDatePresets
            dateSectionKeywordMatch -> allDatePresets
            else -> allDatePresets.filter { (_, label) ->
                label.contains(trimmedQuery, ignoreCase = true)
            }
        }
    }
    val showDateSection = !isSearching || dateSectionKeywordMatch || matchingDatePresets.isNotEmpty()

    val visibleCategories = remember(selectedTagTab, isSearching) {
        if (isSearching || selectedTagTab == TagPickerTab.ALL) {
            TagCategoryOrder
        } else {
            listOfNotNull(selectedTagTab.category)
        }
    }
    val tagSections = remember(filteredTags, visibleCategories) {
        visibleCategories.mapNotNull { category ->
            val items = filteredTags.filter { it.category == category }
            if (items.isEmpty()) null else category to items
        }
    }

    val noSearchMatches = isSearching &&
        matchingToggles.isEmpty() &&
        !showEmojiToggle &&
        filteredEmojis.isEmpty() &&
        tagSections.isEmpty() &&
        !showDateSection

    Surface(
        modifier = modifier,
        shape = panelShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (noSearchMatches) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    PickerEmptyState(
                        message = stringResource(R.string.no_matches_found),
                        iconRes = R.drawable.search_24px
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(top = 14.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (matchingToggles.isNotEmpty() || showEmojiToggle || filteredEmojis.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (matchingToggles.isNotEmpty()) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(matchingToggles, key = { it.first.name }) { (type, label) ->
                                        val isSelected = filters.isToggleActive(type)
                                        JunePill(
                                            label = label,
                                            selected = isSelected,
                                            leadingIcon = painterResource(type.iconRes(isSelected)),
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                            onClick = { onUpdateFilters(filters.toggled(type)) }
                                        )
                                    }
                                }
                            }

                            if (showEmojiToggle || filteredEmojis.isNotEmpty()) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (showEmojiToggle) {
                                        item(key = SearchToggle.HAS_EMOJI.name) {
                                            val isSelected = filters.isToggleActive(SearchToggle.HAS_EMOJI)
                                            JunePill(
                                                label = emojiToggleLabel,
                                                selected = isSelected,
                                                leadingIcon = painterResource(SearchToggle.HAS_EMOJI.iconRes(isSelected)),
                                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                                onClick = { onUpdateFilters(filters.toggled(SearchToggle.HAS_EMOJI)) }
                                            )
                                        }
                                    }
                                    items(filteredEmojis, key = { it.emoji }) { stat ->
                                        val isSelected = stat.emoji in filters.selectedEmojis
                                        JunePill(
                                            label = stat.count.toString(),
                                            selected = isSelected,
                                            leadingContent = { Text(text = stat.emoji, fontSize = 15.sp) },
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                            contentPadding = PaddingValues(horizontal = 9.dp),
                                            onClick = {
                                                val nextSet = if (isSelected) {
                                                    filters.selectedEmojis - stat.emoji
                                                } else {
                                                    filters.selectedEmojis + stat.emoji
                                                }
                                                onUpdateFilters(
                                                    filters.copy(
                                                        hasEmoji = false,
                                                        selectedEmojis = nextSet
                                                    )
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (!isSearching || tagSections.isNotEmpty()) {
                        Column(
                            modifier = Modifier.animateContentSize(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.tags),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )

                            AnimatedVisibility(
                                visible = !isSearching,
                                enter = fadeIn() + expandVertically(),
                                exit = fadeOut() + shrinkVertically()
                            ) {
                                JuneConnectedButtonGroup(
                                    options = TagPickerTab.entries,
                                    selected = { it == selectedTagTab },
                                    onSelect = onSelectTagTab,
                                    equalWeight = true,
                                    label = { tab ->
                                        tab.category?.label ?: stringResource(R.string.all)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    buttonModifier = Modifier.height(36.dp),
                                    colors = ToggleButtonDefaults.toggleButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        checkedContainerColor = activeCategorySpec?.containerColor
                                            ?: MaterialTheme.colorScheme.primary,
                                        checkedContentColor = activeCategorySpec?.color
                                            ?: MaterialTheme.colorScheme.onPrimary
                                    )
                                )
                            }

                            if (tagSections.isEmpty()) {
                                PickerEmptyState(
                                    message = stringResource(R.string.no_matches_found),
                                    iconRes = R.drawable.sell_24px,
                                    modifier = Modifier.padding(vertical = 16.dp)
                                )
                            } else {
                                TagPickerSections(
                                    sections = tagSections,
                                    isAllOverview = !isSearching && selectedTagTab == TagPickerTab.ALL,
                                    showHeaders = isSearching || selectedTagTab == TagPickerTab.ALL,
                                    selectedTagNames = selectedTagSet,
                                    onToggleTag = { tagName ->
                                        val nextTags = if (tagName in filters.selectedTags) {
                                            filters.selectedTags - tagName
                                        } else {
                                            filters.selectedTags + tagName
                                        }
                                        onUpdateFilters(
                                            filters.copy(selectedTags = nextTags)
                                        )
                                    },
                                    onCategoryHeaderClick = { category -> onSelectTagTab(category.toPickerTab()) }
                                )
                            }
                        }
                    }

                    if (showDateSection) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.date),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )

                            if (matchingDatePresets.isNotEmpty()) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(matchingDatePresets, key = { it.first.name }) { (preset, label) ->
                                        val isSelected = filters.datePreset == preset
                                        JunePill(
                                            label = label,
                                            selected = isSelected,
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                            onClick = {
                                                onUpdateFilters(
                                                    if (isSelected) {
                                                        filters.copy(datePreset = null)
                                                    } else {
                                                        filters.copy(
                                                            datePreset = preset,
                                                            startDateMillis = null,
                                                            endDateMillis = null
                                                        )
                                                    }
                                                )
                                            }
                                        )
                                    }
                                }
                            }

                            if (!isSearching || dateSectionKeywordMatch) {
                                val fromSelected = filters.datePreset == DatePreset.CUSTOM && filters.startDateMillis != null
                                val toSelected = filters.datePreset == DatePreset.CUSTOM && filters.endDateMillis != null
                                val anyRangeSelected = fromSelected || toSelected
                                JuneConnectedActionBar(
                                    actions = listOf(
                                        ConnectedBarAction(
                                            iconRes = R.drawable.today_24px,
                                            contentDescriptionRes = R.string.date,
                                            isActive = anyRangeSelected,
                                            onClick = { onOpenDateRangePicker(0) }
                                        ),
                                        ConnectedBarAction(
                                            label = filters.startDateMillis?.toCompactDate() ?: stringResource(R.string.from),
                                            isActive = fromSelected,
                                            weight = 1f,
                                            onClick = { onOpenDateRangePicker(0) }
                                        ),
                                        ConnectedBarAction(
                                            label = filters.endDateMillis?.toCompactDate() ?: stringResource(R.string.to),
                                            isActive = toSelected,
                                            weight = 1f,
                                            onClick = { onOpenDateRangePicker(1) }
                                        )
                                    ),
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    buttonHeight = 36.dp,
                                    iconOnlyWidth = 42.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                )
                            }
                        }
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (applyNavigationBarsPadding) Modifier.navigationBarsPadding() else Modifier)
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                ) {
                    PickerSearchBar(
                        query = filterQuery,
                        onQueryChange = onQueryChange,
                        placeholder = stringResource(R.string.search),
                        modifier = Modifier.fillMaxWidth(),
                        height = 48.dp,
                        shape = MaterialTheme.shapes.large,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                }
            }
        }
    }
}
