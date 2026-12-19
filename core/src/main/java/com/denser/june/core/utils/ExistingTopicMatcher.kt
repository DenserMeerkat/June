package com.denser.june.core.utils

import java.util.Locale

/** Matches existing Topic tags against the diary body without creating or normalizing tags. */
object ExistingTopicMatcher {
    private val urlPattern = Regex(
        """(?i)(?:\b[a-z][a-z0-9+.-]*://|\bwww\.)\S+|\b(?:[a-z0-9-]+\.)+[a-z]{2,}(?:/\S*)?""",
    )

    fun match(text: String, tags: List<String>): List<String> {
        if (text.isEmpty() || tags.isEmpty()) return emptyList()

        val excludedRanges = urlPattern.findAll(text).map { it.range }.toList()
        val seen = mutableSetOf<String>()

        return tags.filter { tag ->
            if (!tag.startsWith("#")) return@filter false

            val name = tag.drop(1)
            if (name.isBlank() || !seen.add(tag.lowercase(Locale.ROOT))) return@filter false

            var start = text.indexOf(name, ignoreCase = true)
            while (start >= 0) {
                val end = start + name.length
                val hasLeadingBoundary = hasBoundaryBefore(text, start, name.first())
                val hasTrailingBoundary = hasBoundaryAfter(text, end, name.last())
                val overlapsUrl = excludedRanges.any { range ->
                    (range.first < end) && (range.last >= start)
                }

                if (hasLeadingBoundary && hasTrailingBoundary && !overlapsUrl) return@filter true
                start = text.indexOf(name, startIndex = start + 1, ignoreCase = true)
            }

            false
        }
    }

    private fun hasBoundaryBefore(text: String, start: Int, firstNameChar: Char): Boolean =
        (!firstNameChar.isAsciiWord()) || (start == 0) || (!text[start - 1].isAsciiWord())

    private fun hasBoundaryAfter(text: String, end: Int, lastNameChar: Char): Boolean =
        (!lastNameChar.isAsciiWord()) || (end == text.length) || (!text[end].isAsciiWord())

    private fun Char.isAsciiWord(): Boolean = when (code) {
        in 48..57 -> true
        in 65..90 -> true
        in 97..122 -> true
        95 -> true
        else -> false
    }
}
