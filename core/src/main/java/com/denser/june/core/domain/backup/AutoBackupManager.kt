package com.denser.june.core.domain.backup

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.denser.june.core.data.backup.AutoBackupNotificationHelper
import com.denser.june.core.data.backup.SafBackupDirectory
import com.denser.june.core.domain.logging.AppLogger
import com.denser.june.core.domain.preferences.AutoBackupPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal interface BackupFile {
    val uriString: String
    val name: String?
    val lastModified: Long
    val sizeBytes: Long?
    val isDirectory: Boolean
    fun openWriteStream(truncate: Boolean): OutputStream?
    fun renameTo(newName: String): Boolean
    fun delete(): Boolean
}

internal interface BackupDirectory {
    fun listFiles(): List<BackupFile>
    fun createZipFile(fileName: String): BackupFile?
}

internal object AutoBackupFileMatcher {
    private val AUTO_BACKUP_FILE_REGEX = Regex(
        """^June_Auto_Backup(?:_(\d{8}_\d{6}))?(?:\s*\(\d+\)|[-_]\d+)?(?:\.zip)+(?:\s*\(\d+\))?$""",
        RegexOption.IGNORE_CASE
    )

    fun isAutoBackupFile(file: BackupFile): Boolean {
        if (file.isDirectory) return false
        val name = file.name ?: return false
        return AUTO_BACKUP_FILE_REGEX.matches(name)
    }

    fun sortOldestFirst(files: List<BackupFile>): List<BackupFile> {
        if (files.size <= 1) return files
        val formatter = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).apply { isLenient = false }
        return files.map { file ->
            val nameTs = file.name?.let { name ->
                AUTO_BACKUP_FILE_REGEX.matchEntire(name)?.groupValues?.getOrNull(1)
                    ?.takeIf { it.isNotBlank() }
                    ?.let { ts -> runCatching { formatter.parse(ts)?.time }.getOrNull() }
            } ?: 0L
            file to maxOf(file.lastModified, nameTs)
        }.sortedWith(
            compareBy<Pair<BackupFile, Long>> { it.first.sizeBytes != 0L }
                .thenBy { it.second }
                .thenBy { it.first.lastModified }
                .thenBy { it.first.name.orEmpty() }
                .thenBy { it.first.uriString }
        ).map { it.first }
    }
}

internal object AutoBackupStorageCoordinator {
    private const val TAG = "AutoBackupManager"

    fun writeAndPruneBackup(
        directory: BackupDirectory,
        tempFile: File,
        targetFileName: String,
        retentionCount: Int
    ): Result<String> {
        if (!tempFile.exists() || tempFile.length() <= 0L) {
            return Result.failure(IllegalStateException("Exported backup file is missing or empty"))
        }

        val activeFileResult = if (retentionCount == 1) {
            writeSingleWithOverwrite(directory, tempFile, targetFileName)
        } else {
            createAndWriteNewFile(directory, tempFile, targetFileName)
        }

        val activeFile = activeFileResult.getOrElse { return Result.failure(it) }
        if (retentionCount > 0) {
            pruneOldBackups(directory, activeFile.uriString, keepOtherCount = retentionCount - 1)
        }

        return Result.success(activeFile.name?.takeIf { it.isNotBlank() } ?: targetFileName)
    }

    private fun writeSingleWithOverwrite(
        directory: BackupDirectory,
        tempFile: File,
        targetFileName: String
    ): Result<BackupFile> {
        val existing = directory.listFiles().filter(AutoBackupFileMatcher::isAutoBackupFile)
        val overwriteTarget = AutoBackupFileMatcher.sortOldestFirst(existing).lastOrNull()

        if (overwriteTarget != null) {
            val overwriteResult = runCatching { writeTempToBackupFile(tempFile, overwriteTarget, truncate = true) }
            if (overwriteResult.isSuccess) {
                renameOverwritingCollisions(existing, overwriteTarget, targetFileName)
                return Result.success(overwriteTarget)
            }
            AppLogger.w(
                AppLogger.Category.BACKUP,
                TAG,
                "In-place 'wt' overwrite failed for '${overwriteTarget.name}': ${overwriteResult.exceptionOrNull()?.message}. Falling back to new file."
            )
        }

        return createAndWriteNewFile(directory, tempFile, targetFileName)
    }

    private fun renameOverwritingCollisions(
        existing: List<BackupFile>,
        target: BackupFile,
        targetFileName: String
    ) {
        if (target.name == targetFileName) return

        val collisions = existing.filter { it.uriString != target.uriString && it.name == targetFileName }
        val allCollisionsCleared = collisions.all { collision ->
            collision.delete().also { deleted ->
                if (!deleted) {
                    AppLogger.w(AppLogger.Category.BACKUP, TAG, "Could not delete conflicting file '${collision.name}' before rename")
                }
            }
        }
        if (allCollisionsCleared && !target.renameTo(targetFileName)) {
            AppLogger.w(AppLogger.Category.BACKUP, TAG, "Provider rejected rename of '${target.name}' to '$targetFileName'; updated content preserved")
        }
    }

    private fun createAndWriteNewFile(
        directory: BackupDirectory,
        tempFile: File,
        targetFileName: String
    ): Result<BackupFile> {
        val newFile = directory.createZipFile(targetFileName)
            ?: return Result.failure(IllegalStateException("Failed to create backup file in destination folder"))

        return try {
            writeTempToBackupFile(tempFile, newFile, truncate = false)
            Result.success(newFile)
        } catch (e: Exception) {
            AppLogger.e(AppLogger.Category.BACKUP, TAG, "Failed writing backup to SAF uri", e)
            runCatching { newFile.delete() }
            Result.failure(IllegalStateException("Failed writing backup file to destination", e))
        }
    }

    private fun writeTempToBackupFile(tempFile: File, target: BackupFile, truncate: Boolean) {
        val stream = target.openWriteStream(truncate)
            ?: throw IOException("ContentResolver returned null output stream for ${target.uriString}")
        stream.use { out ->
            tempFile.inputStream().use { input -> input.copyTo(out) }
            out.flush()
        }
    }

    private fun pruneOldBackups(
        directory: BackupDirectory,
        activeUriString: String,
        keepOtherCount: Int
    ) {
        try {
            val nonActive = directory.listFiles()
                .filter { AutoBackupFileMatcher.isAutoBackupFile(it) && it.uriString != activeUriString }
                .let(AutoBackupFileMatcher::sortOldestFirst)

            val deleteCount = (nonActive.size - keepOtherCount).coerceAtLeast(0)
            nonActive.take(deleteCount).forEach { file ->
                AppLogger.d(AppLogger.Category.BACKUP, TAG, "Pruning old auto backup: ${file.name}")
                if (!file.delete()) {
                    AppLogger.w(AppLogger.Category.BACKUP, TAG, "Failed to delete old auto backup '${file.name}' (${file.uriString})")
                }
            }
        } catch (e: Exception) {
            AppLogger.e(AppLogger.Category.BACKUP, TAG, "Failed to prune old auto backups", e)
        }
    }
}

class AutoBackupManager(
    private val context: Context,
    private val exportRepo: ExportRepo,
    private val prefs: AutoBackupPreferences,
    private val notificationHelper: AutoBackupNotificationHelper
) {
    private val backupMutex = Mutex()

    private val _status = MutableStateFlow<BackupOperationStatus>(BackupOperationStatus.Idle)
    val status: StateFlow<BackupOperationStatus> = _status.asStateFlow()

    suspend fun performAutoBackup(ignoreEnabledCheck: Boolean = false): Result<String> = withContext(Dispatchers.IO) {
        if (!backupMutex.tryLock()) {
            AppLogger.w(AppLogger.Category.BACKUP, "AutoBackupManager", "Auto backup is already running. Skipping concurrent run.")
            return@withContext Result.failure(AutoBackupException.Skipped("Auto backup is already in progress"))
        }

        try {
            if (!ignoreEnabledCheck && !prefs.isAutoBackupEnabled().first()) {
                AppLogger.d(AppLogger.Category.BACKUP, "AutoBackupManager", "Auto backup is disabled. Skipping.")
                return@withContext Result.failure(AutoBackupException.Skipped("Auto backup is disabled"))
            }

            val folderUriString = prefs.getFolderUri().first()
            if (folderUriString.isNullOrBlank()) {
                return@withContext failNonRetriable("Backup folder not selected")
            }

            val folderUri = Uri.parse(folderUriString)
            val dirDoc = DocumentFile.fromTreeUri(context, folderUri)
            if (dirDoc == null || !dirDoc.exists() || !dirDoc.canWrite()) {
                return@withContext failNonRetriable("Cannot write to backup folder. Folder permission may have expired.")
            }

            _status.value = BackupOperationStatus.InProgress("Preparing", 0, 100, 0f, "")
            notificationHelper.showProgressNotification(0, "Preparing…")

            val exportResult = exportRepo.exportData(
                includeMedia = prefs.getIncludeMedia().first(),
                includeAudios = prefs.getIncludeAudios().first(),
                includeSongFiles = prefs.getIncludeSongs().first(),
                includeSettings = prefs.getIncludeSettings().first(),
                includeMapKeys = false,
                onProgress = { status ->
                    _status.value = status
                    val percent = (status.percentage * 100).toInt()
                    val text = if (status.total > 0) "(${status.current}/${status.total}) ${status.phase}" else status.phase
                    notificationHelper.showProgressNotification(percent, text)
                }
            )

            if (exportResult.isFailure) {
                val error = exportResult.exceptionOrNull()
                val errorMsg = error?.message ?: "Export failed"
                AppLogger.e(AppLogger.Category.BACKUP, "AutoBackupManager", "Export failed", error)
                notificationHelper.showFailureNotification(errorMsg)
                _status.value = BackupOperationStatus.Error(errorMsg, error)
                return@withContext Result.failure(error ?: Exception(errorMsg))
            }

            val retentionCount = prefs.getRetentionCount().first()
            val tempFile = exportResult.getOrThrow()
            val targetFileName = "${AUTO_BACKUP_PREFIX}${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.zip"

            try {
                _status.value = BackupOperationStatus.InProgress("Saving", 95, 100, 0.95f, targetFileName)
                notificationHelper.showProgressNotification(95, "Saving…")

                val writeResult = AutoBackupStorageCoordinator.writeAndPruneBackup(
                    directory = SafBackupDirectory(context, folderUri, dirDoc),
                    tempFile = tempFile,
                    targetFileName = targetFileName,
                    retentionCount = retentionCount
                )

                val finalFileName = writeResult.getOrElse { error ->
                    val errorMsg = error.message ?: "Failed writing backup file to destination"
                    notificationHelper.showFailureNotification(errorMsg)
                    _status.value = BackupOperationStatus.Error(errorMsg, error)
                    return@withContext Result.failure(error)
                }

                prefs.setLastAutoBackupTime(System.currentTimeMillis())
                notificationHelper.showSuccessNotification(finalFileName)
                AppLogger.d(AppLogger.Category.BACKUP, "AutoBackupManager", "Auto backup completed successfully: $finalFileName")
                _status.value = BackupOperationStatus.Success("Backup created successfully")
                Result.success(finalFileName)
            } finally {
                if (tempFile.exists()) tempFile.delete()
            }
        } finally {
            _status.value = BackupOperationStatus.Idle
            backupMutex.unlock()
        }
    }

    private fun failNonRetriable(errorMsg: String): Result<String> {
        AppLogger.e(AppLogger.Category.BACKUP, "AutoBackupManager", errorMsg)
        notificationHelper.showFailureNotification(errorMsg)
        return Result.failure(AutoBackupException.NonRetriable(errorMsg))
    }

    companion object {
        const val AUTO_BACKUP_PREFIX = "June_Auto_Backup_"
    }
}
