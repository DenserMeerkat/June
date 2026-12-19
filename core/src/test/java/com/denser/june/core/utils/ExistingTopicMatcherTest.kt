package com.denser.june.core.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class ExistingTopicMatcherTest {
    @Test
    fun matchesExistingChineseAndEnglishTopicsInOrdinaryText() {
        assertEquals(
            listOf("#旅行", "#Coffee"),
            ExistingTopicMatcher.match(
                "今天去旅行了，下午喝了coffee。",
                listOf("#旅行", "#Coffee", "@旅行", "旅行", "#美食")
            )
        )
    }

    @Test
    fun requiresWordBoundariesForEnglishAndIgnoresUrls() {
        assertEquals(
            emptyList<String>(),
            ExistingTopicMatcher.match(
                "workshop https://example.com/travel and example.org/travel",
                listOf("#work", "#travel")
            )
        )
    }

    @Test
    fun ignoresDuplicatesAndKeepsOnlyExistingTopics() {
        assertEquals(
            listOf("#旅行"),
            ExistingTopicMatcher.match("旅行旅行", listOf("#旅行", "#旅行", "@旅行", "旅行"))
        )
        assertEquals(emptyList<String>(), ExistingTopicMatcher.match("美食", emptyList()))
    }
}

class ExistingTopicTagSessionTest {
    private val topics = listOf("#旅行", "#Coffee")

    @Test
    fun appendsMatchedTopicsWithoutReplacingManualTags() {
        val session = ExistingTopicTagSession()

        assertEquals(
            listOf("@朋友", "#旅行", "#Coffee"),
            session.updateBody("今天去旅行，后来喝coffee。", topics, listOf("@朋友"))
        )
    }

    @Test
    fun suppressesManuallyRemovedTopicUntilItsKeywordLeavesAndReturns() {
        val session = ExistingTopicTagSession()
        val automatic = session.updateBody("今天去旅行", topics, listOf("@朋友"))
        val manuallyEdited = session.mergeDialogChanges(
            openingTags = automatic,
            editedTags = listOf("@朋友"),
            latestTags = automatic,
            body = "今天去旅行",
            existingTags = topics
        )

        assertEquals(listOf("@朋友"), manuallyEdited)
        assertEquals(listOf("@朋友"), session.updateBody("今天还是去旅行", topics, manuallyEdited))

        val withoutKeyword = session.updateBody("今天去散步", topics, manuallyEdited)
        assertEquals(listOf("@朋友"), withoutKeyword)
        assertEquals(
            listOf("@朋友", "#旅行"),
            session.updateBody("明天去旅行", topics, withoutKeyword)
        )
    }

    @Test
    fun mergesDialogEditsIntoLatestTagsAndPreservesConcurrentAutomaticAddition() {
        val session = ExistingTopicTagSession()

        assertEquals(
            listOf("@朋友", "#旅行", "#Coffee"),
            session.mergeDialogChanges(
                openingTags = listOf("@朋友"),
                editedTags = listOf("@朋友", "#Coffee"),
                latestTags = listOf("@朋友", "#旅行"),
                body = "今天去旅行",
                existingTags = topics
            )
        )
    }

    @Test
    fun dialogRemovalWinsOverConcurrentAutomaticAddition() {
        val session = ExistingTopicTagSession()

        assertEquals(
            listOf("@朋友"),
            session.mergeDialogChanges(
                openingTags = listOf("@朋友", "#旅行"),
                editedTags = listOf("@朋友"),
                latestTags = listOf("@朋友", "#旅行"),
                body = "今天去旅行",
                existingTags = topics
            )
        )
    }
}
