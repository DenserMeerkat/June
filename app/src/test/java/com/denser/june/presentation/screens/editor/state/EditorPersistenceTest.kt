package com.denser.june.presentation.screens.editor.state

import androidx.compose.ui.text.TextRange
import com.denser.june.core.data.database.journal.DeletedTagTombstone
import com.denser.june.core.data.database.journal.JournalMetadataEntity
import com.denser.june.core.domain.model.*
import com.denser.june.core.domain.model.enums.TagShape
import com.denser.june.core.domain.repository.JournalRepository
import com.denser.june.presentation.screens.editor.EditorState
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class EditorPersistenceTest {

    private class FakeJournalRepo : JournalRepository {
        val journals = linkedMapOf<String, Journal>()
        private var nextId = 1

        override suspend fun insertJournal(journal: Journal): String {
            val id = journal.id.ifBlank { "j_${nextId++}" }
            journals[id] = journal.copy(id = id)
            return id
        }

        override suspend fun updateJournal(journal: Journal) {
            journals[journal.id] = journal
        }

        override suspend fun getJournalById(id: String): Journal? = journals[id]
        override suspend fun softDeleteJournal(id: String) {
            journals[id]?.let { journals[id] = it.copy(deletedAt = 1L) }
        }
        override suspend fun restoreJournal(id: String) {
            journals[id]?.let { journals[id] = it.copy(deletedAt = null) }
        }
        override fun getJournals(query: String?, isBookmarked: Boolean?, isDraft: Boolean?, hasLocation: Boolean?, hasSong: Boolean?, hasMedia: Boolean?, hasAudio: Boolean?): Flow<List<Journal>> = flowOf(journals.values.toList())
        override suspend fun getAllJournals(): List<Journal> = journals.values.toList()
        override suspend fun getAllJournalMetadata(): List<JournalMetadataEntity> = emptyList()
        override suspend fun <R> runInTransaction(block: suspend () -> R): R = block()
        override suspend fun getLatestJournal(): Journal? = journals.values.lastOrNull()
        override fun observePreviousJournalId(id: String, dateTime: Long, createdAt: Long, isLocked: Boolean): Flow<String?> =
            flowOf(
                journals.values
                    .filter { it.deletedAt == null && !it.isDraft && it.isLocked == isLocked }
                    .filter {
                        it.dateTime < dateTime ||
                            (it.dateTime == dateTime && it.createdAt < createdAt) ||
                            (it.dateTime == dateTime && it.createdAt == createdAt && it.id < id)
                    }
                    .maxWithOrNull(compareBy({ it.dateTime }, { it.createdAt }, { it.id }))
                    ?.id
            )
        override fun observeNextJournalId(id: String, dateTime: Long, createdAt: Long, isLocked: Boolean): Flow<String?> =
            flowOf(
                journals.values
                    .filter { it.deletedAt == null && !it.isDraft && it.isLocked == isLocked }
                    .filter {
                        it.dateTime > dateTime ||
                            (it.dateTime == dateTime && it.createdAt > createdAt) ||
                            (it.dateTime == dateTime && it.createdAt == createdAt && it.id > id)
                    }
                    .minWithOrNull(compareBy({ it.dateTime }, { it.createdAt }, { it.id }))
                    ?.id
            )
        override fun getJournalsByDateRange(startDate: Long, endDate: Long): Flow<List<Journal>> = flowOf(emptyList())
        override fun getJournalsByMultipleTags(tags: List<String>): Flow<List<Journal>> = flowOf(emptyList())
        override fun getLockedJournals(): Flow<List<Journal>> = flowOf(emptyList())
        override fun getLockedJournalsCount(): Flow<Int> = flowOf(0)
        override suspend fun insertJournalsBatch(journals: List<Journal>) = Unit
        override suspend fun hardDeleteJournal(id: String) { journals.remove(id) }
        override suspend fun hardDeleteJournals(ids: List<String>, createTombstonesForSynced: Boolean) = Unit
        override suspend fun deleteAllJournals() = journals.clear()
        override suspend fun emptyBin() = Unit
        override suspend fun restoreAllJournals() = Unit
        override suspend fun updateJournalsBatch(journals: List<Journal>) = Unit
        override fun getDeletedJournals(): Flow<List<Journal>> = flowOf(emptyList())
        override suspend fun getJournalsToSync(threshold: Long): List<Journal> = emptyList()
        override suspend fun getAllJournalsIncludeDeletedSync(): List<Journal> = journals.values.toList()
        override suspend fun getOldDeletedJournals(threshold: Long): List<Journal> = emptyList()
        override suspend fun updateSyncStatus(id: String, cloudId: String, syncedAt: Long) = Unit
        override suspend fun updateSyncStatusBatch(updates: List<SyncStatusUpdate>) = Unit
        override suspend fun resetAllSyncStatuses() = Unit
        override suspend fun getAllTombstones(): List<String> = emptyList()
        override suspend fun deleteTombstone(id: String) = Unit
        override fun getTagSuggestions(query: String): Flow<List<String>> = flowOf(emptyList())
        override fun getUniqueTags(): Flow<List<String>> = flowOf(emptyList())
        override fun getTagCounts(): Flow<Map<String, Int>> = flowOf(emptyMap())
        override fun observeTags(): Flow<List<Tag>> = flowOf(emptyList())
        override fun observeTagMetadata(): Flow<List<Tag>> = flowOf(emptyList())
        override fun observeTag(name: String): Flow<Tag?> = flowOf(null)
        override suspend fun getTagByName(name: String): Tag? = null
        override suspend fun upsertTag(tag: Tag) = Unit
        override suspend fun updateTagCustomization(name: String, displayName: String?, icon: String?, imageFileName: String?, shape: TagShape?) = Unit
        override suspend fun upsertTagsFromSync(tags: List<Tag>) = Unit
        override suspend fun getVisibleTagsSync(): List<Tag> = emptyList()
        override suspend fun getAllTagImageFileNames(): Set<String> = emptySet()
        override suspend fun getAllTagTombstones(): List<DeletedTagTombstone> = emptyList()
        override suspend fun deleteTagTombstone(name: String) = Unit
        override suspend fun deleteTagTombstones(names: List<String>) = Unit
        override suspend fun deleteTagFromSync(name: String) = Unit
        override suspend fun toggleBookmark(id: String) = Unit
        override suspend fun toggleLock(id: String) = Unit
        override suspend fun renameTag(oldName: String, newName: String) = Unit
        override suspend fun deleteTag(tagName: String) = Unit
        override fun observeHasUnsyncedJournals(threshold: Long): Flow<Boolean> = flowOf(false)
        override suspend fun hasUnsyncedJournals(threshold: Long): Boolean = false
        override fun observeHasTombstones(): Flow<Boolean> = flowOf(false)
        override suspend fun hasTombstones(): Boolean = false
        override fun observeMaxExplicitTagUpdatedAt(): Flow<Long> = flowOf(0L)
        override suspend fun getMaxExplicitTagUpdatedAt(): Long = 0L
        override fun observeHasTagTombstones(): Flow<Boolean> = flowOf(false)
        override suspend fun hasTagTombstones(): Boolean = false
    }

    private class Harness {
        val repo = FakeJournalRepo()
        val deletedMedia = mutableListOf<String>()
        val deletedAudios = mutableListOf<String>()
        val uncompressedFiles = mutableSetOf<String>()
        val restoredOriginals = mutableListOf<String>()
        val cleanedOriginals = mutableListOf<String>()
        val persistence = EditorPersistence(
            journalRepo = repo,
            deleteMediaFile = { deletedMedia.add(it) },
            deleteAudioFile = { deletedAudios.add(it) },
            hasUncompressedOriginal = { it in uncompressedFiles },
            restoreUncompressedOriginal = {
                restoredOriginals.add(it)
                uncompressedFiles.remove(it)
            },
            cleanUncompressedOriginal = {
                cleanedOriginals.add(it)
                uncompressedFiles.remove(it)
            }
        )
    }

    private fun snapshotFrom(state: EditorState, text: String = state.content) = EditorSnapshot(
        title = state.title,
        body = BodySnapshot.PlainText(text, TextRange(text.length)),
        emoji = state.emoji,
        dateTime = state.dateTime,
        tags = state.tags,
        images = state.images,
        audios = state.audios,
        songDetails = state.songDetails,
        location = state.location,
        mediaLayout = state.mediaLayout,
        font = state.font,
        fontVariation = state.fontVariation,
        theme = state.theme
    )

    private fun sampleAudio(id: String, path: String) = JournalAudio(
        id = id,
        path = path,
        durationMs = 4_000L,
        title = id,
        format = "m4a",
        size = 512L,
        waveform = emptyList(),
        createdAt = 1_000L
    )

    @Test
    fun addSaveUndoSaveCloseProtectsFileInRedoThenDeletesWhenUnreferenced() = runBlocking {
        val h = Harness()
        val history = EditorHistory()
        val base = EditorState(journalId = "j1", isDraft = false, dateTime = 1_000L)
        h.persistence.setBaseline(base.toJournal())

        val withPhoto = base.copy(images = listOf("m1.jpg"), isDirty = true)
        h.persistence.trackCreatedMedia("m1.jpg")
        history.record(snapshotFrom(base), force = true, scope = HistoryScope.Items)

        val saved1 = h.persistence.savePublished(withPhoto, "", history)
        assertNotNull(saved1)
        assertTrue(h.deletedMedia.isEmpty())

        history.undo(snapshotFrom(withPhoto), itemsOnly = true)
        h.persistence.markMediaRemoved("m1.jpg")
        val saved2 = h.persistence.savePublished(base.copy(isDirty = true), "", history)
        assertNotNull(saved2)
        assertTrue("File still referenced in redoStack must not be deleted yet", h.deletedMedia.isEmpty())

        history.clear()
        h.persistence.cleanupOnClear(base.copy(isDirty = false))
        assertEquals(listOf("m1.jpg"), h.deletedMedia)
    }

    @Test
    fun addUndoToCleanThenCloseDeletesUnsavedSessionFiles() {
        val h = Harness()
        val base = EditorState(journalId = "j1", isDraft = false, dateTime = 1_000L, isDirty = false)
        h.persistence.setBaseline(base.toJournal())

        h.persistence.trackCreatedMedia("temp_m.jpg")
        h.persistence.trackCreatedAudio("temp_a.m4a")
        h.persistence.cleanupOnClear(base)

        assertEquals(listOf("temp_m.jpg"), h.deletedMedia)
        assertEquals(listOf("temp_a.m4a"), h.deletedAudios)
    }

    @Test
    fun lightboxCompressDeleteDiscardRestoresUncompressedOriginalForDeletedPhoto() {
        val h = Harness()
        val baseline = EditorState(
            journalId = "j1",
            isDraft = false,
            dateTime = 1_000L,
            images = listOf("p1.jpg", "p2.jpg")
        )
        h.persistence.setBaseline(baseline.toJournal())
        h.uncompressedFiles.add("p1.jpg")
        h.uncompressedFiles.add("p2.jpg")

        h.persistence.discardUnsavedFiles(currentImages = listOf("p2.jpg"))

        assertEquals(setOf("p1.jpg", "p2.jpg"), h.restoredOriginals.toSet())
        assertTrue(h.uncompressedFiles.isEmpty())
    }

    @Test
    fun savePublishedCleansUncompressedOriginalsAfterPersist() = runBlocking {
        val h = Harness()
        val history = EditorHistory()
        val baseline = EditorState(journalId = "j1", isDraft = false, dateTime = 1_000L, images = listOf("p1.jpg"))
        h.persistence.setBaseline(baseline.toJournal())
        h.uncompressedFiles.add("p1.jpg")

        assertTrue(h.persistence.isDirty(baseline, ""))
        h.persistence.savePublished(baseline, "", history)

        assertEquals(listOf("p1.jpg"), h.cleanedOriginals)
        assertTrue(h.uncompressedFiles.isEmpty())
    }

    @Test
    fun deleteUndoSaveNeverDeletesRestoredFile() = runBlocking {
        val h = Harness()
        val history = EditorHistory()
        val audio = sampleAudio("a1", "a1.m4a")
        val baseline = EditorState(
            journalId = "j1",
            isDraft = false,
            dateTime = 1_000L,
            images = listOf("p1.jpg"),
            audios = listOf(audio)
        )
        h.persistence.setBaseline(baseline.toJournal())

        history.record(snapshotFrom(baseline), force = true, scope = HistoryScope.Items)
        h.persistence.markMediaRemoved("p1.jpg")
        h.persistence.markAudioRemoved("a1.m4a")

        val afterUndo = history.undo(snapshotFrom(baseline.copy(images = emptyList(), audios = emptyList())), itemsOnly = true)!!
        assertEquals(listOf("p1.jpg"), afterUndo.images)
        h.persistence.savePublished(baseline.copy(isDirty = true), "", history)
        h.persistence.cleanupOnClear(baseline.copy(isDirty = false))

        assertTrue(h.deletedMedia.isEmpty())
        assertTrue(h.deletedAudios.isEmpty())
    }

    @Test
    fun overflowEvictionDeletesRemovedFileOnceUnreferenced() {
        val h = Harness()
        val history = EditorHistory(maxSize = 1)
        val baseline = EditorState(journalId = "j1", isDraft = false, dateTime = 1_000L)
        h.persistence.setBaseline(baseline.toJournal())

        h.persistence.trackCreatedMedia("orphan.jpg")
        history.record(snapshotFrom(baseline.copy(images = listOf("orphan.jpg"))), force = true, scope = HistoryScope.Items)
        h.persistence.markMediaRemoved("orphan.jpg")

        h.persistence.pruneUnreferencedDeletes(baseline, history)
        assertTrue(h.deletedMedia.isEmpty())

        history.record(snapshotFrom(baseline.copy(title = "next")), force = true, scope = HistoryScope.Editor)
        h.persistence.pruneUnreferencedDeletes(baseline, history)
        assertEquals(listOf("orphan.jpg"), h.deletedMedia)
    }

    @Test
    fun persistPreservesExistingMultiLocationAndMultiSongLists() = runBlocking {
        val h = Harness()
        val history = EditorHistory()
        val loc1 = JournalLocation(latitude = 1.0, longitude = 2.0, name = "A")
        val loc2 = JournalLocation(latitude = 3.0, longitude = 4.0, name = "B")
        val song1 = SongDetails(title = "S1", artistName = "A1")
        val song2 = SongDetails(title = "S2", artistName = "A2")
        val existing = EditorState(
            journalId = "j1",
            isDraft = false,
            dateTime = 1_000L,
            location = loc1,
            songDetails = song1
        ).toJournal().copy(
            locations = listOf(loc1, loc2),
            songs = listOf(song1, song2)
        )
        h.repo.journals[existing.id] = existing
        h.persistence.setBaseline(existing)

        val edited = EditorState(
            journalId = "j1",
            title = "Edited",
            isDraft = false,
            dateTime = 1_000L,
            location = loc1,
            songDetails = song1
        )
        val saved = h.persistence.savePublished(edited, "", history)!!

        assertEquals(listOf(loc1, loc2), saved.locations)
        assertEquals(listOf(song1, song2), saved.songs)
    }

    @Test
    fun defaultEquivalentMediaLayoutIsNotDirtyAndPersistsAsNull() = runBlocking {
        val h = Harness()
        val history = EditorHistory()
        val baseline = EditorState(
            journalId = "j1",
            isDraft = false,
            dateTime = 1_000L,
            images = listOf("a.jpg", "b.jpg")
        )
        h.persistence.setBaseline(baseline.toJournal())
        val defaultLayout = listOf(
            MediaLayoutBlock.MediaGroup(id = "mg1", items = listOf("b.jpg", "a.jpg"))
        )
        val withDefaultLayout = baseline.copy(mediaLayout = defaultLayout)

        assertFalse(h.persistence.isDirty(withDefaultLayout, ""))

        val saved = h.persistence.savePublished(withDefaultLayout.copy(title = "Change"), "", history)!!
        assertNull(saved.mediaLayout)
    }

    @Test
    fun addUndoSaveRedoDiscardStillDeletesUnpersistedSessionFile() = runBlocking {
        val h = Harness()
        val history = EditorHistory()
        val base = EditorState(journalId = "j1", isDraft = false, dateTime = 1_000L)
        h.persistence.setBaseline(base.toJournal())

        val withPhoto = base.copy(images = listOf("temp.jpg"), isDirty = true)
        h.persistence.trackCreatedMedia("temp.jpg")
        history.record(snapshotFrom(base), force = true, scope = HistoryScope.Items)

        history.undo(snapshotFrom(withPhoto), itemsOnly = true)
        h.persistence.markMediaRemoved("temp.jpg")
        h.persistence.savePublished(base.copy(title = "Edited", isDirty = true), "", history)
        assertTrue(h.deletedMedia.isEmpty())

        history.redo(snapshotFrom(base.copy(title = "Edited")), itemsOnly = true)
        h.persistence.discardUnsavedFiles(currentImages = listOf("temp.jpg"))
        assertEquals(listOf("temp.jpg"), h.deletedMedia)
    }

    @Test
    fun nonPlusUnrelatedEditPreservesSavedPlusStyling() = runBlocking {
        val h = Harness()
        val history = EditorHistory()
        val theme = JournalTheme(primaryColor = 0xFF336699.toInt(), style = "TonalSpot")
        val existing = EditorState(
            journalId = "j1",
            title = "Old",
            isDraft = false,
            dateTime = 1_000L,
            font = "Playfair",
            theme = theme
        ).toJournal()
        h.repo.journals[existing.id] = existing
        h.persistence.setBaseline(existing)

        val edited = EditorState(
            journalId = "j1",
            title = "New",
            isDraft = false,
            dateTime = 1_000L,
            font = null,
            theme = null,
            isDirty = true
        )
        val saved = h.persistence.savePublished(
            state = edited,
            currentMarkdown = "",
            history = history,
            isPlus = false,
            stripPlusStyling = false
        )!!

        assertEquals("Playfair", saved.font)
        assertEquals(theme, saved.theme)
    }

    @Test
    fun nonPlusExplicitStripRemovesSavedPlusStyling() = runBlocking {
        val h = Harness()
        val history = EditorHistory()
        val theme = JournalTheme(primaryColor = 0xFF336699.toInt(), style = "TonalSpot")
        val existing = EditorState(
            journalId = "j1",
            title = "Old",
            isDraft = false,
            dateTime = 1_000L,
            font = "Playfair",
            theme = theme
        ).toJournal()
        h.repo.journals[existing.id] = existing
        h.persistence.setBaseline(existing)

        val edited = EditorState(
            journalId = "j1",
            title = "New",
            isDraft = false,
            dateTime = 1_000L,
            font = null,
            theme = null,
            isDirty = true
        )
        val saved = h.persistence.savePublished(
            state = edited,
            currentMarkdown = "",
            history = history,
            isPlus = false,
            stripPlusStyling = true
        )!!

        assertNull(saved.font)
        assertNull(saved.theme)
    }

    @Test
    fun saveDraftSkipsWhileMediaProcessing() = runBlocking {
        val h = Harness()
        val history = EditorHistory()
        val draft = EditorState(
            title = "Draft",
            isDraft = true,
            dateTime = 1_000L,
            images = listOf("m1.mp4"),
            processingMediaPaths = setOf("m1.mp4"),
            isDirty = true
        )

        val saved = h.persistence.saveDraft(draft, "Hello", history)
        assertNull(saved)
        assertTrue(h.repo.journals.isEmpty())
    }

    @Test
    fun nonPlusDraftAutoSaveStripsPlusStyling() = runBlocking {
        val h = Harness()
        val history = EditorHistory()
        val theme = JournalTheme(primaryColor = 0xFF336699.toInt(), style = "TonalSpot")
        val draft = EditorState(
            title = "Draft",
            isDraft = true,
            dateTime = 1_000L,
            font = "Playfair",
            theme = theme,
            isDirty = true
        )

        val saved = h.persistence.saveDraft(
            state = draft,
            currentMarkdown = "Hello",
            history = history,
            isPlus = false
        )!!

        assertNull(saved.font)
        assertNull(saved.fontVariation)
        assertNull(saved.theme)
    }

    @Test
    fun updateBaselineTagRenameKeepsJournalCleanWithDistinctMerge() {
        val h = Harness()
        val existing = EditorState(
            journalId = "j1",
            isDraft = false,
            dateTime = 1_000L,
            tags = listOf("#old", "#new")
        ).toJournal()
        h.persistence.setBaseline(existing)

        h.persistence.updateBaselineTagRename("#old", "#new")
        val updatedState = EditorState(
            journalId = "j1",
            isDraft = false,
            dateTime = 1_000L,
            tags = listOf("#new")
        )

        assertFalse(h.persistence.isDirty(updatedState, ""))
        assertEquals(listOf("#new"), h.persistence.existingJournal?.tags)
    }

    @Test
    fun savePublishedClearsSyncedAtWhenMediaWasCompressed() = runBlocking {
        val h = Harness()
        val history = EditorHistory()
        val existing = EditorState(
            journalId = "j1",
            isDraft = false,
            dateTime = 1_000L,
            images = listOf("p1.jpg"),
            syncedAt = 5_000L,
            cloudId = "cloud_1"
        ).toJournal()
        h.persistence.setBaseline(existing)
        h.uncompressedFiles.add("p1.jpg")

        val saved = h.persistence.savePublished(
            state = EditorState(
                journalId = "j1",
                isDraft = false,
                dateTime = 1_000L,
                images = listOf("p1.jpg"),
                syncedAt = 5_000L,
                cloudId = "cloud_1"
            ),
            currentMarkdown = "",
            history = history
        )!!

        assertNull(saved.syncedAt)
        assertEquals(listOf("p1.jpg"), h.cleanedOriginals)
    }
}
