package com.denser.june.presentation.utils

import java.util.Locale
import kotlin.math.abs

data class SearchableField(
    val text: String,
    val weight: Float,
    val prefixMatchEnabled: Boolean = true,
    val substringMatchEnabled: Boolean = false,
)

data class IndexedField(
    val words: List<String>,
    val weight: Float,
    val prefixMatchEnabled: Boolean = true,
    val substringMatchEnabled: Boolean = false,
    val stems: List<String> = words.map(::lightStem),
)

data class SearchDocument<T>(
    val item: T,
    val normalizedName: String,
    val fields: List<IndexedField>,
    val priority: Int = 0,
    val baseBoost: Float = 0f,
)

private data class StemmedWord(
    val word: String,
    val stem: String,
)

/** Inverted index over [documents] to prune queries to candidate documents before exact scoring. */
class SearchCorpus<T>(
    val documents: List<SearchDocument<T>>,
) {
    private val wordToDocs: HashMap<String, IntArray>
    private val stemToDocs: HashMap<String, IntArray>
    private val vocabWords: Array<String>
    private val vocabDocs: Array<IntArray>
    private val vocabIndicesByLength: HashMap<Int, IntArray>
    private val anyPrefixEnabled: Boolean
    private val anySubstringEnabled: Boolean

    init {
        val wordPostings = HashMap<String, MutableList<Int>>(documents.size * 2)
        val stemPostings = HashMap<String, MutableList<Int>>(documents.size * 2)
        var prefixEnabled = false
        var substringEnabled = false

        for (docIndex in documents.indices) {
            val fields = documents[docIndex].fields
            for (fieldIndex in fields.indices) {
                val field = fields[fieldIndex]
                if (field.prefixMatchEnabled) prefixEnabled = true
                if (field.substringMatchEnabled) substringEnabled = true
                val words = field.words
                val stems = field.stems
                for (i in words.indices) {
                    val word = words[i]
                    val docList = wordPostings.getOrPut(word) { ArrayList(2) }
                    if (docList.isEmpty() || docList.last() != docIndex) {
                        docList.add(docIndex)
                    }
                    val stem = stems[i]
                    val stemList = stemPostings.getOrPut(stem) { ArrayList(2) }
                    if (stemList.isEmpty() || stemList.last() != docIndex) {
                        stemList.add(docIndex)
                    }
                }
            }
        }

        wordToDocs = HashMap<String, IntArray>(wordPostings.size).apply {
            for ((k, v) in wordPostings) put(k, v.toIntArray())
        }
        stemToDocs = HashMap<String, IntArray>(stemPostings.size).apply {
            for ((k, v) in stemPostings) put(k, v.toIntArray())
        }

        val sortedWords = wordToDocs.keys.sorted().toTypedArray()
        vocabWords = sortedWords
        vocabDocs = Array(sortedWords.size) { idx -> wordToDocs.getValue(sortedWords[idx]) }

        val byLen = HashMap<Int, MutableList<Int>>()
        for (i in sortedWords.indices) {
            byLen.getOrPut(sortedWords[i].length) { ArrayList() }.add(i)
        }
        vocabIndicesByLength = HashMap<Int, IntArray>(byLen.size).apply {
            for ((len, indices) in byLen) put(len, indices.toIntArray())
        }

        anyPrefixEnabled = prefixEnabled
        anySubstringEnabled = substringEnabled
    }

    internal fun markCandidatesForTerm(
        term: String,
        termStem: String,
        candidates: BooleanArray,
        matchedList: MutableList<Int>,
    ) {
        wordToDocs[term]?.let { markDocs(it, candidates, matchedList) }
        if (termStem != term) {
            wordToDocs[termStem]?.let { markDocs(it, candidates, matchedList) }
            stemToDocs[termStem]?.let { markDocs(it, candidates, matchedList) }
        }

        if (anyPrefixEnabled) {
            val start = lowerBound(vocabWords, term)
            var idx = start
            while (idx < vocabWords.size && vocabWords[idx].startsWith(term)) {
                if (vocabWords[idx].length > term.length) {
                    markDocs(vocabDocs[idx], candidates, matchedList)
                }
                idx++
            }
        }

        if (anySubstringEnabled && term.length >= SUBSTRING_MIN_TOKEN_LENGTH) {
            for (idx in vocabWords.indices) {
                val word = vocabWords[idx]
                if (word.length > term.length && word.contains(term)) {
                    markDocs(vocabDocs[idx], candidates, matchedList)
                }
            }
        }

        if (term.length >= FUZZY_MIN_TOKEN_LENGTH) {
            val len = term.length
            for (targetLen in (len - 1)..(len + 1)) {
                val indices = vocabIndicesByLength[targetLen] ?: continue
                for (vocabIdx in indices) {
                    if (isWithinOneEdit(vocabWords[vocabIdx], term)) {
                        markDocs(vocabDocs[vocabIdx], candidates, matchedList)
                    }
                }
            }
        }
    }

    private fun markDocs(
        docIds: IntArray,
        candidates: BooleanArray,
        matchedList: MutableList<Int>,
    ) {
        for (docId in docIds) {
            if (!candidates[docId]) {
                candidates[docId] = true
                matchedList.add(docId)
            }
        }
    }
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

private const val EXACT_WORD_SCORE = 1.0f
private const val STEMMED_WORD_SCORE = 0.85f
private const val WORD_PREFIX_SCORE = 0.75f
private const val SUBSTRING_WORD_SCORE = 0.55f
private const val EXACT_NAME_BONUS = 6.0f
private const val PREFIX_NAME_BONUS = 0.45f
private const val SYNONYM_WEIGHT = 0.45f
private const val FUZZY_MIN_TOKEN_LENGTH = 5
private const val FUZZY_ONE_EDIT_SCORE = 0.5f
private const val SUBSTRING_MIN_TOKEN_LENGTH = 4

private data class RankedSearchItem<T>(
    val item: T,
    val normalizedName: String,
    val matchedTokensCount: Int,
    val score: Float,
    val priority: Int,
)

fun tokenizePickerQuery(rawQuery: String): List<String> = tokenizeSearchWords(rawQuery, deduplicate = false)

fun tokenizeSearchWords(
    text: String,
    deduplicate: Boolean = false,
): List<String> {
    if (text.isEmpty()) return emptyList()
    val result = ArrayList<String>(4)
    val seen = if (deduplicate) HashSet<String>() else null
    appendNormalizedWords(text, result, seen)
    return result
}

fun tokenizeSearchWords(
    texts: Collection<String>,
    deduplicate: Boolean = true,
): List<String> {
    if (texts.isEmpty()) return emptyList()
    val result = ArrayList<String>(texts.size)
    val seen = if (deduplicate) HashSet<String>(texts.size * 2) else null
    for (text in texts) {
        appendNormalizedWords(text, result, seen)
    }
    return result
}

private fun appendNormalizedWords(
    text: String,
    out: MutableList<String>,
    seen: MutableSet<String>?,
) {
    val len = text.length
    var start = 0
    while (start < len) {
        while (start < len && isWordDelimiter(text[start])) start++
        if (start >= len) break
        var end = start
        while (end < len && !isWordDelimiter(text[end])) end++
        val word = text.substring(start, end).lowercase(Locale.ROOT)
        if (seen == null || seen.add(word)) {
            out.add(word)
        }
        start = end + 1
    }
}

fun normalizeSearchQuery(rawQuery: String): String =
    tokenizeSearchWords(rawQuery, deduplicate = false).joinToString(" ")

fun <T> rankSearchItems(
    items: List<T>,
    tokens: List<String>,
    extractName: (T) -> String,
    extractFields: (T) -> List<SearchableField>,
    rawQuery: String = "",
    extractPriority: (T) -> Int = { 0 },
    synonyms: Map<String, List<String>> = emptyMap(),
    extractBaseBoost: (T) -> Float = { 0f },
    extractDynamicBoost: (T, List<String>) -> Float = { _, _ -> 0f },
): List<T> {
    if (tokens.isEmpty()) return items
    val documents = items.map { item ->
        val rawName = extractName(item)
        SearchDocument(
            item = item,
            normalizedName = normalizeSearchQuery(rawName),
            fields = extractFields(item).map { field ->
                IndexedField(
                    words = tokenizeSearchWords(field.text, deduplicate = true),
                    weight = field.weight,
                    prefixMatchEnabled = field.prefixMatchEnabled,
                    substringMatchEnabled = field.substringMatchEnabled,
                )
            },
            priority = extractPriority(item),
            baseBoost = extractBaseBoost(item),
        )
    }
    return rankSearchDocuments(
        documents = documents,
        tokens = tokens,
        rawQuery = rawQuery,
        synonyms = synonyms,
        extractDynamicBoost = extractDynamicBoost,
    )
}

fun <T> rankSearchDocuments(
    documents: List<SearchDocument<T>>,
    tokens: List<String>,
    rawQuery: String = "",
    synonyms: Map<String, List<String>> = emptyMap(),
    extractDynamicBoost: (T, List<String>) -> Float = { _, _ -> 0f },
): List<T> {
    if (tokens.isEmpty()) return documents.map { it.item }
    return rankSearchInternal(
        documents = documents,
        corpus = null,
        tokens = tokens,
        rawQuery = rawQuery,
        synonyms = synonyms,
        extractDynamicBoost = extractDynamicBoost,
    )
}

fun <T> rankSearchCorpus(
    corpus: SearchCorpus<T>,
    tokens: List<String>,
    rawQuery: String = "",
    synonyms: Map<String, List<String>> = emptyMap(),
    extractDynamicBoost: (T, List<String>) -> Float = { _, _ -> 0f },
): List<T> {
    val documents = corpus.documents
    if (tokens.isEmpty()) return documents.map { it.item }
    return rankSearchInternal(
        documents = documents,
        corpus = corpus,
        tokens = tokens,
        rawQuery = rawQuery,
        synonyms = synonyms,
        extractDynamicBoost = extractDynamicBoost,
    )
}

private fun <T> rankSearchInternal(
    documents: List<SearchDocument<T>>,
    corpus: SearchCorpus<T>?,
    tokens: List<String>,
    rawQuery: String,
    synonyms: Map<String, List<String>>,
    extractDynamicBoost: (T, List<String>) -> Float,
): List<T> {
    val normalizedQuery = normalizeSearchQuery(rawQuery)
    val tokenStems = tokens.map(::lightStem)
    val tokenSet = tokens.toHashSet()
    val perTokenSynonymPhrases: List<List<List<StemmedWord>>> = if (synonyms.isEmpty()) {
        emptyList()
    } else {
        tokens.mapIndexed { index, token ->
            val rawSyns = synonyms[token].orEmpty() + synonyms[tokenStems[index]].orEmpty()
            rawSyns
                .distinct()
                .map { syn -> tokenizeSearchWords(syn, deduplicate = false) }
                .filter { words -> words.isNotEmpty() && !(words.size == 1 && words[0] in tokenSet) }
                .map { words -> words.map { w -> StemmedWord(w, lightStem(w)) } }
        }
    }

    val docsToScore: List<SearchDocument<T>> = if (corpus != null && documents.isNotEmpty()) {
        val candidateFlags = BooleanArray(documents.size)
        val candidateIndices = ArrayList<Int>(128)
        for (index in tokens.indices) {
            corpus.markCandidatesForTerm(tokens[index], tokenStems[index], candidateFlags, candidateIndices)
            if (perTokenSynonymPhrases.isNotEmpty()) {
                for (phraseWords in perTokenSynonymPhrases[index]) {
                    val anchor = phraseWords[0]
                    corpus.markCandidatesForTerm(anchor.word, anchor.stem, candidateFlags, candidateIndices)
                }
            }
        }
        if (candidateIndices.isEmpty()) return emptyList()
        candidateIndices.map { documents[it] }
    } else {
        documents
    }

    val results = ArrayList<RankedSearchItem<T>>(docsToScore.size)
    val totalTokens = tokens.size
    for (doc in docsToScore) {
        val fields = doc.fields
        var totalScore = 0f
        var matchedCount = 0

        for (index in tokens.indices) {
            val directScore = bestScoreAcrossFields(tokens[index], tokenStems[index], fields)
            if (directScore > 0f) {
                matchedCount++
            }
            var synonymScore = 0f
            if (perTokenSynonymPhrases.isNotEmpty()) {
                for (phraseWords in perTokenSynonymPhrases[index]) {
                    val phraseScore = scoreSynonymPhrase(phraseWords, fields) * SYNONYM_WEIGHT
                    if (phraseScore > synonymScore) {
                        synonymScore = phraseScore
                    }
                }
            }
            totalScore += maxOf(directScore, synonymScore)
        }

        if (matchedCount > 0 && normalizedQuery.isNotEmpty()) {
            when {
                doc.normalizedName == normalizedQuery -> totalScore += EXACT_NAME_BONUS
                doc.normalizedName.startsWith(normalizedQuery) -> totalScore += PREFIX_NAME_BONUS
            }
        }

        if (matchedCount > 0 || totalScore > 0f) {
            totalScore += doc.baseBoost + extractDynamicBoost(doc.item, tokens)
            val coverageBucket = if (totalTokens > 1) matchedCount else 0
            results.add(
                RankedSearchItem(
                    item = doc.item,
                    normalizedName = doc.normalizedName,
                    matchedTokensCount = coverageBucket,
                    score = totalScore,
                    priority = doc.priority,
                )
            )
        }
    }

    return results
        .sortedWith(
            compareByDescending<RankedSearchItem<T>> { totalTokens > 1 && it.matchedTokensCount == totalTokens }
                .thenByDescending { it.matchedTokensCount }
                .thenByDescending { it.score }
                .thenByDescending { it.priority }
                .thenBy { it.normalizedName.length }
                .thenBy { it.normalizedName }
        )
        .map { it.item }
}

private fun scoreSynonymPhrase(
    phraseWords: List<StemmedWord>,
    fields: List<IndexedField>,
): Float {
    var sum = 0f
    for (stemmed in phraseWords) {
        val score = bestScoreAcrossFields(stemmed.word, stemmed.stem, fields)
        if (score <= 0f) return 0f
        sum += score
    }
    return sum / phraseWords.size
}

private fun bestScoreAcrossFields(
    token: String,
    tokenStem: String,
    fields: List<IndexedField>,
): Float {
    var best = 0f
    for (field in fields) {
        val candidate = scoreWordsForToken(token, tokenStem, field)
        if (candidate > best) best = candidate
    }
    return best
}

private fun scoreWordsForToken(
    token: String,
    tokenStem: String,
    field: IndexedField,
): Float {
    val words = field.words
    if (words.isEmpty()) return 0f
    val stems = field.stems
    val fuzzyEligible = token.length >= FUZZY_MIN_TOKEN_LENGTH
    val substringEligible = field.substringMatchEnabled && token.length >= SUBSTRING_MIN_TOKEN_LENGTH
    var bestScore = 0f

    for (i in words.indices) {
        val word = words[i]
        if (word == token) {
            return field.weight * EXACT_WORD_SCORE + token.length * 0.02f
        }
        val candidate = when {
            tokenStem != token && (word == tokenStem || stems[i] == tokenStem) ->
                field.weight * STEMMED_WORD_SCORE + tokenStem.length * 0.02f
            field.prefixMatchEnabled && word.length > token.length && word.startsWith(token) ->
                field.weight * WORD_PREFIX_SCORE + token.length * 0.01f
            substringEligible && word.length > token.length && word.contains(token) ->
                field.weight * SUBSTRING_WORD_SCORE
            fuzzyEligible && isWithinOneEdit(word, token) ->
                field.weight * FUZZY_ONE_EDIT_SCORE
            else -> 0f
        }
        if (candidate > bestScore) bestScore = candidate
    }
    return bestScore
}

private fun isWordDelimiter(c: Char): Boolean =
    c == ' ' || c == '_' || c == '-' || c == '\t' || c == '\n'

private fun lightStem(token: String): String {
    val length = token.length
    if (length < 4) return token
    if (length >= 5 && token.endsWith("ies")) return token.substring(0, length - 3) + "y"
    if (length >= 5 && token.endsWith("ing")) return collapseDoubledConsonant(token.substring(0, length - 3))
    if (length >= 5 && token.endsWith("es")) return token.substring(0, length - 2)
    if (length >= 4 && token.endsWith("ed")) return collapseDoubledConsonant(token.substring(0, length - 2))
    if (length >= 4 && token.endsWith("s") && !token.endsWith("ss")) return token.substring(0, length - 1)
    return token
}

private fun collapseDoubledConsonant(stem: String): String {
    if (stem.length < 3) return stem
    val last = stem[stem.length - 1]
    val secondLast = stem[stem.length - 2]
    if (last != secondLast) return stem
    if (last == 'l' || last == 's' || last == 'z') return stem
    return stem.substring(0, stem.length - 1)
}

private fun isWithinOneEdit(a: String, b: String): Boolean {
    val la = a.length
    val lb = b.length
    if (la == lb) {
        var diffs = 0
        var index = 0
        while (index < la) {
            if (a[index] != b[index]) {
                diffs++
                if (diffs > 1) return false
            }
            index++
        }
        return true
    }
    if (abs(la - lb) != 1) return false
    val shorter = if (la < lb) a else b
    val longer = if (la < lb) b else a
    var indexShort = 0
    var indexLong = 0
    var seenSkip = false
    while (indexShort < shorter.length && indexLong < longer.length) {
        if (shorter[indexShort] != longer[indexLong]) {
            if (seenSkip) return false
            seenSkip = true
            indexLong++
        } else {
            indexShort++
            indexLong++
        }
    }
    return true
}
