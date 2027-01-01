package com.denser.june.core.domain.model

import com.denser.june.core.utils.toHexString
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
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
    val locations: List<JournalLocation> = emptyList(),
    val songDetails: SongDetails? = null,
    val songs: List<SongDetails> = emptyList(),
    val audios: List<JournalAudio> = emptyList(),
    @Serializable(with = NullableLenientMediaLayoutSerializer::class)
    val mediaLayout: List<MediaLayoutBlock>? = null,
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
        val thisSongsNormalized = (if (this.songs.size > 1) this.songs else listOfNotNull(this.songDetails)).map {
            it.copy(
                localPreviewPath = it.localPreviewPath?.let { p -> File(p).name },
                localThumbnailPath = it.localThumbnailPath?.let { p -> File(p).name }
            )
        }
        val otherSongsNormalized = (if (other.songs.size > 1) other.songs else listOfNotNull(other.songDetails)).map {
            it.copy(
                localPreviewPath = it.localPreviewPath?.let { p -> File(p).name },
                localThumbnailPath = it.localThumbnailPath?.let { p -> File(p).name }
            )
        }
        val thisLocationsNormalized = if (this.locations.size > 1) this.locations else listOfNotNull(this.location)
        val otherLocationsNormalized = if (other.locations.size > 1) other.locations else listOfNotNull(other.location)
        val thisAudios = this.audios.map { it.copy(path = File(it.path).name) }
        val otherAudios = other.audios.map { it.copy(path = File(it.path).name) }
        val thisLayout = canonicalForComparison(this.images, this.audios, this.songDetails, this.location, this.mediaLayout)
        val otherLayout = canonicalForComparison(other.images, other.audios, other.songDetails, other.location, other.mediaLayout)
        return this.title == other.title &&
               this.content == other.content &&
               this.emoji == other.emoji &&
               this.images.map { File(it).name } == other.images.map { File(it).name } &&
               this.location == other.location &&
               thisLocationsNormalized == otherLocationsNormalized &&
               thisSongNormalized == otherSongNormalized &&
               thisSongsNormalized == otherSongsNormalized &&
               thisAudios == otherAudios &&
               thisLayout == otherLayout &&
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
        val normalizedSong = songDetails?.copy(
            localPreviewPath = songDetails.localPreviewPath?.let { File(it).name },
            localThumbnailPath = songDetails.localThumbnailPath?.let { File(it).name }
        )
        val normalizedSongs = songs.map {
            it.copy(
                localPreviewPath = it.localPreviewPath?.let { p -> File(p).name },
                localThumbnailPath = it.localThumbnailPath?.let { p -> File(p).name }
            )
        }
        val normalized = this.copy(
            images = images.map { File(it).name }.sorted(),
            tags = tags.sorted(),
            createdAt = 0L,
            updatedAt = null,
            syncedAt = null,
            cloudId = null,
            songDetails = normalizedSong,
            songs = normalizedSongs,
            audios = audios.map {
                it.copy(path = File(it.path).name)
            }.sortedBy { it.id },
            mediaLayout = null
        )
        val baseObject = canonicalJsonFormatter.encodeToJsonElement(serializer(), normalized).jsonObject
        val canonicalMap = baseObject.toMutableMap()
        if (locations.isEmpty() || locations == listOfNotNull(location)) {
            canonicalMap.remove("locations")
        }
        if (normalizedSongs.isEmpty() || normalizedSongs == listOfNotNull(normalizedSong)) {
            canonicalMap.remove("songs")
        }
        if (mediaLayout == null) {
            canonicalMap.remove("mediaLayout")
        } else {
            val canonicalLayout = canonicalForComparison(images, audios, songDetails, location, mediaLayout)
            canonicalMap["mediaLayout"] = encodeCanonicalMediaLayoutToJsonArray(canonicalLayout)
        }
        val jsonString = canonicalJsonFormatter.encodeToString(JsonObject.serializer(), JsonObject(canonicalMap))
        val bytes = java.security.MessageDigest.getInstance("SHA-256")
            .digest(jsonString.toByteArray(Charsets.UTF_8))
        return bytes.toHexString()
    }
}

private val canonicalJsonFormatter = kotlinx.serialization.json.Json {
    encodeDefaults = true
    explicitNulls = true
}

@Serializable
data class JournalLocation(
    val latitude: Double,
    val longitude: Double,
    val address: String? = null,
    val name: String? = null,
    val locality: String? = null
)
