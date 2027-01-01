package com.denser.june.core.domain.model

import kotlinx.serialization.*
import kotlinx.serialization.descriptors.*
import kotlinx.serialization.encoding.*
import kotlinx.serialization.json.*
import java.io.File
import java.util.UUID

const val MAX_MEDIA_GROUP_SIZE = 3

@Serializable
enum class MediaGroupLayout {
    AUTO,
    SINGLE,
    COLUMNS,
    ROWS,
    HERO_START,
    HERO_END,
    HERO_TOP,
    HERO_BOTTOM;

    fun normalizedFor(count: Int): MediaGroupLayout = when {
        count <= 1 -> SINGLE
        count == 2 -> when (this) {
            ROWS, HERO_TOP, HERO_BOTTOM -> ROWS
            else -> COLUMNS
        }
        else -> when (this) {
            HERO_START, HERO_END, COLUMNS, HERO_TOP, HERO_BOTTOM -> this
            AUTO, SINGLE, ROWS -> HERO_START
        }
    }

    companion object {
        fun validLayoutsFor(count: Int): List<MediaGroupLayout> = when {
            count <= 1 -> listOf(SINGLE)
            count == 2 -> listOf(COLUMNS, ROWS)
            else -> listOf(HERO_START, HERO_END, COLUMNS, HERO_TOP, HERO_BOTTOM)
        }

        fun fromRaw(raw: String?): MediaGroupLayout =
            entries.firstOrNull { it.name == raw } ?: AUTO
    }
}

@Serializable
sealed interface MediaLayoutBlock {
    val stableKey: String

    @Serializable
    @SerialName("media")
    data class MediaGroup(
        val id: String,
        val items: List<String>,
        val layout: MediaGroupLayout = MediaGroupLayout.AUTO
    ) : MediaLayoutBlock {
        override val stableKey: String get() = "m:$id"
    }

    @Serializable
    @SerialName("audio")
    data class Audio(
        val id: String,
        val audioIds: List<String>
    ) : MediaLayoutBlock {
        override val stableKey: String get() = "a:$id"
    }

    @Serializable
    @SerialName("song")
    data object Song : MediaLayoutBlock {
        override val stableKey: String get() = "song"
    }

    @Serializable
    @SerialName("map")
    data object Map : MediaLayoutBlock {
        override val stableKey: String get() = "map"
    }
}

sealed interface ResolvedMediaBlock {
    val stableKey: String

    data class MediaGroup(
        val id: String,
        val paths: List<String>,
        val keys: List<String>,
        val layout: MediaGroupLayout,
        override val stableKey: String
    ) : ResolvedMediaBlock

    data class Audio(
        val id: String,
        val audios: List<JournalAudio>,
        override val stableKey: String
    ) : ResolvedMediaBlock

    data class Song(
        val details: SongDetails,
        override val stableKey: String = "song"
    ) : ResolvedMediaBlock

    data class Map(
        val location: JournalLocation,
        override val stableKey: String = "map"
    ) : ResolvedMediaBlock
}

sealed interface CanonicalMediaBlock {
    data class MediaGroup(
        val items: List<String>,
        val layout: MediaGroupLayout
    ) : CanonicalMediaBlock

    data class Audio(
        val audioIds: List<String>
    ) : CanonicalMediaBlock

    data object Song : CanonicalMediaBlock
    data object Map : CanonicalMediaBlock
}

enum class MediaSnapZone {
    START,
    END,
    TOP,
    BOTTOM,
    CENTER
}

data class SnapDockSlot(
    val zone: MediaSnapZone,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
}

data class SnapPreview(
    val layout: MediaGroupLayout,
    val sourceSlotIndices: Set<Int>,
)

sealed interface MediaDragSource {
    data class WholeCard(val blockIndex: Int) : MediaDragSource
    data class PhotoTile(val blockIndex: Int, val itemIndex: Int, val key: String) : MediaDragSource
}

fun mediaKey(path: String): String =
    if (path.startsWith("content://") || path.startsWith("file://")) path else File(path).name

fun isTransientMediaKey(key: String): Boolean = key.startsWith("content://")

fun newMediaBlockId(): String = UUID.randomUUID().toString().replace("-", "").take(10)

@OptIn(ExperimentalSerializationApi::class)
object NullableLenientMediaLayoutSerializer : KSerializer<List<MediaLayoutBlock>?> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("NullableLenientMediaLayout")

    override fun serialize(encoder: Encoder, value: List<MediaLayoutBlock>?) {
        val jsonEncoder = encoder as? JsonEncoder
        if (value == null) {
            if (jsonEncoder != null) jsonEncoder.encodeJsonElement(JsonNull) else encoder.encodeNull()
            return
        }
        val array = encodeMediaLayoutToJsonArray(value)
        if (jsonEncoder != null) {
            jsonEncoder.encodeJsonElement(array)
        } else {
            encoder.encodeString(array.toString())
        }
    }

    override fun deserialize(decoder: Decoder): List<MediaLayoutBlock>? {
        val jsonDecoder = decoder as? JsonDecoder
        if (jsonDecoder == null) {
            val raw = decoder.decodeString()
            return decodeMediaLayoutFromString(raw)
        }
        val element = jsonDecoder.decodeJsonElement()
        if (element is JsonNull) return null
        val array = element as? JsonArray ?: return null
        return decodeMediaLayoutFromJsonArray(array)
    }
}

fun encodeMediaLayoutToJsonArray(blocks: List<MediaLayoutBlock>): JsonArray = buildJsonArray {
    blocks.forEach { block ->
        add(
            buildJsonObject {
                when (block) {
                    is MediaLayoutBlock.MediaGroup -> {
                        put("type", "media")
                        put("id", block.id)
                        put("layout", block.layout.name)
                        put("items", buildJsonArray {
                            block.items.forEach { add(JsonPrimitive(it)) }
                        })
                    }
                    is MediaLayoutBlock.Audio -> {
                        put("type", "audio")
                        put("id", block.id)
                        put("audioIds", buildJsonArray {
                            block.audioIds.forEach { add(JsonPrimitive(it)) }
                        })
                    }
                    MediaLayoutBlock.Song -> put("type", "song")
                    MediaLayoutBlock.Map -> put("type", "map")
                }
            }
        )
    }
}

private fun decodeMediaLayoutFromJsonArray(array: JsonArray): List<MediaLayoutBlock> {
    val result = mutableListOf<MediaLayoutBlock>()
    array.forEachIndexed { index, element ->
        val obj = element as? JsonObject ?: return@forEachIndexed
        val type = obj["type"]?.let { (it as? JsonPrimitive)?.contentOrNull } ?: return@forEachIndexed
        when (type) {
            "media" -> {
                val items = (obj["items"] as? JsonArray)
                    ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) }
                    .orEmpty()
                if (items.isNotEmpty()) {
                    val id = (obj["id"] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank)
                        ?: "legacy_m_$index"
                    val layout = MediaGroupLayout.fromRaw(
                        (obj["layout"] as? JsonPrimitive)?.contentOrNull
                    )
                    result.add(MediaLayoutBlock.MediaGroup(id = id, items = items, layout = layout))
                }
            }
            "audio" -> {
                val audioIds = (obj["audioIds"] as? JsonArray)
                    ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) }
                    .orEmpty()
                if (audioIds.isNotEmpty()) {
                    val id = (obj["id"] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank)
                        ?: "legacy_a_$index"
                    result.add(MediaLayoutBlock.Audio(id = id, audioIds = audioIds))
                }
            }
            "song" -> result.add(MediaLayoutBlock.Song)
            "map" -> result.add(MediaLayoutBlock.Map)
        }
    }
    return result
}

fun decodeMediaLayoutFromString(raw: String?): List<MediaLayoutBlock>? {
    if (raw.isNullOrBlank() || raw == "null") return null
    return try {
        val parsed = mediaLayoutJson.parseToJsonElement(raw)
        if (parsed is JsonArray) decodeMediaLayoutFromJsonArray(parsed) else null
    } catch (_: Exception) {
        null
    }
}

fun encodeCanonicalMediaLayoutToJsonArray(blocks: List<CanonicalMediaBlock>): JsonArray = buildJsonArray {
    blocks.forEach { block ->
        add(
            buildJsonObject {
                when (block) {
                    is CanonicalMediaBlock.MediaGroup -> {
                        put("type", "media")
                        put("layout", block.layout.name)
                        put("items", buildJsonArray {
                            block.items.forEach { add(JsonPrimitive(it)) }
                        })
                    }
                    is CanonicalMediaBlock.Audio -> {
                        put("type", "audio")
                        put("audioIds", buildJsonArray {
                            block.audioIds.forEach { add(JsonPrimitive(it)) }
                        })
                    }
                    CanonicalMediaBlock.Song -> put("type", "song")
                    CanonicalMediaBlock.Map -> put("type", "map")
                }
            }
        )
    }
}

private val mediaLayoutJson = kotlinx.serialization.json.Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
}
