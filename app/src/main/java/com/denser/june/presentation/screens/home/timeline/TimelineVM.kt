package com.denser.june.presentation.screens.home.timeline

import android.content.Context
import androidx.lifecycle.*
import com.denser.june.core.R
import com.denser.june.core.domain.model.*
import com.denser.june.core.domain.model.enums.TimeFormat
import com.denser.june.core.domain.preferences.*
import com.denser.june.core.domain.repository.JournalRepository
import com.denser.june.core.utils.*
import com.denser.june.playback.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.time.*

enum class TimelineTab(@param:androidx.annotation.StringRes val labelRes: Int, val iconRes: Int) {
    Journals(R.string.journals, R.drawable.list_alt_24px),
    Media(R.string.media, R.drawable.art_track_24px),
    Audio(R.string.audio_notes, R.drawable.mic_24px),
    Music(R.string.music, R.drawable.music_note_24px),
    Map(R.string.map, R.drawable.location_on_24px)
}

class TimelineVM(
    private val repo: JournalRepository,
    private val journalPrefs: JournalPreferences,
    private val privacyPreferences: PrivacyPreferences,
    private val playbackController: PlaybackController,
    private val context: Context,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val _currentMonth = MutableStateFlow(
        savedStateHandle.get<String>("current_month")?.let { YearMonth.parse(it) }
            ?: YearMonth.now()
    )
    val currentMonth = _currentMonth.asStateFlow()

    private val _yearViewYear = MutableStateFlow<Int?>(null)
    val yearViewYear = _yearViewYear.asStateFlow()

    private val _selectedTab = MutableStateFlow(TimelineTab.Journals)
    val selectedTab = _selectedTab.asStateFlow()

    private val _isCalendarExpanded = MutableStateFlow(true)
    val isCalendarExpanded = _isCalendarExpanded.asStateFlow()

    val startOfWeek = journalPrefs.startOfWeek().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DayOfWeek.SUNDAY
    )

    val timeFormat = journalPrefs.timeFormat().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = TimeFormat.TWELVE_HOUR
    )

    val initialPage = Int.MAX_VALUE / 2
    private val isInternetAllowed = privacyPreferences.getIsInternetAllowedFlow().stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = false
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val journalsInMonth: StateFlow<List<Journal>> = _currentMonth.flatMapLatest { month ->
        val start = combineDateAndTime(month.atDay(1), null)
        val end = combineDateAndTime(month.atEndOfMonth(), LocalTime.of(23, 59, 59))
        repo.getJournalsByDateRange(start, end)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val journalsInYear: StateFlow<List<Journal>> = _yearViewYear.flatMapLatest { year ->
        if (year == null) {
            flowOf(emptyList())
        } else {
            val start = combineDateAndTime(LocalDate.of(year, 1, 1), null)
            val end = combineDateAndTime(LocalDate.of(year, 12, 31), LocalTime.MAX)
            repo.getJournalsByDateRange(start, end).map { journals ->
                journals.filter { !it.isDraft }
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _selectedSong = MutableStateFlow<Pair<Journal, SongDetails>?>(null)
    val activeSong: StateFlow<SongDetails?> = _selectedSong.map { it?.second }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _selectedAudio = MutableStateFlow<Pair<Journal, JournalAudio>?>(null)
    val activeAudio: StateFlow<JournalAudio?> = _selectedAudio.map { it?.second }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val activeAudioJournalId: StateFlow<String?> = _selectedAudio.map { it?.first?.id }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private fun selectedSongTrackId(pair: Pair<Journal, SongDetails>?): String? =
        pair?.let { (journal, song) ->
            PlaybackIds.songId(song.localPreviewPath, song.previewUrl, journal.id)
        }

    private fun selectedAudioTrackId(pair: Pair<Journal, JournalAudio>?): String? =
        pair?.second?.let { audio -> PlaybackIds.audioId(audio.id, audio.path) }

    val isSongPlaying: StateFlow<Boolean> = combine(_selectedSong, playbackController.state) { sel, pb ->
        sel != null && pb.isPlaying && pb.activeTrack?.trackId == selectedSongTrackId(sel)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val isAudioPlaying: StateFlow<Boolean> = combine(_selectedAudio, playbackController.state) { sel, pb ->
        sel != null && pb.isPlaying && pb.activeTrack?.trackId == selectedAudioTrackId(sel)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val isLoading: StateFlow<Boolean> = combine(_selectedSong, playbackController.state) { sel, pb ->
        sel != null && pb.isLoading && pb.activeTrack?.trackId == selectedSongTrackId(sel)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val songProgress: StateFlow<Float> = combine(_selectedSong, playbackController.state) { sel, pb ->
        if (sel != null && pb.activeTrack?.trackId == selectedSongTrackId(sel)) pb.progress else 0f
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0f)

    val audioProgress: StateFlow<Float> = combine(_selectedAudio, playbackController.state) { sel, pb ->
        if (sel != null && pb.activeTrack?.trackId == selectedAudioTrackId(sel)) pb.progress else 0f
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0f)

    init {
        if (!savedStateHandle.contains("current_month")) {
            viewModelScope.launch(Dispatchers.IO) {
                val latestJournal = repo.getLatestJournal()
                if (latestJournal != null) {
                    val latestMonth = latestJournal.dateTime.toYearMonth()
                    if (latestMonth != YearMonth.now()) {
                        withContext(Dispatchers.Main) {
                            onMonthChange(latestMonth)
                        }
                    }
                }
            }
        }
    }

    fun selectDefaultSong(journal: Journal, song: SongDetails) {
        if (_selectedSong.value == null) {
            _selectedSong.value = journal to song
        }
    }

    fun selectDefaultAudio(journal: Journal, audio: JournalAudio) {
        if (_selectedAudio.value == null) {
            _selectedAudio.value = journal to audio
        }
    }

    fun onSongClicked(journal: Journal, song: SongDetails) {
        val track = song.toPlaybackTrack(
            context = context,
            isInternetAllowed = isInternetAllowed.value,
            journalId = journal.id,
            isLocked = journal.isLocked
        ) ?: return
        _selectedSong.value = journal to song
        playbackController.playOrToggle(track)
    }

    fun onAudioClicked(journal: Journal, audio: JournalAudio) {
        val track = audio.toPlaybackTrack(
            context = context,
            journalId = journal.id,
            isLocked = journal.isLocked,
            subtitle = journal.title.ifBlank { null }
        ) ?: return
        _selectedAudio.value = journal to audio
        playbackController.playOrToggle(track)
    }

    fun toggleSongPlayPause() {
        val (journal, song) = _selectedSong.value ?: return
        onSongClicked(journal, song)
    }

    fun toggleAudioPlayPause() {
        val (journal, audio) = _selectedAudio.value ?: return
        onAudioClicked(journal, audio)
    }

    fun rewind5s() {
        val sel = _selectedAudio.value ?: return
        if (playbackController.state.value.activeTrack?.trackId == selectedAudioTrackId(sel)) {
            playbackController.rewind5s()
        }
    }

    fun forward10s() {
        val sel = _selectedAudio.value ?: return
        if (playbackController.state.value.activeTrack?.trackId == selectedAudioTrackId(sel)) {
            playbackController.forward10s()
        }
    }

    fun onMonthChange(newMonth: YearMonth) {
        _currentMonth.value = newMonth
        savedStateHandle["current_month"] = newMonth.toString()
    }

    fun openYearView(year: Int = _currentMonth.value.year) {
        _yearViewYear.value = year
    }

    fun onYearViewYearChange(year: Int) {
        if (_yearViewYear.value != null) {
            _yearViewYear.value = year
        }
    }

    fun closeYearView() {
        _yearViewYear.value = null
    }

    fun selectMonthFromYearView(month: YearMonth) {
        onMonthChange(month)
        _yearViewYear.value = null
    }

    fun onTabChange(tab: TimelineTab) {
        _selectedTab.value = tab
    }

    fun setCalendarExpanded(expanded: Boolean) {
        _isCalendarExpanded.value = expanded
    }

    fun getMonthForPage(page: Int): YearMonth {
        val diff = page - initialPage
        return YearMonth.now().plusMonths(diff.toLong())
    }

    fun getPageForMonth(month: YearMonth): Int {
        val now = YearMonth.now()
        val diff = (month.year - now.year) * 12 + (month.monthValue - now.monthValue)
        return initialPage + diff
    }

    fun getYearForPage(page: Int): Int {
        val diff = page - initialPage
        return YearMonth.now().year + diff
    }

    fun getPageForYear(year: Int): Int {
        val diff = year - YearMonth.now().year
        return initialPage + diff
    }

    fun toggleBookmark(id: String) {
        viewModelScope.launch { repo.toggleBookmark(id) }
    }

    fun toggleLock(id: String) {
        viewModelScope.launch { repo.toggleLock(id) }
    }

    fun deleteJournal(id: String) {
        viewModelScope.launch { repo.softDeleteJournal(id) }
    }

    fun restoreJournal(id: String) {
        viewModelScope.launch { repo.restoreJournal(id) }
    }
}
