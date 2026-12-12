package com.denser.june.core.domain.search

import com.denser.june.core.domain.model.Journal
import com.denser.june.core.domain.model.Tag
import com.denser.june.core.utils.SearchTextUtils
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

class PreparedJournalEntry internal constructor(
    val journal: Journal,
    internal val lowerSegments: Array<String>,
    internal val words: Array<String>,
    internal val stems: Array<String>
)

class JournalSearchIndex private constructor(
    private val entries: List<PreparedJournalEntry>,
    private val wordToDocs: HashMap<String, IntArray>,
    private val stemToDocs: HashMap<String, IntArray>,
    private val vocabWords: Array<String>,
    private val vocabDocs: Array<IntArray>,
    private val vocabIndicesByLength: HashMap<Int, IntArray>,
    val zoneId: ZoneId,
    internal val rebuiltEntryCount: Int
) {
    val size: Int get() = entries.size

    fun search(
        query: String,
        filters: JournalSearchFilters,
        today: LocalDate = LocalDate.now(zoneId)
    ): List<Journal> {
        val trimmedQuery = query.trim().take(JournalSearchEngine.MAX_QUERY_LENGTH)
        val hasQuery = trimmedQuery.isNotEmpty()
        if (!hasQuery && filters.isEmpty) return entries.map { it.journal }
        if (entries.isEmpty()) return emptyList()

        val (startMillis, endMillis) = filters.resolveDateBoundsMillis(zoneId = zoneId, today = today)
        if (!hasQuery) {
            return entries.mapNotNull { entry ->
                if (JournalSearchEngine.matchesFilters(entry.journal, filters, startMillis, endMillis)) {
                    entry.journal
                } else null
            }
        }

        val candidates = resolveMatchingCandidateIndices(
            trimmedQuery = trimmedQuery,
            filters = filters,
            startMillis = startMillis,
            endMillis = endMillis
        ) ?: return emptyList()

        val results = ArrayList<Journal>(candidates.size)
        for (docIdx in candidates) {
            results.add(entries[docIdx].journal)
        }
        return results
    }

    fun countMatches(
        query: String,
        filters: JournalSearchFilters,
        today: LocalDate = LocalDate.now(zoneId)
    ): Int {
        val trimmedQuery = query.trim().take(JournalSearchEngine.MAX_QUERY_LENGTH)
        val hasQuery = trimmedQuery.isNotEmpty()
        if (!hasQuery && filters.isEmpty) return entries.size
        if (entries.isEmpty()) return 0

        val (startMillis, endMillis) = filters.resolveDateBoundsMillis(zoneId = zoneId, today = today)
        if (!hasQuery) {
            var count = 0
            for (entry in entries) {
                if (JournalSearchEngine.matchesFilters(entry.journal, filters, startMillis, endMillis)) {
                    count++
                }
            }
            return count
        }

        val candidates = resolveMatchingCandidateIndices(
            trimmedQuery = trimmedQuery,
            filters = filters,
            startMillis = startMillis,
            endMillis = endMillis
        ) ?: return 0
        return candidates.size
    }

    private fun resolveMatchingCandidateIndices(
        trimmedQuery: String,
        filters: JournalSearchFilters,
        startMillis: Long?,
        endMillis: Long?
    ): List<Int>? {
        val queryTokens = JournalSearchEngine.tokenizeQueryPreservingChars(trimmedQuery)
        if (queryTokens.isEmpty()) {
            val rawLowerQuery = trimmedQuery.lowercase(Locale.ROOT)
            val matched = ArrayList<Int>()
            for (i in entries.indices) {
                val entry = entries[i]
                if (JournalSearchEngine.matchesFilters(entry.journal, filters, startMillis, endMillis) &&
                    entry.lowerSegments.any { it.contains(rawLowerQuery) }
                ) {
                    matched.add(i)
                }
            }
            return matched
        }

        var activeDocs: MutableList<Int>? = null
        val delimitedTokens = ArrayList<String>(2)

        for (token in queryTokens) {
            val cleanToken = token.removePrefix("@").removePrefix("#")
            if (cleanToken.isEmpty()) return null

            if (containsDelimiter(token)) {
                delimitedTokens.add(token)
                continue
            }

            val tokenMatches = BooleanArray(entries.size)
            val tokenMatchedCount = markDocsForCleanToken(token, cleanToken, tokenMatches)
            if (tokenMatchedCount == 0) return null

            if (activeDocs == null) {
                val initial = ArrayList<Int>(tokenMatchedCount)
                for (i in entries.indices) {
                    if (tokenMatches[i] &&
                        JournalSearchEngine.matchesFilters(entries[i].journal, filters, startMillis, endMillis)
                    ) {
                        initial.add(i)
                    }
                }
                if (initial.isEmpty()) return null
                activeDocs = initial
            } else {
                var writeIdx = 0
                for (readIdx in 0 until activeDocs.size) {
                    val docIdx = activeDocs[readIdx]
                    if (tokenMatches[docIdx]) {
                        activeDocs[writeIdx++] = docIdx
                    }
                }
                if (writeIdx == 0) return null
                if (writeIdx < activeDocs.size) {
                    activeDocs.subList(writeIdx, activeDocs.size).clear()
                }
            }
        }

        val candidates: MutableList<Int> = activeDocs ?: ArrayList<Int>(entries.size).also { list ->
            for (i in entries.indices) {
                if (JournalSearchEngine.matchesFilters(entries[i].journal, filters, startMillis, endMillis)) {
                    list.add(i)
                }
            }
        }
        if (candidates.isEmpty()) return null

        if (delimitedTokens.isNotEmpty()) {
            var writeIdx = 0
            for (readIdx in 0 until candidates.size) {
                val docIdx = candidates[readIdx]
                val entry = entries[docIdx]
                var allMatched = true
                for (token in delimitedTokens) {
                    if (!matchesDelimitedToken(entry, token)) {
                        allMatched = false
                        break
                    }
                }
                if (allMatched) {
                    candidates[writeIdx++] = docIdx
                }
            }
            if (writeIdx == 0) return null
            if (writeIdx < candidates.size) {
                candidates.subList(writeIdx, candidates.size).clear()
            }
        }

        return candidates
    }

    private fun markDocsForCleanToken(
        token: String,
        cleanToken: String,
        flags: BooleanArray
    ): Int {
        var count = 0
        fun mark(docIds: IntArray) {
            for (docId in docIds) {
                if (!flags[docId]) {
                    flags[docId] = true
                    count++
                }
            }
        }

        wordToDocs[token]?.let(::mark)
        if (cleanToken != token) {
            wordToDocs[cleanToken]?.let(::mark)
        }

        val tokenStem = SearchTextUtils.lightStem(cleanToken)
        if (tokenStem != cleanToken) {
            wordToDocs[tokenStem]?.let(::mark)
            stemToDocs[tokenStem]?.let(::mark)
        }

        if (cleanToken.length >= 2) {
            var idx = lowerBound(vocabWords, cleanToken)
            while (idx < vocabWords.size && vocabWords[idx].startsWith(cleanToken)) {
                mark(vocabDocs[idx])
                idx++
            }
        }

        val checkRawTokenSub = token != cleanToken
        for (idx in vocabWords.indices) {
            val word = vocabWords[idx]
            if (word.contains(cleanToken) || (checkRawTokenSub && word.contains(token))) {
                mark(vocabDocs[idx])
            }
        }

        if (cleanToken.length in 5..JournalSearchEngine.MAX_FUZZY_TOKEN_LENGTH) {
            val len = cleanToken.length
            for (targetLen in (len - 1)..(len + 1)) {
                val indices = vocabIndicesByLength[targetLen] ?: continue
                for (vocabIdx in indices) {
                    if (SearchTextUtils.isWithinOneEdit(vocabWords[vocabIdx], cleanToken)) {
                        mark(vocabDocs[vocabIdx])
                    }
                }
            }
        }

        return count
    }

    private fun matchesDelimitedToken(
        entry: PreparedJournalEntry,
        token: String
    ): Boolean {
        if (entry.lowerSegments.any { it.contains(token) }) return true
        val cleanToken = token.removePrefix("@").removePrefix("#")
        if (cleanToken.isEmpty()) return false
        if (cleanToken != token && entry.lowerSegments.any { it.contains(cleanToken) }) return true
        if (cleanToken.length in 5..JournalSearchEngine.MAX_FUZZY_TOKEN_LENGTH) {
            for (word in entry.words) {
                if (SearchTextUtils.isWithinOneEdit(word, cleanToken)) return true
            }
        }
        return false
    }

    private fun containsDelimiter(token: String): Boolean {
        for (i in 0 until token.length) {
            if (SearchTextUtils.isWordDelimiter(token[i])) return true
        }
        return false
    }

    private fun lowerBound(sorted: Array<String>, target: String): Int {
        var low = 0
        var high = sorted.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (sorted[mid] < target) low = mid + 1 else high = mid
        }
        return low
    }

    class Builder {
        private var cachedEntriesById = HashMap<String, PreparedJournalEntry>()
        private var lastTagDisplaySignature: Int = 0
        private var lastHasEmojiMeta: Boolean = false
        private var lastZoneId: ZoneId? = null
        private var lastLocale: Locale? = null

        fun build(
            journals: List<Journal>,
            tagsByName: Map<String, Tag>,
            emojiMetadataLookup: (String) -> EmojiSearchMetadata? = { null },
            hasEmojiMetadata: Boolean = false,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): JournalSearchIndex {
            val locale = Locale.getDefault()
            val tagSig = computeTagDisplaySignature(tagsByName)
            val canReuseCache = lastZoneId == zoneId &&
                lastLocale == locale &&
                lastTagDisplaySignature == tagSig &&
                lastHasEmojiMeta == hasEmojiMetadata

            val nextCache = HashMap<String, PreparedJournalEntry>(journals.size)
            val entries = ArrayList<PreparedJournalEntry>(journals.size)
            var rebuilt = 0

            for (journal in journals) {
                val cached = if (canReuseCache) cachedEntriesById[journal.id] else null
                val entry = if (cached != null && cached.journal == journal) {
                    cached
                } else {
                    rebuilt++
                    prepareEntry(journal, tagsByName, emojiMetadataLookup, zoneId)
                }
                nextCache[journal.id] = entry
                entries.add(entry)
            }

            cachedEntriesById = nextCache
            lastTagDisplaySignature = tagSig
            lastHasEmojiMeta = hasEmojiMetadata
            lastZoneId = zoneId
            lastLocale = locale

            val wordPostings = HashMap<String, MutableList<Int>>(entries.size * 8)
            val stemPostings = HashMap<String, MutableList<Int>>(entries.size * 8)

            for (docIdx in entries.indices) {
                val words = entries[docIdx].words
                val stems = entries[docIdx].stems
                for (i in words.indices) {
                    val word = words[i]
                    val docList = wordPostings.getOrPut(word) { ArrayList(2) }
                    if (docList.isEmpty() || docList.last() != docIdx) {
                        docList.add(docIdx)
                    }
                    val stem = stems[i]
                    val stemList = stemPostings.getOrPut(stem) { ArrayList(2) }
                    if (stemList.isEmpty() || stemList.last() != docIdx) {
                        stemList.add(docIdx)
                    }
                }
            }

            val wordToDocs = HashMap<String, IntArray>(wordPostings.size).apply {
                for ((k, v) in wordPostings) put(k, v.toIntArray())
            }
            val stemToDocs = HashMap<String, IntArray>(stemPostings.size).apply {
                for ((k, v) in stemPostings) put(k, v.toIntArray())
            }

            val sortedWords = wordToDocs.keys.sorted().toTypedArray()
            val vocabDocs = Array(sortedWords.size) { idx -> wordToDocs.getValue(sortedWords[idx]) }
            val byLen = HashMap<Int, MutableList<Int>>()
            for (i in sortedWords.indices) {
                byLen.getOrPut(sortedWords[i].length) { ArrayList() }.add(i)
            }
            val vocabIndicesByLength = HashMap<Int, IntArray>(byLen.size).apply {
                for ((len, indices) in byLen) put(len, indices.toIntArray())
            }

            return JournalSearchIndex(
                entries = entries,
                wordToDocs = wordToDocs,
                stemToDocs = stemToDocs,
                vocabWords = sortedWords,
                vocabDocs = vocabDocs,
                vocabIndicesByLength = vocabIndicesByLength,
                zoneId = zoneId,
                rebuiltEntryCount = rebuilt
            )
        }

        private fun prepareEntry(
            journal: Journal,
            tagsByName: Map<String, Tag>,
            emojiMetadataLookup: (String) -> EmojiSearchMetadata?,
            zoneId: ZoneId
        ): PreparedJournalEntry {
            val segments = JournalSearchEngine.collectLowerSegments(
                journal = journal,
                tagsByName = tagsByName,
                emojiMetadataLookup = emojiMetadataLookup,
                zoneId = zoneId
            )
            val words = SearchTextUtils.tokenizeSearchWords(segments, deduplicate = true).toTypedArray()
            val stems = Array(words.size) { i -> SearchTextUtils.lightStem(words[i]) }
            return PreparedJournalEntry(
                journal = journal,
                lowerSegments = segments.toTypedArray(),
                words = words,
                stems = stems
            )
        }

        private fun computeTagDisplaySignature(tagsByName: Map<String, Tag>): Int {
            var hash = 0
            for ((name, tag) in tagsByName) {
                val display = tag.displayName
                if (!display.isNullOrBlank()) {
                    hash += name.hashCode() * 31 + display.hashCode()
                }
            }
            return hash
        }
    }
}
