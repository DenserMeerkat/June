package com.denser.june.core.data.database.converters

import androidx.room.TypeConverter
import com.denser.june.core.domain.model.FontVariationConfig
import com.denser.june.core.domain.model.JournalAudio
import com.denser.june.core.domain.model.JournalLocation
import com.denser.june.core.domain.model.JournalTheme
import com.denser.june.core.domain.model.MediaLayoutBlock
import com.denser.june.core.domain.model.SongDetails
import com.denser.june.core.domain.model.decodeMediaLayoutFromString
import com.denser.june.core.domain.model.encodeMediaLayoutToJsonArray
import kotlinx.serialization.json.Json

class JournalTypeConverters {
    private val json = Json { ignoreUnknownKeys = true }

    @TypeConverter
    fun fromSongDetails(value: SongDetails?): String? {
        return value?.let { json.encodeToString(it) }
    }

    @TypeConverter
    fun toSongDetails(value: String?): SongDetails? {
        return value?.let { json.decodeFromString(it) }
    }

    @TypeConverter
    fun fromSongsList(value: List<SongDetails>): String {
        if (value.isEmpty()) return "[]"
        return json.encodeToString(value)
    }

    @TypeConverter
    fun toSongsList(value: String): List<SongDetails> {
        if (value.isEmpty() || value == "[]") return emptyList()
        return try {
            json.decodeFromString(value)
        } catch (e: Exception) {
            emptyList()
        }
    }

    @TypeConverter
    fun fromJournalLocation(value: JournalLocation?): String? {
        return value?.let { json.encodeToString(it) }
    }

    @TypeConverter
    fun toJournalLocation(value: String?): JournalLocation? {
        return value?.let { json.decodeFromString(it) }
    }

    @TypeConverter
    fun fromLocationsList(value: List<JournalLocation>): String {
        if (value.isEmpty()) return "[]"
        return json.encodeToString(value)
    }

    @TypeConverter
    fun toLocationsList(value: String): List<JournalLocation> {
        if (value.isEmpty() || value == "[]") return emptyList()
        return try {
            json.decodeFromString(value)
        } catch (e: Exception) {
            emptyList()
        }
    }

    @TypeConverter
    fun fromImagesList(value: List<String>): String {
        if (value.isEmpty()) return "[]"
        return json.encodeToString(value)
    }

    @TypeConverter
    fun toImagesList(value: String): List<String> {
        if (value.isEmpty() || value == "[]") return emptyList()
        return try {
            json.decodeFromString(value)
        } catch (e: Exception) {
            emptyList()
        }
    }

    @TypeConverter
    fun fromFontVariationConfig(value: FontVariationConfig?): String? {
        return value?.let { json.encodeToString(it) }
    }

    @TypeConverter
    fun toFontVariationConfig(value: String?): FontVariationConfig? {
        return value?.let {
            try {
                json.decodeFromString(it)
            } catch (e: Exception) {
                null
            }
        }
    }

    @TypeConverter
    fun fromJournalTheme(value: JournalTheme?): String? {
        return value?.let { json.encodeToString(it) }
    }

    @TypeConverter
    fun toJournalTheme(value: String?): JournalTheme? {
        return value?.let {
            try {
                json.decodeFromString(it)
            } catch (e: Exception) {
                null
            }
        }
    }

    @TypeConverter
    fun fromAudiosList(value: List<JournalAudio>): String {
        if (value.isEmpty()) return "[]"
        return json.encodeToString(value)
    }

    @TypeConverter
    fun toAudiosList(value: String): List<JournalAudio> {
        if (value.isEmpty() || value == "[]") return emptyList()
        return try {
            json.decodeFromString(value)
        } catch (e: Exception) {
            emptyList()
        }
    }

    @TypeConverter
    fun fromMediaLayout(value: List<MediaLayoutBlock>?): String? {
        return value?.let { encodeMediaLayoutToJsonArray(it).toString() }
    }

    @TypeConverter
    fun toMediaLayout(value: String?): List<MediaLayoutBlock>? {
        return decodeMediaLayoutFromString(value)
    }
}