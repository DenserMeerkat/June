package com.denser.june.core.domain.model

import com.denser.june.core.utils.toHexString
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.io.File

@Serializable
@SerialName("Journal")
data class Journal(
    @Serializable(with = StringIdSerializer::class)
    val id: String,
    val title: String,
    val content: String,
    val emoji: String? = null,
    val images: List<String> = emptyList(),
    val location: JournalLocation? = null,
    val songDetails: SongDetails? = null,
    val audios: List<JournalAudio> = emptyList(),
    val tags: List<String> = emptyList(),
    val createdAt: Long,
    val updatedAt: Long?,
    val dateTime: Long,
    val isBookmarked: Boolean = false,
    val isArchived: Boolean = false,
    val isDraft: Boolean = true,
    val isLocked: Boolean = false,
    val theme: JournalTheme? = null,
    val font: String? = null,
    val fontVariation: FontVariationConfig? = null,
    val deletedAt: Long? = null,
    val syncedAt: Long? = null,
    val cloudId: String? = null,
) {
    val isDeleted: Boolean get() = deletedAt != null
    val isSynced: Boolean get() = !isDraft && syncedAt != null && (updatedAt == null || syncedAt >= updatedAt)

    fun isContentEqualTo(other: Journal): Boolean {
        val thisSongNormalized = this.songDetails?.copy(
            localPreviewPath = this.songDetails.localPreviewPath?.let { File(it).name },
            localThumbnailPath = this.songDetails.localThumbnailPath?.let { File(it).name }
        )
        val otherSongNormalized = other.songDetails?.copy(
            localPreviewPath = other.songDetails.localPreviewPath?.let { File(it).name },
            localThumbnailPath = other.songDetails.localThumbnailPath?.let { File(it).name }
        )
        val thisAudios = this.audios.map { it.copy(path = File(it.path).name) }
        val otherAudios = other.audios.map { it.copy(path = File(it.path).name) }
        return this.title == other.title &&
               this.content == other.content &&
               this.emoji == other.emoji &&
               this.images.map { File(it).name } == other.images.map { File(it).name } &&
               this.location == other.location &&
               thisSongNormalized == otherSongNormalized &&
               thisAudios == otherAudios &&
               this.tags == other.tags &&
               this.isBookmarked == other.isBookmarked &&
               this.isArchived == other.isArchived &&
               this.isDraft == other.isDraft &&
               this.isLocked == other.isLocked &&
               this.theme == other.theme &&
               this.font == other.font &&
               this.fontVariation == other.fontVariation &&
               this.deletedAt == other.deletedAt
    }

    fun computeContentHash(): String {
        val normalized = this.copy(
            images = images.map { File(it).name }.sorted(),
            tags = tags.sorted(),
            createdAt = 0L,
            updatedAt = null,
            syncedAt = null,
            cloudId = null,
            songDetails = songDetails?.copy(
                localPreviewPath = songDetails.localPreviewPath?.let { File(it).name },
                localThumbnailPath = songDetails.localThumbnailPath?.let { File(it).name }
            ),
            audios = audios.map {
                it.copy(path = File(it.path).name)
            }.sortedBy { it.id }
        )
        val jsonString = canonicalJsonFormatter.encodeToString(serializer(), normalized)
        val bytes = java.security.MessageDigest.getInstance("SHA-256")
            .digest(jsonString.toByteArray(Charsets.UTF_8))
        return bytes.toHexString()
    }
}

private val canonicalJsonFormatter = kotlinx.serialization.json.Json {
    encodeDefaults = true
    explicitNulls = true
}

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class JournalLocation(
    val latitude: Double,
    val longitude: Double,
    val address: String? = null,
    val name: String? = null,
    val locality: String? = null,
    // Omitted when null so existing location hashes and payloads stay unchanged.
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val customName: String? = null
)
