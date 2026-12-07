package com.denser.june.core.domain.preferences

interface EmojiPreferences {
    fun getRecentEmojis(): List<String>
    fun addRecentEmoji(emoji: String)
    fun removeRecentEmoji(emoji: String)
    fun getRecentIcons(): List<String>
    fun addRecentIcon(iconId: String)
    fun removeRecentIcon(iconId: String)
}
