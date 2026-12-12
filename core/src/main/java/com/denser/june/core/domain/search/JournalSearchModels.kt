package com.denser.june.core.domain.search

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

enum class SyncFilter {
    ALL,
    SYNCED_ONLY,
    LOCAL_ONLY
}

enum class DatePreset {
    LAST_7_DAYS,
    THIS_MONTH,
    LAST_30_DAYS,
    THIS_YEAR,
    LAST_YEAR,
    CUSTOM
}

data class JournalSearchFilters(
    val isBookmarked: Boolean = false,
    val isDraft: Boolean = false,
    val hasPhotos: Boolean = false,
    val hasVideos: Boolean = false,
    val hasAudio: Boolean = false,
    val hasMusic: Boolean = false,
    val hasLocation: Boolean = false,
    val hasEmoji: Boolean = false,
    val selectedEmojis: Set<String> = emptySet(),
    val selectedTags: List<String> = emptyList(),
    val syncFilter: SyncFilter = SyncFilter.ALL,
    val datePreset: DatePreset? = null,
    val startDateMillis: Long? = null,
    val endDateMillis: Long? = null
) {
    val hasDateFilter: Boolean
        get() = datePreset != null || startDateMillis != null || endDateMillis != null

    val isEmpty: Boolean
        get() = !isBookmarked &&
            !isDraft &&
            !hasPhotos &&
            !hasVideos &&
            !hasAudio &&
            !hasMusic &&
            !hasLocation &&
            !hasEmoji &&
            selectedEmojis.isEmpty() &&
            selectedTags.isEmpty() &&
            syncFilter == SyncFilter.ALL &&
            !hasDateFilter

    val hasNonQueryFilters: Boolean
        get() = !isEmpty

    val activeFilterCount: Int
        get() {
            var count = SearchToggle.entries.count { isToggleActive(it) }
            count += selectedEmojis.size
            count += selectedTags.size
            if (hasDateFilter) count++
            return count
        }

    fun isToggleActive(type: SearchToggle): Boolean = when (type) {
        SearchToggle.BOOKMARKED -> isBookmarked
        SearchToggle.DRAFT -> isDraft
        SearchToggle.PHOTOS -> hasPhotos
        SearchToggle.VIDEOS -> hasVideos
        SearchToggle.AUDIO -> hasAudio
        SearchToggle.MUSIC -> hasMusic
        SearchToggle.LOCATION -> hasLocation
        SearchToggle.HAS_EMOJI -> hasEmoji && selectedEmojis.isEmpty()
        SearchToggle.SYNCED -> syncFilter == SyncFilter.SYNCED_ONLY
        SearchToggle.LOCAL_ONLY -> syncFilter == SyncFilter.LOCAL_ONLY
    }

    fun withToggle(type: SearchToggle, enabled: Boolean): JournalSearchFilters = when (type) {
        SearchToggle.BOOKMARKED -> copy(isBookmarked = enabled)
        SearchToggle.DRAFT -> copy(isDraft = enabled)
        SearchToggle.PHOTOS -> copy(hasPhotos = enabled)
        SearchToggle.VIDEOS -> copy(hasVideos = enabled)
        SearchToggle.AUDIO -> copy(hasAudio = enabled)
        SearchToggle.MUSIC -> copy(hasMusic = enabled)
        SearchToggle.LOCATION -> copy(hasLocation = enabled)
        SearchToggle.HAS_EMOJI -> copy(hasEmoji = enabled, selectedEmojis = emptySet())
        SearchToggle.SYNCED -> copy(
            syncFilter = when {
                enabled -> SyncFilter.SYNCED_ONLY
                syncFilter == SyncFilter.SYNCED_ONLY -> SyncFilter.ALL
                else -> syncFilter
            }
        )
        SearchToggle.LOCAL_ONLY -> copy(
            syncFilter = when {
                enabled -> SyncFilter.LOCAL_ONLY
                syncFilter == SyncFilter.LOCAL_ONLY -> SyncFilter.ALL
                else -> syncFilter
            }
        )
    }

    fun toggled(type: SearchToggle): JournalSearchFilters =
        withToggle(type, enabled = !isToggleActive(type))

    fun resolveDateBoundsMillis(
        zoneId: ZoneId = ZoneId.systemDefault(),
        today: LocalDate = LocalDate.now(zoneId)
    ): Pair<Long?, Long?> {
        val (startDate, endDate) = when (datePreset) {
            DatePreset.LAST_7_DAYS -> today.minusDays(6) to today
            DatePreset.THIS_MONTH -> today.withDayOfMonth(1) to today
            DatePreset.LAST_30_DAYS -> today.minusDays(29) to today
            DatePreset.THIS_YEAR -> today.withDayOfYear(1) to today
            DatePreset.LAST_YEAR -> {
                val prev = today.minusYears(1)
                prev.withDayOfYear(1) to prev.withMonth(12).withDayOfMonth(31)
            }
            DatePreset.CUSTOM, null -> {
                val customStart = startDateMillis?.let {
                    java.time.Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate()
                }
                val customEnd = endDateMillis?.let {
                    java.time.Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate()
                }
                customStart to customEnd
            }
        }
        val startMillis = startDate?.atStartOfDay(zoneId)?.toInstant()?.toEpochMilli()
        val endMillis = endDate?.atTime(LocalTime.MAX)?.atZone(zoneId)?.toInstant()?.toEpochMilli()
        return startMillis to endMillis
    }
}

data class EmojiSearchMetadata(
    val name: String,
    val slug: String,
    val category: String,
    val keywords: List<String> = emptyList()
)

data class UsedEmojiStat(
    val emoji: String,
    val count: Int
)

enum class SearchToggle(val isSyncOnly: Boolean = false) {
    BOOKMARKED,
    DRAFT,
    PHOTOS,
    VIDEOS,
    AUDIO,
    MUSIC,
    LOCATION,
    HAS_EMOJI,
    SYNCED(isSyncOnly = true),
    LOCAL_ONLY(isSyncOnly = true)
}

sealed interface SearchSuggestion {
    val matchedSpan: String

    data class Filter(
        val type: SearchToggle,
        override val matchedSpan: String
    ) : SearchSuggestion

    data class Tag(
        val tagName: String,
        override val matchedSpan: String
    ) : SearchSuggestion

    data class Emoji(
        val emoji: String,
        val label: String,
        override val matchedSpan: String
    ) : SearchSuggestion
}
