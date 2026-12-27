package com.denser.june.core.domain.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaLayoutOpsTest {

    private fun audio(id: String, title: String? = null) = JournalAudio(
        id = id,
        path = "/data/audios/$id.m4a",
        durationMs = 5_000L,
        title = title
    )

    private val song = SongDetails(title = "Track", artistName = "Artist")
    private val loc = JournalLocation(latitude = 12.3, longitude = 45.6, name = "Cafe")

    @Test
    fun reconcile_nullLayout_matchesDefaultReversedChunksAndOrder() {
        val images = listOf("/m/p1.jpg", "/m/p2.jpg", "/m/p3.jpg", "/m/p4.jpg")
        val audios = listOf(audio("a1"), audio("a2"))

        val resolved = reconcileMediaLayout(images, audios, song, loc, savedLayout = null)

        assertEquals(6, resolved.size)
        val first = resolved[0] as ResolvedMediaBlock.MediaGroup
        assertEquals(listOf("/m/p4.jpg", "/m/p3.jpg", "/m/p2.jpg"), first.paths)
        assertEquals(MediaGroupLayout.HERO_START, first.layout)

        val second = resolved[1] as ResolvedMediaBlock.MediaGroup
        assertEquals(listOf("/m/p1.jpg"), second.paths)
        assertEquals(MediaGroupLayout.SINGLE, second.layout)

        assertEquals(listOf("a1"), (resolved[2] as ResolvedMediaBlock.Audio).audios.map { it.id })
        assertEquals(listOf("a2"), (resolved[3] as ResolvedMediaBlock.Audio).audios.map { it.id })

        assertTrue(resolved[4] is ResolvedMediaBlock.Song)
        assertTrue(resolved[5] is ResolvedMediaBlock.Map)
        assertEquals(resolved.map { it.stableKey }.distinct().size, resolved.size)
    }

    @Test
    fun reconcile_appendsNewAttachmentsInPickerOrderWithoutDisturbingCustomOrder() {
        val saved = listOf(
            MediaLayoutBlock.Song,
            MediaLayoutBlock.MediaGroup("g1", listOf("p1.jpg"), MediaGroupLayout.SINGLE)
        )
        val images = listOf("/m/p1.jpg", "/m/p2.jpg", "/m/p3.jpg")
        val audios = listOf(audio("a1"))

        val resolved = reconcileMediaLayout(images, audios, song, loc, saved)

        assertTrue(resolved[0] is ResolvedMediaBlock.Song)
        assertEquals(listOf("p1.jpg"), (resolved[1] as ResolvedMediaBlock.MediaGroup).keys)
        val appended = resolved[2] as ResolvedMediaBlock.MediaGroup
        assertEquals(listOf("p2.jpg", "p3.jpg"), appended.keys)
        assertEquals(MediaGroupLayout.COLUMNS, appended.layout)
        assertEquals(listOf("a1"), (resolved[3] as ResolvedMediaBlock.Audio).audios.map { it.id })
        assertTrue(resolved[4] is ResolvedMediaBlock.Map)
    }

    @Test
    fun reconcile_duplicateBasenames_preservesBothAndGeneratesUniqueKeys() {
        val images = listOf("/dir1/dup.jpg", "/dir2/dup.jpg")
        val saved = listOf(
            MediaLayoutBlock.MediaGroup("same", listOf("dup.jpg"), MediaGroupLayout.SINGLE),
            MediaLayoutBlock.MediaGroup("same", listOf("dup.jpg"), MediaGroupLayout.SINGLE)
        )

        val resolved = reconcileMediaLayout(images, emptyList(), null, null, saved)

        assertEquals(2, resolved.size)
        assertEquals(listOf("/dir1/dup.jpg"), (resolved[0] as ResolvedMediaBlock.MediaGroup).paths)
        assertEquals(listOf("/dir2/dup.jpg"), (resolved[1] as ResolvedMediaBlock.MediaGroup).paths)
        assertEquals(2, resolved.map { it.stableKey }.distinct().size)
    }

    @Test
    fun reconcile_duplicateBasenamesLeftovers_keepExactPickerOrder() {
        val images = listOf("/dir1/dup.jpg", "/dir2/b.jpg", "/dir3/dup.jpg")
        val saved = listOf(
            MediaLayoutBlock.MediaGroup("first", listOf("dup.jpg"), MediaGroupLayout.SINGLE)
        )

        val resolved = reconcileMediaLayout(images, emptyList(), null, null, saved)

        assertEquals(2, resolved.size)
        assertEquals(listOf("/dir1/dup.jpg"), (resolved[0] as ResolvedMediaBlock.MediaGroup).paths)
        assertEquals(listOf("/dir2/b.jpg", "/dir3/dup.jpg"), (resolved[1] as ResolvedMediaBlock.MediaGroup).paths)
    }

    @Test
    fun reconcile_chunksOversizedForeignGroupAndNormalizesLayouts() {
        val images = listOf("/m/p1.jpg", "/m/p2.jpg", "/m/p3.jpg", "/m/p4.jpg")
        val saved = listOf(
            MediaLayoutBlock.MediaGroup("big", listOf("p1.jpg", "p2.jpg", "p3.jpg", "p4.jpg"), MediaGroupLayout.HERO_TOP)
        )

        val resolved = reconcileMediaLayout(images, emptyList(), null, null, saved)

        assertEquals(2, resolved.size)
        val g1 = resolved[0] as ResolvedMediaBlock.MediaGroup
        val g2 = resolved[1] as ResolvedMediaBlock.MediaGroup
        assertEquals(3, g1.paths.size)
        assertEquals(MediaGroupLayout.HERO_TOP, g1.layout)
        assertEquals(1, g2.paths.size)
        assertEquals(MediaGroupLayout.SINGLE, g2.layout)
    }

    @Test
    fun normalizedFor_downgradesDeterministically() {
        assertEquals(MediaGroupLayout.ROWS, MediaGroupLayout.HERO_TOP.normalizedFor(2))
        assertEquals(MediaGroupLayout.ROWS, MediaGroupLayout.HERO_BOTTOM.normalizedFor(2))
        assertEquals(MediaGroupLayout.COLUMNS, MediaGroupLayout.HERO_START.normalizedFor(2))
        assertEquals(MediaGroupLayout.COLUMNS, MediaGroupLayout.HERO_END.normalizedFor(2))
        assertEquals(MediaGroupLayout.COLUMNS, MediaGroupLayout.SINGLE.normalizedFor(2))
        assertEquals(MediaGroupLayout.SINGLE, MediaGroupLayout.COLUMNS.normalizedFor(1))
        assertEquals(MediaGroupLayout.HERO_START, MediaGroupLayout.ROWS.normalizedFor(3))
    }

    @Test
    fun snapMerge_oneOntoOne_allZones() {
        val blocks = listOf(
            MediaLayoutBlock.MediaGroup("a", listOf("a.jpg"), MediaGroupLayout.SINGLE),
            MediaLayoutBlock.MediaGroup("b", listOf("b.jpg"), MediaGroupLayout.SINGLE)
        )
        val start = snapMergeMedia(blocks, MediaDragSource.WholeCard(0), 1, MediaSnapZone.START)
        assertEquals(MediaLayoutBlock.MediaGroup("b", listOf("a.jpg", "b.jpg"), MediaGroupLayout.COLUMNS), start.single())

        val end = snapMergeMedia(blocks, MediaDragSource.WholeCard(0), 1, MediaSnapZone.END)
        assertEquals(MediaLayoutBlock.MediaGroup("b", listOf("b.jpg", "a.jpg"), MediaGroupLayout.COLUMNS), end.single())

        val top = snapMergeMedia(blocks, MediaDragSource.WholeCard(0), 1, MediaSnapZone.TOP)
        assertEquals(MediaLayoutBlock.MediaGroup("b", listOf("a.jpg", "b.jpg"), MediaGroupLayout.ROWS), top.single())

        val bottom = snapMergeMedia(blocks, MediaDragSource.WholeCard(0), 1, MediaSnapZone.BOTTOM)
        assertEquals(MediaLayoutBlock.MediaGroup("b", listOf("b.jpg", "a.jpg"), MediaGroupLayout.ROWS), bottom.single())
    }

    @Test
    fun snapMerge_oneOntoTwo_andTwoOntoOne_symmetricSlotZeroHero() {
        val oneOntoTwo = listOf(
            MediaLayoutBlock.MediaGroup("s", listOf("s.jpg"), MediaGroupLayout.SINGLE),
            MediaLayoutBlock.MediaGroup("t", listOf("t0.jpg", "t1.jpg"), MediaGroupLayout.COLUMNS)
        )
        val start12 = snapMergeMedia(oneOntoTwo, MediaDragSource.WholeCard(0), 1, MediaSnapZone.START).single() as MediaLayoutBlock.MediaGroup
        assertEquals(MediaGroupLayout.HERO_START, start12.layout)
        assertEquals(listOf("s.jpg", "t0.jpg", "t1.jpg"), start12.items)

        val end12 = snapMergeMedia(oneOntoTwo, MediaDragSource.WholeCard(0), 1, MediaSnapZone.END).single() as MediaLayoutBlock.MediaGroup
        assertEquals(MediaGroupLayout.HERO_END, end12.layout)
        assertEquals(listOf("s.jpg", "t0.jpg", "t1.jpg"), end12.items)

        val center12 = snapMergeMedia(oneOntoTwo, MediaDragSource.WholeCard(0), 1, MediaSnapZone.CENTER).single() as MediaLayoutBlock.MediaGroup
        assertEquals(MediaGroupLayout.COLUMNS, center12.layout)
        assertEquals(listOf("t0.jpg", "s.jpg", "t1.jpg"), center12.items)

        val twoOntoOne = listOf(
            MediaLayoutBlock.MediaGroup("s", listOf("s0.jpg", "s1.jpg"), MediaGroupLayout.COLUMNS),
            MediaLayoutBlock.MediaGroup("t", listOf("t.jpg"), MediaGroupLayout.SINGLE)
        )
        val start21 = snapMergeMedia(twoOntoOne, MediaDragSource.WholeCard(0), 1, MediaSnapZone.START).single() as MediaLayoutBlock.MediaGroup
        assertEquals(MediaGroupLayout.HERO_END, start21.layout)
        assertEquals(listOf("t.jpg", "s0.jpg", "s1.jpg"), start21.items)

        val top21 = snapMergeMedia(twoOntoOne, MediaDragSource.WholeCard(0), 1, MediaSnapZone.TOP).single() as MediaLayoutBlock.MediaGroup
        assertEquals(MediaGroupLayout.HERO_BOTTOM, top21.layout)
        assertEquals(listOf("t.jpg", "s0.jpg", "s1.jpg"), top21.items)
    }

    @Test
    fun snapMerge_rejectsOverMaxGroupSize_andHandlesSelfGroupDrop() {
        val full = listOf(
            MediaLayoutBlock.MediaGroup("s", listOf("s.jpg"), MediaGroupLayout.SINGLE),
            MediaLayoutBlock.MediaGroup("t", listOf("t0.jpg", "t1.jpg", "t2.jpg"), MediaGroupLayout.HERO_START)
        )
        val unchanged = snapMergeMedia(full, MediaDragSource.WholeCard(0), 1, MediaSnapZone.START)
        assertSame(full, unchanged)

        val twoItemSelf = listOf(
            MediaLayoutBlock.MediaGroup("g", listOf("a.jpg", "b.jpg"), MediaGroupLayout.COLUMNS)
        )
        val swapped = snapMergeMedia(twoItemSelf, MediaDragSource.PhotoTile(0, 1, "b.jpg"), 0, MediaSnapZone.TOP).single() as MediaLayoutBlock.MediaGroup
        assertEquals("g", swapped.id)
        assertEquals(MediaGroupLayout.ROWS, swapped.layout)
        assertEquals(listOf("b.jpg", "a.jpg"), swapped.items)
    }

    @Test
    fun moveBlock_and_extractMediaItem_handleGapIndicesCleanly() {
        val blocks = listOf(
            MediaLayoutBlock.MediaGroup("a", listOf("a.jpg"), MediaGroupLayout.SINGLE),
            MediaLayoutBlock.Song,
            MediaLayoutBlock.Map
        )
        assertEquals(listOf(MediaLayoutBlock.Song, blocks[0], MediaLayoutBlock.Map), moveBlock(blocks, 0, 2))
        assertEquals(listOf(MediaLayoutBlock.Map, blocks[0], MediaLayoutBlock.Song), moveBlock(blocks, 2, 0))
        assertSame(blocks, moveBlock(blocks, 1, 1))
        assertSame(blocks, moveBlock(blocks, 1, 2))

        val grouped = listOf(
            MediaLayoutBlock.MediaGroup("g", listOf("p1.jpg", "p2.jpg", "p3.jpg"), MediaGroupLayout.HERO_TOP)
        )
        val extractedAbove = extractMediaItem(grouped, 0, 2, 0)
        assertEquals(2, extractedAbove.size)
        assertEquals(listOf("p3.jpg"), (extractedAbove[0] as MediaLayoutBlock.MediaGroup).items)
        val shrunk = extractedAbove[1] as MediaLayoutBlock.MediaGroup
        assertEquals(listOf("p1.jpg", "p2.jpg"), shrunk.items)
        assertEquals(MediaGroupLayout.ROWS, shrunk.layout)
    }

    @Test
    fun reconcile_splitsLegacyGroupedAudio_andApplyAudioOrderKeepsSingleCards() {
        val legacy = listOf(
            MediaLayoutBlock.Audio("a1", listOf("1", "2")),
            MediaLayoutBlock.Song,
            MediaLayoutBlock.Audio("a2", listOf("3"))
        )
        val audios = listOf(audio("1"), audio("2"), audio("3"))
        val resolved = reconcileMediaLayout(emptyList(), audios, song, null, legacy)
        assertEquals(4, resolved.size)
        assertEquals(listOf("1"), (resolved[0] as ResolvedMediaBlock.Audio).audios.map { it.id })
        assertEquals(listOf("2"), (resolved[1] as ResolvedMediaBlock.Audio).audios.map { it.id })
        assertTrue(resolved[2] is ResolvedMediaBlock.Song)
        assertEquals(listOf("3"), (resolved[3] as ResolvedMediaBlock.Audio).audios.map { it.id })
        assertEquals(4, resolved.map { it.stableKey }.distinct().size)

        val reordered = applyAudioOrder(resolved.toLayoutBlocks(), listOf("3", "1", "2"))!!
        assertEquals(listOf("3"), (reordered[0] as MediaLayoutBlock.Audio).audioIds)
        assertEquals(listOf("1"), (reordered[1] as MediaLayoutBlock.Audio).audioIds)
        assertEquals(listOf("2"), (reordered[3] as MediaLayoutBlock.Audio).audioIds)
    }

    @Test
    fun computeSnapZone_respectsDockSlotsReorderBandsRtlAndTwoOntoOneCenter() {
        assertNull(computeSnapZone(0.5f, 0.10f, sourceCount = 1, targetCount = 1))
        assertNull(computeSnapZone(0.5f, 0.90f, sourceCount = 1, targetCount = 2))
        assertNull(computeSnapZone(0.5f, 0.50f, sourceCount = 2, targetCount = 2))
        assertEquals(MediaSnapZone.START, computeSnapZone(0.18f, 0.50f, sourceCount = 1, targetCount = 1, isRtl = false))
        assertEquals(MediaSnapZone.END, computeSnapZone(0.18f, 0.50f, sourceCount = 1, targetCount = 1, isRtl = true))
        assertEquals(MediaSnapZone.TOP, computeSnapZone(0.50f, 0.30f, sourceCount = 1, targetCount = 1))
        assertEquals(MediaSnapZone.BOTTOM, computeSnapZone(0.50f, 0.70f, sourceCount = 1, targetCount = 1))
        assertEquals(MediaSnapZone.CENTER, computeSnapZone(0.50f, 0.50f, sourceCount = 1, targetCount = 2))
        assertEquals(MediaSnapZone.CENTER, computeSnapZone(0.50f, 0.50f, sourceCount = 2, targetCount = 1))
        assertEquals(MediaSnapZone.TOP, computeSnapZone(0.50f, 0.25f, sourceCount = 2, targetCount = 1))
        assertEquals(MediaSnapZone.BOTTOM, computeSnapZone(0.50f, 0.75f, sourceCount = 2, targetCount = 1))
    }

    @Test
    fun snapDockSlots_stayInsideMiddleBandWithoutOverlap() {
        for (count in listOf(2, 3)) {
            val slots = snapDockSlots(count)
            assertEquals(if (count == 2) 4 else 5, slots.size)
            slots.forEach { slot ->
                assertTrue(slot.left >= 0f && slot.right <= 1f && slot.left < slot.right)
                assertTrue(slot.top >= 0.16f && slot.bottom <= 0.84f && slot.top < slot.bottom)
            }
            for (i in slots.indices) {
                for (j in i + 1 until slots.size) {
                    val a = slots[i]
                    val b = slots[j]
                    val overlaps = a.left < b.right && a.right > b.left && a.top < b.bottom && a.bottom > b.top
                    assertFalse(overlaps)
                }
            }
        }
    }

    @Test
    fun previewSnapMerge_matchesSnapMergeMedia_andSwapPreservesLayout() {
        val twoOntoOne = listOf(
            MediaLayoutBlock.MediaGroup("s", listOf("s0.jpg", "s1.jpg"), MediaGroupLayout.COLUMNS),
            MediaLayoutBlock.MediaGroup("t", listOf("t.jpg"), MediaGroupLayout.SINGLE)
        )
        val preview = previewSnapMerge(sourceCount = 2, targetCount = 1, zone = MediaSnapZone.CENTER)!!
        val committed = snapMergeMedia(twoOntoOne, MediaDragSource.WholeCard(0), 1, MediaSnapZone.CENTER).single() as MediaLayoutBlock.MediaGroup
        assertEquals(committed.layout, preview.layout)
        assertEquals(setOf(0, 2), preview.sourceSlotIndices)

        val heroThree = listOf(
            MediaLayoutBlock.MediaGroup("g", listOf("a.jpg", "b.jpg", "c.jpg"), MediaGroupLayout.HERO_START)
        )
        val swapped = swapMediaItems(heroThree, 0, 1, 2).single() as MediaLayoutBlock.MediaGroup
        assertEquals(MediaGroupLayout.HERO_START, swapped.layout)
        assertEquals(listOf("a.jpg", "c.jpg", "b.jpg"), swapped.items)
        assertSame(heroThree, swapMediaItems(heroThree, 0, 1, 1))
        assertEquals(listOf(MediaGroupLayout.COLUMNS, MediaGroupLayout.ROWS), MediaGroupLayout.validLayoutsFor(2))
        assertEquals(5, MediaGroupLayout.validLayoutsFor(3).size)
    }

    @Test
    fun equivalentToDefault_and_hashIgnoresBlockId() {
        val images = listOf("/m/p1.jpg", "/m/p2.jpg")
        val explicitDefault = listOf(
            MediaLayoutBlock.MediaGroup("random_id_1", listOf("p2.jpg", "p1.jpg"), MediaGroupLayout.COLUMNS),
            MediaLayoutBlock.Song
        )
        assertTrue(isEquivalentToDefault(images, emptyList(), song, null, explicitDefault))

        val reordered = listOf(
            MediaLayoutBlock.Song,
            MediaLayoutBlock.MediaGroup("other_id", listOf("p2.jpg", "p1.jpg"), MediaGroupLayout.COLUMNS)
        )
        assertFalse(isEquivalentToDefault(images, emptyList(), song, null, reordered))

        val j1 = Journal(
            id = "j", title = "t", content = "c", images = images, songDetails = song,
            createdAt = 1L, updatedAt = 1L, dateTime = 1L, mediaLayout = reordered
        )
        val j2 = j1.copy(
            mediaLayout = listOf(
                MediaLayoutBlock.Song,
                MediaLayoutBlock.MediaGroup("different_id", listOf("p2.jpg", "p1.jpg"), MediaGroupLayout.COLUMNS)
            )
        )
        assertTrue(j1.isContentEqualTo(j2))
        assertEquals(j1.computeContentHash(), j2.computeContentHash())

        val jNull = j1.copy(mediaLayout = null)
        assertFalse(jNull.computeContentHash() == j1.computeContentHash())
    }

    @Test
    fun lenientSerializer_skipsUnknownFutureSubtypesAndCoercesUnknownLayout() {
        val raw = """
            [
              {"type":"media","id":"g1","layout":"FUTURE_LAYOUT","items":["a.jpg","b.jpg"]},
              {"type":"future_collage","id":"x","items":["c.jpg"]},
              {"type":"song"},
              {"type":"audio","id":"a1","audioIds":["1"]},
              {"type":"map"}
            ]
        """.trimIndent()
        val decoded = decodeMediaLayoutFromString(raw)
        assertNotNull(decoded)
        assertEquals(4, decoded!!.size)
        val group = decoded[0] as MediaLayoutBlock.MediaGroup
        assertEquals(MediaGroupLayout.AUTO, group.layout)
        assertEquals(listOf("a.jpg", "b.jpg"), group.items)
        assertEquals(MediaLayoutBlock.Song, decoded[1])
        assertEquals(MediaLayoutBlock.Audio("a1", listOf("1")), decoded[2])
        assertEquals(MediaLayoutBlock.Map, decoded[3])

        val roundTripped = Json.decodeFromString(NullableLenientMediaLayoutSerializer, encodeMediaLayoutToJsonArray(decoded).toString())
        assertEquals(decoded, roundTripped)
        assertNull(decodeMediaLayoutFromString("not-json"))
        assertTrue(Json.decodeFromString(NullableLenientMediaLayoutSerializer, "null") == null)
        assertEquals(JsonArray::class, encodeMediaLayoutToJsonArray(decoded)::class)
    }

    @Test
    fun transientAndReplaceHelpers_preserveCustomOrder() {
        val initial = listOf(
            MediaLayoutBlock.Song,
            MediaLayoutBlock.MediaGroup("g1", listOf("content://tmp/1", "p1.jpg"), MediaGroupLayout.COLUMNS),
            MediaLayoutBlock.Audio("a1", listOf("temp_id"))
        )
        val replaced = replaceMediaKey(initial, "content://tmp/1", "/files/media/media_1.jpg")
        assertEquals(listOf("media_1.jpg", "p1.jpg"), (replaced!![1] as MediaLayoutBlock.MediaGroup).items)

        val stripped = stripTransientMediaKeys(initial)
        assertEquals(listOf("p1.jpg"), (stripped!![1] as MediaLayoutBlock.MediaGroup).items)
        assertEquals(MediaGroupLayout.SINGLE, (stripped[1] as MediaLayoutBlock.MediaGroup).layout)

        val audioSwapped = replaceAudioId(stripped, "temp_id", "final_id")
        assertEquals(listOf("final_id"), (audioSwapped!![2] as MediaLayoutBlock.Audio).audioIds)
    }
}
