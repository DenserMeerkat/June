package com.denser.june.presentation.screens.editor.components.tags

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.denser.june.core.domain.model.Tag
import com.denser.june.core.domain.model.enums.TagCategory
import com.denser.june.core.utils.TagUtils

internal val TAG_PICKER_CATEGORY_ORDER = listOf(
    TagCategory.People,
    TagCategory.Topics,
    TagCategory.Spaces
)

internal enum class TagPickerTab(val category: TagCategory? = null) {
    ALL(null),
    PEOPLE(TagCategory.People),
    TOPICS(TagCategory.Topics),
    SPACES(TagCategory.Spaces);

    fun defaultCreateCategory(): TagCategory = category ?: TagCategory.People
}

internal fun TagCategory.toPickerTab(): TagPickerTab = when (this) {
    TagCategory.People -> TagPickerTab.PEOPLE
    TagCategory.Topics -> TagPickerTab.TOPICS
    TagCategory.Spaces -> TagPickerTab.SPACES
}

@Stable
internal class JournalTagsState(
    private val initialTagsState: State<List<String>>,
    private val availableTagsState: State<List<Tag>>,
    private val localTagsState: MutableState<List<String>>,
    private val queryState: MutableState<String>,
    private val selectedTabState: MutableState<TagPickerTab>
) {

    var localTags: List<String>
        get() = localTagsState.value
        set(value) {
            localTagsState.value = value
        }

    var query: String
        get() = queryState.value
        private set(value) {
            queryState.value = value
        }

    var selectedTab: TagPickerTab
        get() = selectedTabState.value
        set(value) {
            selectedTabState.value = value
        }

    val hasChanges: Boolean
        get() = localTags != initialTagsState.value

    val localTagsSet: Set<String> by derivedStateOf { localTags.toHashSet() }

    val trimmedQuery: String
        get() = query.trim()

    val cleanQuery: String
        get() = TagUtils.getCleanTagName(trimmedQuery)

    val mergedLibrary: List<Tag> by derivedStateOf {
        val byName = availableTagsState.value.associateBy { it.name }.toMutableMap()
        localTags.forEach { name ->
            if (!byName.containsKey(name)) {
                byName[name] = Tag(name = name)
            }
        }
        byName.values.sortedWith(
            compareByDescending<Tag> { it.entryCount }
                .thenBy { it.effectiveLabel.lowercase() }
        )
    }

    val existingTagNames: Set<String> by derivedStateOf {
        mergedLibrary.mapTo(HashSet(mergedLibrary.size)) { it.name }
    }

    val activeGrouped: List<Tag> by derivedStateOf {
        val byName = mergedLibrary.associateBy { it.name }
        val resolved = localTags.map { byName[it] ?: Tag(name = it) }
        TAG_PICKER_CATEGORY_ORDER.flatMap { category ->
            resolved.filter { it.category == category }
        }
    }

    val filteredLibrary: List<Tag> by derivedStateOf {
        val q = trimmedQuery
        if (q.isEmpty()) mergedLibrary
        else mergedLibrary.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.effectiveLabel.contains(q, ignoreCase = true)
        }
    }

    fun updateQuery(next: String) {
        if (next.length <= 32) {
            query = next
        }
    }

    fun toggleTag(tagName: String) {
        localTags = if (tagName in localTags) localTags - tagName else localTags + tagName
    }

    fun applySavedCustomization(existing: Tag?, canonicalName: String) {
        if (existing == null) {
            if (canonicalName !in localTags) localTags = localTags + canonicalName
            query = ""
        } else if (existing.name != canonicalName) {
            localTags = localTags.map { if (it == existing.name) canonicalName else it }.distinct()
        }
    }
}

@Composable
internal fun rememberJournalTagsState(
    initialTags: List<String>,
    availableTags: List<Tag>
): JournalTagsState {
    val initialTagsState = rememberUpdatedState(initialTags)
    val availableTagsState = rememberUpdatedState(availableTags)
    val localTagsState = rememberSaveable { mutableStateOf(initialTags) }
    val queryState = rememberSaveable { mutableStateOf("") }
    val selectedTabState = rememberSaveable { mutableStateOf(TagPickerTab.ALL) }

    return remember {
        JournalTagsState(
            initialTagsState = initialTagsState,
            availableTagsState = availableTagsState,
            localTagsState = localTagsState,
            queryState = queryState,
            selectedTabState = selectedTabState
        )
    }
}
