package com.denser.june.core.media.compress

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.denser.june.core.R
import com.denser.june.core.domain.BulkPhotoCompressionManager
import com.denser.june.core.domain.BulkPhotoCompressionPhase
import com.denser.june.core.domain.BulkPhotoCompressionState
import com.denser.june.core.domain.model.Journal
import com.denser.june.core.domain.repository.JournalRepository
import com.denser.june.core.media.compress.model.CompressionPreset
import com.denser.june.core.media.exif.ExifUtils
import com.denser.june.core.media.storage.MediaStorageManager
import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import kotlinx.coroutines.currentCoroutineContext

internal object BulkPhotoCompressionData {
    const val WORK_NAME = "com.denser.june.bulk_photo_compression"
    const val KEY_PRESET = "preset"
    const val KEY_COMPLETED = "completed"
    const val KEY_TOTAL = "total"
    const val KEY_COMPRESSED = "compressed"
    const val KEY_SKIPPED = "skipped"
    const val KEY_FAILED = "failed"
    const val KEY_FAILURE_MESSAGE = "failure_message"
}

class WorkManagerBulkPhotoCompressionManager(
    context: Context
) : BulkPhotoCompressionManager {
    private val appContext = context.applicationContext
    private val workManager = WorkManager.getInstance(appContext)

    override val state: Flow<BulkPhotoCompressionState> =
        workManager.getWorkInfosForUniqueWorkFlow(BulkPhotoCompressionData.WORK_NAME)
            .map { workInfos ->
                workInfos.firstOrNull { !it.state.isFinished } ?: workInfos.firstOrNull()
            }
            .onEach { workInfo ->
                if (workInfo?.state?.isFinished == true) {
                    bulkPhotoCompressionJobFile(appContext, workInfo.id).delete()
                }
            }
            .map { workInfo -> workInfo?.toBulkPhotoCompressionState() ?: BulkPhotoCompressionState() }

    override fun start(preset: CompressionPreset) {
        if (preset == CompressionPreset.ORIGINAL) return
        val request = OneTimeWorkRequestBuilder<BulkPhotoCompressionWorker>()
            .setInputData(workDataOf(BulkPhotoCompressionData.KEY_PRESET to preset.name))
            .build()
        workManager.enqueueUniqueWork(
            BulkPhotoCompressionData.WORK_NAME,
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    override fun cancel() {
        workManager.cancelUniqueWork(BulkPhotoCompressionData.WORK_NAME)
    }
}

private fun WorkInfo.toBulkPhotoCompressionState(): BulkPhotoCompressionState {
    val source = if (state.isFinished) outputData else progress
    val phase = when (state) {
        WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> BulkPhotoCompressionPhase.ENQUEUED
        WorkInfo.State.RUNNING -> BulkPhotoCompressionPhase.RUNNING
        WorkInfo.State.SUCCEEDED -> BulkPhotoCompressionPhase.SUCCEEDED
        WorkInfo.State.FAILED -> BulkPhotoCompressionPhase.FAILED
        WorkInfo.State.CANCELLED -> BulkPhotoCompressionPhase.CANCELLED
    }
    return BulkPhotoCompressionState(
        phase = phase,
        completed = source.getInt(BulkPhotoCompressionData.KEY_COMPLETED, 0),
        total = source.getInt(BulkPhotoCompressionData.KEY_TOTAL, 0),
        compressed = source.getInt(BulkPhotoCompressionData.KEY_COMPRESSED, 0),
        skipped = source.getInt(BulkPhotoCompressionData.KEY_SKIPPED, 0),
        failed = source.getInt(BulkPhotoCompressionData.KEY_FAILED, 0),
        failureMessage = source.getString(BulkPhotoCompressionData.KEY_FAILURE_MESSAGE)
    )
}

class BulkPhotoCompressionWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams), KoinComponent {

    private val journalRepository: JournalRepository by inject()

    override suspend fun doWork(): Result {
        val preset = inputData.getString(BulkPhotoCompressionData.KEY_PRESET)
            ?.let { runCatching { CompressionPreset.valueOf(it) }.getOrNull() }
            ?.takeIf { it != CompressionPreset.ORIGINAL }
            ?: return Result.failure(workDataOf(
                BulkPhotoCompressionData.KEY_FAILURE_MESSAGE to "Missing or invalid compression preset"
            ))

        val jobFile = bulkPhotoCompressionJobFile(applicationContext, id)
        return try {
            var job = loadOrCreateJob(jobFile, preset)
            val total = job.paths.size
            setProgress(progressData(job, total))
            if (total == 0) {
                return Result.success(resultData(job, total))
            }

            setForeground(createForegroundInfo(job.completed, total))
            while (job.completed < total) {
                currentCoroutineContext().ensureActive()
                val index = job.completed
                val path = job.paths[index]
                val pendingHash = job.pendingOutputHash
                val alreadyApplied = pendingHash != null && sha256(
                    MediaStorageManager.resolveMediaFile(applicationContext, path)
                ) == pendingHash

                val outcome = if (alreadyApplied) {
                    ItemOutcome.COMPRESSED
                } else {
                    if (pendingHash != null) {
                        job = job.copy(pendingOutputHash = null)
                        writeJob(jobFile, job)
                    }
                    compressOne(path, preset) { outputHash ->
                        job = job.copy(pendingOutputHash = outputHash)
                        writeJob(jobFile, job)
                    }
                }

                job = when (outcome) {
                    ItemOutcome.COMPRESSED -> job.copy(
                        completed = index + 1,
                        compressed = job.compressed + 1,
                        pendingOutputHash = null
                    )
                    ItemOutcome.SKIPPED -> job.copy(
                        completed = index + 1,
                        skipped = job.skipped + 1,
                        pendingOutputHash = null
                    )
                    ItemOutcome.FAILED -> job.copy(
                        completed = index + 1,
                        failed = job.failed + 1,
                        pendingOutputHash = null
                    )
                }
                writeJob(jobFile, job)
                setProgress(progressData(job, total))
                setForeground(createForegroundInfo(job.completed, total))
            }
            Result.success(resultData(job, total))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(
                workDataOf(
                    BulkPhotoCompressionData.KEY_FAILURE_MESSAGE to
                        (error.message ?: "Photo compression failed")
                )
            )
        }
    }

    private suspend fun loadOrCreateJob(
        jobFile: File,
        preset: CompressionPreset
    ): BulkPhotoCompressionJob {
        if (jobFile.exists()) {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    jobJson.decodeFromString(
                        BulkPhotoCompressionJob.serializer(),
                        jobFile.readText(Charsets.UTF_8)
                    )
                }.getOrNull()
            }
            if (saved?.preset == preset.name) return saved
        }

        val journals: List<Journal> = journalRepository.getAllJournalsIncludeDeletedSync()
        val paths = withContext(Dispatchers.IO) {
            val uniquePaths = linkedSetOf<String>()
            journals.asSequence()
                .flatMap { it.images.asSequence() }
                .forEach { rawPath ->
                    if (!ExifUtils.isVideoPath(rawPath)) {
                        val file = MediaStorageManager.resolveMediaFile(applicationContext, rawPath)
                        if (file.exists() && PhotoCompressor.isSupportedPhoto(file)) {
                            val resolved = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
                            uniquePaths += resolved
                        }
                    }
                }
            uniquePaths.toList()
        }
        val job = BulkPhotoCompressionJob(preset = preset.name, paths = paths)
        writeJob(jobFile, job)
        return job
    }

    private suspend fun compressOne(
        path: String,
        preset: CompressionPreset,
        onOutputReady: suspend (String) -> Unit
    ): ItemOutcome {
        val target = MediaStorageManager.resolveMediaFile(applicationContext, path)
        if (!target.exists() || target.length() <= 0L) return ItemOutcome.SKIPPED
        if (ExifUtils.isVideoPath(target.name) || !PhotoCompressor.isSupportedPhoto(target)) {
            return ItemOutcome.SKIPPED
        }
        if (CompressUtils.getUncompressedOriginalFile(applicationContext, path) != null) {
            return ItemOutcome.SKIPPED
        }

        return try {
            val sourceHash = sha256(target) ?: return ItemOutcome.FAILED
            val preview = PhotoCompressor.generatePhotoPreview(
                applicationContext,
                path,
                preset,
                cacheKeySuffix = sourceHash
            )
            if (preview.isAlreadyOptimal || preview.previewPath == target.absolutePath) {
                return ItemOutcome.SKIPPED
            }
            val previewFile = File(preview.previewPath)
            if (!previewFile.exists() || previewFile.length() <= 0L) return ItemOutcome.FAILED
            if (sha256(target) != sourceHash) return ItemOutcome.SKIPPED
            if (CompressUtils.getUncompressedOriginalFile(applicationContext, path) != null) {
                return ItemOutcome.SKIPPED
            }

            val outputHash = sha256(previewFile) ?: return ItemOutcome.FAILED
            onOutputReady(outputHash)
            val applied = CompressUtils.applyCompressedFile(previewFile, target)
            if (previewFile.name.startsWith("preview_")) {
                previewFile.delete()
            }
            if (applied) ItemOutcome.COMPRESSED else ItemOutcome.FAILED
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            ItemOutcome.FAILED
        }
    }

    private fun createForegroundInfo(completed: Int, total: Int): ForegroundInfo {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                applicationContext.getString(R.string.bulk_photo_compression_notification_channel),
                NotificationManager.IMPORTANCE_LOW
            )
        )

        val notification = NotificationCompat.Builder(applicationContext, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notification)
            .setContentTitle(applicationContext.getString(R.string.bulk_photo_compression_notification_title))
            .setContentText(
                applicationContext.getString(
                    R.string.bulk_photo_compression_notification_progress,
                    completed,
                    total
                )
            )
            .setProgress(total, completed.coerceIn(0, total), false)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .addAction(
                R.drawable.close_24px,
                applicationContext.getString(R.string.bulk_photo_compression_cancel),
                WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)
            )
            .build()

        return when {
            Build.VERSION.SDK_INT >= 35 -> ForegroundInfo(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> ForegroundInfo(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
            else -> ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    private fun resultData(job: BulkPhotoCompressionJob, total: Int): Data = workDataOf(
        BulkPhotoCompressionData.KEY_COMPLETED to job.completed,
        BulkPhotoCompressionData.KEY_TOTAL to total,
        BulkPhotoCompressionData.KEY_COMPRESSED to job.compressed,
        BulkPhotoCompressionData.KEY_SKIPPED to job.skipped,
        BulkPhotoCompressionData.KEY_FAILED to job.failed
    )

    private suspend fun writeJob(file: File, job: BulkPhotoCompressionJob) {
        withContext(Dispatchers.IO) {
            val parent = file.parentFile ?: throw IllegalStateException("Missing job directory")
            if (!parent.exists() && !parent.mkdirs()) {
                throw IllegalStateException("Unable to create job directory")
            }
            val temporary = File(parent, file.name + ".tmp")
            val bytes = jobJson.encodeToString(BulkPhotoCompressionJob.serializer(), job)
                .toByteArray(Charsets.UTF_8)
            FileOutputStream(temporary).use { stream ->
                stream.write(bytes)
                stream.fd.sync()
            }
            try {
                Files.move(
                    temporary.toPath(),
                    file.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(
                    temporary.toPath(),
                    file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING
                )
            }
        }
    }

    private suspend fun sha256(file: File): String? = withContext(Dispatchers.IO) {
        if (!file.exists() || !file.isFile) return@withContext null
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        digest.digest().joinToString("") { byte ->
            (byte.toInt() and 0xff).toString(16).padStart(2, '0')
        }
    }

    private fun progressData(job: BulkPhotoCompressionJob, total: Int): Data = workDataOf(
        BulkPhotoCompressionData.KEY_COMPLETED to job.completed,
        BulkPhotoCompressionData.KEY_TOTAL to total,
        BulkPhotoCompressionData.KEY_COMPRESSED to job.compressed,
        BulkPhotoCompressionData.KEY_SKIPPED to job.skipped,
        BulkPhotoCompressionData.KEY_FAILED to job.failed
    )

    private enum class ItemOutcome {
        COMPRESSED,
        SKIPPED,
        FAILED
    }

    companion object {
        private const val NOTIFICATION_CHANNEL_ID = "bulk_photo_compression"
        private const val NOTIFICATION_ID = 6042
    }
}

@Serializable
private data class BulkPhotoCompressionJob(
    val preset: String,
    val paths: List<String>,
    val completed: Int = 0,
    val compressed: Int = 0,
    val skipped: Int = 0,
    val failed: Int = 0,
    val pendingOutputHash: String? = null
)

private val jobJson = Json { ignoreUnknownKeys = true }

internal fun bulkPhotoCompressionJobFile(context: Context, id: UUID): File =
    File(File(context.filesDir, "bulk_photo_compression"), "${id}.json")

