package com.denser.june.core.domain.preferences

import com.denser.june.core.domain.model.enums.MapTheme
import com.denser.june.core.domain.model.enums.ThemeMode
import com.denser.june.core.domain.model.enums.TimeFormat
import com.denser.june.core.domain.model.enums.MapStyleProvider
import com.denser.june.core.domain.model.enums.BinRetention
import com.denser.june.core.domain.model.enums.EditorLayoutDirection
import com.denser.june.core.domain.model.enums.EditorToolbarConfig
import java.time.DayOfWeek
import kotlinx.coroutines.flow.Flow

interface JournalPreferences {
    fun isAutoTimeEnabled(): Flow<Boolean>
    suspend fun setAutoTimeEnabled(enabled: Boolean)

    fun startOfWeek(): Flow<DayOfWeek>
    suspend fun setStartOfWeek(dayOfWeek: DayOfWeek)

    fun isReminderEnabled(): Flow<Boolean>
    suspend fun setReminderEnabled(enabled: Boolean)

    fun reminderTime(): Flow<String>
    suspend fun setReminderTime(time: String)

    fun reminderDays(): Flow<Set<DayOfWeek>>
    suspend fun setReminderDays(days: Set<DayOfWeek>)

    fun timeFormat(): Flow<TimeFormat>
    suspend fun setTimeFormat(format: TimeFormat)

    fun mapTheme(): Flow<MapTheme>
    suspend fun setMapTheme(theme: MapTheme)

    fun isMarkdownEnabled(): Flow<Boolean>
    suspend fun setMarkdownEnabled(enabled: Boolean)

    fun mapStyleProvider(): Flow<MapStyleProvider>
    suspend fun setMapStyleProvider(provider: MapStyleProvider)

    fun maptilerKey(): Flow<String>
    suspend fun setMaptilerKey(key: String)

    fun stadiaKey(): Flow<String>
    suspend fun setStadiaKey(key: String)

    fun isMapProviderVerified(provider: MapStyleProvider): Flow<Boolean>
    suspend fun setMapProviderVerified(provider: MapStyleProvider, verified: Boolean)

    fun alwaysOpenNewNote(): Flow<Boolean>
    suspend fun setAlwaysOpenNewNote(enabled: Boolean)

    fun openInReadMode(): Flow<Boolean>
    suspend fun setOpenInReadMode(enabled: Boolean)

    fun isKeyboardCapitalizationEnabled(): Flow<Boolean>
    suspend fun setKeyboardCapitalizationEnabled(enabled: Boolean)

    fun editorToolbarConfig(): Flow<EditorToolbarConfig>
    suspend fun setEditorToolbarConfig(config: EditorToolbarConfig)

    fun editorLayoutDirection(): Flow<EditorLayoutDirection>
    suspend fun setEditorLayoutDirection(direction: EditorLayoutDirection)

    fun isForceLtrUiEnabled(): Flow<Boolean>
    suspend fun setForceLtrUiEnabled(enabled: Boolean)

    fun isCompressPhotosEnabled(): Flow<Boolean>
    suspend fun setCompressPhotosEnabled(enabled: Boolean)

    fun getPhotoCompressionQuality(): Flow<Int>
    suspend fun setPhotoCompressionQuality(quality: Int)

    fun isCompressVideosEnabled(): Flow<Boolean>
    suspend fun setCompressVideosEnabled(enabled: Boolean)

    fun getVideoCompressionQuality(): Flow<Int>
    suspend fun setVideoCompressionQuality(quality: Int)

    fun isCompressAudioEnabled(): Flow<Boolean>
    suspend fun setCompressAudioEnabled(enabled: Boolean)

    fun getAudioCompressionQuality(): Flow<Int>
    suspend fun setAudioCompressionQuality(quality: Int)

    fun isMapThemeAccentEnabled(): Flow<Boolean>
    suspend fun setMapThemeAccentEnabled(enabled: Boolean)

    fun binRetention(): Flow<BinRetention>
    suspend fun setBinRetention(retention: BinRetention)

    fun isHapticFeedbackEnabled(): Flow<Boolean>
    suspend fun setHapticFeedbackEnabled(enabled: Boolean)
}
