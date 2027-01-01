package com.denser.june.core.sync.fakes

import com.denser.june.core.data.database.journal.DeletedTagTombstone
import com.denser.june.core.domain.model.*
import com.denser.june.core.domain.model.enums.*
import com.denser.june.core.domain.repository.JournalRepository
import kotlinx.coroutines.flow.*

/**
 * In-memory FakeJournalRepository for unit testing.
 */
class FakeJournalRepository : JournalRepository {

    val db = mutableMapOf<String, Journal>()
    val tombstones = mutableSetOf<String>()
    val tagStore = mutableMapOf<String, Tag>()
    val tagTombstones = mutableMapOf<String, DeletedTagTombstone>()

    private val _journalFlow = MutableStateFlow<List<Journal>>(emptyList())
    private val _tagsFlow = MutableStateFlow<List<Tag>>(emptyList())
    private val _maxTagUpdatedAtFlow = MutableStateFlow(0L)
    private val _hasTagTombstonesFlow = MutableStateFlow(false)

    private fun refreshTagSignals() {
        _tagsFlow.value = tagStore.values.toList()
        _maxTagUpdatedAtFlow.value = tagStore.values.filter { it.isExplicit }.maxOfOrNull { it.updatedAt } ?: 0L
        _hasTagTombstonesFlow.value = tagTombstones.isNotEmpty()
    }

    fun seed(journal: Journal) {
        db[journal.id] = journal
        _journalFlow.value = db.values.filter { it.deletedAt == null }.toList()
    }

    fun seedSynced(journal: Journal, syncedAt: Long) = seed(journal.copy(syncedAt = syncedAt, cloudId = "${journal.id}.json"))

    override fun getJournals(query: String?, isBookmarked: Boolean?, isDraft: Boolean?, hasLocation: Boolean?, hasSong: Boolean?, hasMedia: Boolean?, hasAudio: Boolean?): Flow<List<Journal>> =
        _journalFlow

    override suspend fun getAllJournals(): List<Journal> =
        db.values.filter { it.deletedAt == null }

    override suspend fun getAllJournalMetadata(): List<com.denser.june.core.data.database.journal.JournalMetadataEntity> =
        db.values.map {
            com.denser.june.core.data.database.journal.JournalMetadataEntity(
                id = it.id,
                dateTime = it.dateTime,
                title = it.title,
                createdAt = it.createdAt,
                updatedAt = it.updatedAt,
                deletedAt = it.deletedAt,
                syncedAt = it.syncedAt,
                cloudId = it.cloudId
            )
        }

    override suspend fun <R> runInTransaction(block: suspend () -> R): R = block()

    override suspend fun getJournalById(id: String): Journal? = db[id]

    override suspend fun getLatestJournal(): Journal? =
        db.values.filter { it.deletedAt == null }.maxByOrNull { it.dateTime }

    override fun observePreviousJournalId(id: String, dateTime: Long, createdAt: Long, isLocked: Boolean): Flow<String?> =
        _journalFlow.map {
            db.values
                .filter { j -> j.deletedAt == null && !j.isDraft && j.isLocked == isLocked }
                .filter { j ->
                    j.dateTime < dateTime ||
                        (j.dateTime == dateTime && j.createdAt < createdAt) ||
                        (j.dateTime == dateTime && j.createdAt == createdAt && j.id < id)
                }
                .maxWithOrNull(compareBy({ j -> j.dateTime }, { j -> j.createdAt }, { j -> j.id }))
                ?.id
        }

    override fun observeNextJournalId(id: String, dateTime: Long, createdAt: Long, isLocked: Boolean): Flow<String?> =
        _journalFlow.map {
            db.values
                .filter { j -> j.deletedAt == null && !j.isDraft && j.isLocked == isLocked }
                .filter { j ->
                    j.dateTime > dateTime ||
                        (j.dateTime == dateTime && j.createdAt > createdAt) ||
                        (j.dateTime == dateTime && j.createdAt == createdAt && j.id > id)
                }
                .minWithOrNull(compareBy({ j -> j.dateTime }, { j -> j.createdAt }, { j -> j.id }))
                ?.id
        }

    override fun getJournalsByDateRange(startDate: Long, endDate: Long): Flow<List<Journal>> =
        _journalFlow.map { it.filter { j -> j.dateTime in startDate..endDate } }

    override fun getJournalsByMultipleTags(tags: List<String>): Flow<List<Journal>> =
        _journalFlow.map { it.filter { j -> j.tags.containsAll(tags) } }

    override suspend fun insertJournal(journal: Journal): String {
        db[journal.id] = journal
        val now = System.currentTimeMillis()
        journal.tags.map { it.trim() }.filter { it.isNotBlank() }.distinct().forEach { tagName ->
            val existing = tagStore[tagName]
            if (existing == null) {
                tagStore[tagName] = Tag(
                    name = tagName,
                    category = TagCategory.fromTag(tagName),
                    isExplicit = !journal.isLocked,
                    updatedAt = if (!journal.isLocked) now else 0L
                )
            } else if (!journal.isLocked && !existing.isExplicit) {
                tagStore[tagName] = existing.copy(
                    isExplicit = true,
                    updatedAt = if (existing.updatedAt == 0L) now else existing.updatedAt
                )
            }
            if (!journal.isLocked) tagTombstones.remove(tagName)
        }
        refreshTagSignals()
        _journalFlow.value = db.values.filter { it.deletedAt == null }.toList()
        return journal.id
    }

    override suspend fun insertJournalsBatch(journals: List<Journal>) {
        journals.forEach { insertJournal(it) }
    }

    override suspend fun updateJournal(journal: Journal) { insertJournal(journal) }

    override suspend fun updateJournalsBatch(journals: List<Journal>) {
        insertJournalsBatch(journals)
    }

    override suspend fun softDeleteJournal(id: String) {
        db[id]?.let {
            db[id] = it.copy(deletedAt = System.currentTimeMillis(), updatedAt = System.currentTimeMillis())
        }
        _journalFlow.value = db.values.filter { it.deletedAt == null }.toList()
    }

    override suspend fun restoreJournal(id: String) {
        db[id]?.let { db[id] = it.copy(deletedAt = null, updatedAt = System.currentTimeMillis()) }
        _journalFlow.value = db.values.filter { it.deletedAt == null }.toList()
    }

    override suspend fun hardDeleteJournal(id: String) {
        db.remove(id)
        tombstones.add(id)
        _journalFlow.value = db.values.filter { it.deletedAt == null }.toList()
    }

    override suspend fun hardDeleteJournals(ids: List<String>, createTombstonesForSynced: Boolean) {
        ids.forEach { id ->
            val journal = db.remove(id)
            if (createTombstonesForSynced && journal?.syncedAt != null && !journal.isLocked) {
                tombstones.add(id)
            }
        }
        _journalFlow.value = db.values.filter { it.deletedAt == null }.toList()
    }

    override suspend fun deleteAllJournals() { db.clear(); _journalFlow.value = emptyList() }

    override suspend fun emptyBin() {
        val deletedIds = journalDaoGetDeletedJournalsSync().map { it.id }
        if (deletedIds.isNotEmpty()) {
            tombstones.addAll(deletedIds)
            db.entries.removeIf { it.value.deletedAt != null }
        }
    }

    private fun journalDaoGetDeletedJournalsSync() = db.values.filter { it.deletedAt != null }

    override suspend fun restoreAllJournals() {
        db.keys.forEach { id -> db[id] = db[id]!!.copy(deletedAt = null) }
        _journalFlow.value = db.values.toList()
    }

    override fun getDeletedJournals(): Flow<List<Journal>> =
        _journalFlow.map { _ -> db.values.filter { it.deletedAt != null } }

    override suspend fun getJournalsToSync(threshold: Long): List<Journal> =
        db.values.filter { j ->
            (j.updatedAt ?: 0L) > ((j.syncedAt ?: 0L) + threshold) || j.syncedAt == null
        }

    override suspend fun getAllJournalsIncludeDeletedSync(): List<Journal> = db.values.toList()

    override suspend fun getOldDeletedJournals(threshold: Long): List<Journal> =
        db.values.filter { it.deletedAt != null && it.deletedAt!! < threshold }

    override suspend fun updateSyncStatus(id: String, cloudId: String, syncedAt: Long) {
        db[id]?.let { db[id] = it.copy(cloudId = cloudId, syncedAt = syncedAt) }
    }

    override suspend fun updateSyncStatusBatch(updates: List<com.denser.june.core.domain.model.SyncStatusUpdate>) {
        updates.forEach { update ->
            db[update.id]?.let { db[update.id] = it.copy(cloudId = update.cloudId, syncedAt = update.syncedAt) }
        }
    }

    override suspend fun resetAllSyncStatuses() {
        db.keys.forEach { id -> db[id] = db[id]!!.copy(cloudId = null, syncedAt = null) }
    }

    override suspend fun getAllTombstones(): List<String> = tombstones.toList()

    override suspend fun deleteTombstone(id: String) { tombstones.remove(id) }

    override fun getTagSuggestions(query: String): Flow<List<String>> =
        _journalFlow.map { list ->
            list.filter { !it.isLocked }
                .flatMap { it.tags }
                .filter { it.startsWith(query, ignoreCase = true) }
                .distinct()
        }
    override fun getUniqueTags(): Flow<List<String>> =
        _journalFlow.map { list ->
            list.filter { !it.isLocked }
                .flatMap { it.tags }
                .distinct()
        }
    override fun getTagCounts(): Flow<Map<String, Int>> =
        _journalFlow.map { list ->
            list.filter { !it.isLocked }
                .flatMap { it.tags }
                .groupingBy { it }
                .eachCount()
        }

    override fun observeTags(): Flow<List<Tag>> = _tagsFlow

    override fun observeTagMetadata(): Flow<List<Tag>> = _tagsFlow

    override fun observeTag(name: String): Flow<Tag?> =
        _tagsFlow.map { list -> list.firstOrNull { it.name == name } }

    override suspend fun getTagByName(name: String): Tag? = tagStore[name]

    override suspend fun upsertTag(tag: Tag) {
        val effectiveTime = if (tag.updatedAt > 0L) tag.updatedAt else System.currentTimeMillis()
        tagStore[tag.name] = tag.copy(isExplicit = true, updatedAt = effectiveTime)
        tagTombstones.remove(tag.name)
        refreshTagSignals()
    }

    override suspend fun updateTagCustomization(
        name: String,
        displayName: String?,
        icon: String?,
        imageFileName: String?,
        shape: TagShape?
    ) {
        val existing = tagStore[name] ?: Tag(name = name)
        tagStore[name] = existing.copy(
            displayName = displayName,
            icon = icon,
            imageFileName = imageFileName,
            shape = shape,
            isExplicit = true,
            updatedAt = System.currentTimeMillis()
        )
        tagTombstones.remove(name)
        refreshTagSignals()
    }

    override suspend fun upsertTagsFromSync(tags: List<Tag>) {
        tags.forEach {
            tagStore[it.name] = it
            tagTombstones.remove(it.name)
        }
        refreshTagSignals()
    }

    override suspend fun getVisibleTagsSync(): List<Tag> =
        tagStore.values.filter { it.isExplicit || db.values.any { j -> !j.isLocked && j.deletedAt == null && it.name in j.tags } }

    override suspend fun getAllTagImageFileNames(): Set<String> =
        tagStore.values.mapNotNull { it.imageFileName }.toSet()

    override suspend fun getAllTagTombstones(): List<DeletedTagTombstone> =
        tagTombstones.values.toList()

    override suspend fun deleteTagTombstone(name: String) {
        tagTombstones.remove(name)
        refreshTagSignals()
    }

    override suspend fun deleteTagTombstones(names: List<String>) {
        names.forEach { tagTombstones.remove(it) }
        refreshTagSignals()
    }

    override suspend fun deleteTagFromSync(name: String) {
        val trimmed = name.trim()
        tagStore.remove(trimmed)
        val timestamp = System.currentTimeMillis()
        db.keys.forEach { id ->
            val journal = db[id] ?: return@forEach
            val updated = journal.tags.filter { it != trimmed }
            if (updated != journal.tags) {
                db[id] = journal.copy(tags = updated, updatedAt = timestamp)
            }
        }
        _journalFlow.value = db.values.filter { it.deletedAt == null }.toList()
        refreshTagSignals()
    }
    override suspend fun toggleBookmark(id: String) {
        db[id]?.let {
            db[id] = it.copy(isBookmarked = !it.isBookmarked)
            _journalFlow.value = db.values.filter { j -> j.deletedAt == null }.toList()
        }
    }
    override suspend fun toggleLock(id: String) {
        db[id]?.let {
            db[id] = it.copy(isLocked = !it.isLocked)
            _journalFlow.value = db.values.filter { j -> j.deletedAt == null }.toList()
        }
    }
    override suspend fun renameTag(oldName: String, newName: String) {
        val trimmedOld = oldName.trim()
        val trimmedNew = newName.trim()
        if (trimmedOld.isEmpty() || trimmedNew.isEmpty() || trimmedOld == trimmedNew) return
        val timestamp = System.currentTimeMillis()
        val oldEntity = tagStore.remove(trimmedOld)
        val targetEntity = tagStore[trimmedNew]
        val targetCategory = TagCategory.fromTag(trimmedNew)
        tagStore[trimmedNew] = if (targetEntity != null) {
            targetEntity.copy(
                displayName = if (targetCategory == TagCategory.Spaces) null else (targetEntity.displayName ?: oldEntity?.displayName),
                icon = targetEntity.icon ?: oldEntity?.icon,
                imageFileName = targetEntity.imageFileName ?: oldEntity?.imageFileName,
                shape = targetEntity.shape ?: oldEntity?.shape,
                isExplicit = targetEntity.isExplicit || (oldEntity?.isExplicit ?: true),
                updatedAt = timestamp
            )
        } else {
            Tag(
                name = trimmedNew,
                category = targetCategory,
                displayName = if (targetCategory == TagCategory.Spaces) null else oldEntity?.displayName,
                icon = oldEntity?.icon,
                imageFileName = oldEntity?.imageFileName,
                shape = oldEntity?.shape,
                isExplicit = oldEntity?.isExplicit ?: true,
                updatedAt = timestamp
            )
        }
        tagTombstones[trimmedOld] = DeletedTagTombstone(trimmedOld, timestamp)
        tagTombstones.remove(trimmedNew)
        var changed = false
        db.keys.forEach { id ->
            val journal = db[id] ?: return@forEach
            val updated = journal.tags.map { if (it == trimmedOld) trimmedNew else it }.distinct()
            if (updated != journal.tags) {
                db[id] = journal.copy(tags = updated, updatedAt = timestamp)
                changed = true
            }
        }
        if (changed) {
            _journalFlow.value = db.values.filter { j -> j.deletedAt == null }.toList()
        }
        refreshTagSignals()
    }
    override suspend fun deleteTag(tagName: String) {
        val trimmed = tagName.trim()
        if (trimmed.isEmpty()) return
        val timestamp = System.currentTimeMillis()
        tagStore.remove(trimmed)
        tagTombstones[trimmed] = DeletedTagTombstone(trimmed, timestamp)
        var changed = false
        db.keys.forEach { id ->
            val journal = db[id] ?: return@forEach
            val updated = journal.tags.filter { it != trimmed }
            if (updated != journal.tags) {
                db[id] = journal.copy(tags = updated, updatedAt = timestamp)
                changed = true
            }
        }
        if (changed) {
            _journalFlow.value = db.values.filter { j -> j.deletedAt == null }.toList()
        }
        refreshTagSignals()
    }
    override fun observeHasUnsyncedJournals(threshold: Long): Flow<Boolean> =
        _journalFlow.map { _ -> hasTombstones() || hasUnsyncedJournals(threshold) }
    override suspend fun hasUnsyncedJournals(threshold: Long): Boolean =
        db.values.any { j -> (j.updatedAt ?: 0L) > ((j.syncedAt ?: 0L) + threshold) || j.syncedAt == null }
    override fun observeHasTombstones(): Flow<Boolean> = flowOf(tombstones.isNotEmpty())
    override suspend fun hasTombstones(): Boolean = tombstones.isNotEmpty()
    override fun observeMaxExplicitTagUpdatedAt(): Flow<Long> = _maxTagUpdatedAtFlow
    override suspend fun getMaxExplicitTagUpdatedAt(): Long = _maxTagUpdatedAtFlow.value
    override fun observeHasTagTombstones(): Flow<Boolean> = _hasTagTombstonesFlow
    override suspend fun hasTagTombstones(): Boolean = tagTombstones.isNotEmpty()

    override fun getLockedJournals(): Flow<List<Journal>> =
        _journalFlow.map { _ -> db.values.filter { it.deletedAt == null && it.isLocked } }

    override fun getLockedJournalsCount(): Flow<Int> =
        _journalFlow.map { _ -> db.values.count { it.deletedAt == null && it.isLocked } }
}
