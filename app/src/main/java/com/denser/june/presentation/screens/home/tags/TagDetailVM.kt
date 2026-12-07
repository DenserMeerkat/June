package com.denser.june.presentation.screens.home.tags

import androidx.lifecycle.*
import com.denser.june.core.domain.model.*
import com.denser.june.core.domain.model.enums.*
import com.denser.june.core.domain.preferences.JournalPreferences
import com.denser.june.core.domain.repository.JournalRepository
import com.denser.june.core.utils.TagUtils
import com.denser.june.core.utils.toLocalDate
import com.denser.june.presentation.components.journal.DayJournalGroupData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

private sealed interface TagLookupState {
    data object Loading : TagLookupState
    data class Loaded(val tag: Tag?) : TagLookupState
}

data class TagDetailUiState(
    val primaryTagName: String,
    val activeTags: List<String>,
    val tag: Tag? = null,
    val allTags: List<Tag> = emptyList(),
    val tagMetadataMap: Map<String, Tag> = emptyMap(),
    val journals: List<Journal>? = null,
    val dayGroups: List<DayJournalGroupData>? = null,
    val availableFilters: List<String> = emptyList(),
    val timeFormat: TimeFormat = TimeFormat.TWELVE_HOUR,
    val isInitialLoading: Boolean = true
)

@OptIn(ExperimentalCoroutinesApi::class)
class TagDetailVM(
    initialTagName: String,
    private val repository: JournalRepository,
    journalPrefs: JournalPreferences
) : ViewModel() {

    private val _activeTags = MutableStateFlow(listOf(initialTagName))
    private val activeTags: StateFlow<List<String>> = _activeTags.asStateFlow()

    private val tagLookup: Flow<TagLookupState> = _activeTags
        .map { it.firstOrNull() ?: initialTagName }
        .distinctUntilChanged()
        .flatMapLatest { name ->
            repository.observeTag(name).map<Tag?, TagLookupState> { TagLookupState.Loaded(it) }
        }

    private val journalsFlow: Flow<List<Journal>?> = activeTags
        .flatMapLatest { queryTags ->
            repository.getJournalsByMultipleTags(queryTags)
        }

    private val journalSummaryFlow = combine(
        activeTags,
        journalsFlow.onStart { emit(null) }
    ) { active, journals ->
        val dayGroups = journals
            ?.groupBy { it.dateTime.toLocalDate() }
            ?.map { (date, list) -> DayJournalGroupData(date, list) }
        val availableFilters = TagUtils.rankCoOccurringTags(journals = journals, activeTags = active)
        Triple(journals, dayGroups, availableFilters)
    }.flowOn(Dispatchers.Default)

    private val tagMetadataFlow = repository.observeTagMetadata()
        .map { allTags -> allTags to allTags.associateBy { it.name } }
        .flowOn(Dispatchers.Default)

    val uiState: StateFlow<TagDetailUiState> = combine(
        activeTags,
        tagLookup.onStart { emit(TagLookupState.Loading) },
        tagMetadataFlow,
        journalSummaryFlow,
        journalPrefs.timeFormat()
    ) { active, lookup, (allTags, tagMetadataMap), (journals, dayGroups, availableFilters), timeFormat ->
        val primaryName = active.firstOrNull() ?: initialTagName
        val loadedTag = (lookup as? TagLookupState.Loaded)?.tag
        val isInitialLoading = lookup is TagLookupState.Loading || journals == null

        TagDetailUiState(
            primaryTagName = primaryName,
            activeTags = active,
            tag = loadedTag,
            allTags = allTags,
            tagMetadataMap = tagMetadataMap,
            journals = journals,
            dayGroups = dayGroups,
            availableFilters = availableFilters,
            timeFormat = timeFormat,
            isInitialLoading = isInitialLoading
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = TagDetailUiState(
            primaryTagName = initialTagName,
            activeTags = listOf(initialTagName)
        )
    )

    fun saveCustomization(
        canonicalName: String,
        displayName: String?,
        icon: String?,
        imageFileName: String?,
        shape: TagShape?
    ) {
        val current = _activeTags.value.firstOrNull() ?: return
        viewModelScope.launch {
            if (current != canonicalName) {
                repository.renameTag(current, canonicalName)
                _activeTags.value = listOf(canonicalName)
            }
            repository.updateTagCustomization(
                name = canonicalName,
                displayName = displayName,
                icon = icon,
                imageFileName = imageFileName,
                shape = shape
            )
        }
    }

    fun deleteTag(onDeleted: () -> Unit) {
        val target = _activeTags.value.firstOrNull() ?: return
        viewModelScope.launch {
            repository.deleteTag(target)
            onDeleted()
        }
    }

    fun toggleFilter(tag: String) {
        _activeTags.update { current ->
            if (tag in current) {
                if (current.size > 1) current - tag else current
            } else {
                current + tag
            }
        }
    }

    fun removeActiveTag(tag: String) {
        _activeTags.update { current ->
            if (current.size > 1 && tag in current) current - tag else current
        }
    }

    fun clearFilters() {
        _activeTags.update { current ->
            listOfNotNull(current.firstOrNull())
        }
    }

    fun toggleBookmark(id: String) { viewModelScope.launch { repository.toggleBookmark(id) } }
    fun toggleLock(id: String) { viewModelScope.launch { repository.toggleLock(id) } }
    fun softDelete(id: String) { viewModelScope.launch { repository.softDeleteJournal(id) } }
    fun restoreJournal(id: String) { viewModelScope.launch { repository.restoreJournal(id) } }
}
