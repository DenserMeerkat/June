package com.denser.june.presentation.screens.editor.state

import androidx.compose.ui.text.TextRange
import com.denser.hyphen.state.HyphenTextState
import com.denser.june.core.domain.model.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.time.*
import kotlin.time.Duration.Companion.milliseconds

class EditorHistoryTest {

    private fun sampleSnapshot(
        title: String = "",
        text: String = "",
        images: List<String> = emptyList(),
        audios: List<JournalAudio> = emptyList(),
        font: String? = null
    ) = EditorSnapshot(
        title = title,
        body = BodySnapshot.PlainText(text, TextRange(text.length)),
        emoji = null,
        dateTime = 1_000L,
        tags = emptyList(),
        images = images,
        audios = audios,
        songDetails = null,
        location = null,
        mediaLayout = null,
        font = font,
        fontVariation = null,
        theme = null
    )

    private fun sampleAudio(id: String, path: String) = JournalAudio(
        id = id,
        path = path,
        durationMs = 5_000L,
        title = id,
        format = "m4a",
        size = 1_024L,
        waveform = emptyList(),
        createdAt = 1_000L
    )

    @Test
    fun debouncesContinuousTypingAndAcceptsForcedCheckpoints() {
        val clock = TestTimeSource()
        val history = EditorHistory(maxSize = 50, debounceMs = 500L, timeSource = clock)

        history.record(sampleSnapshot(text = "a"), force = false)
        assertTrue(history.canUndo)

        clock += 200.milliseconds
        history.record(sampleSnapshot(text = "ab"), force = false)
        val undone1 = history.undo(sampleSnapshot(text = "abc"))
        assertEquals("a", (undone1?.body as BodySnapshot.PlainText).text)
        assertFalse(history.canUndo)

        clock += 100.milliseconds
        history.record(sampleSnapshot(text = "x"), force = true)
        clock += 100.milliseconds
        history.record(sampleSnapshot(text = "y"), force = true)
        val undone2 = history.undo(sampleSnapshot(text = "z"))
        assertEquals("y", (undone2?.body as BodySnapshot.PlainText).text)
        val undone3 = history.undo(undone2)
        assertEquals("x", (undone3?.body as BodySnapshot.PlainText).text)
    }

    @Test
    fun suppressesConsecutiveDuplicateSnapshots() {
        val clock = TestTimeSource()
        val history = EditorHistory(timeSource = clock)
        val snap = sampleSnapshot(title = "Hello", text = "World")

        history.record(snap, force = true)
        history.record(snap, force = true)

        assertNotNull(history.undo(sampleSnapshot(title = "Hello", text = "World\n")))
        assertFalse(history.canUndo)
    }

    @Test
    fun clearsRedoOnNewEditAndReportsOverflowEvictions() {
        val clock = TestTimeSource()
        val history = EditorHistory(maxSize = 2, timeSource = clock)

        history.record(sampleSnapshot(title = "1"), force = true)
        history.record(sampleSnapshot(title = "2"), force = true)
        val evictedOverflow = history.record(sampleSnapshot(title = "3"), force = true)
        assertEquals(1, evictedOverflow.size)
        assertEquals("1", evictedOverflow.first().title)

        val current = sampleSnapshot(title = "4")
        val afterUndo = history.undo(current)
        assertEquals("3", afterUndo?.title)
        assertTrue(history.canRedo)

        val evictedRedo = history.record(sampleSnapshot(title = "new"), force = true)
        assertEquals(1, evictedRedo.size)
        assertEquals("4", evictedRedo.first().title)
        assertFalse(history.canRedo)
    }

    @Test
    fun supportsRichTextSnapshotsViaHyphen() {
        val hyphen = HyphenTextState(initialText = "**Bold**")
        val history = EditorHistory()
        val initial = sampleSnapshot().copy(body = BodySnapshot.RichText(hyphen.snapshot()))

        history.record(initial, force = true)
        hyphen.setMarkdown("Updated text")
        val updated = sampleSnapshot().copy(body = BodySnapshot.RichText(hyphen.snapshot()))

        val restored = history.undo(updated)!!
        assertTrue(restored.body is BodySnapshot.RichText)
        hyphen.restore((restored.body as BodySnapshot.RichText).hyphen)
        assertEquals("**Bold**", hyphen.toMarkdown())

        val redone = history.redo(restored)!!
        hyphen.restore((redone.body as BodySnapshot.RichText).hyphen)
        assertEquals("Updated text", hyphen.toMarkdown())
    }

    @Test
    fun replacesAsyncPlaceholdersAndTracksReferences() {
        val history = EditorHistory()
        val audioPlaceholder = sampleAudio("temp_a", "")
        val resolvedAudio = sampleAudio("real_a", "/files/audios/real_a.m4a")
        val snap = sampleSnapshot(
            images = listOf("content://temp/1"),
            audios = listOf(audioPlaceholder)
        ).copy(
            mediaLayout = listOf(
                MediaLayoutBlock.MediaGroup(id = "mg_1", items = listOf("content://temp/1")),
                MediaLayoutBlock.Audio(id = "aud_1", audioIds = listOf("temp_a"))
            )
        )

        history.record(snap, force = true)
        history.replaceMediaKey("content://temp/1", "/files/media/img_1.jpg")
        history.replaceAudioId("temp_a", resolvedAudio)

        assertEquals(setOf("/files/media/img_1.jpg"), history.referencedMediaPaths())
        assertEquals(setOf("/files/audios/real_a.m4a"), history.referencedAudioPaths())

        val restored = history.undo(sampleSnapshot())!!
        assertEquals(listOf("/files/media/img_1.jpg"), restored.images)
        assertEquals(listOf("real_a"), restored.audios.map { it.id })
        assertTrue(restored.mediaLayout?.any { it is MediaLayoutBlock.Audio && it.audioIds == listOf("real_a") } == true)
    }

    @Test
    fun prunesFailedImportsFromHistoryStacks() {
        val history = EditorHistory()
        val tempAudio = sampleAudio("temp_a", "")
        history.record(sampleSnapshot(images = listOf("content://bad"), audios = listOf(tempAudio)), force = true)

        history.pruneFailedMedia("content://bad")
        history.pruneFailedAudio("temp_a")

        val restored = history.undo(sampleSnapshot())!!
        assertTrue(restored.images.isEmpty())
        assertTrue(restored.audios.isEmpty())
    }

    @Test
    fun itemsOnlyUndoStopsAtEditorBoundary() {
        val history = EditorHistory()
        history.record(sampleSnapshot(title = "base"), force = true, scope = HistoryScope.Editor)
        history.record(sampleSnapshot(title = "after-text", images = emptyList()), force = true, scope = HistoryScope.Items)
        history.record(sampleSnapshot(title = "after-text", images = listOf("a.jpg")), force = true, scope = HistoryScope.Items)

        assertTrue(history.canUndoItems)
        assertFalse(history.canRedoItems)

        val current = sampleSnapshot(title = "after-text", images = listOf("a.jpg", "b.jpg"))
        val step1 = history.undo(current, itemsOnly = true)
        assertEquals(listOf("a.jpg"), step1?.images)
        assertTrue(history.canUndoItems)
        assertTrue(history.canRedoItems)

        val step2 = history.undo(step1!!, itemsOnly = true)
        assertEquals(emptyList<String>(), step2?.images)
        assertFalse(history.canUndoItems)
        assertTrue(history.canUndo)

        assertNull(history.undo(step2!!, itemsOnly = true))

        val globalStep = history.undo(step2)
        assertEquals("base", globalStep?.title)
        assertFalse(history.canUndo)
    }

    @Test
    fun interleavedTimelinePreservesScopeOnUndoAndRedo() {
        val history = EditorHistory()
        history.record(sampleSnapshot(title = "t0"), force = true, scope = HistoryScope.Items)
        history.record(sampleSnapshot(title = "t0", images = listOf("a.jpg")), force = true, scope = HistoryScope.Editor)
        history.record(sampleSnapshot(title = "t1", images = listOf("a.jpg")), force = true, scope = HistoryScope.Items)

        val s3 = sampleSnapshot(title = "t1", images = listOf("a.jpg", "b.jpg"))
        val afterItemsUndo = history.undo(s3, itemsOnly = true)!!
        assertEquals(listOf("a.jpg"), afterItemsUndo.images)
        assertFalse(history.canUndoItems)
        assertTrue(history.canRedoItems)
        assertNull(history.undo(afterItemsUndo, itemsOnly = true))

        val afterItemsRedo = history.redo(afterItemsUndo, itemsOnly = true)!!
        assertEquals(listOf("a.jpg", "b.jpg"), afterItemsRedo.images)
        assertTrue(history.canUndoItems)
        assertFalse(history.canRedoItems)

        val u1 = history.undo(afterItemsRedo)!!
        val u2 = history.undo(u1)!!
        assertEquals(listOf("a.jpg"), u1.images)
        assertEquals("t0", u2.title)
        assertTrue(history.canUndoItems)
        assertFalse(history.canRedoItems)
        assertNull(history.redo(u2, itemsOnly = true))

        val r1 = history.redo(u2)!!
        assertEquals("t1", r1.title)
        assertTrue(history.canRedoItems)
    }

    @Test
    fun forcedCheckpointDoesNotDebounceFollowingTyping() {
        val clock = TestTimeSource()
        val history = EditorHistory(maxSize = 50, debounceMs = 500L, timeSource = clock)

        history.record(sampleSnapshot(text = "before-item"), force = true, scope = HistoryScope.Items)
        clock += 200.milliseconds
        history.record(sampleSnapshot(text = "before-item", images = listOf("a.jpg")), force = false, scope = HistoryScope.Editor)
        clock += 200.milliseconds
        history.record(sampleSnapshot(text = "before-item!", images = listOf("a.jpg")), force = false, scope = HistoryScope.Editor)

        val s1 = history.undo(sampleSnapshot(text = "before-item!!", images = listOf("a.jpg")))!!
        assertEquals("before-item", (s1.body as BodySnapshot.PlainText).text)
        assertEquals(listOf("a.jpg"), s1.images)

        val s2 = history.undo(s1)!!
        assertEquals(emptyList<String>(), s2.images)
        assertFalse(history.canUndo)
    }

    @Test
    fun forcedEditorCheckpointDoesNotDebounceFollowingTypingWithinWindow() {
        val clock = TestTimeSource()
        val history = EditorHistory(maxSize = 50, debounceMs = 500L, timeSource = clock)

        history.record(sampleSnapshot(text = "a"), force = true, scope = HistoryScope.Editor)
        clock += 200.milliseconds
        history.record(sampleSnapshot(text = "b"), force = false, scope = HistoryScope.Editor)

        val s1 = history.undo(sampleSnapshot(text = "c"))!!
        assertEquals("b", (s1.body as BodySnapshot.PlainText).text)
        val s2 = history.undo(s1)!!
        assertEquals("a", (s2.body as BodySnapshot.PlainText).text)
        assertFalse(history.canUndo)
    }

    @Test
    fun dropTrailingNoOpRemovesGhostPreImportSnapshotOnly() {
        val history = EditorHistory()
        val realPrev = sampleSnapshot(title = "real")
        val preImport = sampleSnapshot(title = "current")

        history.record(realPrev, force = true, scope = HistoryScope.Editor)
        assertFalse(history.dropTrailingNoOp(preImport))
        assertTrue(history.canUndo)

        history.record(preImport, force = true, scope = HistoryScope.Items)
        assertTrue(history.dropTrailingNoOp(preImport))
        assertFalse(history.canUndoItems)
        assertTrue(history.canUndo)
        assertEquals("real", history.undo(preImport)?.title)
    }

    @Test
    fun asyncMidFlightPlaceholderReplacementPreservesRedoScope() {
        val history = EditorHistory()
        val tempAudio = sampleAudio("temp_a", "")
        val resolvedAudio = sampleAudio("real_a", "/files/audios/real_a.m4a")
        val preImport = sampleSnapshot(images = emptyList(), audios = emptyList())
        val withPlaceholders = sampleSnapshot(images = listOf("content://temp/1"), audios = listOf(tempAudio))

        history.record(preImport, force = true, scope = HistoryScope.Items)
        val undone = history.undo(withPlaceholders, itemsOnly = true)!!
        assertTrue(undone.images.isEmpty())
        assertTrue(history.canRedoItems)

        history.replaceMediaKey("content://temp/1", "/files/media/img_1.jpg")
        history.replaceAudioId("temp_a", resolvedAudio)

        assertTrue(history.canRedoItems)
        assertEquals(setOf("/files/media/img_1.jpg"), history.referencedMediaPaths())
        assertEquals(setOf("/files/audios/real_a.m4a"), history.referencedAudioPaths())

        val redone = history.redo(undone, itemsOnly = true)!!
        assertEquals(listOf("/files/media/img_1.jpg"), redone.images)
        assertEquals(listOf("real_a"), redone.audios.map { it.id })
    }

    @Test
    fun duplicateForcedRecordStillClearsStaleRedoStack() {
        val history = EditorHistory()
        val s0 = sampleSnapshot(title = "0")
        val s1 = sampleSnapshot(title = "1")
        val s2 = sampleSnapshot(title = "2")

        history.record(s0, force = true, scope = HistoryScope.Editor)
        history.record(s1, force = true, scope = HistoryScope.Editor)
        history.undo(s2)
        assertTrue(history.canRedo)

        val evicted = history.record(s1, force = true, scope = HistoryScope.Editor)
        assertEquals(listOf(s2), evicted)
        assertFalse(history.canRedo)
    }

    @Test
    fun renameTagPatchesUndoAndRedoStacksWithDistinctMerge() {
        val history = EditorHistory()
        val s0 = sampleSnapshot(title = "0").copy(tags = listOf("#old", "#keep"))
        val s1 = sampleSnapshot(title = "1").copy(tags = listOf("#old", "#new"))
        val s2 = sampleSnapshot(title = "2").copy(tags = listOf("#other"))

        history.record(s0, force = true, scope = HistoryScope.Editor)
        history.record(s1, force = true, scope = HistoryScope.Editor)
        history.undo(s2)

        history.renameTag("#old", "#new")

        val redone = history.redo(s1.copy(tags = listOf("#new")))!!
        assertEquals(listOf("#other"), redone.tags)

        val u1 = history.undo(redone)!!
        assertEquals(listOf("#new"), u1.tags)

        val u2 = history.undo(u1)!!
        assertEquals(listOf("#new", "#keep"), u2.tags)
    }
}
