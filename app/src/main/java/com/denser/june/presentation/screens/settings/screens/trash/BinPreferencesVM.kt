package com.denser.june.presentation.screens.settings.screens.trash

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.denser.june.core.data.trash.BinCleanupWorker
import com.denser.june.core.domain.model.enums.BinRetention
import com.denser.june.core.domain.preferences.JournalPreferences
import com.denser.june.core.domain.trash.BinPurgeManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PendingRetentionChange(
    val targetRetention: BinRetention,
    val expiredCount: Int
)

class BinPreferencesVM(
    private val context: Context,
    private val journalPrefs: JournalPreferences,
    private val binPurgeManager: BinPurgeManager
) : ViewModel() {

    val binRetention: StateFlow<BinRetention> = journalPrefs.binRetention()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = BinRetention.THIRTY_DAYS
        )

    private val _pendingConfirmation = MutableStateFlow<PendingRetentionChange?>(null)
    val pendingConfirmation: StateFlow<PendingRetentionChange?> = _pendingConfirmation.asStateFlow()

    fun onSelectRetention(target: BinRetention) {
        val current = binRetention.value
        if (target == current) return

        viewModelScope.launch {
            val targetDays = target.days
            val currentDays = current.days
            val isShortening = targetDays != null && (currentDays == null || targetDays < currentDays)
            if (isShortening) {
                val expiredCount = binPurgeManager.countExpiredEntries(target)
                if (expiredCount > 0) {
                    _pendingConfirmation.value = PendingRetentionChange(
                        targetRetention = target,
                        expiredCount = expiredCount
                    )
                    return@launch
                }
            }
            applyRetention(target)
        }
    }

    fun confirmRetentionChange() {
        val pending = _pendingConfirmation.value ?: return
        _pendingConfirmation.value = null
        viewModelScope.launch {
            applyRetention(pending.targetRetention)
        }
    }

    fun dismissConfirmation() {
        _pendingConfirmation.value = null
    }

    private suspend fun applyRetention(target: BinRetention) {
        journalPrefs.setBinRetention(target)
        BinCleanupWorker.syncSchedule(context, target)
        binPurgeManager.purgeExpiredEntries()
    }
}
