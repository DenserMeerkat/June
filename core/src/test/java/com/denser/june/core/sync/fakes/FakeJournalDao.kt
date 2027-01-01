package com.denser.june.core.sync.fakes

import com.denser.june.core.data.database.journal.*
import kotlinx.coroutines.flow.*

class FakeJournalDao : JournalDao {
    val journals = mutableMapOf<String, JournalEntity>()
    val tagEntities = mutableMapOf<String, TagEntity>()
    val tags: MutableSet<String> = object : AbstractMutableSet<String>() {
        override val size: Int get() = tagEntities.size
        override fun iterator(): MutableIterator<String> = tagEntities.keys.iterator()
        override fun add(element: String): Boolean {
            if (tagEntities.containsKey(element)) return false
            tagEntities[element] = TagEntity(name = element)
            return true
        }
    }
    val crossRefs = mutableSetOf<JournalTagCrossRef>()
    val tombstones = mutableListOf<DeletedJournalTombstone>()
    val tagTombstones = mutableListOf<DeletedTagTombstone>()

    override suspend fun insertJournal(journal: JournalEntity) {
        journals[journal.id] = journal
    }

    override suspend fun insertJournals(journals: List<JournalEntity>) {
        journals.forEach { this.journals[it.id] = it }
    }

    override suspend fun updateJournal(journal: JournalEntity) {
        journals[journal.id] = journal
    }

    override suspend fun updateJournals(journals: List<JournalEntity>) {
        journals.forEach { this.journals[it.id] = it }
    }

    override suspend fun deleteJournal(id: String) {
        journals.remove(id)
    }

    override suspend fun deleteAllJournals() {
        journals.clear()
    }

    override fun getAllJournals(): Flow<List<JournalEntity>> =
        flowOf(journals.values.filter { it.deletedAt == null && !it.isLocked })

    override suspend fun getAllJournalsSync(): List<JournalEntity> =
        journals.values.filter { it.deletedAt == null && !it.isLocked }

    override suspend fun getAllJournalsIncludeDeletedSync(): List<JournalEntity> =
        journals.values.toList()

    override suspend fun getAllJournalMetadata(): List<com.denser.june.core.data.database.journal.JournalMetadataEntity> =
        journals.values.map {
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

    override suspend fun getJournalById(id: String): JournalEntity? = journals[id]

    override suspend fun getLatestJournal(): JournalEntity? =
        journals.values.maxByOrNull { it.dateTime }

    override fun observePreviousJournalId(id: String, dateTime: Long, createdAt: Long, isLocked: Boolean): Flow<String?> =
        flowOf(
            journals.values
                .filter { j -> j.deletedAt == null && !j.isDraft && j.isLocked == isLocked }
                .filter { j ->
                    j.dateTime < dateTime ||
                        (j.dateTime == dateTime && j.createdAt < createdAt) ||
                        (j.dateTime == dateTime && j.createdAt == createdAt && j.id < id)
                }
                .maxWithOrNull(compareBy({ j -> j.dateTime }, { j -> j.createdAt }, { j -> j.id }))
                ?.id
        )

    override fun observeNextJournalId(id: String, dateTime: Long, createdAt: Long, isLocked: Boolean): Flow<String?> =
        flowOf(
            journals.values
                .filter { j -> j.deletedAt == null && !j.isDraft && j.isLocked == isLocked }
                .filter { j ->
                    j.dateTime > dateTime ||
                        (j.dateTime == dateTime && j.createdAt > createdAt) ||
                        (j.dateTime == dateTime && j.createdAt == createdAt && j.id > id)
                }
                .minWithOrNull(compareBy({ j -> j.dateTime }, { j -> j.createdAt }, { j -> j.id }))
                ?.id
        )

    override fun searchJournal(query: String): Flow<List<JournalEntity>> = flowOf(emptyList())

    override fun getJournalsByDateRange(startDate: Long, endDate: Long): Flow<List<JournalEntity>> =
        flowOf(emptyList())

    override fun getJournals(
        query: String?,
        isBookmarked: Boolean?,
        isDraft: Boolean?,
        hasLocation: Boolean?,
        hasSong: Boolean?,
        hasMedia: Boolean?,
        hasAudio: Boolean?
    ): Flow<List<JournalEntity>> = flowOf(emptyList())

    override fun getJournalsByTagName(tagName: String): Flow<List<JournalEntity>> {
        val matchingIds = crossRefs.filter { it.tagName == tagName }.map { it.id }.toSet()
        return flowOf(journals.values.filter { it.id in matchingIds && it.deletedAt == null && !it.isLocked })
    }

    override suspend fun getJournalsByTagNameSync(tagName: String): List<JournalEntity> {
        val matchingIds = crossRefs.filter { it.tagName == tagName }.map { it.id }.toSet()
        return journals.values.filter { it.id in matchingIds && it.deletedAt == null && !it.isLocked }
    }

    override suspend fun insertTags(tags: List<TagEntity>) {
        tags.forEach { tagEntities.putIfAbsent(it.name, it) }
    }

    override suspend fun insertTag(tag: TagEntity) {
        tagEntities.putIfAbsent(tag.name, tag)
    }

    override suspend fun upsertTag(tag: TagEntity) {
        tagEntities[tag.name] = tag
    }

    override suspend fun upsertTags(tags: List<TagEntity>) {
        tags.forEach { tagEntities[it.name] = it }
    }

    override suspend fun markTagsExplicit(names: List<String>, updatedAt: Long) {
        names.forEach { name ->
            tagEntities[name]?.let { existing ->
                if (!existing.isExplicit) {
                    tagEntities[name] = existing.copy(
                        isExplicit = true,
                        updatedAt = if (existing.updatedAt == 0L) updatedAt else existing.updatedAt
                    )
                }
            }
        }
    }

    override fun observeMaxExplicitTagUpdatedAt(): Flow<Long> =
        flowOf(tagEntities.values.filter { it.isExplicit }.maxOfOrNull { it.updatedAt } ?: 0L)

    override suspend fun getMaxExplicitTagUpdatedAt(): Long =
        tagEntities.values.filter { it.isExplicit }.maxOfOrNull { it.updatedAt } ?: 0L

    override fun observeHasTagTombstones(): Flow<Boolean> =
        flowOf(tagTombstones.isNotEmpty())

    override suspend fun hasTagTombstones(): Boolean = tagTombstones.isNotEmpty()

    override suspend fun getTagByNameSync(name: String): TagEntity? = tagEntities[name]

    override fun observeTagWithCount(name: String): Flow<TagWithCount?> {
        val entity = tagEntities[name] ?: return flowOf(null)
        val count = crossRefs.count { ref ->
            ref.tagName == name && journals[ref.id]?.let { it.deletedAt == null && !it.isLocked } == true
        }
        return flowOf(
            TagWithCount(
                name = entity.name,
                category = entity.category,
                displayName = entity.displayName,
                icon = entity.icon,
                imageFileName = entity.imageFileName,
                shape = entity.shape,
                isExplicit = entity.isExplicit,
                updatedAt = entity.updatedAt,
                entryCount = count
            )
        )
    }

    override fun observeAllTagEntities(): Flow<List<TagEntity>> =
        flowOf(tagEntities.values.toList())

    override fun observeVisibleTagsWithCounts(): Flow<List<TagWithCount>> {
        val list = tagEntities.values.mapNotNull { entity ->
            val count = crossRefs.count { ref ->
                ref.tagName == entity.name && journals[ref.id]?.let { it.deletedAt == null && !it.isLocked } == true
            }
            if (!entity.isExplicit && count == 0) null
            else TagWithCount(
                name = entity.name,
                category = entity.category,
                displayName = entity.displayName,
                icon = entity.icon,
                imageFileName = entity.imageFileName,
                shape = entity.shape,
                isExplicit = entity.isExplicit,
                updatedAt = entity.updatedAt,
                entryCount = count
            )
        }
        return flowOf(list)
    }

    override suspend fun getVisibleTagsSync(): List<TagEntity> =
        tagEntities.values.filter { entity ->
            entity.isExplicit || crossRefs.any { ref ->
                ref.tagName == entity.name && journals[ref.id]?.let { it.deletedAt == null && !it.isLocked } == true
            }
        }

    override suspend fun getAllTagImageFileNamesSync(): List<String> =
        tagEntities.values.mapNotNull { it.imageFileName }

    override suspend fun insertTagTombstone(tombstone: DeletedTagTombstone) {
        tagTombstones.removeAll { it.name == tombstone.name }
        tagTombstones.add(tombstone)
    }

    override suspend fun insertTagTombstones(tombstones: List<DeletedTagTombstone>) {
        tombstones.forEach { insertTagTombstone(it) }
    }

    override suspend fun getAllTagTombstones(): List<DeletedTagTombstone> = tagTombstones.toList()

    override suspend fun deleteTagTombstone(name: String) {
        tagTombstones.removeAll { it.name == name }
    }

    override suspend fun deleteTagTombstones(names: List<String>) {
        val nameSet = names.toSet()
        tagTombstones.removeAll { it.name in nameSet }
    }

    override suspend fun deleteAllTagTombstones() {
        tagTombstones.clear()
    }

    override suspend fun insertJournalTagCrossRefs(crossRefs: List<JournalTagCrossRef>) {
        this.crossRefs.addAll(crossRefs)
    }

    override suspend fun deleteTagsForJournal(journalId: String) {
        crossRefs.removeAll { it.id == journalId }
    }

    override suspend fun deleteTagsForJournals(journalIds: List<String>) {
        val ids = journalIds.toSet()
        crossRefs.removeAll { it.id in ids }
    }

    override suspend fun deleteOrphanedCrossRefs() {
        val validIds = journals.keys
        crossRefs.removeAll { it.id !in validIds }
    }

    override suspend fun deleteAllCrossRefs() {
        crossRefs.clear()
    }

    override suspend fun deleteAllTags() {
        tags.clear()
    }

    override suspend fun deleteOrphanedTags() {
        val usedTags = crossRefs.map { it.tagName }.toSet()
        tags.removeAll { it !in usedTags }
    }

    override fun getTagSuggestions(query: String): Flow<List<String>> = flowOf(emptyList())

    override fun getAllUniqueTags(): Flow<List<String>> = flowOf(tags.toList())

    override fun getAllTagCounts(): Flow<List<TagCount>> = flowOf(emptyList())

    override fun getJournalsWithAllTags(tags: List<String>, tagCount: Int): Flow<List<JournalEntity>> =
        flowOf(emptyList())

    override fun getLockedJournals(): Flow<List<JournalEntity>> =
        flowOf(journals.values.filter { it.deletedAt == null && it.isLocked })

    override fun getLockedJournalsCount(): Flow<Int> =
        flowOf(journals.values.count { it.deletedAt == null && it.isLocked })

    override suspend fun updateTagName(oldName: String, newName: String) {
        tagEntities.remove(oldName)?.let { old ->
            tagEntities[newName] = old.copy(name = newName)
        }
    }

    override suspend fun getAllJournalsByTagNameSync(tagName: String): List<JournalEntity> {
        val matchingIds = crossRefs.filter { it.tagName == tagName }.map { it.id }.toSet()
        return journals.values.filter { it.id in matchingIds }
    }

    override suspend fun copyTagCrossRefs(oldName: String, newName: String) {
        val newRefs = crossRefs.filter { it.tagName == oldName }.map { JournalTagCrossRef(it.id, newName) }
        crossRefs.addAll(newRefs)
    }

    override suspend fun deleteTagCrossRefs(tagName: String) {
        crossRefs.removeAll { it.tagName == tagName }
    }

    override suspend fun updateTagCrossRefName(oldName: String, newName: String) {
        copyTagCrossRefs(oldName, newName)
        deleteTagCrossRefs(oldName)
    }

    override suspend fun deleteTag(tagName: String) {
        tagEntities.remove(tagName)
    }

    override fun getDeletedJournals(): Flow<List<JournalEntity>> =
        flowOf(journals.values.filter { it.deletedAt != null })

    override suspend fun getDeletedJournalsSync(): List<JournalEntity> =
        journals.values.filter { it.deletedAt != null }

    override suspend fun softDeleteJournal(id: String, timestamp: Long) {
        journals[id]?.let { journals[id] = it.copy(deletedAt = timestamp, updatedAt = timestamp) }
    }

    override suspend fun hardDeleteJournal(id: String) {
        journals.remove(id)
    }

    override suspend fun getJournalsByIdsSync(ids: List<String>): List<JournalEntity> =
        ids.mapNotNull { journals[it] }

    override suspend fun hardDeleteJournals(ids: List<String>) {
        ids.forEach { journals.remove(it) }
    }

    override suspend fun softDeleteAllJournals(timestamp: Long) {
        journals.keys.forEach { id ->
            journals[id]?.let { journals[id] = it.copy(deletedAt = timestamp, updatedAt = timestamp) }
        }
    }

    override suspend fun restoreAllJournals(timestamp: Long) {
        journals.keys.forEach { id ->
            journals[id]?.let { journals[id] = it.copy(deletedAt = null, updatedAt = timestamp) }
        }
    }

    override suspend fun emptyBin() {
        journals.values.removeAll { it.deletedAt != null }
    }

    override suspend fun getJournalsToSync(threshold: Long): List<JournalEntity> = emptyList()

    override suspend fun updateSyncStatus(id: String, cloudId: String, syncedAt: Long) {
        journals[id]?.let { journals[id] = it.copy(cloudId = cloudId, syncedAt = syncedAt) }
    }

    override suspend fun resetAllSyncStatuses() {
        journals.keys.forEach { id ->
            journals[id]?.let { journals[id] = it.copy(cloudId = null, syncedAt = null) }
        }
    }

    override suspend fun insertTombstone(tombstone: DeletedJournalTombstone) {
        tombstones.add(tombstone)
    }

    override suspend fun getAllTombstones(): List<DeletedJournalTombstone> = tombstones.toList()

    override suspend fun deleteTombstone(id: String) {
        tombstones.removeAll { it.id == id }
    }

    override suspend fun getOldDeletedJournals(threshold: Long): List<JournalEntity> = emptyList()

    override suspend fun insertTombstones(tombstones: List<DeletedJournalTombstone>) {
        this.tombstones.addAll(tombstones)
    }

    override suspend fun bumpJournalTimestampsByTag(tagName: String, timestamp: Long) {
        val ids = crossRefs.filter { it.tagName == tagName }.map { it.id }.toSet()
        ids.forEach { id ->
            journals[id]?.let { journals[id] = it.copy(updatedAt = timestamp) }
        }
    }

    override suspend fun hasUnsyncedJournals(threshold: Long): Boolean = false

    override fun observeHasUnsyncedJournals(threshold: Long): Flow<Boolean> = flowOf(false)

    override suspend fun hasTombstones(): Boolean = tombstones.isNotEmpty()

    override fun observeHasTombstones(): Flow<Boolean> = flowOf(tombstones.isNotEmpty())
}
