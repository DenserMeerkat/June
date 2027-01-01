package com.denser.june.core.domain.repository

import com.denser.june.core.data.database.journal.DeletedTagTombstone
import com.denser.june.core.domain.model.*
import com.denser.june.core.domain.model.enums.TagShape
import kotlinx.coroutines.flow.Flow

interface JournalRepository {
    fun getJournals(
        query: String? = null,
        isBookmarked: Boolean? = null,
        isDraft: Boolean? = null,
        hasLocation: Boolean? = null,
        hasSong: Boolean? = null,
        hasMedia: Boolean? = null,
        hasAudio: Boolean? = null
    ): Flow<List<Journal>>

    suspend fun getAllJournals(): List<Journal>
    suspend fun getAllJournalMetadata(): List<com.denser.june.core.data.database.journal.JournalMetadataEntity>
    suspend fun <R> runInTransaction(block: suspend () -> R): R
    suspend fun getJournalById(id: String): Journal?
    suspend fun getLatestJournal(): Journal?
    fun observePreviousJournalId(id: String, dateTime: Long, createdAt: Long, isLocked: Boolean): Flow<String?>
    fun observeNextJournalId(id: String, dateTime: Long, createdAt: Long, isLocked: Boolean): Flow<String?>
    fun getJournalsByDateRange(startDate: Long, endDate: Long): Flow<List<Journal>>
    fun getJournalsByMultipleTags(tags: List<String>): Flow<List<Journal>>
    fun getLockedJournals(): Flow<List<Journal>>
    fun getLockedJournalsCount(): Flow<Int>
    
    suspend fun insertJournal(journal: Journal): String
    suspend fun insertJournalsBatch(journals: List<Journal>)
    suspend fun softDeleteJournal(id: String)
    suspend fun restoreJournal(id: String)
    suspend fun hardDeleteJournal(id: String)
    suspend fun hardDeleteJournals(ids: List<String>, createTombstonesForSynced: Boolean = true)
    suspend fun deleteAllJournals()
    suspend fun emptyBin()
    suspend fun restoreAllJournals()
    suspend fun updateJournal(journal: Journal)
    suspend fun updateJournalsBatch(journals: List<Journal>)

    fun getDeletedJournals(): Flow<List<Journal>>
    suspend fun getJournalsToSync(threshold: Long): List<Journal>
    suspend fun getAllJournalsIncludeDeletedSync(): List<Journal>
    suspend fun getOldDeletedJournals(threshold: Long): List<Journal>
    
    suspend fun updateSyncStatus(id: String, cloudId: String, syncedAt: Long)
    suspend fun updateSyncStatusBatch(updates: List<com.denser.june.core.domain.model.SyncStatusUpdate>)
    suspend fun resetAllSyncStatuses()

    suspend fun getAllTombstones(): List<String>
    suspend fun deleteTombstone(id: String)

    fun getTagSuggestions(query: String): Flow<List<String>>
    fun getUniqueTags(): Flow<List<String>>
    fun getTagCounts(): Flow<Map<String, Int>>
    fun observeTags(): Flow<List<Tag>>
    fun observeTagMetadata(): Flow<List<Tag>>
    fun observeTag(name: String): Flow<Tag?>
    suspend fun getTagByName(name: String): Tag?
    suspend fun upsertTag(tag: Tag)
    suspend fun updateTagCustomization(
        name: String,
        displayName: String?,
        icon: String?,
        imageFileName: String?,
        shape: TagShape?
    )
    suspend fun upsertTagsFromSync(tags: List<Tag>)
    suspend fun getVisibleTagsSync(): List<Tag>
    suspend fun getAllTagImageFileNames(): Set<String>
    suspend fun getAllTagTombstones(): List<DeletedTagTombstone>
    suspend fun deleteTagTombstone(name: String)
    suspend fun deleteTagTombstones(names: List<String>)
    suspend fun deleteTagFromSync(name: String)
    suspend fun toggleBookmark(id: String)
    suspend fun toggleLock(id: String)
    suspend fun renameTag(oldName: String, newName: String)
    suspend fun deleteTag(tagName: String)

    fun observeHasUnsyncedJournals(threshold: Long): Flow<Boolean>
    suspend fun hasUnsyncedJournals(threshold: Long): Boolean
    fun observeHasTombstones(): Flow<Boolean>
    suspend fun hasTombstones(): Boolean
    fun observeMaxExplicitTagUpdatedAt(): Flow<Long>
    suspend fun getMaxExplicitTagUpdatedAt(): Long
    fun observeHasTagTombstones(): Flow<Boolean>
    suspend fun hasTagTombstones(): Boolean
}
