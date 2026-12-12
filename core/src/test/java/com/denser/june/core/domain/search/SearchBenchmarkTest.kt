package com.denser.june.core.domain.search

import com.denser.june.core.domain.model.*
import com.denser.june.core.domain.model.enums.TagCategory
import com.denser.june.core.utils.SearchTextUtils
import org.junit.Assert.*
import org.junit.Test
import java.time.*
import kotlin.system.measureNanoTime

class SearchBenchmarkTest {

    private val zone = ZoneId.of("America/New_York")
    private val today = LocalDate.of(2026, 12, 12)

    private fun emojiMeta(emoji: String): EmojiSearchMetadata? = when (emoji) {
        "☕" -> EmojiSearchMetadata("hot beverage", "hot_beverage", "food_and_drink", listOf("coffee", "cafe", "espresso"))
        "😊" -> EmojiSearchMetadata("smiling face with smiling eyes", "smiling_face", "smileys_and_emotions", listOf("happy", "smile", "glad"))
        "🎉" -> EmojiSearchMetadata("party popper", "party_popper", "activities_and_events", listOf("celebrate", "party"))
        else -> null
    }

    private fun generateCorpus(count: Int): Pair<List<Journal>, Map<String, Tag>> {
        val tagList = listOf(
            Tag("#new_york", TagCategory.Topics, entryCount = 400),
            Tag("#morning_routine", TagCategory.Topics, entryCount = 300),
            Tag("@sarah_m", TagCategory.People, displayName = "Mom", entryCount = 250),
            Tag("Travel", TagCategory.Spaces, entryCount = 200),
            Tag("Work", TagCategory.Spaces, entryCount = 150)
        )
        val tagsByName = tagList.associateBy { it.name }
        val emojis = listOf("☕", "😊", "🎉", null)
        val snippets = listOf(
            "Grabbed a **latte** near [Central Park](https://centralparknyc.org) and walked along the lake.",
            "## Sprint Retrospective\n- Shipped search improvements\n- [x] Added benchmarks\n> Focus on smooth frame pacing.",
            "Listening to Miles Davis while commuting through downtown Manhattan in the rain.",
            "Quiet evening reading typography notes, sketching layouts, and organizing travel photos.",
            "東京タワーでコーヒーを飲んだ思い出メモ。"
        )
        val baseMillis = LocalDate.of(2026, 12, 12).atTime(18, 0).atZone(zone).toInstant().toEpochMilli()

        val journals = List(count) { idx ->
            val dayOffset = (idx % 365).toLong()
            val dt = baseMillis - dayOffset * 86_400_000L
            Journal(
                id = "j_$idx",
                title = "Entry #$idx ${if (idx % 7 == 0) "Morning Walk" else "Daily Note"}",
                content = "${snippets[idx % snippets.size]} Note index $idx.",
                emoji = emojis[idx % emojis.size],
                tags = listOf(tagList[idx % tagList.size].name, tagList[(idx + 2) % tagList.size].name),
                location = if (idx % 4 == 0) JournalLocation(40.78, -73.96, name = "Manhattan", locality = "New York") else null,
                images = if (idx % 3 == 0) listOf("/media/photo_$idx.jpg") else if (idx % 5 == 0) listOf("/media/clip_$idx.mp4") else emptyList(),
                audios = if (idx % 6 == 0) listOf(JournalAudio("a_$idx", "/audios/$idx.m4a", 12_000, title = "Voice memo $idx")) else emptyList(),
                songDetails = if (idx % 8 == 0) {
                    SongDetails(
                        title = "Blue in Green",
                        artistName = "Miles Davis",
                        albumName = "Kind of Blue",
                        genre = "Jazz",
                        sourceType = SongSourceType.LINK,
                        links = PlatformLinks(spotify = "https://open.spotify.com/track/$idx")
                    )
                } else null,
                dateTime = dt,
                createdAt = dt,
                updatedAt = null,
                isBookmarked = idx % 10 == 0,
                isDraft = idx % 11 == 0,
                syncedAt = if (idx % 2 == 0) dt else null
            )
        }
        return journals to tagsByName
    }

    @Test
    fun indexSearchMatchesEngineWithExactParityAcrossComplexQueries() {
        val (journals, tagsByName) = generateCorpus(250)
        val index = JournalSearchIndex.Builder().build(
            journals = journals,
            tagsByName = tagsByName,
            emojiMetadataLookup = ::emojiMeta,
            hasEmojiMetadata = true,
            zoneId = zone
        )

        val queries = listOf(
            "",
            "latte",
            "New York latte",
            "Mom",
            "☕",
            "happy",
            "walked",
            "Manhattan spotify",
            "centralparknyc.org",
            "@sarah_m",
            "#new_york",
            "2026-12-12",
            "commutng",
            "ny",
            "東京",
            "---",
            "nonexistentxyztoken"
        )
        val filterCombos = listOf(
            JournalSearchFilters(),
            JournalSearchFilters(isBookmarked = true),
            JournalSearchFilters(hasAudio = true, hasMusic = true),
            JournalSearchFilters(selectedEmojis = setOf("☕"), datePreset = DatePreset.LAST_30_DAYS),
            JournalSearchFilters(selectedTags = listOf("#new_york"))
        )

        for (filters in filterCombos) {
            for (query in queries) {
                val expected = JournalSearchEngine.filterAndSearch(
                    journals = journals,
                    query = query,
                    filters = filters,
                    tagsByName = tagsByName,
                    emojiMetadataLookup = ::emojiMeta,
                    zoneId = zone,
                    today = today
                ).map { it.id }

                val actual = index.search(query = query, filters = filters, today = today).map { it.id }
                assertEquals("Parity mismatch for query='$query' filters=$filters", expected, actual)
                assertEquals(expected.size, index.countMatches(query = query, filters = filters, today = today))
            }
        }
    }

    @Test
    fun incrementalRebuildReusesUnchangedEntries() {
        val (journals, tagsByName) = generateCorpus(500)
        val builder = JournalSearchIndex.Builder()
        val initial = builder.build(journals, tagsByName, ::emojiMeta, hasEmojiMetadata = true, zoneId = zone)
        assertEquals(500, initial.rebuiltEntryCount)

        val mutated = journals.toMutableList()
        mutated[10] = mutated[10].copy(title = "UniquePineappleHeadline", isBookmarked = !mutated[10].isBookmarked)

        val updated = builder.build(mutated, tagsByName, ::emojiMeta, hasEmojiMetadata = true, zoneId = zone)
        assertEquals(1, updated.rebuiltEntryCount)
        assertEquals(listOf("j_10"), updated.search("UniquePineappleHeadline", JournalSearchFilters(), today).map { it.id })
    }

    @Test
    fun benchmarkScaleSearchAndGuardrailsStayWithinBudget() {
        val (journals, tagsByName) = generateCorpus(3000)
        val builder = JournalSearchIndex.Builder()

        lateinit var index: JournalSearchIndex
        val buildMs = measureNanoTime {
            index = builder.build(journals, tagsByName, ::emojiMeta, hasEmojiMetadata = true, zoneId = zone)
        } / 1_000_000.0

        val mutated = journals.toMutableList()
        mutated[0] = mutated[0].copy(isBookmarked = !mutated[0].isBookmarked)
        val incrementalMs = measureNanoTime {
            index = builder.build(mutated, tagsByName, ::emojiMeta, hasEmojiMetadata = true, zoneId = zone)
        } / 1_000_000.0

        var hitCount = 0
        val indexedHitMs = measureNanoTime {
            hitCount = index.search("New York latte", JournalSearchFilters(hasPhotos = true), today).size
        } / 1_000_000.0

        var missCount = 0
        val worstCaseTypoMissMs = measureNanoTime {
            missCount = index.search("zxqvbnmlkjhgfds", JournalSearchFilters(), today).size
        } / 1_000_000.0

        val filterOnlyMs = measureNanoTime {
            index.countMatches("", JournalSearchFilters(isBookmarked = true, datePreset = DatePreset.LAST_30_DAYS), today)
        } / 1_000_000.0

        println(
            "JournalSearchBenchmark(3000): build=${"%.2f".format(buildMs)}ms, " +
                "incremental=${"%.2f".format(incrementalMs)}ms, " +
                "hit(${hitCount})=${"%.2f".format(indexedHitMs)}ms, " +
                "typoMiss(${missCount})=${"%.2f".format(worstCaseTypoMissMs)}ms, " +
                "filterCount=${"%.2f".format(filterOnlyMs)}ms"
        )

        assertTrue(hitCount > 0)
        assertEquals(0, missCount)
        assertTrue("Incremental rebuild too slow: ${incrementalMs}ms", incrementalMs < 150.0)
        assertTrue("Indexed search too slow: ${indexedHitMs}ms", indexedHitMs < 100.0)
        assertTrue("Worst-case typo search too slow: ${worstCaseTypoMissMs}ms", worstCaseTypoMissMs < 100.0)
        assertTrue("Filter-only count too slow: ${filterOnlyMs}ms", filterOnlyMs < 50.0)
    }

    @Test
    fun adversarialInputsDoNotTriggerRedosOrUnboundedScans() {
        val redosInput = "[a".repeat(20_000) + "![b".repeat(5_000)
        val stripMs = measureNanoTime {
            val stripped = SearchTextUtils.stripMarkdownForSearch(redosInput)
            assertTrue(stripped.isNotEmpty())
        } / 1_000_000.0
        assertTrue("ReDoS guard failed: ${stripMs}ms", stripMs < 50.0)

        val (journals, tagsByName) = generateCorpus(500)
        val index = JournalSearchIndex.Builder().build(journals, tagsByName, ::emojiMeta, hasEmojiMetadata = true, zoneId = zone)

        val giantPastedQuery = ("word ").repeat(2000) + "a".repeat(2000)
        val giantQueryMs = measureNanoTime {
            val res = index.search(giantPastedQuery, JournalSearchFilters(), today)
            assertEquals(0, res.size)
        } / 1_000_000.0
        assertTrue("Giant query guardrail failed: ${giantQueryMs}ms", giantQueryMs < 50.0)
    }
}
