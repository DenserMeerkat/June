package com.denser.june.presentation.screens.search

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.denser.june.core.domain.model.*
import com.denser.june.core.domain.model.enums.TimeFormat
import com.denser.june.core.domain.preferences.*
import com.denser.june.core.domain.repository.JournalRepository
import com.denser.june.core.domain.search.*
import com.denser.june.core.utils.toLocalDate
import com.denser.june.presentation.components.journal.*
import com.denser.june.presentation.components.pickers.emoji.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class SearchFeedUiState(
    val isLoading: Boolean = true,
    val journals: List<Journal> = emptyList(),
    val dayGroups: List<DayJournalGroupData> = emptyList(),
    val totalCount: Int = 0,
    val isFiltered: Boolean = false
)

sealed interface ActiveFilter {
    val key: String

    data class Toggle(val type: SearchToggle) : ActiveFilter {
        override val key = "chip_${type.name}"
    }

    data class Emoji(val emoji: String) : ActiveFilter {
        override val key = "chip_emoji_$emoji"
    }

    data class Tag(val tagName: String) : ActiveFilter {
        override val key = "chip_tag_$tagName"
    }

    data class DateRange(
        val preset: DatePreset?,
        val startDateMillis: Long?,
        val endDateMillis: Long?
    ) : ActiveFilter {
        override val key = "chip_date"
    }
}

fun JournalSearchFilters.toActiveFilters(): List<ActiveFilter> {
    val chips = ArrayList<ActiveFilter>(activeFilterCount)
    SearchToggle.entries.forEach { type ->
        if (isToggleActive(type)) chips.add(ActiveFilter.Toggle(type))
    }
    selectedEmojis.forEach { chips.add(ActiveFilter.Emoji(it)) }
    if (hasDateFilter) chips.add(ActiveFilter.DateRange(datePreset, startDateMillis, endDateMillis))
    selectedTags.forEach { chips.add(ActiveFilter.Tag(it)) }
    return chips
}

fun JournalSearchFilters.withoutFilter(filter: ActiveFilter): JournalSearchFilters = when (filter) {
    is ActiveFilter.Toggle -> withToggle(filter.type, enabled = false)
    is ActiveFilter.Emoji -> copy(selectedEmojis = selectedEmojis - filter.emoji)
    is ActiveFilter.Tag -> copy(selectedTags = selectedTags - filter.tagName)
    is ActiveFilter.DateRange -> copy(datePreset = null, startDateMillis = null, endDateMillis = null)
}

fun JournalSearchFilters.withSuggestion(suggestion: SearchSuggestion): JournalSearchFilters =
    when (suggestion) {
        is SearchSuggestion.Filter -> withToggle(suggestion.type, enabled = true)
        is SearchSuggestion.Tag -> {
            if (suggestion.tagName in selectedTags) this
            else copy(selectedTags = selectedTags + suggestion.tagName)
        }
        is SearchSuggestion.Emoji -> {
            copy(hasEmoji = false, selectedEmojis = selectedEmojis + suggestion.emoji)
        }
    }

private data class EmojiMetadataCache(
    val hasAssets: Boolean = false,
    val byEmoji: Map<String, EmojiSearchMetadata> = emptyMap()
)

class SearchVM(
    private val context: Context,
    private val journalRepo: JournalRepository,
    journalPrefs: JournalPreferences,
    syncPrefs: SyncPreferences,
    private val feedStore: JournalFeedStore
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    private val _filters = MutableStateFlow(JournalSearchFilters())
    val filters = _filters.asStateFlow()

    private val _emojiMetadata = MutableStateFlow(buildEmojiMetadataCache(getCachedEmojiAssets()))

    private val indexBuilder = JournalSearchIndex.Builder()

    @Volatile
    private var latestIndex: JournalSearchIndex? = null

    val hasActiveFilters: StateFlow<Boolean> = combine(_searchQuery, _filters) { q, f ->
        q.isNotEmpty() || !f.isEmpty
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val timeFormat: StateFlow<TimeFormat> = journalPrefs.timeFormat()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = TimeFormat.TWELVE_HOUR
        )

    private val isSyncEnabled: StateFlow<Boolean> = syncPrefs.getSyncEnabled()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val allTags: StateFlow<List<Tag>> = feedStore.tags

    val tagMetadataMap: StateFlow<Map<String, Tag>> = feedStore.tagMetadataMap

    init {
        viewModelScope.launch(Dispatchers.Default) {
            delay(260L)
            if (!_emojiMetadata.value.hasAssets) {
                val loaded = loadEmojiAssets(context.applicationContext.resources)
                _emojiMetadata.value = buildEmojiMetadataCache(loaded)
            }
            combine(
                feedStore.feed.filterNotNull(),
                tagMetadataMap,
                _emojiMetadata
            ) { snapshot, tagsByName, emojiCache ->
                if (snapshot.journals.isNotEmpty()) {
                    indexBuilder.build(
                        journals = snapshot.journals,
                        tagsByName = tagsByName,
                        emojiMetadataLookup = emojiCache.byEmoji::get,
                        hasEmojiMetadata = emojiCache.hasAssets
                    ).also { latestIndex = it }
                }
            }.collect()
        }
    }

    val usedEmojis: StateFlow<List<UsedEmojiStat>> = feedStore.feed
        .filterNotNull()
        .map { snapshot ->
            snapshot.journals
                .mapNotNull { it.emoji?.takeIf { e -> e.isNotBlank() } }
                .groupingBy { it }
                .eachCount()
                .entries
                .sortedByDescending { it.value }
                .map { UsedEmojiStat(it.key, it.value) }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @Suppress("UNCHECKED_CAST")
    val smartSuggestions: StateFlow<List<SearchSuggestion>> = combine(
        _searchQuery,
        _filters,
        allTags,
        usedEmojis,
        _emojiMetadata,
        isSyncEnabled
    ) { array: Array<Any?> ->
        val q = array[0] as String
        val f = array[1] as JournalSearchFilters
        val tags = array[2] as List<Tag>
        val emojis = array[3] as List<UsedEmojiStat>
        val emojiCache = array[4] as EmojiMetadataCache
        val syncOn = array[5] as Boolean

        JournalSearchEngine.computeSmartSuggestions(
            query = q,
            currentFilters = f,
            allTags = tags,
            usedEmojis = emojis,
            emojiMetadataLookup = emojiCache.byEmoji::get,
            isSyncEnabled = syncOn
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    private val debouncedQueryFlow: Flow<String> = _searchQuery
        .debounce { query -> if (query.isBlank()) 0L else 180L }
        .distinctUntilChanged()

    private val initialFeedState = feedStore.currentSnapshot()?.let { snapshot ->
        SearchFeedUiState(
            isLoading = false,
            journals = snapshot.journals,
            dayGroups = snapshot.dayGroups,
            totalCount = snapshot.journals.size
        )
    } ?: SearchFeedUiState(isLoading = true)

    val feedUiState: StateFlow<SearchFeedUiState> = combine(
        feedStore.feed,
        debouncedQueryFlow,
        _filters
    ) { snapshot, debouncedQuery, filters ->
        if (snapshot == null) {
            SearchFeedUiState(isLoading = true)
        } else if (debouncedQuery.isBlank() && filters.isEmpty) {
            SearchFeedUiState(
                isLoading = false,
                journals = snapshot.journals,
                dayGroups = snapshot.dayGroups,
                totalCount = snapshot.journals.size
            )
        } else {
            val index = latestIndex
            val filtered = if (index != null) {
                index.search(query = debouncedQuery, filters = filters)
            } else {
                JournalSearchEngine.filterAndSearch(
                    journals = snapshot.journals,
                    query = debouncedQuery,
                    filters = filters,
                    tagsByName = tagMetadataMap.value,
                    emojiMetadataLookup = _emojiMetadata.value.byEmoji::get
                )
            }
            val dayGroups = filtered
                .groupBy { it.dateTime.toLocalDate() }
                .map { (date, journalsOnDay) -> DayJournalGroupData(date, journalsOnDay) }
            SearchFeedUiState(
                isLoading = false,
                journals = filtered,
                dayGroups = dayGroups,
                totalCount = filtered.size,
                isFiltered = true
            )
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = initialFeedState
        )

    fun onQueryChange(newQuery: String) {
        _searchQuery.value = if (newQuery.length <= JournalSearchEngine.MAX_QUERY_LENGTH) {
            newQuery
        } else {
            newQuery.take(JournalSearchEngine.MAX_QUERY_LENGTH)
        }
    }

    fun clearSearch() {
        _searchQuery.value = ""
    }

    fun applyFilters(newFilters: JournalSearchFilters) {
        _filters.value = newFilters
    }

    fun removeActiveFilter(filter: ActiveFilter) {
        _filters.update { it.withoutFilter(filter) }
    }

    fun applySuggestion(suggestion: SearchSuggestion) {
        _filters.update { it.withSuggestion(suggestion) }
        _searchQuery.update { current ->
            JournalSearchEngine.stripMatchedQuerySpan(current, suggestion.matchedSpan)
        }
    }

    fun resetAllFilters() {
        _searchQuery.value = ""
        _filters.value = JournalSearchFilters()
    }

    suspend fun countMatchesForPreview(candidateFilters: JournalSearchFilters): Int =
        withContext(Dispatchers.Default) {
            val query = _searchQuery.value
            val index = latestIndex
            if (index != null) {
                index.countMatches(query = query, filters = candidateFilters)
            } else {
                val journals = feedStore.feed.value?.journals.orEmpty()
                JournalSearchEngine.filterAndSearch(
                    journals = journals,
                    query = query,
                    filters = candidateFilters,
                    tagsByName = tagMetadataMap.value,
                    emojiMetadataLookup = _emojiMetadata.value.byEmoji::get
                ).size
            }
        }

    fun emojiMetadata(emoji: String): EmojiSearchMetadata? =
        _emojiMetadata.value.byEmoji[emoji]

    private fun buildEmojiMetadataCache(assets: EmojiAssets?): EmojiMetadataCache {
        if (assets == null) return EmojiMetadataCache()
        val mapped = HashMap<String, EmojiSearchMetadata>(assets.emojisByValue.size)
        for ((emoji, bundled) in assets.emojisByValue) {
            mapped[emoji] = EmojiSearchMetadata(
                name = bundled.name,
                slug = bundled.slug,
                category = bundled.category,
                keywords = bundled.keywords
            )
        }
        return EmojiMetadataCache(hasAssets = true, byEmoji = mapped)
    }

    fun deleteJournal(id: String) {
        viewModelScope.launch { journalRepo.softDeleteJournal(id) }
    }

    fun toggleBookmark(id: String) {
        viewModelScope.launch { journalRepo.toggleBookmark(id) }
    }

    fun toggleLock(id: String) {
        viewModelScope.launch { journalRepo.toggleLock(id) }
    }

    fun restoreJournal(id: String) {
        viewModelScope.launch { journalRepo.restoreJournal(id) }
    }
}
