package com.denser.june.core.sync

import com.denser.june.core.data.database.journal.DeletedTagTombstone
import com.denser.june.core.domain.model.Tag
import com.denser.june.core.domain.model.enums.*
import com.denser.june.core.domain.sync.*
import com.denser.june.core.media.storage.TagMediaStorage
import com.denser.june.core.sync.fixtures.SyncFixtures
import com.denser.june.core.sync.fixtures.SyncFixtures.T0
import com.denser.june.core.sync.fixtures.SyncFixtures.T1
import com.denser.june.core.sync.fixtures.SyncFixtures.T2
import com.denser.june.core.sync.fixtures.SyncFixtures.T3
import com.denser.june.core.sync.harness.BaseSyncTest
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class SyncTagsTest : BaseSyncTest() {

    @Test
    fun `sync uploads visible tag metadata and avatar image`() = runTest {
        val imgFile = File(harness.tagMediaDir, "tag_123.jpg").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        harness.repo.upsertTag(
            Tag(
                name = "@densermeerkat",
                category = TagCategory.People,
                displayName = "Denser Meerkat",
                icon = "person",
                imageFileName = imgFile.name,
                shape = TagShape.FLOWER,
                updatedAt = T1
            )
        )

        val result = harness.sync()

        assertTrue(result.isSuccess)
        val remoteTag = harness.cloud.remoteTagsPayload?.tags?.firstOrNull { it.name == "@densermeerkat" }
        assertNotNull(remoteTag)
        assertEquals("Denser Meerkat", remoteTag?.displayName)
        assertEquals("person", remoteTag?.icon)
        assertEquals("FLOWER", remoteTag?.shape)
        assertTrue(harness.cloud.remoteTagMedia.containsKey("tag_123.jpg"))
        assertEquals(1, harness.cloud.manifest?.totalTagMedia)
    }

    @Test
    fun `sync downloads newer remote tag metadata and avatar image`() = runTest {
        harness.cloud.remoteTagMedia["tag_remote.jpg"] = byteArrayOf(9, 8, 7)
        harness.cloud.remoteTagsPayload = TagsSyncPayload(
            tags = listOf(
                TagSyncRecord(
                    name = "#hiking",
                    category = TagCategory.Topics.name,
                    displayName = "Hiking",
                    icon = "hiking",
                    imageFileName = "tag_remote.jpg",
                    shape = TagShape.SUNNY.name,
                    updatedAt = T2
                )
            )
        )
        harness.cloud.manifest = SyncManifest(
            lastSyncTime = T2,
            lastSyncDeviceId = "remote",
            databaseVersion = 8,
            schemaVersion = SyncManifest.CURRENT_SCHEMA_VERSION,
            totalJournals = 0,
            totalTagMedia = 1,
            tagMediaMetadata = mapOf("tag_remote.jpg" to MediaSyncMeta(size = 3L, hash = ""))
        )

        val result = harness.sync()

        assertTrue(result.isSuccess)
        val local = harness.repo.getTagByName("#hiking")
        assertNotNull(local)
        assertEquals("Hiking", local?.displayName)
        assertEquals("hiking", local?.icon)
        assertEquals(TagShape.SUNNY, local?.shape)
        assertTrue(File(harness.tagMediaDir, "tag_remote.jpg").exists())
    }

    @Test
    fun `tag-only customization or tag deletion transitions sync status to Dirty`() = runTest {
        harness.testDispatcher.scheduler.advanceUntilIdle()
        assertFalse(harness.syncManager.status.value is SyncStatus.Dirty)

        harness.repo.updateTagCustomization(
            name = "#focus",
            displayName = "Deep Focus",
            icon = "lightbulb",
            imageFileName = null,
            shape = TagShape.GEM
        )
        harness.testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(SyncStatus.Dirty, harness.syncManager.status.value)

        val syncRes = harness.sync()
        assertTrue(syncRes.isSuccess)
        harness.testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(SyncStatus.Success, harness.syncManager.status.value)

        harness.repo.deleteTag("#focus")
        harness.testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(SyncStatus.Dirty, harness.syncManager.status.value)
    }

    @Test
    fun `remote tag deletion strips local journal tag and uploads updated journal hash in single sync`() = runTest {
        val initial = harness.givenSyncedJournal(
            id = "j1",
            tags = listOf("#old", "#keep"),
            updatedAt = T0,
            syncedAt = T1
        )
        harness.repo.upsertTag(Tag(name = "#old", category = TagCategory.Topics, updatedAt = T1))
        harness.repo.upsertTag(Tag(name = "#keep", category = TagCategory.Topics, updatedAt = T1))

        harness.cloud.remoteTagsPayload = TagsSyncPayload(
            tags = listOf(TagSyncRecord(name = "#keep", category = TagCategory.Topics.name, updatedAt = T1)),
            deletedTags = listOf(TagTombstoneRecord(name = "#old", deletedAt = T2))
        )

        val result = harness.sync()
        assertTrue(result.isSuccess)

        assertNull(harness.repo.getTagByName("#old"))
        val localJournal = harness.repo.getJournalById("j1")
        assertNotNull(localJournal)
        assertEquals(listOf("#keep"), localJournal!!.tags)

        val remoteJournal = harness.cloud.getJournal("j1")
        assertEquals(listOf("#keep"), remoteJournal?.tags)
        assertEquals(localJournal.computeContentHash(), harness.cloud.manifest?.journalMetadata?.get("j1")?.contentHash)
        assertNotEquals(initial.computeContentHash(), remoteJournal?.computeContentHash())
    }

    @Test
    fun `failed tags download aborts cleanly without wiping remote tags`() = runTest {
        val existingRemote = TagsSyncPayload(
            tags = listOf(TagSyncRecord(name = "@remote_friend", category = TagCategory.People.name, updatedAt = T2))
        )
        harness.cloud.remoteTagsPayload = existingRemote
        harness.cloud.failNextTagsDownload = true
        harness.repo.upsertTag(Tag(name = "#local", category = TagCategory.Topics, updatedAt = T3))

        val result = harness.sync()
        assertTrue(result.isFailure)
        assertEquals(existingRemote, harness.cloud.remoteTagsPayload)
    }

    @Test
    fun `failed tags upload preserves local tag tombstones for retry`() = runTest {
        harness.repo.upsertTag(Tag(name = "#temp", category = TagCategory.Topics, updatedAt = T1))
        harness.repo.deleteTag("#temp")
        harness.cloud.failNextTagsUpload = true

        val result = harness.sync()
        assertTrue(result.isFailure)
        assertTrue(harness.repo.getAllTagTombstones().any { it.name == "#temp" })
    }

    @Test
    fun `downloading tag avatar clears prior missing-file cache state`() = runTest {
        TagMediaStorage.clearCache()
        // Populate negative cache before image exists on disk (file check returns null in standalone unit test,
        // and markTagImagePresent explicitly marks it present on download)
        harness.cloud.remoteTagMedia["tag_cached.jpg"] = byteArrayOf(7, 8, 9)
        harness.cloud.remoteTagsPayload = TagsSyncPayload(
            tags = listOf(
                TagSyncRecord(
                    name = "@alice",
                    category = TagCategory.People.name,
                    imageFileName = "tag_cached.jpg",
                    updatedAt = T2
                )
            )
        )
        harness.cloud.manifest = SyncManifest(
            lastSyncTime = T2,
            lastSyncDeviceId = "remote",
            databaseVersion = 8,
            schemaVersion = SyncManifest.CURRENT_SCHEMA_VERSION,
            totalJournals = 0,
            totalTagMedia = 1,
            tagMediaMetadata = mapOf("tag_cached.jpg" to MediaSyncMeta(size = 3L, hash = ""))
        )

        val result = harness.sync()
        assertTrue(result.isSuccess)
        assertFalse(TagMediaStorage.isKnownMissingTagImage("tag_cached.jpg"))
    }
}
