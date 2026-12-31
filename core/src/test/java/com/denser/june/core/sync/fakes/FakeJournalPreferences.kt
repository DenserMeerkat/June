package com.denser.june.core.sync.fakes

import com.denser.june.core.domain.model.enums.*
import com.denser.june.core.domain.preferences.JournalPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.DayOfWeek

class FakeJournalPreferences(
    initialBinRetention: BinRetention = BinRetention.THIRTY_DAYS
) : JournalPreferences {
    private val _autoTime = MutableStateFlow(false)
    private val _startOfWeek = MutableStateFlow(DayOfWeek.SUNDAY)
    private val _reminderEnabled = MutableStateFlow(false)
    private val _reminderTime = MutableStateFlow("21:14")
    private val _reminderDays = MutableStateFlow<Set<DayOfWeek>>(emptySet())
    private val _timeFormat = MutableStateFlow(TimeFormat.TWELVE_HOUR)
    private val _mapTheme = MutableStateFlow(MapTheme.APP)
    private val _isMarkdown = MutableStateFlow(true)
    private val _mapStyleProvider = MutableStateFlow(MapStyleProvider.CARTO)
    private val _maptilerKey = MutableStateFlow("")
    private val _stadiaKey = MutableStateFlow("")
    private val _alwaysOpenNote = MutableStateFlow(false)
    private val _openInReadMode = MutableStateFlow(false)
    private val _capitalization = MutableStateFlow(true)
    private val _layoutDirection = MutableStateFlow(EditorLayoutDirection.AUTO)
    private val _toolbarConfig = MutableStateFlow(EditorToolbarConfig.DEFAULT)
    private val _forceLtr = MutableStateFlow(true)
    private val _compressPhotos = MutableStateFlow(false)
    private val _photoQuality = MutableStateFlow(80)
    private val _compressVideos = MutableStateFlow(false)
    private val _videoQuality = MutableStateFlow(1080)
    private val _compressAudio = MutableStateFlow(false)
    private val _audioQuality = MutableStateFlow(128)
    private val _mapAccent = MutableStateFlow(true)
    private val _binRetention = MutableStateFlow(initialBinRetention)
    private val _hapticFeedbackEnabled = MutableStateFlow(true)

    override fun isAutoTimeEnabled(): Flow<Boolean> = _autoTime
    override suspend fun setAutoTimeEnabled(enabled: Boolean) { _autoTime.value = enabled }
    override fun startOfWeek(): Flow<DayOfWeek> = _startOfWeek
    override suspend fun setStartOfWeek(dayOfWeek: DayOfWeek) { _startOfWeek.value = dayOfWeek }
    override fun isReminderEnabled(): Flow<Boolean> = _reminderEnabled
    override suspend fun setReminderEnabled(enabled: Boolean) { _reminderEnabled.value = enabled }
    override fun reminderTime(): Flow<String> = _reminderTime
    override suspend fun setReminderTime(time: String) { _reminderTime.value = time }
    override fun reminderDays(): Flow<Set<DayOfWeek>> = _reminderDays
    override suspend fun setReminderDays(days: Set<DayOfWeek>) { _reminderDays.value = days }
    override fun timeFormat(): Flow<TimeFormat> = _timeFormat
    override suspend fun setTimeFormat(format: TimeFormat) { _timeFormat.value = format }
    override fun mapTheme(): Flow<MapTheme> = _mapTheme
    override suspend fun setMapTheme(theme: MapTheme) { _mapTheme.value = theme }
    override fun isMarkdownEnabled(): Flow<Boolean> = _isMarkdown
    override suspend fun setMarkdownEnabled(enabled: Boolean) { _isMarkdown.value = enabled }
    override fun mapStyleProvider(): Flow<MapStyleProvider> = _mapStyleProvider
    override suspend fun setMapStyleProvider(provider: MapStyleProvider) { _mapStyleProvider.value = provider }
    override fun maptilerKey(): Flow<String> = _maptilerKey
    override suspend fun setMaptilerKey(key: String) { _maptilerKey.value = key }
    override fun stadiaKey(): Flow<String> = _stadiaKey
    override suspend fun setStadiaKey(key: String) { _stadiaKey.value = key }
    override fun isMapProviderVerified(provider: MapStyleProvider): Flow<Boolean> = MutableStateFlow(true)
    override suspend fun setMapProviderVerified(provider: MapStyleProvider, verified: Boolean) {}
    override fun alwaysOpenNewNote(): Flow<Boolean> = _alwaysOpenNote
    override suspend fun setAlwaysOpenNewNote(enabled: Boolean) { _alwaysOpenNote.value = enabled }
    override fun openInReadMode(): Flow<Boolean> = _openInReadMode
    override suspend fun setOpenInReadMode(enabled: Boolean) { _openInReadMode.value = enabled }
    override fun isKeyboardCapitalizationEnabled(): Flow<Boolean> = _capitalization
    override suspend fun setKeyboardCapitalizationEnabled(enabled: Boolean) { _capitalization.value = enabled }
    override fun editorToolbarConfig(): Flow<EditorToolbarConfig> = _toolbarConfig
    override suspend fun setEditorToolbarConfig(config: EditorToolbarConfig) { _toolbarConfig.value = config.normalize() }
    override fun editorLayoutDirection(): Flow<EditorLayoutDirection> = _layoutDirection
    override suspend fun setEditorLayoutDirection(direction: EditorLayoutDirection) { _layoutDirection.value = direction }
    override fun isForceLtrUiEnabled(): Flow<Boolean> = _forceLtr
    override suspend fun setForceLtrUiEnabled(enabled: Boolean) { _forceLtr.value = enabled }
    override fun isCompressPhotosEnabled(): Flow<Boolean> = _compressPhotos
    override suspend fun setCompressPhotosEnabled(enabled: Boolean) { _compressPhotos.value = enabled }
    override fun getPhotoCompressionQuality(): Flow<Int> = _photoQuality
    override suspend fun setPhotoCompressionQuality(quality: Int) { _photoQuality.value = quality }
    override fun isCompressVideosEnabled(): Flow<Boolean> = _compressVideos
    override suspend fun setCompressVideosEnabled(enabled: Boolean) { _compressVideos.value = enabled }
    override fun getVideoCompressionQuality(): Flow<Int> = _videoQuality
    override suspend fun setVideoCompressionQuality(quality: Int) { _videoQuality.value = quality }
    override fun isCompressAudioEnabled(): Flow<Boolean> = _compressAudio
    override suspend fun setCompressAudioEnabled(enabled: Boolean) { _compressAudio.value = enabled }
    override fun getAudioCompressionQuality(): Flow<Int> = _audioQuality
    override suspend fun setAudioCompressionQuality(quality: Int) { _audioQuality.value = quality }
    override fun isMapThemeAccentEnabled(): Flow<Boolean> = _mapAccent
    override suspend fun setMapThemeAccentEnabled(enabled: Boolean) { _mapAccent.value = enabled }
    override fun binRetention(): Flow<BinRetention> = _binRetention
    override suspend fun setBinRetention(retention: BinRetention) { _binRetention.value = retention }
    override fun isHapticFeedbackEnabled(): Flow<Boolean> = _hapticFeedbackEnabled
    override suspend fun setHapticFeedbackEnabled(enabled: Boolean) { _hapticFeedbackEnabled.value = enabled }
}
