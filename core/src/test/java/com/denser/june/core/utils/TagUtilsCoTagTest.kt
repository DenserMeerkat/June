package com.denser.june.core.utils

import com.denser.june.core.domain.model.Journal
import org.junit.Assert.*
import org.junit.Test

class TagUtilsCoTagTest {

    private val dayMs = 86_400_000L

    private fun entry(id: String, dateTime: Long, vararg tags: String) = Journal(
        id = id,
        title = id,
        content = id,
        tags = tags.toList(),
        dateTime = dateTime,
        createdAt = dateTime,
        updatedAt = dateTime
    )

    @Test
    fun rankCoOccurringTags_returnsEmptyForSingleOrZeroEntries() {
        assertTrue(TagUtils.rankCoOccurringTags(emptyList(), listOf("@alex")).isEmpty())
        assertTrue(
            TagUtils.rankCoOccurringTags(
                listOf(entry("1", 100L, "@alex", "Travel", "#coffee")),
                listOf("@alex")
            ).isEmpty()
        )
    }

    @Test
    fun rankCoOccurringTags_excludesActiveAndFullOverlapTags() {
        val entries = listOf(
            entry("1", 10 * dayMs, "@office_friend", "Office", "#lunch"),
            entry("2", 20 * dayMs, "@office_friend", "Office", "#standup"),
            entry("3", 30 * dayMs, "@office_friend", "Office", "#lunch")
        )

        val result = TagUtils.rankCoOccurringTags(entries, listOf("@office_friend"))

        assertFalse("@office_friend" in result)
        assertFalse("Office" in result)
        assertEquals(listOf("#lunch", "#standup"), result)
    }

    @Test
    fun rankCoOccurringTags_balancesFrequencyRecencyAndDiversity() {
        val newest = 120 * dayMs
        val entries = listOf(
            entry("1", newest - 100 * dayMs, "Work", "#old_habit"),
            entry("2", newest - 95 * dayMs, "Work", "#old_habit"),
            entry("3", newest - 90 * dayMs, "Work", "#old_habit"),
            entry("4", newest - 85 * dayMs, "Work", "#old_habit"),
            entry("5", newest - 2 * dayMs, "Work", "@maya"),
            entry("6", newest - 1 * dayMs, "Work", "@maya"),
            entry("7", newest, "Work", "@maya")
        )

        val result = TagUtils.rankCoOccurringTags(entries, listOf("Work"))

        assertEquals(listOf("@maya", "#old_habit"), result)
    }

    @Test
    fun rankCoOccurringTags_respectsMaxCount() {
        val entries = (1..25).map { idx ->
            entry("j$idx", idx * dayMs, "Travel", "#tag_$idx")
        }

        val result = TagUtils.rankCoOccurringTags(entries, listOf("Travel"), maxCount = 5)

        assertEquals(5, result.size)
    }
}
