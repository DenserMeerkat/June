package com.denser.june.core.utils

import java.util.Locale

/** Keeps body-based Topic matching additive and honors manual removals for this editor session. */
class ExistingTopicTagSession {
    private val suppressedWhilePresent = mutableSetOf<String>()

    fun updateBody(body: String, existingTags: List<String>, currentTags: List<String>): List<String> {
        val matches = ExistingTopicMatcher.match(body, existingTags)
        val matchingKeys = matches.mapTo(mutableSetOf(), ::key)
        suppressedWhilePresent.retainAll(matchingKeys)

        val result = currentTags.toMutableList()
        val presentKeys = currentTags.mapTo(mutableSetOf(), ::key)
        matches.forEach { match ->
            val matchKey = key(match)
            if ((matchKey !in suppressedWhilePresent) && presentKeys.add(matchKey)) {
                result += match
            }
        }
        return result
    }

    fun mergeDialogChanges(
        openingTags: List<String>,
        editedTags: List<String>,
        latestTags: List<String>,
        body: String,
        existingTags: List<String>,
    ): List<String> {
        val matches = ExistingTopicMatcher.match(body, existingTags)
        val matchingKeys = matches.mapTo(mutableSetOf(), ::key)
        suppressedWhilePresent.retainAll(matchingKeys)

        val openingKeys = openingTags.mapTo(mutableSetOf(), ::key)
        val editedKeys = editedTags.mapTo(mutableSetOf(), ::key)
        val removedKeys = openingKeys.asSequence()
            .filter { (it !in editedKeys) && (it in matchingKeys) }
            .toSet()
        suppressedWhilePresent += removedKeys

        val result = latestTags.asSequence()
            .filterNot { key(it) in removedKeys }
            .toMutableList()
        val resultKeys = result.mapTo(mutableSetOf(), ::key)
        editedTags.forEach { tag ->
            val tagKey = key(tag)
            if ((tagKey !in openingKeys) && resultKeys.add(tagKey)) {
                result += tag
            }
        }
        return result
    }

    private fun key(tag: String): String = tag.lowercase(Locale.ROOT)
}
