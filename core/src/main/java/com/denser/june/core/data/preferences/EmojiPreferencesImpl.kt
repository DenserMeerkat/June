package com.denser.june.core.data.preferences

import android.content.Context
import com.denser.june.core.domain.preferences.EmojiPreferences
import org.json.JSONArray
import java.util.concurrent.ConcurrentHashMap

class EmojiPreferencesImpl(
    private val context: Context,
) : EmojiPreferences {

    private val listCache = ConcurrentHashMap<String, List<String>>()

    private companion object {
        const val PREFS_NAME = "emoji_prefs"
        const val KEY_RECENTS = "recent_emojis"
        const val KEY_RECENT_ICONS = "recent_icons"
        const val MAX_RECENTS = 30
    }

    override fun getRecentEmojis(): List<String> = getRecentList(KEY_RECENTS)

    override fun addRecentEmoji(emoji: String) {
        addToRecentList(KEY_RECENTS, emoji)
    }

    override fun removeRecentEmoji(emoji: String) {
        removeFromRecentList(KEY_RECENTS, emoji)
    }

    override fun getRecentIcons(): List<String> = getRecentList(KEY_RECENT_ICONS)

    override fun addRecentIcon(iconId: String) {
        addToRecentList(KEY_RECENT_ICONS, iconId)
    }

    override fun removeRecentIcon(iconId: String) {
        removeFromRecentList(KEY_RECENT_ICONS, iconId)
    }

    private fun removeFromRecentList(key: String, item: String) {
        val current = getRecentList(key).filter { it != item }
        saveRecentList(key, current)
    }

    private fun getRecentList(key: String): List<String> {
        listCache[key]?.let { return it }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(key, null)
        val parsed = if (raw == null) {
            emptyList()
        } else {
            runCatching {
                val jsonArray = JSONArray(raw)
                buildList(jsonArray.length()) {
                    for (i in 0 until jsonArray.length()) {
                        val item = jsonArray.optString(i)
                        if (!item.isNullOrEmpty()) add(item)
                    }
                }
            }.getOrDefault(emptyList())
        }
        listCache.putIfAbsent(key, parsed)
        return listCache[key] ?: parsed
    }

    private fun addToRecentList(key: String, item: String) {
        val prev = getRecentList(key)
        val current = ArrayList<String>(minOf(prev.size + 1, MAX_RECENTS)).apply {
            add(item)
            for (existing in prev) {
                if (existing != item && size < MAX_RECENTS) add(existing)
            }
        }
        saveRecentList(key, current)
    }

    private fun saveRecentList(key: String, items: List<String>) {
        listCache[key] = items
        val jsonArray = JSONArray()
        items.forEach { jsonArray.put(it) }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(key, jsonArray.toString())
            .apply()
    }
}
