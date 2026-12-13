package com.denser.june.core.domain.trash

import com.denser.june.core.domain.logging.AppLogger
import com.denser.june.core.domain.model.enums.BinRetention
import com.denser.june.core.domain.preferences.JournalPreferences
import com.denser.june.core.domain.repository.JournalRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class BinPurgeManager(
    private val journalRepo: JournalRepository,
    private val journalPrefs: JournalPreferences,
    private val onCleanupStorage: suspend (migrateLegacy: Boolean) -> Unit = {}
) {
    private val purgeMutex = Mutex()

    suspend fun countExpiredEntries(
        retention: BinRetention,
        now: Long = System.currentTimeMillis()
    ): Int {
        val cutoff = retention.cutoffTimestamp(now) ?: return 0
        return journalRepo.getOldDeletedJournals(cutoff).size
    }

    suspend fun purgeExpiredEntries(now: Long = System.currentTimeMillis()): Int = purgeMutex.withLock {
        val retention = journalPrefs.binRetention().first()
        val cutoff = retention.cutoffTimestamp(now) ?: return@withLock 0
        val expired = journalRepo.getOldDeletedJournals(cutoff)
        if (expired.isEmpty()) return@withLock 0

        AppLogger.d(
            AppLogger.Category.DATABASE,
            TAG,
            "Purging ${expired.size} expired bin entries (retention=${retention.name}, cutoff=$cutoff)"
        )
        journalRepo.hardDeleteJournals(
            ids = expired.map { it.id },
            createTombstonesForSynced = true
        )
        runCatching { onCleanupStorage(false) }
            .onFailure {
                AppLogger.w(AppLogger.Category.DATABASE, TAG, "Storage cleanup after bin purge failed: ${it.message}")
            }
        expired.size
    }

    suspend fun cleanupOrphanedLocalStorage(migrateLegacy: Boolean = false) = purgeMutex.withLock {
        onCleanupStorage(migrateLegacy)
    }

    companion object {
        private const val TAG = "BinPurgeManager"
    }
}
