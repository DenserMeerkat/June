package com.denser.june.core.data.backup

import android.content.Context
import androidx.core.net.toUri
import com.denser.june.core.data.database.song.SongLibraryDao
import com.denser.june.core.data.database.song.SongLibraryEntity
import com.denser.june.core.domain.backup.BackupOperationStatus
import com.denser.june.core.domain.backup.BackupSummary
import com.denser.june.core.domain.backup.ExportSchema
import com.denser.june.core.domain.backup.RestoreException
import com.denser.june.core.domain.backup.RestoreRepo
import com.denser.june.core.domain.backup.SettingsBackupRepo
import com.denser.june.core.domain.logging.AppLogger
import com.denser.june.core.domain.model.*
import com.denser.june.core.domain.repository.JournalRepository
import com.denser.june.core.domain.sync.*
import com.denser.june.core.media.storage.TagMediaStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import com.denser.june.core.domain.sync.SyncGate
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

class RestoreImpl(
    private val journalRepo: JournalRepository,
    private val songLibraryDao: SongLibraryDao,
    private val settingsBackupRepo: SettingsBackupRepo,
    private val context: Context,
    private val syncGate: SyncGate = SyncGate()
) : RestoreRepo {

    private val delegate by lazy {
        BackupRestorer(
            journalRepo = journalRepo,
            songLibraryDao = songLibraryDao,
            settingsBackupRepo = settingsBackupRepo,
            filesDir = context.filesDir,
            syncGate = syncGate,
            openInputStream = { path ->
                val directFile = File(path)
                if (directFile.exists() && directFile.isFile) {
                    directFile.inputStream()
                } else {
                    context.contentResolver.openInputStream(path.toUri())
                }
            }
        )
    }

    override suspend fun restoreData(
        path: String,
        onProgress: ((BackupOperationStatus.InProgress) -> Unit)?
    ): Result<BackupSummary> = delegate.restoreData(path, onProgress)
}

internal class BackupRestorer(
    private val journalRepo: JournalRepository,
    private val songLibraryDao: SongLibraryDao,
    private val settingsBackupRepo: SettingsBackupRepo,
    private val filesDir: File,
    private val syncGate: SyncGate = SyncGate(),
    private val openInputStream: (String) -> InputStream?
) {

    companion object {
        private const val TAG = "RestoreImpl"
        private const val MEDIA_FOLDER = "media"
    }

    suspend fun restoreData(
        path: String,
        onProgress: ((BackupOperationStatus.InProgress) -> Unit)? = null
    ): Result<BackupSummary> =
        withContext(Dispatchers.IO) {
            syncGate.holdWhile {
                try {
                val mediaDir = File(filesDir, MEDIA_FOLDER).apply { if (!exists()) mkdirs() }
                val audioDir = File(filesDir, "audios").apply { if (!exists()) mkdirs() }
                val songLibraryDir = File(filesDir, "songs/library").apply { if (!exists()) mkdirs() }
                val songArtDir = File(filesDir, "songs/art").apply { if (!exists()) mkdirs() }
                val tagImagesDir = TagMediaStorage.getTagImagesDir(filesDir)
                val journalsList = mutableListOf<Journal>()
                var restoredTagsPayload: TagsSyncPayload? = null
                var settingsJson: String? = null
                var isLegacy = false
                var isMarkdown = false

                AppLogger.d(AppLogger.Category.BACKUP, TAG, "Starting restore from provided backup path")

                openInputStream(path)?.use { inputStream ->
                    ZipInputStream(inputStream).use { zis ->
                        var entry = zis.nextEntry
                        while (entry != null) {
                            if (entry.name == "journal_data.json") {
                                isLegacy = true
                            } else if (entry.name.endsWith(".md", ignoreCase = true) || entry.name.endsWith(".markdown", ignoreCase = true)) {
                                isMarkdown = true
                            }
                            zis.closeEntry()
                            entry = zis.nextEntry
                        }
                    }
                }

                AppLogger.d(AppLogger.Category.BACKUP, TAG, "Backup type detected - isLegacy: $isLegacy, isMarkdown: $isMarkdown")

                val extractedMediaMap = mutableMapOf<String, String>()
                var extractedMediaCount = 0
                var extractedAudioCount = 0
                var extractedSongCount = 0
                var extractedTagMediaCount = 0

                openInputStream(path)?.use { inputStream ->
                    ZipInputStream(inputStream).use { zis ->
                        var entry = zis.nextEntry
                        while (entry != null) {
                            val entryName = entry.name
                            when {
                                isLegacy -> {
                                    if (entryName == "journal_data.json") {
                                        val jsonString = String(zis.readBytes(), Charsets.UTF_8)
                                        val json = Json { ignoreUnknownKeys = true }
                                        val schema = json.decodeFromString<ExportSchema>(jsonString)
                                        journalsList.addAll(schema.journals)
                                    } else if ((entryName.startsWith("media/") || entryName.startsWith("journal_media/")) && !entry.isDirectory) {
                                        val fileName = File(entryName).name
                                        val targetFile = File(mediaDir, fileName)
                                        FileOutputStream(targetFile).use { fos ->
                                            zis.copyTo(fos)
                                        }
                                        extractedMediaMap[entryName] = targetFile.absolutePath
                                        extractedMediaMap[fileName] = targetFile.absolutePath
                                        extractedMediaCount++
                                    }
                                }
                                isMarkdown -> {
                                    if ((entryName.startsWith("journals/") || !entryName.contains("/")) &&
                                        (entryName.endsWith(".md", ignoreCase = true) || entryName.endsWith(".markdown", ignoreCase = true))
                                    ) {
                                        val mdText = String(zis.readBytes(), Charsets.UTF_8)
                                        val fileName = File(entryName).name
                                        val journal = com.denser.june.core.domain.markdown.MarkdownEngine.fromMarkdown(mdText, fileName)
                                        journalsList.add(journal)
                                    } else if ((entryName.startsWith("media/") || entryName.startsWith("journal_media/")) && !entry.isDirectory) {
                                        val originalFileName = File(entryName).name
                                        val safeFileName = if (originalFileName.startsWith("media_")) {
                                            originalFileName
                                        } else {
                                            "media_${System.currentTimeMillis()}_${(0..9999).random()}_$originalFileName"
                                        }
                                        val targetFile = File(mediaDir, safeFileName)
                                        FileOutputStream(targetFile).use { fos ->
                                            zis.copyTo(fos)
                                        }
                                        val absPath = targetFile.absolutePath
                                        extractedMediaMap[entryName] = absPath
                                        extractedMediaMap[entryName.removePrefix("media/").trimStart('/')] = absPath
                                        extractedMediaMap["../$entryName"] = absPath
                                        extractedMediaMap[originalFileName] = absPath
                                        extractedMediaCount++
                                    }
                                }
                                else -> {
                                    if (entryName == "settings.json" || entryName == "settings/settings.json") {
                                        settingsJson = String(zis.readBytes(), Charsets.UTF_8)
                                        AppLogger.d(AppLogger.Category.BACKUP, TAG, "Detected settings.json in backup archive")
                                    } else if (entryName == "tags.json") {
                                        val jsonString = String(zis.readBytes(), Charsets.UTF_8)
                                        restoredTagsPayload = jsonString.deserializeTagsPayload()
                                    } else if (entryName.startsWith("tags/images/") && !entry.isDirectory) {
                                        val fileName = File(entryName).name
                                        if (fileName.isNotBlank()) {
                                            val targetFile = File(tagImagesDir, fileName)
                                            FileOutputStream(targetFile).use { fos ->
                                                zis.copyTo(fos)
                                            }
                                            if (targetFile.exists() && targetFile.length() > 0L) {
                                                TagMediaStorage.markTagImagePresent(fileName)
                                            }
                                            extractedTagMediaCount++
                                        }
                                    } else if (entryName.startsWith("journals/") && entryName.endsWith(".json")) {
                                        val jsonString = String(zis.readBytes(), Charsets.UTF_8)
                                        val json = Json { ignoreUnknownKeys = true }
                                        val journal = json.decodeFromString<Journal>(jsonString)
                                        journalsList.add(journal)
                                    } else if ((entryName.startsWith("media/") || entryName.startsWith("journal_media/")) && !entry.isDirectory) {
                                        val fileName = File(entryName).name
                                        val targetFile = File(mediaDir, fileName)
                                        FileOutputStream(targetFile).use { fos ->
                                            zis.copyTo(fos)
                                        }
                                        extractedMediaMap[entryName] = targetFile.absolutePath
                                        extractedMediaMap[fileName] = targetFile.absolutePath
                                        extractedMediaCount++
                                    } else if ((entryName.startsWith("songs/") || entryName.startsWith("song_media/")) && !entry.isDirectory) {
                                        val fileName = File(entryName).name
                                        val targetFile = if (entryName.startsWith("songs/art/") || entryName.startsWith("song_media/art/")) {
                                            File(songArtDir, fileName)
                                        } else {
                                            File(songLibraryDir, fileName)
                                        }
                                        FileOutputStream(targetFile).use { fos ->
                                            zis.copyTo(fos)
                                        }
                                        extractedSongCount++
                                    } else if ((entryName.startsWith("audios/") || entryName.startsWith("journal_audio/")) && !entry.isDirectory) {
                                        val fileName = File(entryName).name
                                        val targetFile = File(audioDir, fileName)
                                        FileOutputStream(targetFile).use { fos ->
                                            zis.copyTo(fos)
                                        }
                                        extractedMediaMap[entryName] = targetFile.absolutePath
                                        extractedMediaMap[fileName] = targetFile.absolutePath
                                        extractedAudioCount++
                                    }
                                }
                            }
                            zis.closeEntry()
                            entry = zis.nextEntry
                        }
                    }
                }

                var settingsRestored = false
                if (settingsJson != null) {
                    val restoreResult = settingsBackupRepo.restoreSettingsJson(settingsJson)
                    if (restoreResult.isSuccess) {
                        settingsRestored = true
                        AppLogger.d(AppLogger.Category.BACKUP, TAG, "Successfully restored settings from backup")
                    } else {
                        AppLogger.e(AppLogger.Category.BACKUP, TAG, "Failed to restore settings from backup", restoreResult.exceptionOrNull())
                    }
                }

                if (journalsList.isEmpty() && !settingsRestored && restoredTagsPayload == null) {
                    AppLogger.e(AppLogger.Category.BACKUP, TAG, "No journals, tags, or settings found in backup file to restore")
                    return@holdWhile Result.failure(RestoreException.InvalidFile)
                }

                val preExistingTagsByName = restoredTagsPayload?.let { payload ->
                    val names = (payload.tags.map { it.name } + payload.deletedTags.map { it.name }).distinct()
                    names.mapNotNull { name ->
                        journalRepo.getTagByName(name)?.let { name to it }
                    }.toMap()
                } ?: emptyMap()

                val totalJournals = journalsList.size
                if (totalJournals > 0) {
                    AppLogger.d(AppLogger.Category.BACKUP, TAG, "Found ${journalsList.size} journals to import. Inserting into DB...")

                    journalsList.forEachIndexed { idx, journal ->
                        val updatedJournal = remapMediaPaths(journal, extractedMediaMap, mediaDir, audioDir, songLibraryDir, songArtDir)
                        val existing = journalRepo.getJournalById(updatedJournal.id)
                        val journalToSave = if (existing != null) {
                            updatedJournal.copy(
                                cloudId = existing.cloudId,
                                syncedAt = existing.syncedAt,
                                createdAt = existing.createdAt
                            )
                        } else {
                            updatedJournal
                        }
                        val id = journalRepo.insertJournal(journalToSave)

                        journalToSave.songDetails?.let { song ->
                            song.localPreviewPath?.let { path ->
                                val audioFile = File(path)
                                if (audioFile.exists()) {
                                    val contentHash = audioFile.nameWithoutExtension
                                    songLibraryDao.upsert(
                                        SongLibraryEntity(
                                            contentHash = contentHash,
                                            localPath = audioFile.absolutePath,
                                            localArtPath = song.localThumbnailPath,
                                            sourceUrl = song.previewUrl,
                                            sourceType = song.sourceType.name,
                                            title = song.title,
                                            artistName = song.artistName,
                                            albumName = song.albumName,
                                            genre = song.genre,
                                            thumbnailUrl = song.thumbnailUrl
                                        )
                                    )
                                }
                            }
                        }

                        onProgress?.invoke(
                            BackupOperationStatus.InProgress(
                                phase = "Restoring Journals",
                                current = idx + 1,
                                total = totalJournals,
                                percentage = (idx + 1).toFloat() / totalJournals,
                                currentItemName = journal.title.ifBlank { "Journal ${idx + 1}" }
                            )
                        )

                        AppLogger.d(AppLogger.Category.BACKUP, TAG, "Successfully imported journal with ID: $id")
                    }
                }

                restoredTagsPayload?.let { payload ->
                    val tombstoneMap = payload.deletedTags.associate { it.name to it.deletedAt }
                    val tagsToUpsert = mutableListOf<Tag>()

                    payload.tags.forEach { record ->
                        val incoming = record.toDomain()
                        val preExisting = preExistingTagsByName[incoming.name]
                        val tombstoneDeletedAt = tombstoneMap[incoming.name]
                        val latestEdit = maxOf(preExisting?.updatedAt ?: 0L, incoming.updatedAt)

                        if (tombstoneDeletedAt != null && tombstoneDeletedAt > latestEdit) {
                            if (preExisting != null || journalRepo.getTagByName(incoming.name) != null) {
                                journalRepo.deleteTagFromSync(incoming.name)
                            }
                        } else if (preExisting == null || incoming.updatedAt >= preExisting.updatedAt) {
                            tagsToUpsert.add(incoming)
                        }
                    }

                    payload.deletedTags.forEach { tombstone ->
                        if (payload.tags.none { it.name == tombstone.name }) {
                            val preExisting = preExistingTagsByName[tombstone.name]
                            val currentLocal = preExisting ?: journalRepo.getTagByName(tombstone.name)
                            if (currentLocal != null && tombstone.deletedAt > (preExisting?.updatedAt ?: 0L)) {
                                journalRepo.deleteTagFromSync(tombstone.name)
                            }
                        }
                    }

                    if (tagsToUpsert.isNotEmpty()) {
                        journalRepo.upsertTagsFromSync(tagsToUpsert)
                    }
                }

                val summary = BackupSummary(
                    totalJournals = journalsList.size,
                    totalMedia = extractedMediaCount,
                    totalAudios = extractedAudioCount,
                    totalSongs = extractedSongCount,
                    hasSettings = settingsRestored,
                    totalTags = restoredTagsPayload?.tags?.size ?: 0,
                    totalTagMedia = extractedTagMediaCount
                )

                AppLogger.d(AppLogger.Category.BACKUP, TAG, "Restore completed successfully. Summary: $summary")
                Result.success(summary)
            } catch (e: IllegalArgumentException) {
                AppLogger.e(AppLogger.Category.BACKUP, TAG, "Restore failed: Invalid URI", e)
                Result.failure(RestoreException.InvalidFile)
            } catch (e: SerializationException) {
                AppLogger.e(AppLogger.Category.BACKUP, TAG, "Restore failed: Schema Mismatch or Malformed JSON.", e)
                Result.failure(RestoreException.OldSchema)
            } catch (e: Exception) {
                AppLogger.e(AppLogger.Category.BACKUP, TAG, "Restore failed: Unexpected error during ZIP extraction or DB insertion", e)
                Result.failure(RestoreException.InvalidFile)
            }
        }
    }

    private fun remapMediaPaths(
        journal: Journal,
        extractedMediaMap: Map<String, String>,
        mediaDir: File,
        audioDir: File,
        songLibraryDir: File,
        songArtDir: File
    ): Journal {
        val mediaKeyMap = mutableMapOf<String, String>()
        val newPaths = if (journal.images.isNotEmpty()) {
            journal.images.map { oldPath ->
                val clean = oldPath.trim()
                val fileName = File(clean).name
                val mapped = extractedMediaMap[clean]
                    ?: extractedMediaMap[clean.removePrefix("../")]
                    ?: extractedMediaMap[clean.removePrefix("media/")]
                    ?: extractedMediaMap[clean.removePrefix("journal_media/")]
                    ?: extractedMediaMap["${journal.id}/$fileName"]
                    ?: extractedMediaMap[fileName]

                val resolvedPath = if (mapped != null && File(mapped).exists()) {
                    mapped
                } else {
                    val direct = File(mediaDir, fileName)
                    if (direct.exists()) direct.absolutePath else oldPath
                }
                val newFileName = File(resolvedPath).name
                if (newFileName != fileName) {
                    mediaKeyMap[fileName] = newFileName
                    mediaKeyMap[clean] = newFileName
                }
                resolvedPath
            }
        } else {
            journal.images
        }

        val localizedAudios = if (journal.audios.isNotEmpty()) {
            journal.audios.map { audio ->
                val clean = audio.path.trim()
                val fileName = File(clean).name
                val mapped = extractedMediaMap[clean]
                    ?: extractedMediaMap[clean.removePrefix("audios/")]
                    ?: extractedMediaMap[clean.removePrefix("journal_audio/")]
                    ?: extractedMediaMap[fileName]
                val resolvedPath = if (mapped != null && File(mapped).exists()) {
                    mapped
                } else {
                    val direct = File(audioDir, fileName)
                    if (direct.exists()) direct.absolutePath else audio.path
                }
                audio.copy(path = resolvedPath)
            }
        } else {
            journal.audios
        }

        fun localizeSong(song: SongDetails): SongDetails {
            val localAudio = song.localPreviewPath?.let {
                val file = File(songLibraryDir, File(it).name)
                if (file.exists()) file.absolutePath else null
            }
            val localArt = song.localThumbnailPath?.let {
                val file = File(songArtDir, File(it).name)
                if (file.exists()) file.absolutePath else null
            }
            return song.copy(localPreviewPath = localAudio, localThumbnailPath = localArt)
        }
        val localizedSong = journal.songDetails?.let(::localizeSong)
        val localizedSongs = journal.songs.map(::localizeSong)

        val remappedLayout = remapMediaKeys(journal.mediaLayout, mediaKeyMap)
        return journal.copy(
            images = newPaths,
            audios = localizedAudios,
            songDetails = localizedSong,
            songs = localizedSongs,
            mediaLayout = remappedLayout
        )
    }
}
