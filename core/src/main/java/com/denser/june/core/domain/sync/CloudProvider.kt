package com.denser.june.core.domain.sync

import com.denser.june.core.domain.model.*
import com.denser.june.core.domain.model.enums.*
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

private val sharedJson = Json { ignoreUnknownKeys = true; coerceInputValues = true }

fun Journal.serialize(): String {
    return sharedJson.encodeToString(Journal.serializer(), this)
}

fun String.deserializeJournal(): Journal {
    return sharedJson.decodeFromString(Journal.serializer(), this)
}

fun SyncManifest.serialize(): String {
    return sharedJson.encodeToString(SyncManifest.serializer(), this)
}

fun TagsSyncPayload.serialize(): String {
    return sharedJson.encodeToString(TagsSyncPayload.serializer(), this)
}

fun String.deserializeTagsPayload(): TagsSyncPayload {
    return sharedJson.decodeFromString(TagsSyncPayload.serializer(), this)
}

@Serializable
data class TagSyncRecord(
    val name: String,
    val category: String = TagCategory.Spaces.name,
    val displayName: String? = null,
    val icon: String? = null,
    val imageFileName: String? = null,
    val shape: String? = null,
    val isExplicit: Boolean = true,
    val updatedAt: Long = 0L
)

@Serializable
data class TagTombstoneRecord(
    val name: String,
    val deletedAt: Long = 0L
)

@Serializable
data class TagsSyncPayload(
    val schemaVersion: Int = 1,
    val tags: List<TagSyncRecord> = emptyList(),
    val deletedTags: List<TagTombstoneRecord> = emptyList()
)

fun Tag.toSyncRecord(): TagSyncRecord = TagSyncRecord(
    name = name,
    category = category.name,
    displayName = displayName,
    icon = icon,
    imageFileName = imageFileName,
    shape = shape?.name,
    isExplicit = isExplicit,
    updatedAt = updatedAt
)

fun TagSyncRecord.toDomain(): Tag = Tag(
    name = name,
    category = TagCategory.fromName(category, name),
    displayName = displayName,
    icon = icon,
    imageFileName = imageFileName,
    shape = TagShape.fromName(shape),
    isExplicit = isExplicit,
    updatedAt = updatedAt
)

@Serializable
data class RemoteFileMeta(
    val name: String,
    val lastModified: Long
)

@Serializable
data class JournalSyncMeta(
    val rev: Int = 1,
    val contentHash: String = ""
)

@Serializable
data class MediaSyncMeta(
    val size: Long = 0L,
    val hash: String = ""
)

interface CloudProvider {
    val name: String

    /**
     * Authenticate or reconnect with the provider.
     */
    suspend fun connect(): Result<Unit>

    /**
     * Check if the user is currently authenticated.
     */
    fun isConnected(): Flow<Boolean>

    /**
     * Disconnect and clear local tokens.
     */
    suspend fun disconnect()

    /**
     * Upload a journal entry (metadata) to the cloud.
     */
    suspend fun uploadJournal(journal: Journal): Result<String>

    /**
     * Download a journal entry from the cloud.
     */
    suspend fun downloadJournal(cloudId: String): Result<Journal>

    /**
     * Upload a media file to the cloud.
     */
    suspend fun uploadMedia(journalId: String, file: File): Result<String>

    /**
     * Download a media file from the cloud.
     */
    suspend fun downloadMedia(journalId: String, cloudId: String, targetFile: File): Result<File>

    /**
     * Update the sync manifest in the cloud.
     */
    suspend fun updateManifest(manifest: SyncManifest): Result<Unit>

    /**
     * Get the current sync manifest from the cloud.
     */
    suspend fun getManifest(): Result<SyncManifest?>

    /**
     * List all journal filenames and metadata in the cloud.
     */
    suspend fun listJournals(): Result<List<RemoteFileMeta>>

    /**
     * List all media filenames in the cloud.
     */
    suspend fun listMedia(): Result<List<String>>

    /**
     * Delete a media file from the cloud.
     */
    suspend fun deleteMedia(journalId: String, filename: String): Result<Unit>

    /**
     * Delete a journal file from the cloud.
     */
    suspend fun deleteJournal(cloudId: String): Result<Unit>

    /**
     * Upload a song media file to the cloud.
     */
    suspend fun uploadSongMedia(file: File): Result<String>

    /**
     * Download a song media file from the cloud.
     */
    suspend fun downloadSongMedia(filename: String, targetFile: File): Result<File>

    /**
     * List all song media filenames in the cloud.
     */
    suspend fun listSongMedia(): Result<List<String>>

    /**
     * Delete a song media file from the cloud.
     */
    suspend fun deleteSongMedia(filename: String): Result<Unit>

    /**
     * Upload an audio recording to the cloud.
     */
    suspend fun uploadAudio(file: File): Result<String>

    /**
     * Download an audio recording from the cloud.
     */
    suspend fun downloadAudio(filename: String, targetFile: File): Result<File>

    /**
     * List all audio recording filenames in the cloud.
     */
    suspend fun listAudios(): Result<List<String>>

    /**
     * Delete an audio recording from the cloud.
     */
    suspend fun deleteAudio(filename: String): Result<Unit>

    suspend fun uploadTagsMetadata(payload: TagsSyncPayload): Result<Unit>

    suspend fun downloadTagsMetadata(): Result<TagsSyncPayload?>

    suspend fun uploadTagMedia(file: File): Result<String>

    suspend fun downloadTagMedia(filename: String, targetFile: File): Result<File>

    suspend fun listTagMedia(): Result<List<String>>

    suspend fun deleteTagMedia(filename: String): Result<Unit>

    /**
     * Flow of the remote folder URL (e.g., Google Drive folder web link) if supported.
     */
    val folderUrl: Flow<String?> get() = kotlinx.coroutines.flow.flowOf(null)

    /**
     * Reconnect or rediscover the cloud folder if corrupted or missing.
     */
    suspend fun reconnectFolder(): Result<Unit> = Result.success(Unit)
}

@Serializable
data class SyncManifest(
    val lastSyncTime: Long,
    val lastSyncDeviceId: String,
    val databaseVersion: Int,
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val totalJournals: Int,
    val totalMedia: Int = 0,
    val totalSongMedia: Int = 0,
    val totalAudio: Int = 0,
    val totalTagMedia: Int = 0,
    val deletedIds: List<String> = emptyList(),
    val deletedTags: List<String> = emptyList(),
    val journalMetadata: Map<String, JournalSyncMeta> = emptyMap(),
    val mediaMetadata: Map<String, MediaSyncMeta> = emptyMap(),
    val songMediaMetadata: Map<String, MediaSyncMeta> = emptyMap(),
    val audioMetadata: Map<String, MediaSyncMeta> = emptyMap(),
    val tagMediaMetadata: Map<String, MediaSyncMeta> = emptyMap()
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 6
    }
}
