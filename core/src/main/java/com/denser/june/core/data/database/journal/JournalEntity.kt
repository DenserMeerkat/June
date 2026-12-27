package com.denser.june.core.data.database.journal

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverters
import com.denser.june.core.data.database.converters.JournalTypeConverters
import com.denser.june.core.domain.model.FontVariationConfig
import com.denser.june.core.domain.model.JournalAudio
import com.denser.june.core.domain.model.JournalLocation
import com.denser.june.core.domain.model.JournalTheme
import com.denser.june.core.domain.model.MediaLayoutBlock
import com.denser.june.core.domain.model.SongDetails

@Entity(tableName = "journals")
@TypeConverters(JournalTypeConverters::class)
data class JournalEntity(
    @PrimaryKey
    val id: String,
    val title: String,
    val content: String,
    val emoji: String? = null,
    val images: List<String> = emptyList(),
    val location: JournalLocation? = null,
    val locations: List<JournalLocation> = emptyList(),
    val songDetails: SongDetails? = null,
    val songs: List<SongDetails> = emptyList(),
    val audios: List<JournalAudio> = emptyList(),
    val mediaLayout: List<MediaLayoutBlock>? = null,
    val tags: List<String> = emptyList(),
    val createdAt: Long = 0,
    val updatedAt: Long? = null,
    val dateTime: Long,
    val isBookmarked: Boolean = false,
    val isArchived: Boolean = false,
    val isDraft: Boolean = true,
    val isLocked: Boolean = false,
    val theme: JournalTheme? = null,
    val font: String? = null,
    val fontVariation: FontVariationConfig? = null,
    val deletedAt: Long? = null,
    val syncedAt: Long? = null,
    val cloudId: String? = null,
)