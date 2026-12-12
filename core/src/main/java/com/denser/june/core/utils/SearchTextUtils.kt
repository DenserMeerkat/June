package com.denser.june.core.utils

import java.util.Locale
import kotlin.math.abs

object SearchTextUtils {
    private val MARKDOWN_CHECKBOX_REGEX = Regex("(?m)^\\s*[-*]\\s*\\[[xX ]\\]\\s*")
    private val MARKDOWN_LIST_PREFIX_REGEX = Regex("(?m)^\\s*(?:[-*+]|\\d+\\.)\\s+")
    private val MARKDOWN_HEADING_QUOTE_REGEX = Regex("(?m)^\\s*(?:#{1,6}|>)\\s*")
    private val MARKDOWN_SYNTAX_CHARS_REGEX = Regex("[*_~`]+")

    fun isWordDelimiter(c: Char): Boolean =
        c == ' ' || c == '_' || c == '-' || c == '\t' || c == '\n' || c == '\r' ||
            c == ',' || c == '.' || c == ';' || c == ':' || c == '/' || c == '\\' ||
            c == '(' || c == ')' || c == '[' || c == ']' || c == '{' || c == '}' ||
            c == '"' || c == '\'' || c == '!' || c == '?'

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

    fun lightStem(token: String): String {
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

    fun isWithinOneEdit(a: String, b: String): Boolean {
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

    fun stripMarkdownForSearch(markdown: String): String {
        if (markdown.isBlank()) return ""
        var hasBracket = false
        var hasListTrigger = false
        var hasHeadingOrQuote = false
        var hasSyntaxChars = false
        for (i in 0 until markdown.length) {
            when (markdown[i]) {
                '[' -> hasBracket = true
                '-', '+', '.' -> hasListTrigger = true
                '#', '>' -> hasHeadingOrQuote = true
                '*' -> {
                    hasListTrigger = true
                    hasSyntaxChars = true
                }
                '_', '~', '`' -> hasSyntaxChars = true
            }
        }
        if (!hasBracket && !hasListTrigger && !hasHeadingOrQuote && !hasSyntaxChars) {
            return markdown
        }

        var text = if (hasBracket && markdown.indexOf(']') != -1) {
            stripMarkdownLinksAndImagesLinear(markdown)
        } else {
            markdown
        }
        if (hasListTrigger) {
            text = MARKDOWN_CHECKBOX_REGEX.replace(text, "")
            text = MARKDOWN_LIST_PREFIX_REGEX.replace(text, "")
        }
        if (hasHeadingOrQuote) {
            text = MARKDOWN_HEADING_QUOTE_REGEX.replace(text, "")
        }
        if (hasSyntaxChars) {
            text = MARKDOWN_SYNTAX_CHARS_REGEX.replace(text, "")
        }
        return text
    }

    private fun stripMarkdownLinksAndImagesLinear(input: String): String {
        val len = input.length
        val out = StringBuilder(len)
        var i = 0
        while (i < len) {
            if (i + 3 < len && input[i] == '!' && input[i + 1] == '[' && input[i + 2] == '[') {
                val closeWiki = input.indexOf("]]", i + 3)
                if (closeWiki != -1) {
                    out.append(' ')
                    i = closeWiki + 2
                    continue
                }
            }
            val isImage = input[i] == '!' && i + 1 < len && input[i + 1] == '['
            if (isImage || input[i] == '[') {
                val labelStart = if (isImage) i + 2 else i + 1
                val closeBracket = input.indexOf(']', labelStart)
                if (closeBracket != -1 && closeBracket + 1 < len && input[closeBracket + 1] == '(') {
                    val closeParen = input.indexOf(')', closeBracket + 2)
                    if (closeParen != -1) {
                        val label = input.substring(labelStart, closeBracket)
                        out.append(label)
                        if (!isImage) {
                            val url = input.substring(closeBracket + 2, closeParen)
                            out.append(' ').append(url)
                        }
                        i = closeParen + 1
                        continue
                    }
                }
            }
            out.append(input[i])
            i++
        }
        return out.toString()
    }
}
