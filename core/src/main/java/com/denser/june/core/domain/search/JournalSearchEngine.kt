package com.denser.june.core.domain.search

import com.denser.june.core.domain.model.Journal
import com.denser.june.core.domain.model.Tag
import com.denser.june.core.media.exif.MediaMetadataReader
import com.denser.june.core.utils.SearchTextUtils
import com.denser.june.core.utils.TagUtils
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object JournalSearchEngine {

    const val MAX_QUERY_LENGTH = 200
    const val MAX_QUERY_TOKENS = 16
    const val MAX_FUZZY_TOKEN_LENGTH = 32
    const val MAX_SUGGESTION_QUERY_LENGTH = 80

    private val WHITESPACE_RUN_REGEX = Regex("\\s+")

    private val FULL_MONTH_FORMATTER = DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH)
    private val SHORT_MONTH_FORMATTER = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)
    private val FULL_WEEKDAY_FORMATTER = DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)
    private val SHORT_WEEKDAY_FORMATTER = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)
    private val ISO_DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT)

    @Volatile
    private var cachedDefaultMonthFormatter: Pair<Locale, DateTimeFormatter>? = null

    private fun defaultLocaleMonthFormatter(locale: Locale): DateTimeFormatter {
        val existing = cachedDefaultMonthFormatter
        if (existing != null && existing.first == locale) return existing.second
        val created = DateTimeFormatter.ofPattern("MMMM", locale)
        cachedDefaultMonthFormatter = locale to created
        return created
    }

    private val FILTER_INTENT_KEYWORDS: Map<SearchToggle, List<String>> = mapOf(
        SearchToggle.BOOKMARKED to listOf("bookmarked", "bookmark", "starred", "favorite", "favorites"),
        SearchToggle.DRAFT to listOf("drafts", "draft", "unfinished"),
        SearchToggle.AUDIO to listOf("audios", "audio", "voice", "recording", "recordings", "memo", "mic"),
        SearchToggle.MUSIC to listOf("music", "song", "songs", "track", "tracks", "spotify"),
        SearchToggle.PHOTOS to listOf("photos", "photo", "pictures", "picture", "images", "image", "media", "gallery"),
        SearchToggle.VIDEOS to listOf("videos", "video", "clips", "clip"),
        SearchToggle.LOCATION to listOf("location", "locations", "place", "places", "map"),
        SearchToggle.HAS_EMOJI to listOf("emojis", "emoji", "mood", "moods"),
        SearchToggle.SYNCED to listOf("synced", "cloud"),
        SearchToggle.LOCAL_ONLY to listOf("local")
    )

    fun filterKeywords(type: SearchToggle): List<String> =
        FILTER_INTENT_KEYWORDS[type].orEmpty()

    fun filterAndSearch(
        journals: List<Journal>,
        query: String,
        filters: JournalSearchFilters,
        tagsByName: Map<String, Tag>,
        emojiMetadataLookup: (String) -> EmojiSearchMetadata? = { null },
        zoneId: ZoneId = ZoneId.systemDefault(),
        today: LocalDate = LocalDate.now(zoneId)
    ): List<Journal> {
        val trimmedQuery = query.trim().take(MAX_QUERY_LENGTH)
        val hasQuery = trimmedQuery.isNotEmpty()
        if (!hasQuery && filters.isEmpty) return journals

        val (startMillis, endMillis) = filters.resolveDateBoundsMillis(zoneId = zoneId, today = today)
        val queryTokens = if (hasQuery) tokenizeQueryPreservingChars(trimmedQuery) else emptyList()
        val rawLowerQuery = trimmedQuery.lowercase(Locale.ROOT)
        val defaultLocale = Locale.getDefault()
        val localMonthFormatter = defaultLocaleMonthFormatter(defaultLocale)

        return journals.filter { journal ->
            matchesFilters(
                journal = journal,
                filters = filters,
                startMillis = startMillis,
                endMillis = endMillis
            ) && (!hasQuery || matchesQuery(
                journal = journal,
                queryTokens = queryTokens,
                rawLowerQuery = rawLowerQuery,
                tagsByName = tagsByName,
                emojiMetadataLookup = emojiMetadataLookup,
                zoneId = zoneId,
                localMonthFormatter = localMonthFormatter
            ))
        }
    }

    fun matchesFilters(
        journal: Journal,
        filters: JournalSearchFilters,
        startMillis: Long?,
        endMillis: Long?
    ): Boolean {
        if (filters.isBookmarked && !journal.isBookmarked) return false
        if (filters.isDraft && !journal.isDraft) return false
        if (filters.hasPhotos && journal.images.none { MediaMetadataReader.isPhotoPath(it) }) return false
        if (filters.hasVideos && journal.images.none { MediaMetadataReader.isVideoPath(it) }) return false

        if (filters.hasAudio && journal.audios.isEmpty()) return false
        if (filters.hasMusic && journal.songDetails == null) return false
        if (filters.hasLocation && journal.location == null) return false

        if (filters.selectedEmojis.isNotEmpty()) {
            if (journal.emoji == null || journal.emoji !in filters.selectedEmojis) return false
        } else if (filters.hasEmoji && journal.emoji.isNullOrBlank()) {
            return false
        }

        if (filters.selectedTags.isNotEmpty() && !filters.selectedTags.all { it in journal.tags }) {
            return false
        }

        when (filters.syncFilter) {
            SyncFilter.ALL -> Unit
            SyncFilter.SYNCED_ONLY -> if (!journal.isSynced) return false
            SyncFilter.LOCAL_ONLY -> if (journal.isSynced) return false
        }

        if (startMillis != null && journal.dateTime < startMillis) return false
        if (endMillis != null && journal.dateTime > endMillis) return false

        return true
    }

    private fun matchesQuery(
        journal: Journal,
        queryTokens: List<String>,
        rawLowerQuery: String,
        tagsByName: Map<String, Tag>,
        emojiMetadataLookup: (String) -> EmojiSearchMetadata?,
        zoneId: ZoneId,
        localMonthFormatter: DateTimeFormatter
    ): Boolean {
        val lowerSegments = collectLowerSegments(
            journal = journal,
            tagsByName = tagsByName,
            emojiMetadataLookup = emojiMetadataLookup,
            zoneId = zoneId,
            localMonthFormatter = localMonthFormatter
        )
        if (lowerSegments.isEmpty()) return false

        if (queryTokens.isEmpty()) {
            return lowerSegments.any { it.contains(rawLowerQuery) }
        }

        var unresolvedTokens: MutableList<String>? = null
        for (token in queryTokens) {
            val cleanToken = token.removePrefix("@").removePrefix("#")
            val directHit = lowerSegments.any { it.contains(token) } ||
                (cleanToken.isNotEmpty() && cleanToken != token && lowerSegments.any { it.contains(cleanToken) })
            if (!directHit) {
                if (cleanToken.isEmpty()) return false
                val list = unresolvedTokens ?: ArrayList<String>(queryTokens.size).also { unresolvedTokens = it }
                list.add(cleanToken)
            }
        }
        val remaining = unresolvedTokens ?: return true

        val docWords = SearchTextUtils.tokenizeSearchWords(lowerSegments, deduplicate = true)
        var docStems: List<String>? = null

        for (cleanToken in remaining) {
            val tokenStem = SearchTextUtils.lightStem(cleanToken)
            val stems = if (tokenStem != cleanToken) {
                docStems ?: docWords.map { SearchTextUtils.lightStem(it) }.also { docStems = it }
            } else {
                null
            }
            if (!matchesWordList(cleanToken, tokenStem, docWords, stems)) return false
        }
        return true
    }

    internal fun matchesWordList(
        cleanToken: String,
        tokenStem: String,
        docWords: List<String>,
        docStems: List<String>?
    ): Boolean {
        val fuzzyEligible = cleanToken.length in 5..MAX_FUZZY_TOKEN_LENGTH
        for (i in docWords.indices) {
            val word = docWords[i]
            if (word == cleanToken) return true
            if (cleanToken.length >= 2 && word.startsWith(cleanToken)) return true
            if (docStems != null && (word == tokenStem || docStems[i] == tokenStem)) return true
            if (cleanToken.length >= 3 && word.contains(cleanToken)) return true
            if (fuzzyEligible && SearchTextUtils.isWithinOneEdit(word, cleanToken)) return true
        }
        return false
    }

    internal fun collectLowerSegments(
        journal: Journal,
        tagsByName: Map<String, Tag>,
        emojiMetadataLookup: (String) -> EmojiSearchMetadata?,
        zoneId: ZoneId,
        localMonthFormatter: DateTimeFormatter = defaultLocaleMonthFormatter(Locale.getDefault())
    ): List<String> {
        val segments = ArrayList<String>(16)

        if (journal.title.isNotBlank()) {
            segments.add(journal.title.lowercase(Locale.ROOT))
        }
        if (journal.content.isNotBlank()) {
            val cleaned = SearchTextUtils.stripMarkdownForSearch(journal.content)
            if (cleaned.isNotBlank()) segments.add(cleaned.lowercase(Locale.ROOT))
        }

        journal.emoji?.takeIf { it.isNotBlank() }?.let { emoji ->
            segments.add(emoji.lowercase(Locale.ROOT))
            val meta = emojiMetadataLookup(emoji)
            if (meta != null) {
                segments.add(meta.name.lowercase(Locale.ROOT))
                segments.add(meta.slug.replace('_', ' ').lowercase(Locale.ROOT))
                for (kw in meta.keywords) {
                    if (kw.isNotEmpty()) segments.add(kw.lowercase(Locale.ROOT))
                }
            } else {
                fallbackMoodKeywords(emoji)?.let { segments.add(it) }
            }
        }

        journal.tags.forEach { tagName ->
            segments.add(tagName.lowercase(Locale.ROOT))
            val clean = TagUtils.getCleanTagName(tagName)
            if (clean.isNotBlank()) {
                val cleanLower = clean.lowercase(Locale.ROOT)
                segments.add(cleanLower)
                val spaced = cleanLower.replace('_', ' ').replace('-', ' ')
                if (spaced != cleanLower) segments.add(spaced)
            }
            tagsByName[tagName]?.displayName?.takeIf { it.isNotBlank() }?.let {
                segments.add(it.lowercase(Locale.ROOT))
            }
        }

        journal.location?.let { loc ->
            loc.name?.takeIf { it.isNotBlank() }?.let { segments.add(it.lowercase(Locale.ROOT)) }
            loc.address?.takeIf { it.isNotBlank() }?.let { segments.add(it.lowercase(Locale.ROOT)) }
            loc.locality?.takeIf { it.isNotBlank() }?.let { segments.add(it.lowercase(Locale.ROOT)) }
        }

        journal.songDetails?.let { song ->
            if (song.title.isNotBlank()) segments.add(song.title.lowercase(Locale.ROOT))
            if (song.artistName.isNotBlank()) segments.add(song.artistName.lowercase(Locale.ROOT))
            song.albumName?.takeIf { it.isNotBlank() }?.let { segments.add(it.lowercase(Locale.ROOT)) }
            song.genre?.takeIf { it.isNotBlank() }?.let { segments.add(it.lowercase(Locale.ROOT)) }
            if (song.sourceType.name == "LOCAL_FILE") {
                segments.add("local audio")
            }
            val links = song.links
            if (!links.spotify.isNullOrBlank()) segments.add("spotify")
            if (!links.appleMusic.isNullOrBlank()) segments.add("apple music")
            if (!links.youtubeMusic.isNullOrBlank()) segments.add("youtube music")
            if (!links.youtube.isNullOrBlank()) segments.add("youtube")
            if (!links.amazonMusic.isNullOrBlank()) segments.add("amazon music")
            if (!links.deezer.isNullOrBlank()) segments.add("deezer")
            if (!links.tidal.isNullOrBlank()) segments.add("tidal")
            if (!links.soundcloud.isNullOrBlank()) segments.add("soundcloud")
        }

        journal.audios.forEach { audio ->
            audio.title?.takeIf { it.isNotBlank() }?.let { segments.add(it.lowercase(Locale.ROOT)) }
            if (audio.format.isNotBlank()) segments.add(audio.format.lowercase(Locale.ROOT))
        }

        journal.font?.takeIf { it.isNotBlank() }?.let { fontName ->
            segments.add(fontName.lowercase(Locale.ROOT))
        }

        val zoned = Instant.ofEpochMilli(journal.dateTime).atZone(zoneId)
        val engMonth = FULL_MONTH_FORMATTER.format(zoned).lowercase(Locale.ROOT)
        segments.add(engMonth)
        segments.add(SHORT_MONTH_FORMATTER.format(zoned).lowercase(Locale.ROOT))
        segments.add(zoned.year.toString())
        segments.add(zoned.dayOfMonth.toString())
        segments.add(FULL_WEEKDAY_FORMATTER.format(zoned).lowercase(Locale.ROOT))
        segments.add(SHORT_WEEKDAY_FORMATTER.format(zoned).lowercase(Locale.ROOT))
        segments.add(ISO_DATE_FORMATTER.format(zoned))

        val defaultLocaleMonth = localMonthFormatter.format(zoned).lowercase(Locale.ROOT)
        if (defaultLocaleMonth != engMonth) {
            segments.add(defaultLocaleMonth)
        }

        return segments
    }

    internal fun tokenizeQueryPreservingChars(rawQuery: String): List<String> {
        val parts = rawQuery.trim().split(WHITESPACE_RUN_REGEX)
        val result = ArrayList<String>(minOf(parts.size, MAX_QUERY_TOKENS))
        for (part in parts) {
            if (part.isEmpty()) continue
            val cleaned = part.lowercase(Locale.ROOT).trim(',', ';', '.', '(', ')')
            if (cleaned.isNotEmpty()) {
                result.add(cleaned)
                if (result.size >= MAX_QUERY_TOKENS) break
            }
        }
        return result
    }

    private fun fallbackMoodKeywords(emoji: String): String? = when (emoji) {
        "😭" -> "awful terrible depressed crying sad"
        "😡" -> "angry mad furious frustrated"
        "😰" -> "anxious nervous stressed worried"
        "😔" -> "sad down lonely unhappy"
        "😴" -> "tired exhausted sleepy drained"
        "🤒" -> "sick ill unwell fever"
        "😐" -> "meh okay fine neutral"
        "😌" -> "calm peaceful relaxed chill"
        "🎯" -> "productive focused accomplished"
        "🥰" -> "grateful blessed loved thankful"
        "🤩" -> "rad awesome excited ecstatic great"
        "😊", "😄", "🙂" -> "good happy content cheerful smile"
        "☀️" -> "clear sunny sun"
        "🌧️" -> "rain drizzle shower"
        "⛈️" -> "thunder storm lightning"
        "❄️" -> "snow blizzard"
        "🌫️" -> "fog mist haze"
        "⛅" -> "cloud overcast"
        "💨" -> "wind breezy"
        else -> null
    }

    fun computeSmartSuggestions(
        query: String,
        currentFilters: JournalSearchFilters,
        allTags: List<Tag>,
        usedEmojis: List<UsedEmojiStat>,
        emojiMetadataLookup: (String) -> EmojiSearchMetadata? = { null },
        isSyncEnabled: Boolean = false,
        maxSuggestions: Int = 6
    ): List<SearchSuggestion> {
        val trimmed = query.trim().take(MAX_SUGGESTION_QUERY_LENGTH)
        if (trimmed.length < 2 && !trimmed.startsWith("@") && !trimmed.startsWith("#")) {
            return emptyList()
        }

        val suggestions = ArrayList<SearchSuggestion>(maxSuggestions)
        val lowerQuery = trimmed.lowercase(Locale.ROOT)
        val queryTokens = tokenizeQueryPreservingChars(trimmed)

        for ((toggleType, keywords) in FILTER_INTENT_KEYWORDS) {
            if (!isFilterSuggestionApplicable(toggleType, currentFilters, isSyncEnabled)) continue

            val matchedKeyword = keywords.firstOrNull { kw ->
                queryTokens.any { token ->
                    token.length >= 3 && (kw == token || kw.startsWith(token))
                }
            }
            if (matchedKeyword != null) {
                val matchedSpan = findOriginalTokenSpan(trimmed, matchedKeyword) ?: continue
                suggestions.add(SearchSuggestion.Filter(toggleType, matchedSpan))
            }
        }

        val cleanQuery = TagUtils.getCleanTagName(lowerQuery).replace('_', ' ')
        val matchingTags = allTags
            .asSequence()
            .filter { it.name !in currentFilters.selectedTags }
            .mapNotNull { tag ->
                val cleanTag = tag.cleanName.replace('_', ' ').lowercase(Locale.ROOT)
                val displayLower = tag.displayName?.lowercase(Locale.ROOT)
                val nameLower = tag.name.lowercase(Locale.ROOT)

                val score = when {
                    nameLower == lowerQuery || cleanTag == cleanQuery || displayLower == cleanQuery -> 3
                    nameLower.startsWith(lowerQuery) || cleanTag.startsWith(cleanQuery) ||
                        displayLower?.startsWith(cleanQuery) == true -> 2
                    cleanQuery.length >= 2 && (
                        cleanTag.contains(cleanQuery) ||
                            displayLower?.contains(cleanQuery) == true ||
                            queryTokens.any { token ->
                                token.length >= 3 && (cleanTag == token || displayLower == token)
                            }
                        ) -> 1
                    else -> 0
                }
                if (score > 0) tag to score else null
            }
            .sortedWith(
                compareByDescending<Pair<Tag, Int>> { it.second }
                    .thenByDescending { it.first.entryCount }
                    .thenBy { it.first.effectiveLabel.lowercase(Locale.ROOT) }
            )
            .take(4)
            .map { (tag, _) ->
                val span = findTagMatchedSpan(trimmed, tag, queryTokens) ?: trimmed
                SearchSuggestion.Tag(tagName = tag.name, matchedSpan = span)
            }
        suggestions.addAll(matchingTags)

        if (lowerQuery.length >= 3) {
            val matchingEmojis = usedEmojis
                .asSequence()
                .filter { it.emoji !in currentFilters.selectedEmojis }
                .mapNotNull { stat ->
                    val meta = emojiMetadataLookup(stat.emoji) ?: return@mapNotNull null
                    val nameLower = meta.name.lowercase(Locale.ROOT)
                    val matched = nameLower == lowerQuery ||
                        meta.keywords.any { kw -> kw.equals(lowerQuery, ignoreCase = true) } ||
                        queryTokens.any { token ->
                            token.length >= 3 && (
                                nameLower.contains(token) ||
                                    meta.keywords.any { kw -> kw.equals(token, ignoreCase = true) }
                                )
                        }
                    if (matched) stat to meta else null
                }
                .take(2)
                .map { (stat, meta) ->
                    SearchSuggestion.Emoji(
                        emoji = stat.emoji,
                        label = meta.name,
                        matchedSpan = findEmojiMatchedSpan(trimmed, queryTokens, meta)
                    )
                }
            suggestions.addAll(matchingEmojis)
        }

        return suggestions.take(maxSuggestions)
    }

    private fun isFilterSuggestionApplicable(
        type: SearchToggle,
        filters: JournalSearchFilters,
        isSyncEnabled: Boolean
    ): Boolean {
        if (type.isSyncOnly && !isSyncEnabled) return false
        return !filters.isToggleActive(type)
    }

    private fun findOriginalTokenSpan(query: String, targetKeyword: String): String? {
        val tokens = query.trim().split(WHITESPACE_RUN_REGEX)
        return tokens.firstOrNull { raw ->
            val lower = raw.lowercase(Locale.ROOT)
            lower.length >= 3 && (targetKeyword == lower || targetKeyword.startsWith(lower))
        }
    }

    private fun findTagMatchedSpan(query: String, tag: Tag, queryTokens: List<String>): String? {
        val cleanQuery = TagUtils.getCleanTagName(query.trim()).replace('_', ' ').lowercase(Locale.ROOT)
        val cleanTag = tag.cleanName.replace('_', ' ').lowercase(Locale.ROOT)
        val displayLower = tag.displayName?.lowercase(Locale.ROOT)
        if (cleanTag.contains(cleanQuery) || displayLower?.contains(cleanQuery) == true ||
            tag.name.lowercase(Locale.ROOT).startsWith(query.trim().lowercase(Locale.ROOT))
        ) {
            return query.trim()
        }
        val matchedToken = queryTokens.firstOrNull { token ->
            token.length >= 3 && (cleanTag == token || displayLower == token)
        }
        return matchedToken
    }

    private fun findEmojiMatchedSpan(
        query: String,
        queryTokens: List<String>,
        meta: EmojiSearchMetadata
    ): String {
        val nameLower = meta.name.lowercase(Locale.ROOT)
        val trimmedLower = query.trim().lowercase(Locale.ROOT)
        if (nameLower == trimmedLower || meta.keywords.any { it.equals(trimmedLower, ignoreCase = true) }) {
            return query.trim()
        }
        return queryTokens.firstOrNull { token ->
            token.length >= 3 && (nameLower.contains(token) || meta.keywords.any { it.equals(token, ignoreCase = true) })
        } ?: query.trim()
    }

    fun stripMatchedQuerySpan(query: String, matchedSpan: String): String {
        if (matchedSpan.isBlank()) return query.trim()
        val idx = query.indexOf(matchedSpan, ignoreCase = true)
        if (idx == -1) return query.trim()
        val before = query.substring(0, idx)
        val after = query.substring(idx + matchedSpan.length)
        return "$before $after".replace(WHITESPACE_RUN_REGEX, " ").trim()
    }
}
