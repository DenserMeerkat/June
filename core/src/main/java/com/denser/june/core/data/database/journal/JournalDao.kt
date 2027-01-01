package com.denser.june.core.data.database.journal

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.denser.june.core.domain.model.SyncStatusUpdate
import kotlinx.coroutines.flow.Flow

@Dao
interface JournalDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertJournal(journal: JournalEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertJournals(journals: List<JournalEntity>)

    @Update
    suspend fun updateJournal(journal: JournalEntity)

    @Update
    suspend fun updateJournals(journals: List<JournalEntity>)

    @Query("DELETE FROM journals WHERE id = :id")
    suspend fun deleteJournal(id: String)

    @Query("DELETE FROM journals")
    suspend fun deleteAllJournals()

    @Query("SELECT * FROM journals WHERE deletedAt IS NULL AND isLocked = 0 ORDER BY dateTime DESC, createdAt DESC")
    fun getAllJournals(): Flow<List<JournalEntity>>

    @Query("SELECT * FROM journals WHERE deletedAt IS NULL AND isLocked = 0 ORDER BY dateTime DESC, createdAt DESC")
    suspend fun getAllJournalsSync(): List<JournalEntity>

    @Query("SELECT * FROM journals ORDER BY dateTime DESC, createdAt DESC")
    suspend fun getAllJournalsIncludeDeletedSync(): List<JournalEntity>

    @Query("SELECT id, dateTime, title, createdAt, updatedAt, deletedAt, syncedAt, cloudId FROM journals")
    suspend fun getAllJournalMetadata(): List<JournalMetadataEntity>

    @Query("SELECT * FROM journals WHERE id = :id")
    suspend fun getJournalById(id: String): JournalEntity?

    @Query("SELECT * FROM journals WHERE deletedAt IS NULL ORDER BY dateTime DESC, createdAt DESC LIMIT 1")
    suspend fun getLatestJournal(): JournalEntity?

    @Query("""
        SELECT id FROM journals
        WHERE deletedAt IS NULL AND isDraft = 0 AND isLocked = :isLocked
          AND (
            dateTime < :dateTime
            OR (dateTime = :dateTime AND createdAt < :createdAt)
            OR (dateTime = :dateTime AND createdAt = :createdAt AND id < :id)
          )
        ORDER BY dateTime DESC, createdAt DESC, id DESC
        LIMIT 1
    """)
    fun observePreviousJournalId(id: String, dateTime: Long, createdAt: Long, isLocked: Boolean): Flow<String?>

    @Query("""
        SELECT id FROM journals
        WHERE deletedAt IS NULL AND isDraft = 0 AND isLocked = :isLocked
          AND (
            dateTime > :dateTime
            OR (dateTime = :dateTime AND createdAt > :createdAt)
            OR (dateTime = :dateTime AND createdAt = :createdAt AND id > :id)
          )
        ORDER BY dateTime ASC, createdAt ASC, id ASC
        LIMIT 1
    """)
    fun observeNextJournalId(id: String, dateTime: Long, createdAt: Long, isLocked: Boolean): Flow<String?>

    @Query("SELECT * FROM journals WHERE deletedAt IS NULL AND isLocked = 0 AND title LIKE '%' || :query || '%' ")
    fun searchJournal(query: String): Flow<List<JournalEntity>>

    @Query(""" SELECT * FROM journals WHERE deletedAt IS NULL AND isLocked = 0 AND dateTime >= :startDate AND dateTime <= :endDate ORDER BY dateTime DESC, createdAt DESC """)
    fun getJournalsByDateRange(startDate: Long, endDate: Long): Flow<List<JournalEntity>>

    @Query("""
        SELECT * FROM journals 
        WHERE (
            :query IS NULL OR :query = '' OR
            title LIKE '%' || :query || '%' OR 
            content LIKE '%' || :query || '%' OR
            id IN (
                SELECT ref.id 
                FROM journal_tag_cross_ref ref 
                LEFT JOIN tags t ON ref.tagName = t.name
                WHERE ref.tagName LIKE '%' || :query || '%'
                   OR t.displayName LIKE '%' || :query || '%'
            ) OR
        (
            (CASE strftime('%m', dateTime / 1000, 'unixepoch')
                WHEN '01' THEN 'January' WHEN '02' THEN 'February' WHEN '03' THEN 'March'
                WHEN '04' THEN 'April'   WHEN '05' THEN 'May'      WHEN '06' THEN 'June'
                WHEN '07' THEN 'July'    WHEN '08' THEN 'August'   WHEN '09' THEN 'September'
                WHEN '10' THEN 'October' WHEN '11' THEN 'November' WHEN '12' THEN 'December'
            END LIKE '%' || REPLACE(:query, ',', '') || '%')
            OR
            (strftime('%Y', dateTime / 1000, 'unixepoch') LIKE '%' || REPLACE(:query, ',', '') || '%')
            OR
            (strftime('%d', dateTime / 1000, 'unixepoch') LIKE '%' || REPLACE(:query, ',', '') || '%')
        ) OR
        
            (location LIKE '%"name":"%' || :query || '%') OR
            (location LIKE '%"address":"%' || :query || '%') OR
            (location LIKE '%"locality":"%' || :query || '%') OR
            (songDetails LIKE '%"title":"%' || :query || '%') OR
            (songDetails LIKE '%"artistName":"%' || :query || '%')
        )
        AND (:isBookmarked IS NULL OR isBookmarked = :isBookmarked)
        AND (:isDraft IS NULL OR isDraft = :isDraft)
        
        AND (:hasMedia IS NULL OR (:hasMedia = 1 AND images != '[]') OR (:hasMedia = 0 AND images = '[]'))
        
        AND (:hasLocation IS NULL OR (:hasLocation = 1 AND location IS NOT NULL) OR (:hasLocation = 0 AND location IS NULL))
        
        AND (:hasSong IS NULL OR (:hasSong = 1 AND songDetails IS NOT NULL) OR (:hasSong = 0 AND songDetails IS NULL))
        AND (:hasAudio IS NULL OR (:hasAudio = 1 AND audios != '[]') OR (:hasAudio = 0 AND audios = '[]'))
        AND deletedAt IS NULL
        AND isLocked = 0
        ORDER BY dateTime DESC, createdAt DESC
    """)
    fun getJournals(
        query: String? = null,
        isBookmarked: Boolean? = null,
        isDraft: Boolean? = null,
        hasLocation: Boolean? = null,
        hasSong: Boolean? = null,
        hasMedia: Boolean? = null,
        hasAudio: Boolean? = null
    ): Flow<List<JournalEntity>>

    @Transaction
    @Query("""
        SELECT j.* FROM journals j
        INNER JOIN journal_tag_cross_ref ref ON j.id = ref.id
        WHERE ref.tagName = :tagName AND j.deletedAt IS NULL AND j.isLocked = 0
        ORDER BY j.dateTime DESC, j.createdAt DESC
    """)
    fun getJournalsByTagName(tagName: String): Flow<List<JournalEntity>>

    @Transaction
    @Query("""
        SELECT j.* FROM journals j
        INNER JOIN journal_tag_cross_ref ref ON j.id = ref.id
        WHERE ref.tagName = :tagName AND j.deletedAt IS NULL AND j.isLocked = 0
    """)
    suspend fun getJournalsByTagNameSync(tagName: String): List<JournalEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTags(tags: List<TagEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTag(tag: TagEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTag(tag: TagEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTags(tags: List<TagEntity>)

    @Query("""
        UPDATE tags
        SET isExplicit = 1,
            updatedAt = CASE WHEN updatedAt = 0 THEN :updatedAt ELSE updatedAt END
        WHERE name IN (:names) AND isExplicit = 0
    """)
    suspend fun markTagsExplicit(names: List<String>, updatedAt: Long)

    @Query("SELECT COALESCE(MAX(updatedAt), 0) FROM tags WHERE isExplicit = 1")
    fun observeMaxExplicitTagUpdatedAt(): Flow<Long>

    @Query("SELECT COALESCE(MAX(updatedAt), 0) FROM tags WHERE isExplicit = 1")
    suspend fun getMaxExplicitTagUpdatedAt(): Long

    @Query("SELECT EXISTS(SELECT 1 FROM deleted_tag_tombstones)")
    fun observeHasTagTombstones(): Flow<Boolean>

    @Query("SELECT EXISTS(SELECT 1 FROM deleted_tag_tombstones)")
    suspend fun hasTagTombstones(): Boolean

    @Query("SELECT * FROM tags WHERE name = :name")
    suspend fun getTagByNameSync(name: String): TagEntity?

    @Query("""
        SELECT t.name, t.category, t.displayName, t.icon, t.imageFileName, t.shape, t.isExplicit, t.updatedAt,
               COUNT(j.id) AS entryCount
        FROM tags t
        LEFT JOIN journal_tag_cross_ref ref ON t.name = ref.tagName
        LEFT JOIN journals j ON ref.id = j.id AND j.deletedAt IS NULL AND j.isLocked = 0
        WHERE t.name = :name
        GROUP BY t.name
    """)
    fun observeTagWithCount(name: String): Flow<TagWithCount?>

    @Query("SELECT * FROM tags")
    fun observeAllTagEntities(): Flow<List<TagEntity>>

    @Query("""
        SELECT t.name, t.category, t.displayName, t.icon, t.imageFileName, t.shape, t.isExplicit, t.updatedAt,
               COUNT(j.id) AS entryCount
        FROM tags t
        LEFT JOIN journal_tag_cross_ref ref ON t.name = ref.tagName
        LEFT JOIN journals j ON ref.id = j.id AND j.deletedAt IS NULL AND j.isLocked = 0
        GROUP BY t.name
        HAVING t.isExplicit = 1 OR COUNT(j.id) > 0
        ORDER BY COUNT(j.id) DESC, MAX(j.dateTime) DESC, t.name ASC
    """)
    fun observeVisibleTagsWithCounts(): Flow<List<TagWithCount>>

    @Query("""
        SELECT t.*
        FROM tags t
        LEFT JOIN journal_tag_cross_ref ref ON t.name = ref.tagName
        LEFT JOIN journals j ON ref.id = j.id AND j.deletedAt IS NULL AND j.isLocked = 0
        GROUP BY t.name
        HAVING t.isExplicit = 1 OR COUNT(j.id) > 0
    """)
    suspend fun getVisibleTagsSync(): List<TagEntity>

    @Query("SELECT imageFileName FROM tags WHERE imageFileName IS NOT NULL AND imageFileName != ''")
    suspend fun getAllTagImageFileNamesSync(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTagTombstone(tombstone: DeletedTagTombstone)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTagTombstones(tombstones: List<DeletedTagTombstone>)

    @Query("SELECT * FROM deleted_tag_tombstones")
    suspend fun getAllTagTombstones(): List<DeletedTagTombstone>

    @Query("DELETE FROM deleted_tag_tombstones WHERE name = :name")
    suspend fun deleteTagTombstone(name: String)

    @Query("DELETE FROM deleted_tag_tombstones WHERE name IN (:names)")
    suspend fun deleteTagTombstones(names: List<String>)

    @Query("DELETE FROM deleted_tag_tombstones")
    suspend fun deleteAllTagTombstones()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertJournalTagCrossRefs(crossRefs: List<JournalTagCrossRef>)

    @Query("DELETE FROM journal_tag_cross_ref WHERE id = :journalId")
    suspend fun deleteTagsForJournal(journalId: String)

    @Query("DELETE FROM journal_tag_cross_ref WHERE id IN (:journalIds)")
    suspend fun deleteTagsForJournals(journalIds: List<String>)

    @Query("DELETE FROM journal_tag_cross_ref WHERE id NOT IN (SELECT id FROM journals)")
    suspend fun deleteOrphanedCrossRefs()

    @Query("DELETE FROM journal_tag_cross_ref")
    suspend fun deleteAllCrossRefs()

    @Query("DELETE FROM tags")
    suspend fun deleteAllTags()

    @Query("DELETE FROM tags WHERE name NOT IN (SELECT DISTINCT tagName FROM journal_tag_cross_ref)")
    suspend fun deleteOrphanedTags()

    @Query("""
        SELECT t.name 
        FROM tags t
        LEFT JOIN journal_tag_cross_ref ref ON t.name = ref.tagName
        LEFT JOIN journals j ON ref.id = j.id AND j.deletedAt IS NULL AND j.isLocked = 0
        WHERE (t.name LIKE :query || '%' OR t.displayName LIKE '%' || :query || '%')
        GROUP BY t.name
        HAVING t.isExplicit = 1 OR COUNT(j.id) > 0
        ORDER BY MAX(j.dateTime) DESC, MAX(j.createdAt) DESC, t.name ASC
    """)
    fun getTagSuggestions(query: String): Flow<List<String>>

    @Query("""
        SELECT t.name 
        FROM tags t
        LEFT JOIN journal_tag_cross_ref ref ON t.name = ref.tagName
        LEFT JOIN journals j ON ref.id = j.id AND j.deletedAt IS NULL AND j.isLocked = 0
        GROUP BY t.name
        HAVING t.isExplicit = 1 OR COUNT(j.id) > 0
        ORDER BY MAX(j.dateTime) DESC, MAX(j.createdAt) DESC, t.name ASC
    """)
    fun getAllUniqueTags(): Flow<List<String>>

    @Query("""
        SELECT t.name, COUNT(ref.id) as count
        FROM tags t
        INNER JOIN journal_tag_cross_ref ref ON t.name = ref.tagName
        INNER JOIN journals j ON ref.id = j.id
        WHERE j.deletedAt IS NULL AND j.isLocked = 0
        GROUP BY t.name
    """)
    fun getAllTagCounts(): Flow<List<TagCount>>

    @Query("""
        SELECT j.* FROM journals j
        INNER JOIN journal_tag_cross_ref ref ON j.id = ref.id
        WHERE ref.tagName IN (:tags) AND j.deletedAt IS NULL AND j.isLocked = 0
        GROUP BY j.id
        HAVING COUNT(DISTINCT ref.tagName) = :tagCount
        ORDER BY j.dateTime DESC, j.createdAt DESC
    """)
    fun getJournalsWithAllTags(tags: List<String>, tagCount: Int): Flow<List<JournalEntity>>

    @Query("SELECT * FROM journals WHERE deletedAt IS NULL AND isLocked = 1 ORDER BY dateTime DESC, createdAt DESC")
    fun getLockedJournals(): Flow<List<JournalEntity>>

    @Query("SELECT COUNT(*) FROM journals WHERE deletedAt IS NULL AND isLocked = 1")
    fun getLockedJournalsCount(): Flow<Int>

    @Query("UPDATE tags SET name = :newName WHERE name = :oldName")
    suspend fun updateTagName(oldName: String, newName: String)

    @Transaction
    @Query("""
        SELECT j.* FROM journals j
        INNER JOIN journal_tag_cross_ref ref ON j.id = ref.id
        WHERE ref.tagName = :tagName
    """)
    suspend fun getAllJournalsByTagNameSync(tagName: String): List<JournalEntity>

    @Query("""
        INSERT OR IGNORE INTO journal_tag_cross_ref (id, tagName)
        SELECT id, :newName FROM journal_tag_cross_ref WHERE tagName = :oldName
    """)
    suspend fun copyTagCrossRefs(oldName: String, newName: String)

    @Query("DELETE FROM journal_tag_cross_ref WHERE tagName = :tagName")
    suspend fun deleteTagCrossRefs(tagName: String)

    @Query("UPDATE journal_tag_cross_ref SET tagName = :newName WHERE tagName = :oldName")
    suspend fun updateTagCrossRefName(oldName: String, newName: String)

    @Query("DELETE FROM tags WHERE name = :tagName")
    suspend fun deleteTag(tagName: String)

    @Query("SELECT * FROM journals WHERE deletedAt IS NOT NULL ORDER BY updatedAt DESC")
    fun getDeletedJournals(): Flow<List<JournalEntity>>

    @Query("SELECT * FROM journals WHERE deletedAt IS NOT NULL ORDER BY updatedAt DESC")
    suspend fun getDeletedJournalsSync(): List<JournalEntity>

    @Query("UPDATE journals SET deletedAt = :timestamp, updatedAt = :timestamp WHERE id = :id")
    suspend fun softDeleteJournal(id: String, timestamp: Long)

    @Query("DELETE FROM journals WHERE id = :id")
    suspend fun hardDeleteJournal(id: String)

    @Query("SELECT * FROM journals WHERE id IN (:ids)")
    suspend fun getJournalsByIdsSync(ids: List<String>): List<JournalEntity>

    @Query("DELETE FROM journals WHERE id IN (:ids)")
    suspend fun hardDeleteJournals(ids: List<String>)

    @Query("UPDATE journals SET deletedAt = :timestamp, updatedAt = :timestamp WHERE deletedAt IS NULL")
    suspend fun softDeleteAllJournals(timestamp: Long)

    @Query("UPDATE journals SET deletedAt = NULL, updatedAt = :timestamp WHERE deletedAt IS NOT NULL")
    suspend fun restoreAllJournals(timestamp: Long)

    @Query("DELETE FROM journals WHERE deletedAt IS NOT NULL")
    suspend fun emptyBin()

    @Query("SELECT * FROM journals WHERE (updatedAt > (syncedAt + :threshold) OR syncedAt IS NULL)")
    suspend fun getJournalsToSync(threshold: Long): List<JournalEntity>

    @Query("UPDATE journals SET cloudId = :cloudId, syncedAt = :syncedAt WHERE id = :id")
    suspend fun updateSyncStatus(id: String, cloudId: String, syncedAt: Long)

    @Transaction
    suspend fun updateSyncStatusBatch(updates: List<SyncStatusUpdate>) {
        updates.forEach { update ->
            updateSyncStatus(update.id, update.cloudId, update.syncedAt)
        }
    }

    @Query("UPDATE journals SET cloudId = NULL, syncedAt = NULL")
    suspend fun resetAllSyncStatuses()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTombstone(tombstone: DeletedJournalTombstone)

    @Query("SELECT * FROM deleted_journal_tombstones")
    suspend fun getAllTombstones(): List<DeletedJournalTombstone>

    @Query("DELETE FROM deleted_journal_tombstones WHERE id = :id")
    suspend fun deleteTombstone(id: String)

    @Query("SELECT * FROM journals WHERE deletedAt IS NOT NULL AND deletedAt < :threshold")
    suspend fun getOldDeletedJournals(threshold: Long): List<JournalEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTombstones(tombstones: List<DeletedJournalTombstone>)

    @Query("""
        UPDATE journals 
        SET updatedAt = :timestamp 
        WHERE id IN (
            SELECT ref.id FROM journal_tag_cross_ref ref
            WHERE ref.tagName = :tagName
        )
    """)
    suspend fun bumpJournalTimestampsByTag(tagName: String, timestamp: Long)

    @Query("SELECT EXISTS(SELECT 1 FROM journals WHERE (updatedAt > (syncedAt + :threshold) OR syncedAt IS NULL))")
    suspend fun hasUnsyncedJournals(threshold: Long): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM journals WHERE (updatedAt > (syncedAt + :threshold) OR syncedAt IS NULL))")
    fun observeHasUnsyncedJournals(threshold: Long): Flow<Boolean>

    @Query("SELECT EXISTS(SELECT 1 FROM deleted_journal_tombstones)")
    suspend fun hasTombstones(): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM deleted_journal_tombstones)")
    fun observeHasTombstones(): Flow<Boolean>
}

data class TagCount(
    val name: String,
    val count: Int
)

data class TagWithCount(
    val name: String,
    val category: String,
    val displayName: String?,
    val icon: String?,
    val imageFileName: String?,
    val shape: String?,
    val isExplicit: Boolean,
    val updatedAt: Long,
    val entryCount: Int
)