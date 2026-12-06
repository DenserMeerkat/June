package com.denser.june.core.sync.fakes

import com.denser.june.core.domain.model.Journal
import com.denser.june.core.domain.sync.*
import kotlinx.coroutines.flow.*
import java.io.File

/**
 * In-memory FakeCloudProvider for unit testing.
 */
class FakeCloudProvider(override val name: String = "FakeCloud") : CloudProvider {

    private val _journals = mutableMapOf<String, Pair<Journal, Long>>()
    private val _media = mutableMapOf<String, ByteArray>()
    var manifest: SyncManifest? = null

    var failNextConnect = false
    private val _failNextUpload = java.util.concurrent.atomic.AtomicBoolean(false)
    var failNextUpload: Boolean
        get() = _failNextUpload.get()
        set(value) { _failNextUpload.set(value) }
    var failNextDownload = false
    var failNextDeleteJournal = false
    var failNextDeleteMedia = false
    var failNextManifestRead = false
    var failNextManifestWrite = false

    var simulateNetworkError = false
    var simulateAuthRevocation = false
    var manifestWriteCollision = false

    var remoteManifest: SyncManifest?
        get() = manifest
        set(value) { manifest = value }
    val remoteJournals get() = _journals
    val remoteMedia get() = _media
    val remoteSongMedia get() = _songMedia
    val remoteAudios get() = _audios

    var partialListingSize: Int = -1

    var uploadJournalCallCount = 0
    var downloadJournalCallCount = 0
    var uploadMediaCallCount = 0
    var listMediaCallCount = 0
    var listSongMediaCallCount = 0
    var listAudiosCallCount = 0
    var updateManifestCallCount = 0

    private val _isConnected = MutableStateFlow(true)
    override fun isConnected(): Flow<Boolean> = _isConnected

    override suspend fun connect(): Result<Unit> {
        if (failNextConnect) { failNextConnect = false; return Result.failure(Exception("Connect failed")) }
        _isConnected.value = true
        return Result.success(Unit)
    }

    override suspend fun disconnect() { _isConnected.value = false }

    fun putJournal(journal: Journal, modifiedAt: Long = System.currentTimeMillis()) {
        _journals[journal.id] = journal to modifiedAt
    }

    fun removeJournal(id: String) { _journals.remove(id) }
    fun getJournal(id: String): Journal? = _journals[id]?.first
    fun allJournalIds(): Set<String> = _journals.keys.toSet()

    override suspend fun uploadJournal(journal: Journal): Result<String> {
        if (_failNextUpload.compareAndSet(true, false)) { return Result.failure(Exception("Upload failed: 500")) }
        uploadJournalCallCount++
        val now = System.currentTimeMillis()
        _journals[journal.id] = journal to now
        return Result.success("${journal.id}.json")
    }

    override suspend fun downloadJournal(cloudId: String): Result<Journal> {
        if (failNextDownload) { failNextDownload = false; return Result.failure(Exception("Download failed: 500")) }
        downloadJournalCallCount++
        val id = cloudId.removeSuffix(".json")
        val entry = _journals[id] ?: return Result.failure(Exception("Not found: $cloudId"))
        return Result.success(entry.first)
    }

    override suspend fun deleteJournal(cloudId: String): Result<Unit> {
        if (failNextDeleteJournal) { failNextDeleteJournal = false; return Result.failure(Exception("Delete failed: 500")) }
        val id = cloudId.removeSuffix(".json")
        _journals.remove(id)
        return Result.success(Unit)
    }

    override suspend fun listJournals(): Result<List<RemoteFileMeta>> {
        val all = _journals.entries.map { (id, pair) ->
            RemoteFileMeta(name = "$id.json", lastModified = pair.second)
        }
        val result = if (partialListingSize >= 0) all.take(partialListingSize) else all
        return Result.success(result)
    }

    fun putMedia(journalId: String, filename: String, bytes: ByteArray = byteArrayOf(1, 2, 3)) {
        _media["$journalId/$filename"] = bytes
    }

    fun allMediaKeys(): Set<String> = _media.keys.toSet()

    var failNextUploadMedia = false
    var failNextDownloadMedia = false

    override suspend fun uploadMedia(journalId: String, file: File): Result<String> {
        if (simulateAuthRevocation) {
            _isConnected.value = false
            return Result.failure(Exception("401 Unauthorized"))
        }
        if (simulateNetworkError) return Result.failure(Exception("Network error"))
        if (failNextUploadMedia) { failNextUploadMedia = false; return Result.failure(Exception("Media upload failed")) }
        if (failNextUpload) { failNextUpload = false; return Result.failure(Exception("Media upload failed")) }
        uploadMediaCallCount++
        _media["$journalId/${file.name}"] = file.readBytes()
        return Result.success(file.name)
    }

    override suspend fun downloadMedia(journalId: String, cloudId: String, targetFile: File): Result<File> {
        if (simulateAuthRevocation) {
            _isConnected.value = false
            return Result.failure(Exception("401 Unauthorized"))
        }
        if (simulateNetworkError) return Result.failure(Exception("Network error"))
        if (failNextDownloadMedia) { failNextDownloadMedia = false; return Result.failure(Exception("Media download failed")) }
        if (failNextDownload) { failNextDownload = false; return Result.failure(Exception("Media download failed")) }
        val bytes = _media["$journalId/$cloudId"] ?: return Result.failure(Exception("Media not found"))
        targetFile.parentFile?.mkdirs()
        targetFile.writeBytes(bytes)
        return Result.success(targetFile)
    }

    override suspend fun deleteMedia(journalId: String, filename: String): Result<Unit> {
        if (failNextDeleteMedia) { failNextDeleteMedia = false; return Result.failure(Exception("Media delete failed")) }
        if (journalId.isNotBlank()) {
            _media.remove("$journalId/$filename")
        } else {
            val keyToRemove = _media.keys.firstOrNull { it.endsWith("/$filename") || it == filename }
            if (keyToRemove != null) _media.remove(keyToRemove)
        }
        return Result.success(Unit)
    }

    override suspend fun listMedia(): Result<List<String>> {
        listMediaCallCount++
        return Result.success(_media.keys.map { it.substringAfterLast("/") })
    }

    override suspend fun getManifest(): Result<SyncManifest?> {
        if (failNextManifestRead) { failNextManifestRead = false; return Result.failure(Exception("Manifest read failed")) }
        return Result.success(manifest)
    }

    override suspend fun updateManifest(manifest: SyncManifest): Result<Unit> {
        updateManifestCallCount++
        if (simulateAuthRevocation) {
            _isConnected.value = false
            return Result.failure(Exception("401 Unauthorized: Authentication revoked"))
        }
        if (manifestWriteCollision) {
            manifestWriteCollision = false
            return Result.failure(Exception("412 Precondition Failed: Remote manifest updated by another device"))
        }
        if (failNextManifestWrite) { failNextManifestWrite = false; return Result.failure(Exception("Manifest write failed")) }
        this.manifest = manifest
        return Result.success(Unit)
    }

    private val _songMedia = mutableMapOf<String, ByteArray>()
    var failNextUploadSongMedia = false
    var failNextDownloadSongMedia = false
    var failNextDeleteSongMedia = false

    fun putSongMedia(filename: String, bytes: ByteArray = byteArrayOf(1, 2, 3)) {
        _songMedia[filename] = bytes
    }

    fun allSongMediaKeys(): Set<String> = _songMedia.keys.toSet()

    override suspend fun uploadSongMedia(file: File): Result<String> {
        if (failNextUploadSongMedia) { failNextUploadSongMedia = false; return Result.failure(Exception("Song media upload failed")) }
        _songMedia[file.name] = file.readBytes()
        return Result.success(file.name)
    }

    override suspend fun downloadSongMedia(filename: String, targetFile: File): Result<File> {
        if (failNextDownloadSongMedia) { failNextDownloadSongMedia = false; return Result.failure(Exception("Song media download failed")) }
        val bytes = _songMedia[filename] ?: return Result.failure(Exception("Song media not found"))
        targetFile.parentFile?.mkdirs()
        targetFile.writeBytes(bytes)
        return Result.success(targetFile)
    }

    override suspend fun deleteSongMedia(filename: String): Result<Unit> {
        if (failNextDeleteSongMedia) { failNextDeleteSongMedia = false; return Result.failure(Exception("Song media delete failed")) }
        _songMedia.remove(filename)
        return Result.success(Unit)
    }

    override suspend fun listSongMedia(): Result<List<String>> {
        listSongMediaCallCount++
        return Result.success(_songMedia.keys.toList())
    }

    private val _audios = mutableMapOf<String, ByteArray>()
    var failNextUploadAudio = false
    var failNextDownloadAudio = false
    var failNextDeleteAudio = false

    fun putAudio(filename: String, bytes: ByteArray = byteArrayOf(1, 2, 3)) {
        _audios[filename] = bytes
    }

    fun allAudioKeys(): Set<String> = _audios.keys.toSet()

    override suspend fun uploadAudio(file: File): Result<String> {
        if (failNextUploadAudio) { failNextUploadAudio = false; return Result.failure(Exception("Audio upload failed")) }
        _audios[file.name] = file.readBytes()
        return Result.success(file.name)
    }

    override suspend fun downloadAudio(filename: String, targetFile: File): Result<File> {
        if (failNextDownloadAudio) { failNextDownloadAudio = false; return Result.failure(Exception("Audio download failed")) }
        val bytes = _audios[filename] ?: return Result.failure(Exception("Audio not found"))
        targetFile.parentFile?.mkdirs()
        targetFile.writeBytes(bytes)
        return Result.success(targetFile)
    }

    override suspend fun deleteAudio(filename: String): Result<Unit> {
        if (failNextDeleteAudio) { failNextDeleteAudio = false; return Result.failure(Exception("Audio delete failed")) }
        _audios.remove(filename)
        return Result.success(Unit)
    }

    override suspend fun listAudios(): Result<List<String>> {
        listAudiosCallCount++
        return Result.success(_audios.keys.toList())
    }

    var remoteTagsPayload: TagsSyncPayload? = null
    var failNextTagsUpload = false
    var failNextTagsDownload = false
    private val _tagMedia = mutableMapOf<String, ByteArray>()
    val remoteTagMedia get() = _tagMedia

    override suspend fun uploadTagsMetadata(payload: TagsSyncPayload): Result<Unit> {
        if (failNextTagsUpload) {
            failNextTagsUpload = false
            return Result.failure(Exception("Tags metadata upload failed"))
        }
        remoteTagsPayload = payload
        return Result.success(Unit)
    }

    override suspend fun downloadTagsMetadata(): Result<TagsSyncPayload?> {
        if (failNextTagsDownload) {
            failNextTagsDownload = false
            return Result.failure(Exception("Tags metadata download failed"))
        }
        return Result.success(remoteTagsPayload)
    }

    override suspend fun uploadTagMedia(file: File): Result<String> {
        _tagMedia[file.name] = file.readBytes()
        return Result.success(file.name)
    }

    override suspend fun downloadTagMedia(filename: String, targetFile: File): Result<File> {
        val bytes = _tagMedia[filename] ?: return Result.failure(Exception("Tag media not found"))
        targetFile.parentFile?.mkdirs()
        targetFile.writeBytes(bytes)
        return Result.success(targetFile)
    }

    override suspend fun listTagMedia(): Result<List<String>> =
        Result.success(_tagMedia.keys.toList())

    override suspend fun deleteTagMedia(filename: String): Result<Unit> {
        _tagMedia.remove(filename)
        return Result.success(Unit)
    }
}
