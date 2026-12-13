package com.denser.june.core.domain.trash

import com.denser.june.core.domain.model.enums.BinRetention
import com.denser.june.core.sync.fakes.FakeJournalPreferences
import com.denser.june.core.sync.fakes.FakeJournalRepository
import com.denser.june.core.sync.fixtures.SyncFixtures
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class BinPurgeManagerTest {

    private val dayMs = TimeUnit.DAYS.toMillis(1L)

    @Test
    fun `purgeExpiredEntries removes only expired items and runs storage cleanup`() = runTest {
        val now = 200L * dayMs
        val repo = FakeJournalRepository()
        val prefs = FakeJournalPreferences(initialBinRetention = BinRetention.SEVEN_DAYS)
        var cleanupRuns = 0
        val manager = BinPurgeManager(
            journalRepo = repo,
            journalPrefs = prefs,
            onCleanupStorage = { cleanupRuns++ }
        )

        val expiredSynced = SyncFixtures.syncedJournal("exp-synced").copy(deletedAt = now - 8L * dayMs)
        val expiredLocal = SyncFixtures.newJournal("exp-local").copy(deletedAt = now - 10L * dayMs)
        val expiredLocked = SyncFixtures.newJournal("exp-locked").copy(deletedAt = now - 9L * dayMs, isLocked = true)
        val recentDeleted = SyncFixtures.newJournal("recent-bin").copy(deletedAt = now - 3L * dayMs)
        val activeJournal = SyncFixtures.newJournal("active")

        listOf(expiredSynced, expiredLocal, expiredLocked, recentDeleted, activeJournal).forEach { repo.seed(it) }

        assertEquals(3, manager.countExpiredEntries(BinRetention.SEVEN_DAYS, now = now))
        val purgedCount = manager.purgeExpiredEntries(now = now)

        assertEquals(3, purgedCount)
        assertEquals(1, cleanupRuns)
        assertNull(repo.getJournalById("exp-synced"))
        assertNull(repo.getJournalById("exp-local"))
        assertNull(repo.getJournalById("exp-locked"))
        assertNotNull(repo.getJournalById("recent-bin"))
        assertNotNull(repo.getJournalById("active"))
        assertTrue(repo.tombstones.contains("exp-synced"))
        assertFalse(repo.tombstones.contains("exp-local"))
        assertFalse(repo.tombstones.contains("exp-locked"))
    }

    @Test
    fun `purgeExpiredEntries skips completely when retention is NEVER`() = runTest {
        val now = 500L * dayMs
        val repo = FakeJournalRepository()
        val prefs = FakeJournalPreferences(initialBinRetention = BinRetention.NEVER)
        var cleanupRuns = 0
        val manager = BinPurgeManager(
            journalRepo = repo,
            journalPrefs = prefs,
            onCleanupStorage = { cleanupRuns++ }
        )

        val oldBin = SyncFixtures.newJournal("old-bin").copy(deletedAt = now - 365L * dayMs)
        repo.seed(oldBin)

        assertEquals(0, manager.countExpiredEntries(BinRetention.NEVER, now = now))
        assertEquals(0, manager.purgeExpiredEntries(now = now))
        assertEquals(0, cleanupRuns)
        assertNotNull(repo.getJournalById("old-bin"))
    }

    @Test
    fun `purgeExpiredEntries respects 90 day extended retention`() = runTest {
        val now = 500L * dayMs
        val repo = FakeJournalRepository()
        val prefs = FakeJournalPreferences(initialBinRetention = BinRetention.NINETY_DAYS)
        val manager = BinPurgeManager(
            journalRepo = repo,
            journalPrefs = prefs
        )

        val day45 = SyncFixtures.newJournal("bin-45").copy(deletedAt = now - 45L * dayMs)
        val day95 = SyncFixtures.newJournal("bin-95").copy(deletedAt = now - 95L * dayMs)
        repo.seed(day45)
        repo.seed(day95)

        assertEquals(1, manager.purgeExpiredEntries(now = now))
        assertNotNull(repo.getJournalById("bin-45"))
        assertNull(repo.getJournalById("bin-95"))
    }
}
