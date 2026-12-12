package com.denser.june.presentation.components.pickers.emoji

import com.denser.june.core.utils.SearchTextUtils
import com.denser.june.presentation.utils.*

private const val FIELD_WEIGHT_NAME = 3.0f
private const val FIELD_WEIGHT_SLUG = 2.0f
private const val FIELD_WEIGHT_KEYWORDS = 1.5f
private const val FIELD_WEIGHT_CATEGORY = 0.8f

fun buildEmojiSearchDocuments(emojis: List<BundledEmoji>): List<SearchDocument<BundledEmoji>> =
    emojis.map { emoji ->
        SearchDocument(
            item = emoji,
            normalizedName = SearchTextUtils.normalizeSearchQuery(emoji.name),
            fields = listOf(
                IndexedField(
                    words = SearchTextUtils.tokenizeSearchWords(emoji.name, deduplicate = false),
                    weight = FIELD_WEIGHT_NAME,
                ),
                IndexedField(
                    words = SearchTextUtils.tokenizeSearchWords(emoji.slug, deduplicate = false),
                    weight = FIELD_WEIGHT_SLUG,
                ),
                IndexedField(
                    words = SearchTextUtils.tokenizeSearchWords(emoji.keywords, deduplicate = true),
                    weight = FIELD_WEIGHT_KEYWORDS,
                    prefixMatchEnabled = false,
                ),
                IndexedField(
                    words = SearchTextUtils.tokenizeSearchWords(emoji.category, deduplicate = true),
                    weight = FIELD_WEIGHT_CATEGORY,
                    prefixMatchEnabled = false,
                ),
            ),
        )
    }

fun searchEmojiDocuments(
    documents: List<SearchDocument<BundledEmoji>>,
    rawQuery: String,
    selectedCategoryKey: String = "",
): List<BundledEmoji> {
    val tokens = SearchTextUtils.tokenizeSearchWords(rawQuery, deduplicate = false)
    if (tokens.isEmpty()) {
        if (selectedCategoryKey.isEmpty()) return documents.map { it.item }
        return documents.asSequence().map { it.item }.filter { it.category == selectedCategoryKey }.toList()
    }
    return rankSearchDocuments(
        documents = documents,
        tokens = tokens,
        rawQuery = rawQuery,
    )
}

fun searchEmojiCorpus(
    corpus: SearchCorpus<BundledEmoji>,
    rawQuery: String,
    selectedCategoryKey: String = "",
): List<BundledEmoji> {
    val tokens = SearchTextUtils.tokenizeSearchWords(rawQuery, deduplicate = false)
    if (tokens.isEmpty()) {
        val documents = corpus.documents
        if (selectedCategoryKey.isEmpty()) return documents.map { it.item }
        return documents.asSequence().map { it.item }.filter { it.category == selectedCategoryKey }.toList()
    }
    return rankSearchCorpus(
        corpus = corpus,
        tokens = tokens,
        rawQuery = rawQuery,
    )
}

fun searchAndRankEmojis(
    emojis: List<BundledEmoji>,
    selectedCategoryKey: String,
    rawQuery: String,
): List<BundledEmoji> =
    searchEmojiDocuments(
        documents = buildEmojiSearchDocuments(emojis),
        rawQuery = rawQuery,
        selectedCategoryKey = selectedCategoryKey,
    )
