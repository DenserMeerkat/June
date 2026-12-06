package com.denser.june.core.backup

import com.denser.june.core.data.backup.BackupExporter
import com.denser.june.core.data.backup.BackupRestorer
import com.denser.june.core.domain.backup.SettingsBackupRepo
import com.denser.june.core.domain.model.Journal
import com.denser.june.core.domain.model.Tag
import com.denser.june.core.domain.model.enums.TagCategory
import com.denser.june.core.domain.model.enums.TagShape
import com.denser.june.core.domain.sync.TagSyncRecord
import com.denser.june.core.domain.sync.TagTombstoneRecord
import com.denser.june.core.domain.sync.TagsSyncPayload
import com.denser.june.core.domain.sync.serialize
import com.denser.june.core.media.storage.TagMediaStorage
import com.denser.june.core.sync.fakes.FakeJournalRepository
import com.denser.june.core.sync.fakes.FakeSongLibraryDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.createTempDirectory

class BackupAndRestoreTagsTest {

    private lateinit var filesDir: File
    private lateinit var cacheDir: File
    private lateinit var songDao: FakeSongLibraryDao

    private val fakeSettingsRepo = object : SettingsBackupRepo {
        override suspend fun exportSettingsJson(includeMapKeys: Boolean): Result<String> = Result.success("{}")
        override suspend fun restoreSettingsJson(json: String): Result<Unit> = Result.success(Unit)
        override fun hasExportableMapKeys(): Flow<Boolean> = flowOf(false)
    }

    @Before
    fun setUp() {
        filesDir = createTempDirectory("june_backup_files").toFile()
        cacheDir = createTempDirectory("june_backup_cache").toFile()
        songDao = FakeSongLibraryDao()
        TagMediaStorage.clearCache()
    }

    @After
    fun tearDown() {
        TagMediaStorage.clearCache()
        filesDir.deleteRecursively()
        cacheDir.deleteRecursively()
    }

    @Test
    fun `export and restore roundtrip preserves standalone tags, customizations, and tag images`() = runTest {
        val sourceRepo = FakeJournalRepository()
        val tagImagesDir = TagMediaStorage.getTagImagesDir(filesDir)
        val avatarFile = File(tagImagesDir, "tag_alice123.jpg").apply {
            writeBytes(byteArrayOf(10, 20, 30, 40))
        }

        sourceRepo.upsertTag(
            Tag(
                name = "@alice",
                category = TagCategory.People,
                displayName = "Alice Smith",
                icon = null,
                imageFileName = avatarFile.name,
                shape = TagShape.FLOWER,
                updatedAt = 5000L
            )
        )
        sourceRepo.upsertTag(
            Tag(
                name = "Work",
                category = TagCategory.Spaces,
                icon = "work",
                shape = TagShape.GEM,
                updatedAt = 6000L
            )
        )
        sourceRepo.insertJournal(
            Journal(
                id = "j1",
                title = "Standup",
                content = "Met @alice",
                tags = listOf("@alice"),
                createdAt = 1000L,
                updatedAt = 1000L,
                dateTime = 1000L
            )
        )

        val exporter = BackupExporter(sourceRepo, fakeSettingsRepo, filesDir, cacheDir)
        val preCounts = exporter.getPreBackupCounts()
        assertEquals(2, preCounts.totalTags)
        assertEquals(1, preCounts.totalTagMedia)

        val backupResult = exporter.exportData(
            includeMedia = true,
            includeAudios = true,
            includeSongFiles = true,
            includeSettings = true
        )
        assertTrue(backupResult.isSuccess)
        val backupZip = backupResult.getOrThrow()

        // Wipe local tag files before restoring
        avatarFile.delete()
        val targetFilesDir = createTempDirectory("june_restore_files").toFile()
        try {
            val destRepo = FakeJournalRepository()
            val restorer = BackupRestorer(
                journalRepo = destRepo,
                songLibraryDao = songDao,
                settingsBackupRepo = fakeSettingsRepo,
                filesDir = targetFilesDir,
                openInputStream = { p -> File(p).inputStream() }
            )

            val summaryResult = restorer.restoreData(backupZip.absolutePath)
            assertTrue(summaryResult.isSuccess)
            val summary = summaryResult.getOrThrow()
            assertEquals(1, summary.totalJournals)
            assertEquals(2, summary.totalTags)
            assertEquals(1, summary.totalTagMedia)

            val restoredAlice = destRepo.getTagByName("@alice")
            assertEquals("Alice Smith", restoredAlice?.displayName)
            assertEquals("tag_alice123.jpg", restoredAlice?.imageFileName)
            assertEquals(TagShape.FLOWER, restoredAlice?.shape)

            val restoredWork = destRepo.getTagByName("Work")
            assertEquals("work", restoredWork?.icon)
            assertEquals(TagShape.GEM, restoredWork?.shape)

            val restoredAvatar = File(TagMediaStorage.getTagImagesDir(targetFilesDir), "tag_alice123.jpg")
            assertTrue(restoredAvatar.exists())
            assertArrayEquals(byteArrayOf(10, 20, 30, 40), restoredAvatar.readBytes())
            assertFalse(TagMediaStorage.isKnownMissingTagImage("tag_alice123.jpg"))
        } finally {
            targetFilesDir.deleteRecursively()
        }
    }

    @Test
    fun `restore supports tag-only archive and keeps newer local customization`() = runTest {
        val archive = File(cacheDir, "tags_only.zip")
        val payload = TagsSyncPayload(
            tags = listOf(
                TagSyncRecord(
                    name = "#reading",
                    category = TagCategory.Topics.name,
                    displayName = "Old Reading",
                    icon = "book",
                    shape = TagShape.SUNNY.name,
                    updatedAt = 1000L
                )
            ),
            deletedTags = listOf(TagTombstoneRecord(name = "#obsolete", deletedAt = 4000L))
        )

        ZipOutputStream(FileOutputStream(archive)).use { zos ->
            zos.putNextEntry(ZipEntry("tags.json"))
            zos.write(payload.serialize().toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }

        val repo = FakeJournalRepository()
        repo.upsertTag(
            Tag(
                name = "#reading",
                category = TagCategory.Topics,
                displayName = "Newer Reading",
                icon = "menu_book",
                shape = TagShape.HEART,
                updatedAt = 9000L
            )
        )
        repo.upsertTag(
            Tag(
                name = "#obsolete",
                category = TagCategory.Topics,
                updatedAt = 2000L
            )
        )

        val restorer = BackupRestorer(
            journalRepo = repo,
            songLibraryDao = songDao,
            settingsBackupRepo = fakeSettingsRepo,
            filesDir = filesDir,
            openInputStream = { p -> File(p).inputStream() }
        )

        val res = restorer.restoreData(archive.absolutePath)
        assertTrue(res.isSuccess)
        assertEquals("Newer Reading", repo.getTagByName("#reading")?.displayName)
        assertEquals(TagShape.HEART, repo.getTagByName("#reading")?.shape)
        assertNull(repo.getTagByName("#obsolete"))
    }
}
