package com.denser.june.core.utils

import com.denser.june.core.domain.model.Journal
import com.denser.june.core.domain.model.enums.TagCategory
import kotlin.math.ln

object TagUtils {

    const val TAG_CHARACTER_LIMIT = 25
    const val DISPLAY_NAME_CHARACTER_LIMIT = 40
    private const val MAX_CO_TAG_SUGGESTIONS = 20
    private const val MILLIS_PER_DAY = 86_400_000.0
    private val WHITESPACE_RUN_REGEX = Regex("\\s+")
    private val NEWLINE_TAB_RUN_REGEX = Regex("[\\n\\r\\t]+")
    private val NEWLINE_TAB_REGEX = Regex("[\\n\\r\\t]")
    private val INVALID_HANDLE_CHARS_REGEX = Regex("[^\\p{L}\\p{N}_-]")
    private val INLINE_TAG_REGEX = Regex(
        """(?<![\p{L}\p{N}_@#])[@#][\p{L}\p{N}_-]{1,24}(?![\p{L}\p{N}_@#-])"""
    )

    private data class CoTagStats(
        var count: Int = 0,
        var latestDateTime: Long = Long.MIN_VALUE
    )

    fun getCategoryForTag(tag: String): TagCategory = TagCategory.fromTag(tag)

    fun getCleanTagName(tag: String): String = tag.removePrefix("@").removePrefix("#")

    fun appendPrefix(tag: String, category: TagCategory): String = when (category) {
        TagCategory.People -> "@$tag"
        TagCategory.Topics -> "#$tag"
        TagCategory.Spaces -> tag
    }

    fun filterTagsByCategory(tags: List<String>, category: TagCategory): List<String> =
        tags.filter { getCategoryForTag(it) == category }

    fun findUnassignedInlineTags(content: String, assignedTags: Collection<String>): List<String> {
        if (content.isBlank()) return emptyList()

        val assigned = assignedTags
            .asSequence()
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .toHashSet()

        return INLINE_TAG_REGEX.findAll(content)
            .map { it.value }
            .distinctBy { it.lowercase() }
            .filterNot { it.lowercase() in assigned }
            .toList()
    }

    fun deriveInitials(label: String): String {
        val clean = getCleanTagName(label).trim()
        if (clean.isEmpty()) return "?"
        var firstChar = '\u0000'
        var secondWordChar = '\u0000'
        var inSep = true
        var wordCount = 0
        for (i in clean.indices) {
            val c = clean[i]
            val isSep = c.isWhitespace() || c == '_' || c == '-'
            if (isSep) {
                inSep = true
            } else if (inSep) {
                inSep = false
                wordCount++
                if (wordCount == 1) {
                    firstChar = c
                } else if (wordCount == 2) {
                    secondWordChar = c
                    break
                }
            }
        }
        return if (wordCount >= 2) {
            "${firstChar.uppercaseChar()}${secondWordChar.uppercaseChar()}"
        } else {
            clean.take(2).uppercase()
        }
    }

    fun buildCanonicalName(rawInput: String, category: TagCategory): String? {
        val trimmed = getCleanTagName(rawInput.trim())
        if (trimmed.isBlank()) return null
        val normalized = when (category) {
            TagCategory.Spaces -> trimmed.replace(NEWLINE_TAB_RUN_REGEX, " ")
            TagCategory.People, TagCategory.Topics ->
                trimmed.replace(WHITESPACE_RUN_REGEX, "_")
                    .replace(INVALID_HANDLE_CHARS_REGEX, "")
        }.take(if (category == TagCategory.Spaces) TAG_CHARACTER_LIMIT else TAG_CHARACTER_LIMIT - 1)
        if (normalized.isBlank()) return null
        return appendPrefix(normalized, category)
    }

    fun normalizeToTopic(rawTag: String?): String? {
        if (rawTag.isNullOrBlank()) return null
        val cleaned = rawTag.trim().replace(NEWLINE_TAB_REGEX, "")
        if (cleaned.isBlank()) return null

        val prefix = if (cleaned.startsWith("@")) "@" else "#"
        val body = cleaned
            .removePrefix("@")
            .removePrefix("#")
            .trim()
            .trimStart('@', '#')
            .replace(WHITESPACE_RUN_REGEX, "_")
        if (body.isBlank()) return null
        val prefixed = "$prefix$body"

        return if (prefixed.length > TAG_CHARACTER_LIMIT) {
            prefixed.take(TAG_CHARACTER_LIMIT)
        } else {
            prefixed
        }
    }

    fun normalizeToSpace(rawCategory: String?): String? {
        if (rawCategory.isNullOrBlank()) return null
        val clean = rawCategory.trim()
            .removePrefix("@")
            .removePrefix("#")
            .trim()
        if (clean.isBlank()) return null

        return if (clean.length > TAG_CHARACTER_LIMIT) {
            clean.take(TAG_CHARACTER_LIMIT)
        } else {
            clean
        }
    }

    fun normalizeTags(
        tags: Collection<String>?,
        categorySpace: String? = null
    ): List<String> {
        val result = mutableListOf<String>()

        categorySpace?.let { space ->
            normalizeToSpace(space)?.let { result.add(it) }
        }

        tags?.forEach { raw ->
            normalizeToTopic(raw)?.let { result.add(it) }
        }

        return result.distinct()
    }

    fun rankCoOccurringTags(
        journals: List<Journal>?,
        activeTags: List<String>,
        maxCount: Int = MAX_CO_TAG_SUGGESTIONS
    ): List<String> {
        if (journals.isNullOrEmpty() || journals.size <= 1 || activeTags.isEmpty()) {
            return emptyList()
        }

        val activeSet = activeTags.toSet()
        val primaryCategory = getCategoryForTag(activeTags.first())
        val statsByTag = HashMap<String, CoTagStats>()
        var newestEntryTime = Long.MIN_VALUE

        for (journal in journals) {
            if (journal.dateTime > newestEntryTime) {
                newestEntryTime = journal.dateTime
            }
            for (tag in journal.tags.distinct()) {
                if (tag in activeSet) continue
                val stats = statsByTag.getOrPut(tag) { CoTagStats() }
                stats.count += 1
                if (journal.dateTime > stats.latestDateTime) {
                    stats.latestDateTime = journal.dateTime
                }
            }
        }

        val totalEntries = journals.size
        return statsByTag.entries
            .asSequence()
            .filter { (_, stats) -> stats.count in 1 until totalEntries }
            .map { (tag, stats) ->
                val daysBehind = ((newestEntryTime - stats.latestDateTime).coerceAtLeast(0L)) / MILLIS_PER_DAY
                val frequencyScore = ln(stats.count + 1.0) * 2.0
                val recencyScore = 1.5 / (1.0 + daysBehind / 30.0)
                val diversityBoost = if (getCategoryForTag(tag) != primaryCategory) 0.35 else 0.0
                Triple(tag, stats, frequencyScore + recencyScore + diversityBoost)
            }
            .sortedWith(
                compareByDescending<Triple<String, CoTagStats, Double>> { it.third }
                    .thenByDescending { it.second.count }
                    .thenByDescending { it.second.latestDateTime }
                    .thenBy { it.first }
            )
            .take(maxCount)
            .map { it.first }
            .toList()
    }
}
