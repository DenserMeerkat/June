package com.denser.june.core.data.repository

import com.denser.june.core.data.database.journal.*
import com.denser.june.core.domain.model.Journal
import com.denser.june.core.domain.model.enums.*
import com.denser.june.core.sync.fakes.FakeJournalDao
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.*

class JournalTagRepositoryTest {

    private lateinit var fakeDao: FakeJournalDao
    private lateinit var repository: JournalRepositoryImpl

    @Before
    fun setUp() {
        fakeDao = FakeJournalDao()
        repository = JournalRepositoryImpl(journalDao = fakeDao)
    }

    private fun addJournalWithTags(
        id: String,
        tags: List<String>,
        isLocked: Boolean = false,
        deletedAt: Long? = null,
        updatedAt: Long = 1000L
    ): JournalEntity {
        val entity = JournalEntity(
            id = id,
            title = "Title $id",
            content = "Content $id",
            dateTime = 1000L,
            tags = tags,
            isLocked = isLocked,
            deletedAt = deletedAt,
            updatedAt = updatedAt
        )
        fakeDao.journals[id] = entity
        tags.forEach { tag ->
            fakeDao.tags.add(tag)
            fakeDao.crossRefs.add(JournalTagCrossRef(id, tag))
        }
        return entity
    }

    @Test
    fun renameTag_mergesTagsWhenTargetTagAlreadyExists() = runTest {
        addJournalWithTags("j1", listOf("trip"))
        addJournalWithTags("j2", listOf("travel"))
        addJournalWithTags("j3", listOf("trip", "travel"))

        repository.renameTag("trip", "travel")

        assertTrue(fakeDao.tags.contains("travel"))
        assertFalse(fakeDao.tags.contains("trip"))

        assertEquals(listOf("travel"), fakeDao.journals["j1"]?.tags)
        assertEquals(listOf("travel"), fakeDao.journals["j2"]?.tags)
        assertEquals(listOf("travel"), fakeDao.journals["j3"]?.tags)

        val j3Refs = fakeDao.crossRefs.filter { it.id == "j3" }
        assertEquals(1, j3Refs.size)
        assertEquals("travel", j3Refs.first().tagName)

        val tripRefs = fakeDao.crossRefs.filter { it.tagName == "trip" }
        assertTrue(tripRefs.isEmpty())
    }

    @Test
    fun renameTag_updatesLockedAndTrashJournals() = runTest {
        addJournalWithTags("j_locked", listOf("trip"), isLocked = true)
        addJournalWithTags("j_trash", listOf("trip"), deletedAt = 5000L)

        repository.renameTag("trip", "travel")

        assertEquals(listOf("travel"), fakeDao.journals["j_locked"]?.tags)
        assertEquals(listOf("travel"), fakeDao.journals["j_trash"]?.tags)

        val lockedRef = fakeDao.crossRefs.firstOrNull { it.id == "j_locked" }
        val trashRef = fakeDao.crossRefs.firstOrNull { it.id == "j_trash" }

        assertEquals("travel", lockedRef?.tagName)
        assertEquals("travel", trashRef?.tagName)
    }

    @Test
    fun renameTag_doesNotBumpTimestampOnUnchangedJournals() = runTest {
        val initialTimestamp = 1000L
        addJournalWithTags("j_trip", listOf("trip"), updatedAt = initialTimestamp)
        addJournalWithTags("j_travel", listOf("travel"), updatedAt = initialTimestamp)

        repository.renameTag("trip", "travel")

        assertTrue((fakeDao.journals["j_trip"]?.updatedAt ?: 0L) > initialTimestamp)
        assertEquals(initialTimestamp, fakeDao.journals["j_travel"]?.updatedAt)
    }

    @Test
    fun renameTag_handlesSimpleRenameWhenTargetDoesNotExist() = runTest {
        addJournalWithTags("j1", listOf("nature"))

        repository.renameTag("nature", "wildlife")

        assertTrue(fakeDao.tags.contains("wildlife"))
        assertFalse(fakeDao.tags.contains("nature"))
        assertEquals(listOf("wildlife"), fakeDao.journals["j1"]?.tags)

        val j1Ref = fakeDao.crossRefs.firstOrNull { it.id == "j1" }
        assertEquals("wildlife", j1Ref?.tagName)
    }

    @Test
    fun renameTag_noOpOnSameNameOrBlank() = runTest {
        addJournalWithTags("j1", listOf("trip"))

        repository.renameTag("trip", "trip")
        repository.renameTag("trip", "   ")
        repository.renameTag("", "travel")

        assertTrue(fakeDao.tags.contains("trip"))
        assertEquals(listOf("trip"), fakeDao.journals["j1"]?.tags)
    }

    @Test
    fun deleteTag_removesTagFromAllJournalsAndCrossRefs() = runTest {
        addJournalWithTags("j_normal", listOf("trip", "other"))
        addJournalWithTags("j_locked", listOf("trip"), isLocked = true)
        addJournalWithTags("j_trash", listOf("trip"), deletedAt = 5000L)

        repository.deleteTag("trip")

        assertFalse(fakeDao.tags.contains("trip"))
        val remainingTripRefs = fakeDao.crossRefs.filter { it.tagName == "trip" }
        assertTrue(remainingTripRefs.isEmpty())

        assertEquals(listOf("other"), fakeDao.journals["j_normal"]?.tags)
        assertEquals(emptyList<String>(), fakeDao.journals["j_locked"]?.tags)
        assertEquals(emptyList<String>(), fakeDao.journals["j_trash"]?.tags)
    }

    @Test
    fun updateJournal_preservesExistingTagCustomizationMetadata() = runTest {
        repository.updateTagCustomization(
            name = "@densermeerkat",
            displayName = "Denser Meerkat",
            icon = "person",
            imageFileName = "tag_abc.jpg",
            shape = TagShape.COOKIE_4_SIDED
        )

        repository.insertJournal(
            Journal(
                id = "j1",
                title = "Note",
                content = "Body",
                tags = listOf("@densermeerkat"),
                createdAt = 1000L,
                updatedAt = 1000L,
                dateTime = 1000L
            )
        )

        val stored = repository.getTagByName("@densermeerkat")
        assertEquals("Denser Meerkat", stored?.displayName)
        assertEquals("person", stored?.icon)
        assertEquals("tag_abc.jpg", stored?.imageFileName)
        assertEquals(TagShape.COOKIE_4_SIDED, stored?.shape)
    }

    @Test
    fun renameTag_convertingPersonToSpace_clearsDisplayNameAndPreservesIcon() = runTest {
        repository.updateTagCustomization(
            name = "@alex_kim",
            displayName = "Alex Kim",
            icon = "work",
            imageFileName = null,
            shape = TagShape.FLOWER
        )

        repository.renameTag("@alex_kim", "Work")

        val stored = repository.getTagByName("Work")
        assertNotNull(stored)
        assertEquals(TagCategory.Spaces, stored?.category)
        assertNull(stored?.displayName)
        assertEquals("work", stored?.icon)
        assertEquals(TagShape.FLOWER, stored?.shape)
    }

    @Test
    fun emptyBin_keepsEmptyExplicitTagsAndHidesVaultOnlyTags() = runTest {
        repository.updateTagCustomization(
            name = "Travel",
            displayName = null,
            icon = "flight",
            imageFileName = null,
            shape = null
        )
        repository.insertJournal(
            Journal(
                id = "j_vault",
                title = "Secret",
                content = "Locked",
                tags = listOf("@secret_person"),
                isLocked = true,
                createdAt = 1000L,
                updatedAt = 1000L,
                dateTime = 1000L
            )
        )

        repository.emptyBin()

        val visible = repository.observeTags().first().map { it.name }
        assertTrue("Travel" in visible)
        assertFalse("@secret_person" in visible)
    }

    @Test
    fun tagCategory_defaultShapesMatchDesign() {
        assertEquals(TagShape.SQUARE, TagCategory.Spaces.defaultShape())
        assertEquals(TagShape.CIRCLE, TagCategory.People.defaultShape())
        assertEquals(TagShape.SUNNY, TagCategory.Topics.defaultShape())
        assertEquals(15, TagShape.FREE_SHAPE_COUNT)
        assertTrue(TagCategory.entries.all { it.defaultShape().isFree })
        assertFalse(TagShape.entries[TagShape.FREE_SHAPE_COUNT].isFree)
    }

    @Test
    fun insertJournalsBatch_replacesOldCrossRefsAndClearsDeletedTagTombstone() = runTest {
        repository.insertJournal(
            Journal(
                id = "j_batch",
                title = "Old",
                content = "Old body",
                tags = listOf("#old_tag"),
                createdAt = 1000L,
                updatedAt = 1000L,
                dateTime = 1000L
            )
        )
        repository.deleteTag("#reborn")
        assertTrue(fakeDao.tagTombstones.any { it.name == "#reborn" })

        repository.insertJournalsBatch(
            listOf(
                Journal(
                    id = "j_batch",
                    title = "New",
                    content = "New body",
                    tags = listOf("#reborn", "   "),
                    createdAt = 1000L,
                    updatedAt = 2000L,
                    dateTime = 1000L
                )
            )
        )

        val crossRefs = fakeDao.crossRefs.filter { it.id == "j_batch" }.map { it.tagName }
        assertEquals(listOf("#reborn"), crossRefs)
        assertFalse(fakeDao.tagTombstones.any { it.name == "#reborn" })
    }
}
