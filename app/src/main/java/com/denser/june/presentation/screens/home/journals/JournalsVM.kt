package com.denser.june.presentation.screens.home.journals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.denser.june.core.domain.model.Journal
import com.denser.june.core.domain.model.enums.TimeFormat
import com.denser.june.core.domain.preferences.JournalPreferences
import com.denser.june.core.domain.repository.JournalRepository
import com.denser.june.presentation.components.journal.DayJournalGroupData
import com.denser.june.presentation.components.journal.JournalFeedStore
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class JournalsFeedUiState(
    val isLoading: Boolean = false,
    val journals: List<Journal> = emptyList(),
    val dayGroups: List<DayJournalGroupData> = emptyList()
)

class JournalsVM(
    private val journalRepo: JournalRepository,
    journalPrefs: JournalPreferences,
    feedStore: JournalFeedStore
) : ViewModel() {

    val timeFormat: StateFlow<TimeFormat> = journalPrefs.timeFormat()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = TimeFormat.TWELVE_HOUR
        )

    private val initialFeedState = feedStore.currentSnapshot()?.let { snapshot ->
        JournalsFeedUiState(
            isLoading = false,
            journals = snapshot.journals,
            dayGroups = snapshot.dayGroups
        )
    } ?: JournalsFeedUiState(isLoading = true)

    val feedUiState: StateFlow<JournalsFeedUiState> = feedStore.feed
        .map { snapshot ->
            if (snapshot == null) {
                JournalsFeedUiState(isLoading = true)
            } else {
                JournalsFeedUiState(
                    isLoading = false,
                    journals = snapshot.journals,
                    dayGroups = snapshot.dayGroups
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = initialFeedState
        )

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
