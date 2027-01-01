package com.denser.june.core.utils

import com.denser.june.core.domain.model.enums.TagCategory
import org.junit.Assert.*
import org.junit.Test

class TagUtilsTest {

    @Test
    fun extractsDeduplicatesMasksAndStripsPunctuation() {
        val content = """
            See https://example.com#section `#code` and @Alice! with @alice, #paris.
            ```kotlin
            val s = "#fenced"
            ```
        """.trimIndent()
        assertEquals(
            listOf("@Alice", "#paris"),
            TagUtils.findUnassignedInlineTags(content, assignedTags = emptyList())
        )
    }

    @Test
    fun filtersNoiseAndResolvesCanonicalCasing() {
        val content = "Rank #1 in #2027 color #fff #ff00ff @123 #travel @alice"
        assertEquals(
            listOf("#2027", "#Travel", "@Alice"),
            TagUtils.findUnassignedInlineTags(
                content = content,
                assignedTags = emptyList(),
                availableTags = listOf("#2027", "#Travel", "@Alice")
            )
        )
    }

    @Test
    fun respectsCursorExclusionsCapAndExistingPriority() {
        val content = "#tra #new1 #new2 #new3 #new4 #existingA #new5 #assigned #suppressed"
        assertEquals(
            listOf("#existingA", "#new1", "#new2", "#new3", "#new4"),
            TagUtils.findUnassignedInlineTags(
                content = content,
                assignedTags = listOf("#ASSIGNED"),
                availableTags = listOf("#existingA"),
                excludedTags = setOf("#suppressed"),
                cursorPosition = 4
            )
        )
    }

    @Test
    fun findUnassignedMentionsNormalizesAndFilters() {
        val mentions = listOf(
            "alice!" to TagCategory.People,
            "travel," to TagCategory.Topics,
            "ff00ff" to TagCategory.Topics,
            "ALICE" to TagCategory.People,
            "done" to TagCategory.Topics
        )
        assertEquals(
            listOf("@Alice", "#Travel"),
            TagUtils.findUnassignedMentions(
                mentions = mentions,
                assignedTags = listOf("#done"),
                availableTags = listOf("@Alice", "#Travel")
            )
        )
    }
}
