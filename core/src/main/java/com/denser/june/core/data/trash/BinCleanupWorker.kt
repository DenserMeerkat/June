package com.denser.june.core.data.trash

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.denser.june.core.domain.logging.AppLogger
import com.denser.june.core.domain.model.enums.BinRetention
import com.denser.june.core.domain.repository.JournalRepository
import com.denser.june.core.domain.repository.SongRepository
import com.denser.june.core.domain.trash.BinPurgeManager
import com.denser.june.core.media.storage.AudioStorageManager
import com.denser.june.core.media.storage.MediaStorageManager
import com.denser.june.core.media.storage.SongMediaStorage
import com.denser.june.core.media.storage.TagMediaStorage
import kotlinx.coroutines.flow.first
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.concurrent.TimeUnit

class BinCleanupWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams), KoinComponent {

    private val binPurgeManager: BinPurgeManager by inject()

    override suspend fun doWork(): Result {
        AppLogger.d(AppLogger.Category.DATABASE, TAG, "Starting BinCleanupWorker. Attempt: $runAttemptCount")
        return try {
            val purgedCount = binPurgeManager.purgeExpiredEntries()
            AppLogger.d(AppLogger.Category.DATABASE, TAG, "BinCleanupWorker completed. Purged $purgedCount expired entries.")
            Result.success()
        } catch (e: Exception) {
            AppLogger.e(AppLogger.Category.DATABASE, TAG, "BinCleanupWorker failed. Attempt: $runAttemptCount", e)
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val TAG = "BinCleanupWorker"
        internal const val WORK_NAME = "com.denser.june.bin_cleanup_worker"

        fun syncSchedule(context: Context, retention: BinRetention) {
            val workManager = WorkManager.getInstance(context)
            if (retention == BinRetention.NEVER) {
                AppLogger.d(AppLogger.Category.DATABASE, TAG, "Cancelling bin cleanup work")
                workManager.cancelUniqueWork(WORK_NAME)
                return
            }

            AppLogger.d(AppLogger.Category.DATABASE, TAG, "Scheduling daily bin cleanup (retention=${retention.name})")
            val constraints = Constraints.Builder()
                .setRequiresStorageNotLow(true)
                .build()

            val request = PeriodicWorkRequestBuilder<BinCleanupWorker>(1L, TimeUnit.DAYS)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .build()

            workManager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        internal suspend fun cleanupOrphanedLocalStorage(
            context: Context,
            journalRepo: JournalRepository,
            songRepo: SongRepository,
            migrateLegacy: Boolean
        ) {
            if (migrateLegacy) {
                MediaStorageManager.migrateLegacyMediaStorage(context)
                SongMediaStorage.migrateLegacySongStorage(context)
            }
            val allJournals = journalRepo.getAllJournalsIncludeDeletedSync()
            val librarySongs = songRepo.getLibrarySongs().first()
            val activePaths = allJournals.flatMap { it.images } +
                allJournals.mapNotNull { it.songDetails?.localThumbnailPath } +
                librarySongs.mapNotNull { it.localThumbnailPath }
            MediaStorageManager.cleanOrphanedFiles(context, activePaths)
            MediaStorageManager.cleanStaleCacheFiles(context, activePaths)
            val activeAudioPaths = allJournals
                .flatMap { journal -> journal.audios.map { it.path } }
                .filter { it.isNotBlank() }
            AudioStorageManager.cleanOrphanedAudioFiles(context, activeAudioPaths)
            TagMediaStorage.cleanOrphanedTagImages(context, journalRepo.getAllTagImageFileNames())
            songRepo.cleanupUnreferencedSongMedia(allJournals)
        }
    }
}
