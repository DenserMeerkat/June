package com.denser.june.presentation.components.journal

import com.denser.june.core.domain.model.Journal
import com.denser.june.core.domain.model.Tag
import com.denser.june.core.domain.repository.JournalRepository
import com.denser.june.core.utils.toLocalDate
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class JournalFeedSnapshot(
    val journals: List<Journal>,
    val dayGroups: List<DayJournalGroupData>
)

class JournalFeedStore(journalRepo: JournalRepository) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val feed: StateFlow<JournalFeedSnapshot?> = journalRepo.getJournals()
        .map { journals ->
            val dayGroups = journals
                .groupBy { it.dateTime.toLocalDate() }
                .map { (date, journalsOnDay) -> DayJournalGroupData(date, journalsOnDay) }
            JournalFeedSnapshot(journals = journals, dayGroups = dayGroups)
        }
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), null)

    val tags: StateFlow<List<Tag>> = journalRepo.observeTags()
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    val tagMetadataMap: StateFlow<Map<String, Tag>> = journalRepo.observeTagMetadata()
        .map { list -> list.associateBy { it.name } }
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyMap())

    fun currentSnapshot(): JournalFeedSnapshot? = feed.value
}
