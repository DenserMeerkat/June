package com.denser.june.core.data.repository

import androidx.room.withTransaction
import com.denser.june.core.data.database.journal.*
import com.denser.june.core.data.mappers.*
import com.denser.june.core.domain.model.*
import com.denser.june.core.domain.model.enums.*
import com.denser.june.core.domain.repository.JournalRepository
import kotlinx.coroutines.flow.*

class JournalRepositoryImpl(
    private val journalDao: JournalDao,
    private val journalDatabase: JournalDatabase? = null
) : JournalRepository {

    internal var transactionRunner: suspend (suspend () -> Unit) -> Unit = { block ->
        val db = journalDatabase
        if (db != null) {
            db.withTransaction { block() }
        } else {
            block()
        }
    }

    override fun getJournals(
        query: String?,
        isBookmarked: Boolean?,
        isDraft: Boolean?,
        hasLocation: Boolean?,
        hasSong: Boolean?,
        hasMedia: Boolean?,
        hasAudio: Boolean?
    ): Flow<List<Journal>> {
        return journalDao.getJournals(
            query = query,
            isBookmarked = isBookmarked,
            isDraft = isDraft,
            hasLocation = hasLocation,
            hasSong = hasSong,
            hasMedia = hasMedia,
            hasAudio = hasAudio
        ).map { it.asDomain() }
    }

    override suspend fun getAllJournals(): List<Journal> {
        return journalDao.getAllJournalsSync().asDomain()
    }

    override suspend fun getAllJournalMetadata(): List<JournalMetadataEntity> {
        return journalDao.getAllJournalMetadata()
    }

    override suspend fun <R> runInTransaction(block: suspend () -> R): R {
        val db = journalDatabase
        return if (db != null) {
            db.withTransaction { block() }
        } else {
            block()
        }
    }

    override suspend fun getJournalById(id: String): Journal? {
        return journalDao.getJournalById(id)?.asDomain()
    }

    override suspend fun getLatestJournal(): Journal? {
        return journalDao.getLatestJournal()?.asDomain()
    }

    override fun observePreviousJournalId(id: String, dateTime: Long, createdAt: Long, isLocked: Boolean): Flow<String?> =
        journalDao.observePreviousJournalId(id, dateTime, createdAt, isLocked).distinctUntilChanged()

    override fun observeNextJournalId(id: String, dateTime: Long, createdAt: Long, isLocked: Boolean): Flow<String?> =
        journalDao.observeNextJournalId(id, dateTime, createdAt, isLocked).distinctUntilChanged()

    override fun getJournalsByDateRange(startDate: Long, endDate: Long): Flow<List<Journal>> {
        return journalDao.getJournalsByDateRange(startDate, endDate).map { it.asDomain() }
    }

    override fun getJournalsByMultipleTags(tags: List<String>): Flow<List<Journal>> {
        return journalDao.getJournalsWithAllTags(tags = tags, tagCount = tags.size).map { it.asDomain() }
    }

    override suspend fun insertJournal(journal: Journal): String {
        val journalToInsert = if (journal.id.isBlank()) {
            journal.copy(id = java.util.UUID.randomUUID().toString())
        } else journal

        transactionRunner {
            journalDao.insertJournal(journalToInsert.asEntity())
            replaceJournalTags(journalToInsert.id, journalToInsert.tags, journalToInsert.isLocked)
        }
        return journalToInsert.id
    }

    override suspend fun insertJournalsBatch(journals: List<Journal>) {
        if (journals.isEmpty()) return
        transactionRunner {
            val now = System.currentTimeMillis()
            val entities = journals.map { j ->
                val toInsert = if (j.id.isBlank()) j.copy(id = java.util.UUID.randomUUID().toString()) else j
                toInsert.asEntity()
            }
            journalDao.insertJournals(entities)

            entities.map { it.id }.chunked(900).forEach { chunk ->
                journalDao.deleteTagsForJournals(chunk)
            }

            val allTagNames = entities.flatMap { it.tags }.map { it.trim() }.filter { it.isNotBlank() }.distinct()
            val explicitTags = entities.filter { !it.isLocked }
                .flatMap { it.tags }
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .toSet()
            val allTagEntities = allTagNames.map { tagName ->
                val explicit = tagName in explicitTags
                TagEntity(
                    name = tagName,
                    category = TagCategory.fromTag(tagName).name,
                    isExplicit = explicit,
                    updatedAt = if (explicit) now else 0L
                )
            }
            if (allTagEntities.isNotEmpty()) {
                journalDao.insertTags(allTagEntities)
                if (explicitTags.isNotEmpty()) {
                    markTagsExplicitChunked(explicitTags.toList(), now)
                    deleteTagTombstonesLocked(explicitTags.toList())
                }
            }
            val allCrossRefs = entities.flatMap { j ->
                j.tags.map { it.trim() }.filter { it.isNotBlank() }.distinct().map { tag ->
                    JournalTagCrossRef(id = j.id, tagName = tag)
                }
            }
            if (allCrossRefs.isNotEmpty()) {
                journalDao.insertJournalTagCrossRefs(allCrossRefs)
            }
        }
    }

    override suspend fun softDeleteJournal(id: String) {
        journalDao.softDeleteJournal(id, System.currentTimeMillis())
    }

    override suspend fun restoreJournal(id: String) {
        val journal = journalDao.getJournalById(id) ?: return
        val now = System.currentTimeMillis()
        transactionRunner {
            journalDao.updateJournal(journal.copy(deletedAt = null, updatedAt = now))
            if (!journal.isLocked && journal.tags.isNotEmpty()) {
                val normalized = journal.tags.map { it.trim() }.filter { it.isNotBlank() }.distinct()
                if (normalized.isNotEmpty()) {
                    markTagsExplicitChunked(normalized, now)
                    deleteTagTombstonesLocked(normalized)
                }
            }
        }
    }

    override suspend fun hardDeleteJournal(id: String) {
        hardDeleteJournals(listOf(id), createTombstonesForSynced = true)
    }

    override suspend fun hardDeleteJournals(ids: List<String>, createTombstonesForSynced: Boolean) {
        if (ids.isEmpty()) return
        val distinctIds = ids.distinct()
        transactionRunner {
            distinctIds.chunked(900).forEach { chunk ->
                if (createTombstonesForSynced) {
                    val syncedUnlockedIds = journalDao.getJournalsByIdsSync(chunk)
                        .filter { it.syncedAt != null && !it.isLocked }
                        .map { it.id }
                    if (syncedUnlockedIds.isNotEmpty()) {
                        journalDao.insertTombstones(syncedUnlockedIds.map { DeletedJournalTombstone(it) })
                    }
                }
                journalDao.deleteTagsForJournals(chunk)
                journalDao.hardDeleteJournals(chunk)
            }
        }
    }

    override suspend fun deleteAllJournals() {
        journalDao.softDeleteAllJournals(System.currentTimeMillis())
    }

    override suspend fun emptyBin() {
        transactionRunner {
            val deleted = journalDao.getDeletedJournalsSync()
            val syncedDeletedIds = deleted.filter { it.syncedAt != null && !it.isLocked }.map { it.id }
            if (syncedDeletedIds.isNotEmpty()) {
                journalDao.insertTombstones(syncedDeletedIds.map { DeletedJournalTombstone(it) })
            }
            journalDao.emptyBin()
            journalDao.deleteOrphanedCrossRefs()
        }
    }

    override suspend fun restoreAllJournals() {
        journalDao.restoreAllJournals(System.currentTimeMillis())
    }

    override suspend fun updateJournal(journal: Journal) {
        transactionRunner {
            journalDao.updateJournal(journal.asEntity())
            replaceJournalTags(journal.id, journal.tags, journal.isLocked)
        }
    }

    override suspend fun updateJournalsBatch(journals: List<Journal>) {
        if (journals.isEmpty()) return
        transactionRunner {
            journalDao.updateJournals(journals.map { it.asEntity() })
            journals.forEach { j ->
                replaceJournalTags(j.id, j.tags, j.isLocked)
            }
        }
    }

    /**
     * Rewrites the tag rows for a single journal. Must run inside a transaction: the delete
     * followed by the inserts used to be separate transactions, so a process death in between
     * could leave a journal without any tag cross references.
     *
     * Orphaned tags are intentionally not pruned here. This runs on every autosave, and
     * [JournalDao.deleteOrphanedTags] is a full scan of the cross reference table.
     */
    private suspend fun replaceJournalTags(journalId: String, tags: List<String>, isLocked: Boolean) {
        journalDao.deleteTagsForJournal(journalId)
        val normalized = tags.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (normalized.isEmpty()) return
        val now = System.currentTimeMillis()
        journalDao.insertTags(
            normalized.map { tagName ->
                TagEntity(
                    name = tagName,
                    category = TagCategory.fromTag(tagName).name,
                    isExplicit = !isLocked,
                    updatedAt = if (!isLocked) now else 0L
                )
            }
        )
        if (!isLocked) {
            markTagsExplicitChunked(normalized, now)
            deleteTagTombstonesLocked(normalized)
        }
        journalDao.insertJournalTagCrossRefs(normalized.map { JournalTagCrossRef(id = journalId, tagName = it) })
    }


    override fun getTagSuggestions(query: String): Flow<List<String>> {
        return journalDao.getTagSuggestions(query)
    }

    override fun getUniqueTags(): Flow<List<String>> {
        return journalDao.getAllUniqueTags()
    }

    override fun getTagCounts(): Flow<Map<String, Int>> {
        return journalDao.getAllTagCounts().map { list ->
            list.associate { it.name to it.count }
        }
    }

    override fun observeTags(): Flow<List<Tag>> =
        journalDao.observeVisibleTagsWithCounts().map { list -> list.map { it.asDomain() } }

    override fun observeTagMetadata(): Flow<List<Tag>> =
        journalDao.observeAllTagEntities().map { list -> list.map { it.asDomain() } }

    override fun observeTag(name: String): Flow<Tag?> =
        journalDao.observeTagWithCount(name).map { it?.asDomain() }

    override suspend fun getTagByName(name: String): Tag? =
        journalDao.getTagByNameSync(name)?.asDomain()

    override suspend fun upsertTag(tag: Tag) {
        val now = if (tag.updatedAt > 0L) tag.updatedAt else System.currentTimeMillis()
        transactionRunner {
            journalDao.upsertTag(tag.copy(isExplicit = true, updatedAt = now).asEntity())
            journalDao.deleteTagTombstone(tag.name)
        }
    }

    override suspend fun updateTagCustomization(
        name: String,
        displayName: String?,
        icon: String?,
        imageFileName: String?,
        shape: TagShape?
    ) {
        val now = System.currentTimeMillis()
        transactionRunner {
            val existing = journalDao.getTagByNameSync(name)
            val resolvedCategory = TagCategory.fromTag(name)
            val updated = (existing ?: TagEntity(
                name = name,
                category = resolvedCategory.name
            )).copy(
                displayName = if (resolvedCategory == TagCategory.Spaces) null else displayName?.trim()?.takeIf { it.isNotBlank() },
                icon = icon?.trim()?.takeIf { it.isNotBlank() },
                imageFileName = imageFileName?.trim()?.takeIf { it.isNotBlank() },
                shape = shape?.name,
                isExplicit = true,
                updatedAt = now
            )
            journalDao.upsertTag(updated)
            journalDao.deleteTagTombstone(name)
        }
    }

    override suspend fun upsertTagsFromSync(tags: List<Tag>) {
        if (tags.isEmpty()) return
        transactionRunner {
            journalDao.upsertTags(tags.map { it.asEntity() })
            deleteTagTombstonesLocked(tags.map { it.name })
        }
    }

    private suspend fun markTagsExplicitChunked(names: List<String>, updatedAt: Long) {
        if (names.isEmpty()) return
        names.chunked(900).forEach { chunk ->
            journalDao.markTagsExplicit(chunk, updatedAt)
        }
    }

    private suspend fun deleteTagTombstonesLocked(names: List<String>) {
        if (names.isEmpty()) return
        names.chunked(900).forEach { chunk ->
            journalDao.deleteTagTombstones(chunk)
        }
    }

    override suspend fun getVisibleTagsSync(): List<Tag> =
        journalDao.getVisibleTagsSync().map { it.asDomain() }

    override suspend fun getAllTagImageFileNames(): Set<String> =
        journalDao.getAllTagImageFileNamesSync().toSet()

    override suspend fun getAllTagTombstones(): List<DeletedTagTombstone> =
        journalDao.getAllTagTombstones()

    override suspend fun deleteTagTombstone(name: String) {
        journalDao.deleteTagTombstone(name)
    }

    override suspend fun deleteTagTombstones(names: List<String>) {
        if (names.isEmpty()) return
        transactionRunner {
            deleteTagTombstonesLocked(names)
        }
    }

    override suspend fun deleteTagFromSync(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        transactionRunner {
            val timestamp = System.currentTimeMillis()
            val affectedJournals = journalDao.getAllJournalsByTagNameSync(trimmed)
            journalDao.deleteTagCrossRefs(trimmed)
            journalDao.deleteTag(trimmed)
            val updatedEntities = affectedJournals.mapNotNull { entity ->
                val updatedTags = entity.tags.filter { it != trimmed }
                if (updatedTags != entity.tags) entity.copy(tags = updatedTags, updatedAt = timestamp) else null
            }
            if (updatedEntities.isNotEmpty()) {
                journalDao.updateJournals(updatedEntities)
            }
        }
    }

    override suspend fun renameTag(oldName: String, newName: String) {
        val trimmedOld = oldName.trim()
        val trimmedNew = newName.trim()
        if (trimmedOld.isEmpty() || trimmedNew.isEmpty() || trimmedOld == trimmedNew) return

        transactionRunner {
            val timestamp = System.currentTimeMillis()
            val affectedJournals = journalDao.getAllJournalsByTagNameSync(trimmedOld)
            val oldEntity = journalDao.getTagByNameSync(trimmedOld)
            val targetEntity = journalDao.getTagByNameSync(trimmedNew)

            val targetCategory = TagCategory.fromTag(trimmedNew)
            val mergedEntity = if (targetEntity != null) {
                targetEntity.copy(
                    displayName = if (targetCategory == TagCategory.Spaces) null else (targetEntity.displayName ?: oldEntity?.displayName),
                    icon = targetEntity.icon ?: oldEntity?.icon,
                    imageFileName = targetEntity.imageFileName ?: oldEntity?.imageFileName,
                    shape = targetEntity.shape ?: oldEntity?.shape,
                    isExplicit = targetEntity.isExplicit || (oldEntity?.isExplicit ?: true),
                    updatedAt = timestamp
                )
            } else {
                TagEntity(
                    name = trimmedNew,
                    category = targetCategory.name,
                    displayName = if (targetCategory == TagCategory.Spaces) null else oldEntity?.displayName,
                    icon = oldEntity?.icon,
                    imageFileName = oldEntity?.imageFileName,
                    shape = oldEntity?.shape,
                    isExplicit = oldEntity?.isExplicit ?: true,
                    updatedAt = timestamp
                )
            }

            journalDao.upsertTag(mergedEntity)
            journalDao.copyTagCrossRefs(trimmedOld, trimmedNew)
            journalDao.deleteTagCrossRefs(trimmedOld)
            journalDao.deleteTag(trimmedOld)
            journalDao.insertTagTombstone(DeletedTagTombstone(trimmedOld, timestamp))
            journalDao.deleteTagTombstone(trimmedNew)

            val updatedEntities = affectedJournals.mapNotNull { entity ->
                val updatedTags = entity.tags.map { if (it == trimmedOld) trimmedNew else it }.distinct()
                if (updatedTags != entity.tags) {
                    entity.copy(tags = updatedTags, updatedAt = timestamp)
                } else {
                    null
                }
            }

            if (updatedEntities.isNotEmpty()) {
                journalDao.updateJournals(updatedEntities)
            }
        }
    }

    override suspend fun deleteTag(tagName: String) {
        val trimmed = tagName.trim()
        if (trimmed.isEmpty()) return

        transactionRunner {
            val timestamp = System.currentTimeMillis()
            val affectedJournals = journalDao.getAllJournalsByTagNameSync(trimmed)

            journalDao.deleteTagCrossRefs(trimmed)
            journalDao.deleteTag(trimmed)
            journalDao.insertTagTombstone(DeletedTagTombstone(trimmed, timestamp))

            val updatedEntities = affectedJournals.mapNotNull { entity ->
                val updatedTags = entity.tags.filter { it != trimmed }
                if (updatedTags != entity.tags) {
                    entity.copy(tags = updatedTags, updatedAt = timestamp)
                } else {
                    null
                }
            }

            if (updatedEntities.isNotEmpty()) {
                journalDao.updateJournals(updatedEntities)
            }
        }
    }

    override suspend fun toggleBookmark(id: String) {
        val journal = journalDao.getJournalById(id) ?: return
        journalDao.updateJournal(journal.copy(
            isBookmarked = !journal.isBookmarked,
            updatedAt = System.currentTimeMillis()
        ))
    }

    override suspend fun toggleLock(id: String) {
        val journal = journalDao.getJournalById(id) ?: return
        val newLocked = !journal.isLocked
        val updated = if (newLocked) {
            journal.copy(
                isLocked = true,
                cloudId = null,
                syncedAt = null,
                updatedAt = System.currentTimeMillis()
            )
        } else {
            journal.copy(
                isLocked = false,
                updatedAt = System.currentTimeMillis()
            )
        }
        journalDao.updateJournal(updated)
    }

    override fun getDeletedJournals(): Flow<List<Journal>> {
        return journalDao.getDeletedJournals().map { it.asDomain() }
    }

    override suspend fun getJournalsToSync(threshold: Long): List<Journal> {
        return journalDao.getJournalsToSync(threshold).asDomain()
    }

    override suspend fun updateSyncStatus(id: String, cloudId: String, syncedAt: Long) {
        journalDao.updateSyncStatus(id, cloudId, syncedAt)
    }

    override suspend fun updateSyncStatusBatch(updates: List<SyncStatusUpdate>) {
        if (updates.isEmpty()) return
        transactionRunner {
            journalDao.updateSyncStatusBatch(updates)
        }
    }

    override suspend fun resetAllSyncStatuses() {
        journalDao.resetAllSyncStatuses()
    }

    override suspend fun getAllJournalsIncludeDeletedSync(): List<Journal> {
        return journalDao.getAllJournalsIncludeDeletedSync().asDomain()
    }

    override suspend fun getOldDeletedJournals(threshold: Long): List<Journal> {
        return journalDao.getOldDeletedJournals(threshold).asDomain()
    }

    override suspend fun getAllTombstones(): List<String> {
        return journalDao.getAllTombstones().map { it.id }
    }

    override suspend fun deleteTombstone(id: String) {
        journalDao.deleteTombstone(id)
    }

    override fun observeHasUnsyncedJournals(threshold: Long): Flow<Boolean> {
        return journalDao.observeHasUnsyncedJournals(threshold)
    }

    override suspend fun hasUnsyncedJournals(threshold: Long): Boolean {
        return journalDao.hasUnsyncedJournals(threshold)
    }

    override fun observeHasTombstones(): Flow<Boolean> {
        return journalDao.observeHasTombstones()
    }

    override suspend fun hasTombstones(): Boolean {
        return journalDao.hasTombstones()
    }

    override fun observeMaxExplicitTagUpdatedAt(): Flow<Long> {
        return journalDao.observeMaxExplicitTagUpdatedAt()
    }

    override suspend fun getMaxExplicitTagUpdatedAt(): Long {
        return journalDao.getMaxExplicitTagUpdatedAt()
    }

    override fun observeHasTagTombstones(): Flow<Boolean> {
        return journalDao.observeHasTagTombstones()
    }

    override suspend fun hasTagTombstones(): Boolean {
        return journalDao.hasTagTombstones()
    }

    override fun getLockedJournals(): Flow<List<Journal>> {
        return journalDao.getLockedJournals().map { it.asDomain() }
    }

    override fun getLockedJournalsCount(): Flow<Int> {
        return journalDao.getLockedJournalsCount()
    }
}
