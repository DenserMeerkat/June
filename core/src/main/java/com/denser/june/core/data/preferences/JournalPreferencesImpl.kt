package com.denser.june.core.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.denser.june.core.domain.model.enums.BinRetention
import com.denser.june.core.domain.model.enums.EditorLayoutDirection
import com.denser.june.core.domain.model.enums.EditorToolbarConfig
import com.denser.june.core.domain.model.enums.MapTheme
import com.denser.june.core.domain.model.enums.ThemeMode
import com.denser.june.core.domain.model.enums.TimeFormat
import com.denser.june.core.domain.model.enums.MapStyleProvider
import com.denser.june.core.domain.preferences.JournalPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.time.DayOfWeek

class JournalPreferencesImpl(
    private val dataStore: DataStore<Preferences>
) : JournalPreferences {

    private val json = Json { ignoreUnknownKeys = true }

    private companion object {
        val AUTO_TIME_ENABLED = booleanPreferencesKey("auto_time_enabled")
        val START_OF_WEEK = stringPreferencesKey("start_of_week")
        val REMINDER_ENABLED = booleanPreferencesKey("reminder_enabled")
        val REMINDER_TIME = stringPreferencesKey("reminder_time")
        val REMINDER_DAYS = stringPreferencesKey("reminder_days")
        val TIME_FORMAT = stringPreferencesKey("time_format")
        val MAP_THEME = stringPreferencesKey("map_theme")
        val MARKDOWN_ENABLED = booleanPreferencesKey("markdown_enabled")
        val MAP_STYLE_PROVIDER = stringPreferencesKey("map_style_provider")
        val MAPTILER_KEY = stringPreferencesKey("maptiler_key")
        val STADIA_KEY = stringPreferencesKey("stadia_key")
        val MAPTILER_KEY_VERIFIED = booleanPreferencesKey("maptiler_key_verified")
        val STADIA_KEY_VERIFIED = booleanPreferencesKey("stadia_key_verified")
        val ALWAYS_OPEN_NEW_NOTE = booleanPreferencesKey("always_open_new_note")
        val OPEN_IN_READ_MODE = booleanPreferencesKey("open_in_read_mode")
        val KEYBOARD_CAPITALIZATION_ENABLED = booleanPreferencesKey("keyboard_capitalization_enabled")
        val EDITOR_TOOLBAR_CONFIG = stringPreferencesKey("editor_toolbar_config")
        val EDITOR_LAYOUT_DIRECTION = stringPreferencesKey("editor_layout_direction")
        val FORCE_LTR_APP_LAYOUT = booleanPreferencesKey("force_ltr_app_layout")
        val COMPRESS_PHOTOS_ENABLED = booleanPreferencesKey("compress_photos_enabled")
        val PHOTO_COMPRESSION_QUALITY = intPreferencesKey("photo_compression_quality")
        val COMPRESS_VIDEOS_ENABLED = booleanPreferencesKey("compress_videos_enabled")
        val VIDEO_COMPRESSION_QUALITY = intPreferencesKey("video_compression_quality")
        val COMPRESS_AUDIO_ENABLED = booleanPreferencesKey("compress_audio_enabled")
        val AUDIO_COMPRESSION_QUALITY = intPreferencesKey("audio_compression_quality")
        val MAP_THEME_ACCENT_ENABLED = booleanPreferencesKey("map_theme_accent_enabled")
        val BIN_RETENTION = stringPreferencesKey("bin_retention")
        val HAPTIC_FEEDBACK_ENABLED = booleanPreferencesKey("haptic_feedback_enabled")
        const val DEFAULT_REMINDER_TIME = "21:14"
    }

    override fun isAutoTimeEnabled(): Flow<Boolean> = dataStore.data
        .map { preferences -> preferences[AUTO_TIME_ENABLED] ?: false }

    override suspend fun setAutoTimeEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[AUTO_TIME_ENABLED] = enabled
        }
    }

    override fun startOfWeek(): Flow<DayOfWeek> = dataStore.data
        .map { preferences ->
            val value = preferences[START_OF_WEEK] ?: DayOfWeek.SUNDAY.name
            try {
                DayOfWeek.valueOf(value)
            } catch (e: Exception) {
                DayOfWeek.SUNDAY
            }
        }

    override suspend fun setStartOfWeek(dayOfWeek: DayOfWeek) {
        dataStore.edit { preferences ->
            preferences[START_OF_WEEK] = dayOfWeek.name
        }
    }

    override fun isReminderEnabled(): Flow<Boolean> = dataStore.data
        .map { it[REMINDER_ENABLED] ?: false }

    override suspend fun setReminderEnabled(enabled: Boolean) {
        dataStore.edit { it[REMINDER_ENABLED] = enabled }
    }

    override fun reminderTime(): Flow<String> = dataStore.data
        .map { it[REMINDER_TIME] ?: DEFAULT_REMINDER_TIME }

    override suspend fun setReminderTime(time: String) {
        dataStore.edit { it[REMINDER_TIME] = time }
    }

    override fun reminderDays(): Flow<Set<DayOfWeek>> = dataStore.data
        .map { preferences ->
            val value = preferences[REMINDER_DAYS] ?: DayOfWeek.entries.joinToString(",") { it.name }
            value.split(",")
                .filter { it.isNotBlank() }
                .mapNotNull {
                    try { DayOfWeek.valueOf(it) } catch (e: Exception) { null }
                }.toSet()
        }

    override suspend fun setReminderDays(days: Set<DayOfWeek>) {
        dataStore.edit { it[REMINDER_DAYS] = days.joinToString(",") { it.name } }
    }

    override fun timeFormat(): Flow<TimeFormat> = dataStore.data
        .map { preferences ->
            val value = preferences[TIME_FORMAT] ?: TimeFormat.TWELVE_HOUR.name
            try {
                TimeFormat.valueOf(value)
            } catch (e: Exception) {
                TimeFormat.TWELVE_HOUR
            }
        }

    override suspend fun setTimeFormat(format: TimeFormat) {
        dataStore.edit { preferences ->
            preferences[TIME_FORMAT] = format.name
        }
    }

    override fun mapTheme(): Flow<MapTheme> = dataStore.data
        .map { preferences ->
            val value = preferences[MAP_THEME] ?: MapTheme.APP.name
            try {
                MapTheme.valueOf(value)
            } catch (e: Exception) {
                MapTheme.APP
            }
        }

    override suspend fun setMapTheme(theme: MapTheme) {
        dataStore.edit { preferences ->
            preferences[MAP_THEME] = theme.name
        }
    }

    override fun isMarkdownEnabled(): Flow<Boolean> = dataStore.data
        .map { preferences -> preferences[MARKDOWN_ENABLED] ?: true }

    override suspend fun setMarkdownEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[MARKDOWN_ENABLED] = enabled
        }
    }

    override fun mapStyleProvider(): Flow<MapStyleProvider> = dataStore.data
        .map { preferences ->
            val value = preferences[MAP_STYLE_PROVIDER] ?: MapStyleProvider.CARTO.name
            try {
                if (value == "MAPBOX") MapStyleProvider.OPENMAP
                else MapStyleProvider.valueOf(value)
            } catch (e: Exception) {
                MapStyleProvider.CARTO
            }
        }

    override suspend fun setMapStyleProvider(provider: MapStyleProvider) {
        dataStore.edit { preferences ->
            preferences[MAP_STYLE_PROVIDER] = provider.name
        }
    }

    override fun maptilerKey(): Flow<String> = dataStore.data
        .map { preferences -> preferences[MAPTILER_KEY] ?: "" }

    override suspend fun setMaptilerKey(key: String) {
        dataStore.edit { preferences ->
            preferences[MAPTILER_KEY] = key
        }
    }

    override fun stadiaKey(): Flow<String> = dataStore.data
        .map { preferences -> preferences[STADIA_KEY] ?: "" }

    override suspend fun setStadiaKey(key: String) {
        dataStore.edit { preferences ->
            preferences[STADIA_KEY] = key
        }
    }

    override fun isMapProviderVerified(provider: MapStyleProvider): Flow<Boolean> = dataStore.data
        .map { preferences ->
            when (provider) {
                MapStyleProvider.CARTO,
                MapStyleProvider.OPENMAP -> true
                MapStyleProvider.MAPTILER -> preferences[MAPTILER_KEY_VERIFIED] ?: false
                MapStyleProvider.STADIA -> preferences[STADIA_KEY_VERIFIED] ?: false
            }
        }

    override suspend fun setMapProviderVerified(provider: MapStyleProvider, verified: Boolean) {
        dataStore.edit { preferences ->
            when (provider) {
                MapStyleProvider.CARTO,
                MapStyleProvider.OPENMAP -> {}
                MapStyleProvider.MAPTILER -> preferences[MAPTILER_KEY_VERIFIED] = verified
                MapStyleProvider.STADIA -> preferences[STADIA_KEY_VERIFIED] = verified
            }
        }
    }

    override fun alwaysOpenNewNote(): Flow<Boolean> = dataStore.data
        .map { preferences -> preferences[ALWAYS_OPEN_NEW_NOTE] ?: false }

    override suspend fun setAlwaysOpenNewNote(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[ALWAYS_OPEN_NEW_NOTE] = enabled
        }
    }

    override fun openInReadMode(): Flow<Boolean> = dataStore.data
        .map { preferences -> preferences[OPEN_IN_READ_MODE] ?: false }

    override suspend fun setOpenInReadMode(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[OPEN_IN_READ_MODE] = enabled
        }
    }

    override fun isKeyboardCapitalizationEnabled(): Flow<Boolean> = dataStore.data
        .map { preferences -> preferences[KEYBOARD_CAPITALIZATION_ENABLED] ?: true }

    override suspend fun setKeyboardCapitalizationEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEYBOARD_CAPITALIZATION_ENABLED] = enabled
        }
    }

    override fun editorToolbarConfig(): Flow<EditorToolbarConfig> = dataStore.data
        .map { preferences ->
            val raw = preferences[EDITOR_TOOLBAR_CONFIG] ?: return@map EditorToolbarConfig.DEFAULT
            if (raw.isBlank()) return@map EditorToolbarConfig.DEFAULT
            runCatching {
                json.decodeFromString(EditorToolbarConfig.serializer(), raw).normalize()
            }.getOrDefault(EditorToolbarConfig.DEFAULT)
        }

    override suspend fun setEditorToolbarConfig(config: EditorToolbarConfig) {
        val normalized = config.normalize()
        dataStore.edit { preferences ->
            preferences[EDITOR_TOOLBAR_CONFIG] = json.encodeToString(EditorToolbarConfig.serializer(), normalized)
        }
    }

    override fun editorLayoutDirection(): Flow<EditorLayoutDirection> = dataStore.data
        .map { preferences ->
            val value = preferences[EDITOR_LAYOUT_DIRECTION] ?: EditorLayoutDirection.AUTO.name
            try {
                EditorLayoutDirection.valueOf(value)
            } catch (e: Exception) {
                EditorLayoutDirection.AUTO
            }
        }

    override suspend fun setEditorLayoutDirection(direction: EditorLayoutDirection) {
        dataStore.edit { preferences ->
            preferences[EDITOR_LAYOUT_DIRECTION] = direction.name
        }
    }

    override fun isForceLtrUiEnabled(): Flow<Boolean> = dataStore.data
        .map { preferences -> preferences[FORCE_LTR_APP_LAYOUT] ?: true }

    override suspend fun setForceLtrUiEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[FORCE_LTR_APP_LAYOUT] = enabled
        }
    }

    override fun isCompressPhotosEnabled(): Flow<Boolean> = dataStore.data
        .map { preferences -> preferences[COMPRESS_PHOTOS_ENABLED] ?: false }

    override suspend fun setCompressPhotosEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[COMPRESS_PHOTOS_ENABLED] = enabled
        }
    }

    override fun getPhotoCompressionQuality(): Flow<Int> = dataStore.data
        .map { preferences -> preferences[PHOTO_COMPRESSION_QUALITY] ?: 80 }

    override suspend fun setPhotoCompressionQuality(quality: Int) {
        dataStore.edit { preferences ->
            preferences[PHOTO_COMPRESSION_QUALITY] = quality.coerceIn(50, 100)
        }
    }

    override fun isCompressVideosEnabled(): Flow<Boolean> = dataStore.data
        .map { preferences -> preferences[COMPRESS_VIDEOS_ENABLED] ?: false }

    override suspend fun setCompressVideosEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[COMPRESS_VIDEOS_ENABLED] = enabled
        }
    }

    override fun getVideoCompressionQuality(): Flow<Int> = dataStore.data
        .map { preferences -> preferences[VIDEO_COMPRESSION_QUALITY] ?: 1080 }

    override suspend fun setVideoCompressionQuality(quality: Int) {
        dataStore.edit { preferences ->
            preferences[VIDEO_COMPRESSION_QUALITY] = quality
        }
    }

    override fun isCompressAudioEnabled(): Flow<Boolean> = dataStore.data
        .map { preferences -> preferences[COMPRESS_AUDIO_ENABLED] ?: false }

    override suspend fun setCompressAudioEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[COMPRESS_AUDIO_ENABLED] = enabled
        }
    }

    override fun getAudioCompressionQuality(): Flow<Int> = dataStore.data
        .map { preferences -> preferences[AUDIO_COMPRESSION_QUALITY] ?: 128 }

    override suspend fun setAudioCompressionQuality(quality: Int) {
        dataStore.edit { preferences ->
            preferences[AUDIO_COMPRESSION_QUALITY] = quality
        }
    }

    override fun isMapThemeAccentEnabled(): Flow<Boolean> = dataStore.data
        .map { preferences -> preferences[MAP_THEME_ACCENT_ENABLED] ?: true }

    override suspend fun setMapThemeAccentEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[MAP_THEME_ACCENT_ENABLED] = enabled
        }
    }

    override fun binRetention(): Flow<BinRetention> = dataStore.data
        .map { preferences -> BinRetention.fromName(preferences[BIN_RETENTION]) }

    override suspend fun setBinRetention(retention: BinRetention) {
        dataStore.edit { preferences ->
            preferences[BIN_RETENTION] = retention.name
        }
    }

    override fun isHapticFeedbackEnabled(): Flow<Boolean> = dataStore.data
        .map { preferences -> preferences[HAPTIC_FEEDBACK_ENABLED] ?: true }

    override suspend fun setHapticFeedbackEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[HAPTIC_FEEDBACK_ENABLED] = enabled
        }
    }
}
