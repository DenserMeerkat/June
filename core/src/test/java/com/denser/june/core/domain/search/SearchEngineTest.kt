package com.denser.june.core.domain.search

import com.denser.june.core.domain.model.*
import com.denser.june.core.domain.model.enums.TagCategory
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class SearchEngineTest {

    private val zone = ZoneId.of("America/New_York")
    private val today = LocalDate.of(2026, 12, 12)

    private fun epoch(year: Int, month: Int, day: Int): Long =
        LocalDate.of(year, month, day).atTime(14, 0).atZone(zone).toInstant().toEpochMilli()

    private fun emojiMeta(emoji: String): EmojiSearchMetadata? = when (emoji) {
        "☕" -> EmojiSearchMetadata("hot beverage", "hot_beverage", "food_and_drink", listOf("coffee", "cafe", "espresso"))
        "😊" -> EmojiSearchMetadata("smiling face with smiling eyes", "smiling_face", "smileys_and_emotions", listOf("happy", "smile", "glad"))
        "🎉" -> EmojiSearchMetadata("party popper", "party_popper", "activities_and_events", listOf("celebrate", "party"))
        else -> null
    }

    private val tags = mapOf(
        "#new_york" to Tag(name = "#new_york", category = TagCategory.Topics, entryCount = 4),
        "@sarah_m" to Tag(name = "@sarah_m", category = TagCategory.People, displayName = "Mom", entryCount = 3),
        "Travel" to Tag(name = "Travel", category = TagCategory.Spaces, entryCount = 5)
    )

    private val j1 = Journal(
        id = "j1",
        title = "Morning Walk",
        content = "Grabbed a **latte** near [Central Park](https://centralparknyc.org)",
        emoji = "☕",
        tags = listOf("#new_york", "Travel"),
        location = JournalLocation(40.785091, -73.968285, name = "Upper West Side", locality = "Manhattan"),
        images = listOf("/media/img_1.jpg"),
        dateTime = epoch(2026, 12, 12),
        createdAt = epoch(2026, 12, 12),
        updatedAt = null,
        isBookmarked = true,
        isDraft = false
    )

    private val j2 = Journal(
        id = "j2",
        title = "Evening Thoughts",
        content = "Listening to jazz at home",
        emoji = "😊",
        tags = listOf("@sarah_m"),
        songDetails = SongDetails(
            title = "Blue in Green",
            artistName = "Miles Davis",
            albumName = "Kind of Blue",
            genre = "Jazz",
            sourceType = SongSourceType.LINK,
            links = PlatformLinks(spotify = "https://open.spotify.com/track/123")
        ),
        audios = listOf(JournalAudio(id = "a1", path = "/audios/memo.m4a", durationMs = 15_000, title = "Guitar riff")),
        images = listOf("/media/clip.mp4"),
        dateTime = epoch(2026, 12, 10),
        createdAt = epoch(2026, 12, 10),
        updatedAt = null,
        isBookmarked = false,
        isDraft = true,
        syncedAt = 1000L
    )

    private val j3 = Journal(
        id = "j3",
        title = "Quiet Sunday",
        content = "No attachments here",
        emoji = null,
        tags = emptyList(),
        dateTime = epoch(2026, 10, 5),
        createdAt = epoch(2026, 10, 5),
        updatedAt = null,
        isBookmarked = false,
        isDraft = false
    )

    private val all = listOf(j1, j2, j3)

    @Test
    fun textSearchMatchesUnderscoredTagsAndCrossFieldMultiWordQueries() {
        val res = JournalSearchEngine.filterAndSearch(
            journals = all,
            query = "New York latte",
            filters = JournalSearchFilters(),
            tagsByName = tags,
            emojiMetadataLookup = ::emojiMeta,
            zoneId = zone,
            today = today
        )
        assertEquals(listOf("j1"), res.map { it.id })
    }

    @Test
    fun textSearchMatchesTagDisplayName() {
        val res = JournalSearchEngine.filterAndSearch(
            journals = all,
            query = "Mom",
            filters = JournalSearchFilters(),
            tagsByName = tags,
            emojiMetadataLookup = ::emojiMeta,
            zoneId = zone,
            today = today
        )
        assertEquals(listOf("j2"), res.map { it.id })
    }

    @Test
    fun textSearchMatchesEmojisByGlyphAndMetadataKeywords() {
        val byGlyph = JournalSearchEngine.filterAndSearch(
            journals = all,
            query = "☕",
            filters = JournalSearchFilters(),
            tagsByName = tags,
            emojiMetadataLookup = ::emojiMeta,
            zoneId = zone,
            today = today
        )
        assertEquals(listOf("j1"), byGlyph.map { it.id })

        val byKeyword = JournalSearchEngine.filterAndSearch(
            journals = all,
            query = "happy",
            filters = JournalSearchFilters(),
            tagsByName = tags,
            emojiMetadataLookup = ::emojiMeta,
            zoneId = zone,
            today = today
        )
        assertEquals(listOf("j2"), byKeyword.map { it.id })
    }

    @Test
    fun textSearchCoversAudiosSongsAlbumsPlatformsAndLocalDates() {
        val byAudioTitle = JournalSearchEngine.filterAndSearch(
            journals = all,
            query = "guitar riff",
            filters = JournalSearchFilters(),
            tagsByName = tags,
            zoneId = zone,
            today = today
        )
        assertEquals(listOf("j2"), byAudioTitle.map { it.id })

        val byAlbumAndPlatform = JournalSearchEngine.filterAndSearch(
            journals = all,
            query = "Kind of Blue spotify",
            filters = JournalSearchFilters(),
            tagsByName = tags,
            zoneId = zone,
            today = today
        )
        assertEquals(listOf("j2"), byAlbumAndPlatform.map { it.id })

        val byLocalMonth = JournalSearchEngine.filterAndSearch(
            journals = all,
            query = "October 2026",
            filters = JournalSearchFilters(),
            tagsByName = tags,
            zoneId = zone,
            today = today
        )
        assertEquals(listOf("j3"), byLocalMonth.map { it.id })
    }

    @Test
    fun filtersSupportAudioMediaSubtypesDraftEmojisAndTags() {
        assertEquals(
            listOf("j2"),
            JournalSearchEngine.filterAndSearch(all, "", JournalSearchFilters(hasAudio = true), tags, zoneId = zone, today = today).map { it.id }
        )
        assertEquals(
            listOf("j1"),
            JournalSearchEngine.filterAndSearch(all, "", JournalSearchFilters(hasPhotos = true), tags, zoneId = zone, today = today).map { it.id }
        )
        assertEquals(
            listOf("j2"),
            JournalSearchEngine.filterAndSearch(all, "", JournalSearchFilters(hasVideos = true), tags, zoneId = zone, today = today).map { it.id }
        )
        assertEquals(
            listOf("j2"),
            JournalSearchEngine.filterAndSearch(all, "", JournalSearchFilters(isDraft = true), tags, zoneId = zone, today = today).map { it.id }
        )
        assertEquals(
            listOf("j1", "j2"),
            JournalSearchEngine.filterAndSearch(
                all,
                "",
                JournalSearchFilters(selectedEmojis = setOf("☕", "😊")),
                tags,
                zoneId = zone,
                today = today
            ).map { it.id }
        )
        assertEquals(
            emptyList<String>(),
            JournalSearchEngine.filterAndSearch(
                all,
                "",
                JournalSearchFilters(selectedTags = listOf("#new_york", "@sarah_m")),
                tags,
                zoneId = zone,
                today = today
            ).map { it.id }
        )
    }

    @Test
    fun datePresetsFilterByLocalDate() {
        val last7Days = JournalSearchEngine.filterAndSearch(
            all, "", JournalSearchFilters(datePreset = DatePreset.LAST_7_DAYS), tags, zoneId = zone, today = today
        )
        assertEquals(listOf("j1", "j2"), last7Days.map { it.id })

        val lastYear = JournalSearchEngine.filterAndSearch(
            all, "", JournalSearchFilters(datePreset = DatePreset.LAST_YEAR), tags, zoneId = zone, today = today
        )
        assertEquals(emptyList<String>(), lastYear.map { it.id })
    }

    @Test
    fun smartSuggestionsDetectFiltersTagsEmojisAndStripMatchedSpan() {
        val suggestions = JournalSearchEngine.computeSmartSuggestions(
            query = "New York draft",
            currentFilters = JournalSearchFilters(),
            allTags = tags.values.toList(),
            usedEmojis = listOf(UsedEmojiStat("☕", 1), UsedEmojiStat("😊", 1)),
            emojiMetadataLookup = ::emojiMeta
        )

        val draftSuggestion = suggestions.filterIsInstance<SearchSuggestion.Filter>()
            .firstOrNull { it.type == SearchToggle.DRAFT }
        assertTrue(draftSuggestion != null)
        assertEquals("New York", JournalSearchEngine.stripMatchedQuerySpan("New York draft", draftSuggestion!!.matchedSpan))

        val nySuggestions = JournalSearchEngine.computeSmartSuggestions(
            query = "New York",
            currentFilters = JournalSearchFilters(),
            allTags = tags.values.toList(),
            usedEmojis = emptyList(),
            emojiMetadataLookup = ::emojiMeta
        )
        val tagSuggestion = nySuggestions.filterIsInstance<SearchSuggestion.Tag>()
            .firstOrNull { it.tagName == "#new_york" }
        assertTrue(tagSuggestion != null)
        assertEquals("", JournalSearchEngine.stripMatchedQuerySpan("New York", tagSuggestion!!.matchedSpan))

        val suppressed = JournalSearchEngine.computeSmartSuggestions(
            query = "draft",
            currentFilters = JournalSearchFilters(isDraft = true),
            allTags = emptyList(),
            usedEmojis = emptyList()
        )
        assertFalse(suppressed.any { it is SearchSuggestion.Filter && it.type == SearchToggle.DRAFT })

        val toggled = JournalSearchFilters()
            .toggled(SearchToggle.DRAFT)
            .toggled(SearchToggle.SYNCED)
        assertTrue(toggled.isToggleActive(SearchToggle.DRAFT))
        assertTrue(toggled.isToggleActive(SearchToggle.SYNCED))
        assertFalse(toggled.withToggle(SearchToggle.SYNCED, enabled = false).isToggleActive(SearchToggle.SYNCED))
    }
}
