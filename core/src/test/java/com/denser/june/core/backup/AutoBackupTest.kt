package com.denser.june.core.backup

import com.denser.june.core.domain.backup.AutoBackupFileMatcher
import com.denser.june.core.domain.backup.AutoBackupManager
import com.denser.june.core.domain.backup.AutoBackupStorageCoordinator
import com.denser.june.core.domain.backup.BackupDirectory
import com.denser.june.core.domain.backup.BackupFile
import com.denser.june.core.domain.model.enums.AutoBackupInterval
import com.denser.june.core.domain.preferences.AutoBackupPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.util.concurrent.TimeUnit

class FakeAutoBackupPreferences : AutoBackupPreferences {
    private val enabledFlow = MutableStateFlow(false)
    private val folderUriFlow = MutableStateFlow<String?>(null)
    private val intervalFlow = MutableStateFlow(AutoBackupInterval.WEEKLY)
    private val retentionFlow = MutableStateFlow(3)
    private val chargingFlow = MutableStateFlow(false)
    private val lastBackupFlow = MutableStateFlow(0L)
    private val includeMediaFlow = MutableStateFlow(true)
    private val includeAudiosFlow = MutableStateFlow(true)
    private val includeSongsFlow = MutableStateFlow(true)
    private val includeSettingsFlow = MutableStateFlow(true)

    override fun isAutoBackupEnabled(): Flow<Boolean> = enabledFlow
    override suspend fun setAutoBackupEnabled(enabled: Boolean) { enabledFlow.value = enabled }

    override fun getFolderUri(): Flow<String?> = folderUriFlow
    override suspend fun setFolderUri(uri: String?) { folderUriFlow.value = uri }

    override fun getInterval(): Flow<AutoBackupInterval> = intervalFlow
    override suspend fun setInterval(interval: AutoBackupInterval) { intervalFlow.value = interval }

    override fun getRetentionCount(): Flow<Int> = retentionFlow
    override suspend fun setRetentionCount(count: Int) { retentionFlow.value = count }

    override fun isRequireCharging(): Flow<Boolean> = chargingFlow
    override suspend fun setRequireCharging(require: Boolean) { chargingFlow.value = require }

    override fun getLastAutoBackupTime(): Flow<Long> = lastBackupFlow
    override suspend fun setLastAutoBackupTime(timestamp: Long) { lastBackupFlow.value = timestamp }

    override fun getIncludeMedia(): Flow<Boolean> = includeMediaFlow
    override suspend fun setIncludeMedia(include: Boolean) { includeMediaFlow.value = include }

    override fun getIncludeAudios(): Flow<Boolean> = includeAudiosFlow
    override suspend fun setIncludeAudios(include: Boolean) { includeAudiosFlow.value = include }

    override fun getIncludeSongs(): Flow<Boolean> = includeSongsFlow
    override suspend fun setIncludeSongs(include: Boolean) { includeSongsFlow.value = include }

    override fun getIncludeSettings(): Flow<Boolean> = includeSettingsFlow
    override suspend fun setIncludeSettings(include: Boolean) { includeSettingsFlow.value = include }
}

class AutoBackupTest {

    @Test
    fun `auto backup intervals calculate correct durations and parse names`() {
        assertEquals(1L, AutoBackupInterval.DAILY.days)
        assertEquals(TimeUnit.DAYS.toMillis(1), AutoBackupInterval.DAILY.repeatIntervalMillis)

        assertEquals(7L, AutoBackupInterval.WEEKLY.days)
        assertEquals(TimeUnit.DAYS.toMillis(7), AutoBackupInterval.WEEKLY.repeatIntervalMillis)

        assertEquals(30L, AutoBackupInterval.MONTHLY.days)
        assertEquals(TimeUnit.DAYS.toMillis(30), AutoBackupInterval.MONTHLY.repeatIntervalMillis)

        assertEquals(AutoBackupInterval.DAILY, AutoBackupInterval.fromName("DAILY"))
        assertEquals(AutoBackupInterval.DAILY, AutoBackupInterval.fromName("daily"))
        assertEquals(AutoBackupInterval.MONTHLY, AutoBackupInterval.fromName("monthly"))
        assertEquals(AutoBackupInterval.WEEKLY, AutoBackupInterval.fromName("UNKNOWN"))
        assertEquals(AutoBackupInterval.WEEKLY, AutoBackupInterval.fromName(null))
    }

    @Test
    fun `auto backup preferences store and retrieve properties correctly`() = runTest {
        val prefs = FakeAutoBackupPreferences()

        assertFalse(prefs.isAutoBackupEnabled().first())
        assertNull(prefs.getFolderUri().first())
        assertEquals(AutoBackupInterval.WEEKLY, prefs.getInterval().first())
        assertEquals(3, prefs.getRetentionCount().first())
        assertFalse(prefs.isRequireCharging().first())
        assertTrue(prefs.getIncludeMedia().first())
        assertTrue(prefs.getIncludeAudios().first())
        assertTrue(prefs.getIncludeSongs().first())
        assertTrue(prefs.getIncludeSettings().first())

        prefs.setAutoBackupEnabled(true)
        prefs.setFolderUri("content://com.android.externalstorage.documents/tree/primary%3ABackups")
        prefs.setInterval(AutoBackupInterval.DAILY)
        prefs.setRetentionCount(5)
        prefs.setRequireCharging(true)
        prefs.setIncludeMedia(false)
        prefs.setIncludeSongs(false)
        prefs.setLastAutoBackupTime(1700000000000L)

        assertTrue(prefs.isAutoBackupEnabled().first())
        assertEquals("content://com.android.externalstorage.documents/tree/primary%3ABackups", prefs.getFolderUri().first())
        assertEquals(AutoBackupInterval.DAILY, prefs.getInterval().first())
        assertEquals(5, prefs.getRetentionCount().first())
        assertTrue(prefs.isRequireCharging().first())
        assertFalse(prefs.getIncludeMedia().first())
        assertTrue(prefs.getIncludeAudios().first())
        assertFalse(prefs.getIncludeSongs().first())
        assertTrue(prefs.getIncludeSettings().first())
        assertEquals(1700000000000L, prefs.getLastAutoBackupTime().first())
    }

    @Test
    fun `pruning algorithm correctly identifies and selects oldest files exceeding retention`() {
        val files = listOf(
            "June_Auto_Backup_20260101_100000.zip",
            "June_Auto_Backup_20260102_100000.zip",
            "June_Auto_Backup_20260103_100000.zip",
            "June_Auto_Backup_20260104_100000.zip",
            "June_Auto_Backup_20260105_100000.zip",
            "June_Manual_Backup_123.zip",
            "random_file.txt"
        )

        val autoBackups = files.filter {
            it.startsWith(AutoBackupManager.AUTO_BACKUP_PREFIX) && it.endsWith(".zip")
        }.sorted()

        assertEquals(5, autoBackups.size)

        val maxRetention = 3
        val toDelete = if (autoBackups.size > maxRetention) {
            autoBackups.take(autoBackups.size - maxRetention)
        } else emptyList()

        assertEquals(2, toDelete.size)
        assertEquals(listOf("June_Auto_Backup_20260101_100000.zip", "June_Auto_Backup_20260102_100000.zip"), toDelete)

        val remaining = autoBackups - toDelete.toSet()
        assertEquals(3, remaining.size)
        assertEquals(listOf(
            "June_Auto_Backup_20260103_100000.zip",
            "June_Auto_Backup_20260104_100000.zip",
            "June_Auto_Backup_20260105_100000.zip"
        ), remaining)
    }

    @Test
    fun `pruning with retention zero keeps all auto backups`() {
        val files = listOf(
            "June_Auto_Backup_20260101_100000.zip",
            "June_Auto_Backup_20260102_100000.zip"
        )
        val maxRetention = 0
        val toDelete = if (maxRetention > 0 && files.size > maxRetention) {
            files.take(files.size - maxRetention)
        } else emptyList()

        assertTrue(toDelete.isEmpty())
    }

    @Test
    fun `retention 1 overwrites existing file in-place with wt and renames to new timestamp`() {
        val dir = FakeBackupDirectory()
        val oldFile = dir.addFile(
            name = "June_Auto_Backup_20260101_100000.zip",
            content = "old-much-longer-backup-payload".toByteArray(),
            lastModified = 1000L
        )
        val originalUri = oldFile.uriString
        val tempFile = createTempBackupFile("new-short-zip".toByteArray())

        val result = AutoBackupStorageCoordinator.writeAndPruneBackup(
            directory = dir,
            tempFile = tempFile,
            targetFileName = "June_Auto_Backup_20260102_120000.zip",
            retentionCount = 1
        )

        assertTrue(result.isSuccess)
        assertEquals("June_Auto_Backup_20260102_120000.zip", result.getOrNull())
        assertEquals(1, dir.files.size)
        val surviving = dir.files.single()
        assertEquals(originalUri, surviving.uriString)
        assertEquals("June_Auto_Backup_20260102_120000.zip", surviving.name)
        assertArrayEquals("new-short-zip".toByteArray(), surviving.bytes)
        assertTrue(surviving.truncateWriteCount == 1)
        assertTrue(dir.createCount == 0)
    }

    @Test
    fun `retention 1 cleans up legacy timestamped, suffixed, and same-name Drive duplicates`() {
        val dir = FakeBackupDirectory()
        dir.addFile("June_Auto_Backup_20260101_100000.zip", "older".toByteArray(), lastModified = 1000L)
        dir.addFile("June_Auto_Backup_20260102_100000.zip (1)", "collided".toByteArray(), lastModified = 2000L)
        dir.addFile("June_Auto_Backup.zip", "fixed".toByteArray(), lastModified = 1500L)
        val newest = dir.addFile("June_Auto_Backup_20260103_100000.zip", "newest1".toByteArray(), lastModified = 3000L)
        dir.addFile("June_Auto_Backup_20260103_100000.zip", "drive-dup".toByteArray(), lastModified = 2500L)
        dir.addFile("personal_notes.zip", "keep-me".toByteArray(), lastModified = 500L)

        val tempFile = createTempBackupFile("fresh-backup".toByteArray())
        val result = AutoBackupStorageCoordinator.writeAndPruneBackup(
            directory = dir,
            tempFile = tempFile,
            targetFileName = "June_Auto_Backup_20260104_100000.zip",
            retentionCount = 1
        )

        assertTrue(result.isSuccess)
        assertEquals(2, dir.files.size)
        val backup = dir.files.first { it.uriString == newest.uriString }
        assertEquals("June_Auto_Backup_20260104_100000.zip", backup.name)
        assertArrayEquals("fresh-backup".toByteArray(), backup.bytes)
        assertTrue(dir.files.any { it.name == "personal_notes.zip" })
    }

    @Test
    fun `retention 1 clears multiple same-name collisions before renaming`() {
        val dir = FakeBackupDirectory()
        val targetName = "June_Auto_Backup_20260104_100000.zip"
        dir.addFile(targetName, "dup-1".toByteArray(), lastModified = 1000L)
        dir.addFile(targetName, "dup-2".toByteArray(), lastModified = 1500L)
        val newest = dir.addFile("June_Auto_Backup_20260105_100000.zip", "newest".toByteArray(), lastModified = 2000L)

        val tempFile = createTempBackupFile("replaced".toByteArray())
        val result = AutoBackupStorageCoordinator.writeAndPruneBackup(
            directory = dir,
            tempFile = tempFile,
            targetFileName = targetName,
            retentionCount = 1
        )

        assertTrue(result.isSuccess)
        assertEquals(1, dir.files.size)
        assertEquals(newest.uriString, dir.files.single().uriString)
        assertEquals(targetName, dir.files.single().name)
        assertArrayEquals("replaced".toByteArray(), dir.files.single().bytes)
    }

    @Test
    fun `retention 1 falls back to create and delete when wt throws or returns null stream`() {
        val dir = FakeBackupDirectory()
        val oldFile = dir.addFile(
            name = "June_Auto_Backup_20260101_100000.zip",
            content = "old-data".toByteArray(),
            lastModified = 1000L
        ).apply {
            failTruncateStream = true
        }
        val tempFile = createTempBackupFile("fallback-zip".toByteArray())

        val result = AutoBackupStorageCoordinator.writeAndPruneBackup(
            directory = dir,
            tempFile = tempFile,
            targetFileName = "June_Auto_Backup_20260102_120000.zip",
            retentionCount = 1
        )

        assertTrue(result.isSuccess)
        assertEquals(1, dir.files.size)
        val surviving = dir.files.single()
        assertNotEquals(oldFile.uriString, surviving.uriString)
        assertEquals("June_Auto_Backup_20260102_120000.zip", surviving.name)
        assertArrayEquals("fallback-zip".toByteArray(), surviving.bytes)
    }

    @Test
    fun `retention 1 preserves updated content when provider rejects renameTo`() {
        val dir = FakeBackupDirectory()
        val existing = dir.addFile(
            name = "June_Auto_Backup_20260101_100000.zip",
            content = "old".toByteArray(),
            lastModified = 1000L
        ).apply {
            allowRename = false
        }
        val tempFile = createTempBackupFile("updated-bytes".toByteArray())

        val result = AutoBackupStorageCoordinator.writeAndPruneBackup(
            directory = dir,
            tempFile = tempFile,
            targetFileName = "June_Auto_Backup_20260102_120000.zip",
            retentionCount = 1
        )

        assertTrue(result.isSuccess)
        assertEquals("June_Auto_Backup_20260101_100000.zip", result.getOrNull())
        assertEquals(1, dir.files.size)
        assertEquals(existing.uriString, dir.files.single().uriString)
        assertArrayEquals("updated-bytes".toByteArray(), dir.files.single().bytes)
        assertEquals(0, dir.createCount)
    }

    @Test
    fun `null output stream on newly created file fails and cleans up 0-byte orphan`() {
        val dir = FakeBackupDirectory(failNewFileStream = true)
        val tempFile = createTempBackupFile("zip-bytes".toByteArray())

        val result = AutoBackupStorageCoordinator.writeAndPruneBackup(
            directory = dir,
            tempFile = tempFile,
            targetFileName = "June_Auto_Backup_20260102_120000.zip",
            retentionCount = 3
        )

        assertTrue(result.isFailure)
        assertTrue(dir.files.isEmpty())
    }

    @Test
    fun `delete returning false during pruning does not fail backup`() {
        val dir = FakeBackupDirectory()
        dir.addFile("June_Auto_Backup_20260101_100000.zip", "1".toByteArray(), 1000L).apply {
            allowDelete = false
        }
        dir.addFile("June_Auto_Backup_20260102_100000.zip", "2".toByteArray(), 2000L)
        dir.addFile("June_Auto_Backup_20260103_100000.zip", "3".toByteArray(), 3000L)

        val tempFile = createTempBackupFile("4".toByteArray())
        val result = AutoBackupStorageCoordinator.writeAndPruneBackup(
            directory = dir,
            tempFile = tempFile,
            targetFileName = "June_Auto_Backup_20260104_100000.zip",
            retentionCount = 3
        )

        assertTrue(result.isSuccess)
        assertEquals(4, dir.files.size)
    }

    @Test
    fun `retention 3 keeps newest 3 and protects active file even with unknown sizeBytes`() {
        val dir = FakeBackupDirectory()
        dir.addFile("June_Auto_Backup_20260101_100000.zip", "1".toByteArray(), lastModified = 0L, reportSize = false)
        dir.addFile("June_Auto_Backup_20260102_100000.zip", "2".toByteArray(), lastModified = 0L, reportSize = false)
        dir.addFile("June_Auto_Backup_20260103_100000.zip", "3".toByteArray(), lastModified = 0L, reportSize = false)

        val tempFile = createTempBackupFile("4".toByteArray())
        val result = AutoBackupStorageCoordinator.writeAndPruneBackup(
            directory = dir,
            tempFile = tempFile,
            targetFileName = "June_Auto_Backup_20260104_100000.zip",
            retentionCount = 3
        )

        assertTrue(result.isSuccess)
        assertEquals(
            listOf(
                "June_Auto_Backup_20260102_100000.zip",
                "June_Auto_Backup_20260103_100000.zip",
                "June_Auto_Backup_20260104_100000.zip"
            ),
            dir.files.mapNotNull { it.name }.sorted()
        )
    }

    @Test
    fun `matcher recognizes June auto-backup variants and ignores unrelated files`() {
        val matching = listOf(
            "June_Auto_Backup_20260101_100000.zip",
            "June_Auto_Backup_20260101_100000.zip.zip",
            "June_Auto_Backup_20260101_100000 (1).zip",
            "June_Auto_Backup_20260101_100000.zip (1)",
            "June_Auto_Backup_20260101_100000-1.zip",
            "June_Auto_Backup.zip",
            "June_Auto_Backup (2).zip",
            "June_Auto_Backup.zip (2)"
        )
        val nonMatching = listOf(
            "June_Manual_Backup_123.zip",
            "June_Backup_123.zip",
            "June_Auto_Backup_notes.zip",
            "June_Auto_Backup_20260101_100000.txt",
            "random.zip"
        )

        matching.forEach { name ->
            assertTrue("Expected match for $name", AutoBackupFileMatcher.isAutoBackupFile(FakeBackupFile("u", name, 0L, ByteArray(0), false)))
        }
        nonMatching.forEach { name ->
            assertFalse("Expected non-match for $name", AutoBackupFileMatcher.isAutoBackupFile(FakeBackupFile("u", name, 0L, ByteArray(0), false)))
        }
        assertFalse(
            AutoBackupFileMatcher.isAutoBackupFile(
                FakeBackupFile("u", "June_Auto_Backup_20260101_100000.zip", 0L, ByteArray(0), isDirectory = true)
            )
        )
    }

    private fun createTempBackupFile(content: ByteArray): File {
        return File.createTempFile("june_test_backup_", ".zip").apply {
            writeBytes(content)
            deleteOnExit()
        }
    }

    private class FakeBackupFile(
        override val uriString: String,
        override var name: String?,
        override var lastModified: Long,
        var bytes: ByteArray,
        override val isDirectory: Boolean = false,
        private val reportSize: Boolean = true,
        private val onDelete: (FakeBackupFile) -> Unit = {}
    ) : BackupFile {
        var allowRename: Boolean = true
        var allowDelete: Boolean = true
        var failTruncateStream: Boolean = false
        var failNonTruncateStream: Boolean = false
        var truncateWriteCount: Int = 0

        override val sizeBytes: Long?
            get() = if (reportSize) bytes.size.toLong() else null

        override fun openWriteStream(truncate: Boolean): OutputStream? {
            if (truncate && failTruncateStream) return null
            if (!truncate && failNonTruncateStream) return null
            if (truncate) truncateWriteCount++
            return object : ByteArrayOutputStream() {
                override fun close() {
                    super.close()
                    bytes = toByteArray()
                    lastModified = System.currentTimeMillis()
                }
            }
        }

        override fun renameTo(newName: String): Boolean {
            if (!allowRename) return false
            name = newName
            return true
        }

        override fun delete(): Boolean {
            if (!allowDelete) return false
            onDelete(this)
            return true
        }
    }

    private class FakeBackupDirectory(
        private val failNewFileStream: Boolean = false
    ) : BackupDirectory {
        private var nextId = 1
        val files = mutableListOf<FakeBackupFile>()
        var createCount = 0

        fun addFile(
            name: String,
            content: ByteArray,
            lastModified: Long,
            reportSize: Boolean = true
        ): FakeBackupFile {
            val file = FakeBackupFile(
                uriString = "content://test/doc/${nextId++}",
                name = name,
                lastModified = lastModified,
                bytes = content,
                reportSize = reportSize,
                onDelete = { target -> files.removeIf { it.uriString == target.uriString } }
            )
            files.add(file)
            return file
        }

        override fun listFiles(): List<BackupFile> = files.toList()

        override fun createZipFile(fileName: String): BackupFile? {
            createCount++
            val file = FakeBackupFile(
                uriString = "content://test/doc/${nextId++}",
                name = fileName,
                lastModified = System.currentTimeMillis(),
                bytes = ByteArray(0),
                onDelete = { target -> files.removeIf { it.uriString == target.uriString } }
            ).apply {
                failNonTruncateStream = failNewFileStream
            }
            files.add(file)
            return file
        }
    }
}

