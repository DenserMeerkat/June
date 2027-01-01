package com.denser.june.presentation.screens.editor.state

import androidx.compose.ui.text.TextRange
import com.denser.hyphen.state.HyphenSnapshot
import com.denser.june.core.domain.model.*
import kotlin.time.*

sealed interface BodySnapshot {
    data class RichText(val hyphen: HyphenSnapshot) : BodySnapshot
    data class PlainText(val text: String, val selection: TextRange) : BodySnapshot
}

data class EditorSnapshot(
    val title: String,
    val body: BodySnapshot,
    val emoji: String?,
    val dateTime: Long,
    val tags: List<String>,
    val images: List<String>,
    val audios: List<JournalAudio>,
    val songDetails: SongDetails?,
    val location: JournalLocation?,
    val mediaLayout: List<MediaLayoutBlock>?,
    val font: String?,
    val fontVariation: FontVariationConfig?,
    val theme: JournalTheme?
)

enum class HistoryScope {
    Editor,
    Items
}

private data class HistoryEntry(
    val snapshot: EditorSnapshot,
    val scope: HistoryScope
)

class EditorHistory(
    private val maxSize: Int = 50,
    private val debounceMs: Long = 500L,
    private val timeSource: TimeSource = TimeSource.Monotonic
) {
    private val undoStack = ArrayDeque<HistoryEntry>()
    private val redoStack = ArrayDeque<HistoryEntry>()
    private var lastRecordMark: TimeMark? = null

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
    val canUndoItems: Boolean get() = undoStack.lastOrNull()?.scope == HistoryScope.Items
    val canRedoItems: Boolean get() = redoStack.lastOrNull()?.scope == HistoryScope.Items

    fun record(
        snapshot: EditorSnapshot,
        force: Boolean,
        scope: HistoryScope = HistoryScope.Editor
    ): List<EditorSnapshot> {
        val last = undoStack.lastOrNull()
        if (last?.snapshot == snapshot) {
            if (redoStack.isEmpty()) return emptyList()
            val evicted = redoStack.map { it.snapshot }
            redoStack.clear()
            if (force) lastRecordMark = null
            return evicted
        }
        val now = timeSource.markNow()
        val isDebouncing = !force &&
            last?.scope == scope &&
            (lastRecordMark?.let { it.elapsedNow().inWholeMilliseconds < debounceMs } == true)
        if (isDebouncing) {
            lastRecordMark = now
            return emptyList()
        }
        val evicted = ArrayList<EditorSnapshot>()
        if (redoStack.isNotEmpty()) {
            redoStack.forEach { evicted.add(it.snapshot) }
            redoStack.clear()
        }
        undoStack.addLast(HistoryEntry(snapshot, scope))
        lastRecordMark = if (force) null else now
        while (undoStack.size > maxSize) {
            evicted.add(undoStack.removeFirst().snapshot)
        }
        return evicted
    }

    fun undo(current: EditorSnapshot, itemsOnly: Boolean = false): EditorSnapshot? {
        if (undoStack.isEmpty()) return null
        if (itemsOnly && undoStack.last().scope != HistoryScope.Items) return null
        val previous = undoStack.removeLast()
        redoStack.addLast(HistoryEntry(current, previous.scope))
        lastRecordMark = null
        return previous.snapshot
    }

    fun redo(current: EditorSnapshot, itemsOnly: Boolean = false): EditorSnapshot? {
        if (redoStack.isEmpty()) return null
        if (itemsOnly && redoStack.last().scope != HistoryScope.Items) return null
        val next = redoStack.removeLast()
        if (undoStack.lastOrNull()?.snapshot != current) {
            undoStack.addLast(HistoryEntry(current, next.scope))
        }
        lastRecordMark = null
        return next.snapshot
    }

    fun dropTrailingNoOp(current: EditorSnapshot): Boolean {
        val last = undoStack.lastOrNull() ?: return false
        if (last.snapshot != current) return false
        undoStack.removeLast()
        lastRecordMark = null
        return true
    }

    fun replaceMediaKey(oldKey: String, newKey: String) {
        mapStacks { s ->
            if (oldKey !in s.images) s
            else s.copy(
                images = s.images.map { if (it == oldKey) newKey else it },
                mediaLayout = replaceMediaKey(s.mediaLayout, oldKey, newKey)
            )
        }
    }

    fun replaceAudioId(oldId: String, resolved: JournalAudio) {
        mapStacks { s ->
            if (s.audios.none { it.id == oldId }) s
            else s.copy(
                audios = s.audios.map { if (it.id == oldId) resolved else it },
                mediaLayout = replaceAudioId(s.mediaLayout, oldId, resolved.id)
            )
        }
    }

    fun pruneFailedMedia(tempKey: String) {
        mapStacks { s ->
            if (tempKey !in s.images) s
            else s.copy(
                images = s.images - tempKey,
                mediaLayout = pruneRemovedMedia(s.mediaLayout, tempKey)
            )
        }
    }

    fun pruneFailedAudio(tempId: String) {
        mapStacks { s ->
            if (s.audios.none { it.id == tempId }) s
            else s.copy(
                audios = s.audios.filterNot { it.id == tempId },
                mediaLayout = pruneRemovedAudio(s.mediaLayout, tempId)
            )
        }
    }

    fun renameTag(oldName: String, newName: String) {
        mapStacks { s ->
            if (oldName !in s.tags) s
            else s.copy(tags = s.tags.map { if (it == oldName) newName else it }.distinct())
        }
    }

    fun referencedMediaPaths(): Set<String> = buildSet {
        undoStack.forEach { addAll(it.snapshot.images) }
        redoStack.forEach { addAll(it.snapshot.images) }
    }

    fun referencedAudioPaths(): Set<String> = buildSet {
        undoStack.forEach { e -> e.snapshot.audios.forEach { add(it.path) } }
        redoStack.forEach { e -> e.snapshot.audios.forEach { add(it.path) } }
    }

    fun clear(): List<EditorSnapshot> {
        val evicted = ArrayList<EditorSnapshot>(undoStack.size + redoStack.size)
        undoStack.forEach { evicted.add(it.snapshot) }
        redoStack.forEach { evicted.add(it.snapshot) }
        undoStack.clear()
        redoStack.clear()
        lastRecordMark = null
        return evicted
    }

    private fun mapStacks(transform: (EditorSnapshot) -> EditorSnapshot) {
        for (i in undoStack.indices) {
            val entry = undoStack[i]
            undoStack[i] = entry.copy(snapshot = transform(entry.snapshot))
        }
        for (i in redoStack.indices) {
            val entry = redoStack[i]
            redoStack[i] = entry.copy(snapshot = transform(entry.snapshot))
        }
    }
}
