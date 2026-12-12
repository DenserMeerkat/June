package com.denser.june.presentation.components.pickers.icon

import com.denser.june.core.utils.SearchTextUtils
import com.denser.june.presentation.utils.*
import kotlin.math.ln

private const val FIELD_WEIGHT_NAME = 3.0f
private const val FIELD_WEIGHT_ID = 2.4f
private const val FIELD_WEIGHT_KEYWORDS = 1.8f
private const val FIELD_WEIGHT_CATEGORY = 1.0f
private const val POPULARITY_BOOST_SCALE = 0.2f
private const val OFF_VARIANT_PENALTY = -1.2f

private val OFF_QUERY_TOKENS = setOf("off", "disable", "disabled", "no", "hide", "mute", "muted", "silent")

val ICON_SYNONYMS: Map<String, List<String>> = mapOf(
    "happy" to listOf("smile", "satisfied", "mood", "joy", "cheerful"),
    "sad" to listOf("dissatisfied", "mood", "unhappy"),
    "love" to listOf("favorite", "heart", "affection", "romance"),
    "money" to listOf("wallet", "savings", "payments", "currency", "bank", "attach_money"),
    "budget" to listOf("wallet", "savings", "receipt", "payments", "calculate"),
    "journal" to listOf("diary", "book", "stories", "notes", "edit"),
    "diary" to listOf("auto_stories", "menu_book", "journal", "notes"),
    "write" to listOf("edit", "draw", "notes", "article", "pen"),
    "read" to listOf("book", "library", "stories", "newspaper"),
    "chill" to listOf("spa", "self_improvement", "weekend", "relax", "coffee"),
    "relax" to listOf("spa", "self_improvement", "weekend", "calm", "meditation"),
    "workout" to listOf("fitness", "exercise", "gym", "barbell", "run"),
    "gym" to listOf("fitness", "exercise", "weight", "barbell"),
    "vacation" to listOf("travel", "flight", "beach", "luggage", "hotel"),
    "holiday" to listOf("travel", "celebration", "beach", "flight"),
    "trip" to listOf("travel", "flight", "luggage", "explore", "car"),
    "party" to listOf("celebration", "cake", "nightlife", "bar"),
    "birthday" to listOf("cake", "celebration", "gift", "party"),
    "nature" to listOf("forest", "park", "eco", "landscape", "florist"),
    "study" to listOf("school", "book", "library", "science", "graduation"),
    "doctor" to listOf("medical", "hospital", "medication", "healing", "stethoscope"),
    "sick" to listOf("medical", "hospital", "medication", "thermometer"),
    "pet" to listOf("pets", "dog", "cat", "animal", "cruelty_free"),
    "goal" to listOf("target", "flag", "trophy", "star", "checklist"),
    "idea" to listOf("lightbulb", "psychology", "tips", "creative"),
    "dream" to listOf("bedtime", "nightlight", "moon", "sleep", "stars"),
    "morning" to listOf("sunny", "twilight", "cafe", "breakfast", "alarm"),
    "night" to listOf("dark_mode", "bedtime", "nightlight", "moon"),
    "friend" to listOf("person", "group", "diversity", "people", "handshake"),
    "family" to listOf("family_restroom", "home", "cottage", "child", "diversity"),
    "food" to listOf("restaurant", "dining", "cafe", "bakery", "kitchen", "ramen"),
    "drink" to listOf("local_cafe", "local_bar", "wine", "water", "coffee"),
    "music" to listOf("music_note", "headphones", "piano", "album", "mic"),
    "photo" to listOf("photo_camera", "image", "panorama", "portrait"),
    "office" to listOf("work", "business", "desk", "domain", "meeting"),
)

fun buildIconSearchDocuments(icons: List<BundledIcon>): List<SearchDocument<BundledIcon>> =
    icons.map { icon ->
        val resolvedCategoryKey = IconCategory.resolveCategory(icon).key
        SearchDocument(
            item = icon,
            normalizedName = SearchTextUtils.normalizeSearchQuery(icon.name),
            fields = listOf(
                IndexedField(
                    words = SearchTextUtils.tokenizeSearchWords(icon.name, deduplicate = false),
                    weight = FIELD_WEIGHT_NAME,
                ),
                IndexedField(
                    words = SearchTextUtils.tokenizeSearchWords(icon.id, deduplicate = false),
                    weight = FIELD_WEIGHT_ID,
                ),
                IndexedField(
                    words = SearchTextUtils.tokenizeSearchWords(icon.keywords, deduplicate = true),
                    weight = FIELD_WEIGHT_KEYWORDS,
                    prefixMatchEnabled = true,
                    substringMatchEnabled = false,
                ),
                IndexedField(
                    words = SearchTextUtils.tokenizeSearchWords(listOf(icon.category, resolvedCategoryKey), deduplicate = true),
                    weight = FIELD_WEIGHT_CATEGORY,
                    prefixMatchEnabled = true,
                ),
            ),
            priority = icon.popularity + if (icon.isStarter) 10_000 else 0,
            baseBoost = ln(1f + icon.popularity.coerceAtLeast(0).toFloat()) * POPULARITY_BOOST_SCALE,
        )
    }

fun searchIconDocuments(
    documents: List<SearchDocument<BundledIcon>>,
    rawQuery: String,
    selectedCategoryKey: String = "",
): List<BundledIcon> {
    val tokens = SearchTextUtils.tokenizeSearchWords(rawQuery, deduplicate = false)
    if (tokens.isEmpty()) {
        if (selectedCategoryKey.isEmpty()) return documents.map { it.item }
        return documents
            .asSequence()
            .map { it.item }
            .filter { IconCategory.resolveCategory(it).key == selectedCategoryKey }
            .toList()
    }
    return rankSearchDocuments(
        documents = documents,
        tokens = tokens,
        rawQuery = rawQuery,
        synonyms = ICON_SYNONYMS,
        extractDynamicBoost = { icon, queryTokens ->
            if (icon.id.endsWith("_off") && queryTokens.none { it in OFF_QUERY_TOKENS }) {
                OFF_VARIANT_PENALTY
            } else {
                0f
            }
        },
    )
}

fun searchIconCorpus(
    corpus: SearchCorpus<BundledIcon>,
    rawQuery: String,
    selectedCategoryKey: String = "",
): List<BundledIcon> {
    val tokens = SearchTextUtils.tokenizeSearchWords(rawQuery, deduplicate = false)
    if (tokens.isEmpty()) {
        val documents = corpus.documents
        if (selectedCategoryKey.isEmpty()) return documents.map { it.item }
        return documents
            .asSequence()
            .map { it.item }
            .filter { IconCategory.resolveCategory(it).key == selectedCategoryKey }
            .toList()
    }
    return rankSearchCorpus(
        corpus = corpus,
        tokens = tokens,
        rawQuery = rawQuery,
        synonyms = ICON_SYNONYMS,
        extractDynamicBoost = { icon, queryTokens ->
            if (icon.id.endsWith("_off") && queryTokens.none { it in OFF_QUERY_TOKENS }) {
                OFF_VARIANT_PENALTY
            } else {
                0f
            }
        },
    )
}

fun searchAndRankIcons(
    icons: List<BundledIcon>,
    selectedCategoryKey: String,
    rawQuery: String,
): List<BundledIcon> =
    searchIconDocuments(
        documents = buildIconSearchDocuments(icons),
        rawQuery = rawQuery,
        selectedCategoryKey = selectedCategoryKey,
    )
