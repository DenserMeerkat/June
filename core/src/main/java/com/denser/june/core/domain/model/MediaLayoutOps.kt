package com.denser.june.core.domain.model

import java.io.File

private fun buildDefaultMediaLayout(
    images: List<String>,
    audios: List<JournalAudio>,
    songDetails: SongDetails?,
    location: JournalLocation?
): List<MediaLayoutBlock> {
    val result = mutableListOf<MediaLayoutBlock>()
    val occurrenceMap = mutableMapOf<String, Int>()
    images.reversed().chunked(MAX_MEDIA_GROUP_SIZE).forEach { chunk ->
        val keys = chunk.map(::mediaKey)
        val firstKey = keys.first()
        val occ = occurrenceMap.getOrDefault(firstKey, 0)
        occurrenceMap[firstKey] = occ + 1
        result.add(
            MediaLayoutBlock.MediaGroup(
                id = "m_${firstKey}#$occ",
                items = keys,
                layout = MediaGroupLayout.AUTO.normalizedFor(keys.size)
            )
        )
    }
    audios.forEach { audio ->
        result.add(
            MediaLayoutBlock.Audio(
                id = "a_${audio.id}",
                audioIds = listOf(audio.id)
            )
        )
    }
    if (songDetails != null) result.add(MediaLayoutBlock.Song)
    if (location != null) result.add(MediaLayoutBlock.Map)
    return result
}

fun reconcileMediaLayout(
    images: List<String>,
    audios: List<JournalAudio>,
    songDetails: SongDetails?,
    location: JournalLocation?,
    savedLayout: List<MediaLayoutBlock>?
): List<ResolvedMediaBlock> {
    val availableMediaByKey = LinkedHashMap<String, ArrayDeque<Triple<Int, String, String>>>()
    val mediaIterationIndices = if (savedLayout == null) images.indices.reversed() else images.indices
    mediaIterationIndices.forEach { idx ->
        val path = images[idx]
        val key = mediaKey(path)
        availableMediaByKey.getOrPut(key) { ArrayDeque() }.addLast(Triple(idx, key, path))
    }

    val availableAudiosById = LinkedHashMap<String, JournalAudio>()
    audios.forEach { audio -> availableAudiosById[audio.id] = audio }

    var songUsed = false
    var mapUsed = false
    val usedStableKeys = mutableSetOf<String>()

    fun uniqueKey(base: String): String {
        if (usedStableKeys.add(base)) return base
        var suffix = 1
        while (!usedStableKeys.add("$base#$suffix")) {
            suffix++
        }
        return "$base#$suffix"
    }

    val resolved = mutableListOf<ResolvedMediaBlock>()
    val sourceBlocks = savedLayout ?: buildDefaultMediaLayout(images, audios, songDetails, location)

    sourceBlocks.forEach { block ->
        when (block) {
            is MediaLayoutBlock.MediaGroup -> {
                val matched = mutableListOf<Triple<Int, String, String>>()
                block.items.forEach { rawKey ->
                    val normalizedKey = mediaKey(rawKey)
                    val queue = availableMediaByKey[normalizedKey]
                    val next = queue?.removeFirstOrNull()
                    if (next != null) {
                        matched.add(next)
                    }
                }
                matched.chunked(MAX_MEDIA_GROUP_SIZE).forEachIndexed { chunkIdx, chunk ->
                    val chunkId = if (chunkIdx == 0) block.id else "${block.id}_$chunkIdx"
                    resolved.add(
                        ResolvedMediaBlock.MediaGroup(
                            id = chunkId,
                            paths = chunk.map { it.third },
                            keys = chunk.map { it.second },
                            layout = block.layout.normalizedFor(chunk.size),
                            stableKey = uniqueKey("m:$chunkId")
                        )
                    )
                }
            }
            is MediaLayoutBlock.Audio -> {
                block.audioIds.forEachIndexed { idx, audioId ->
                    val audio = availableAudiosById.remove(audioId) ?: return@forEachIndexed
                    val audioBlockId = if (idx == 0) block.id else "${block.id}_$idx"
                    resolved.add(
                        ResolvedMediaBlock.Audio(
                            id = audioBlockId,
                            audios = listOf(audio),
                            stableKey = uniqueKey("a:$audioBlockId")
                        )
                    )
                }
            }
            MediaLayoutBlock.Song -> {
                if (songDetails != null && !songUsed) {
                    songUsed = true
                    resolved.add(ResolvedMediaBlock.Song(details = songDetails, stableKey = uniqueKey("song")))
                }
            }
            MediaLayoutBlock.Map -> {
                if (location != null && !mapUsed) {
                    mapUsed = true
                    resolved.add(ResolvedMediaBlock.Map(location = location, stableKey = uniqueKey("map")))
                }
            }
        }
    }

    val leftoverMedia = availableMediaByKey.values
        .flatMap { it }
        .sortedBy { it.first }
    if (leftoverMedia.isNotEmpty()) {
        val occMap = mutableMapOf<String, Int>()
        leftoverMedia.chunked(MAX_MEDIA_GROUP_SIZE).forEach { chunk ->
            val firstKey = chunk.first().second
            val occ = occMap.getOrDefault(firstKey, 0)
            occMap[firstKey] = occ + 1
            val rawId = "m_${firstKey}#new$occ"
            val stable = uniqueKey("m:$rawId")
            val finalId = stable.removePrefix("m:")
            resolved.add(
                ResolvedMediaBlock.MediaGroup(
                    id = finalId,
                    paths = chunk.map { it.third },
                    keys = chunk.map { it.second },
                    layout = MediaGroupLayout.AUTO.normalizedFor(chunk.size),
                    stableKey = stable
                )
            )
        }
    }

    availableAudiosById.values.forEach { audio ->
        val rawId = "a_${audio.id}"
        val stable = uniqueKey("a:$rawId")
        val finalId = stable.removePrefix("a:")
        resolved.add(
            ResolvedMediaBlock.Audio(
                id = finalId,
                audios = listOf(audio),
                stableKey = stable
            )
        )
    }

    if (songDetails != null && !songUsed) {
        resolved.add(ResolvedMediaBlock.Song(details = songDetails, stableKey = uniqueKey("song")))
    }

    if (location != null && !mapUsed) {
        resolved.add(ResolvedMediaBlock.Map(location = location, stableKey = uniqueKey("map")))
    }

    return resolved
}

fun List<ResolvedMediaBlock>.toLayoutBlocks(): List<MediaLayoutBlock> = map { block ->
    when (block) {
        is ResolvedMediaBlock.MediaGroup -> MediaLayoutBlock.MediaGroup(
            id = block.id,
            items = block.keys,
            layout = block.layout.normalizedFor(block.keys.size)
        )
        is ResolvedMediaBlock.Audio -> MediaLayoutBlock.Audio(
            id = block.id,
            audioIds = block.audios.map { it.id }
        )
        is ResolvedMediaBlock.Song -> MediaLayoutBlock.Song
        is ResolvedMediaBlock.Map -> MediaLayoutBlock.Map
    }
}

fun flattenMediaPaths(blocks: List<ResolvedMediaBlock>): List<String> =
    blocks.filterIsInstance<ResolvedMediaBlock.MediaGroup>().flatMap { it.paths }

fun flattenAudioIds(blocks: List<ResolvedMediaBlock>): List<String> =
    blocks.filterIsInstance<ResolvedMediaBlock.Audio>().flatMap { block -> block.audios.map { it.id } }

fun firstMediaPath(blocks: List<ResolvedMediaBlock>, fallbackImages: List<String>): String? =
    blocks.firstOrNull { it is ResolvedMediaBlock.MediaGroup }
        ?.let { (it as ResolvedMediaBlock.MediaGroup).paths.firstOrNull() }
        ?: fallbackImages.lastOrNull()

fun List<MediaLayoutBlock>.toCanonicalBlocks(): List<CanonicalMediaBlock> = mapNotNull { block ->
    when (block) {
        is MediaLayoutBlock.MediaGroup -> {
            if (block.items.isEmpty()) return@mapNotNull null
            CanonicalMediaBlock.MediaGroup(
                items = block.items.map(::mediaKey),
                layout = block.layout.normalizedFor(block.items.size)
            )
        }
        is MediaLayoutBlock.Audio -> {
            if (block.audioIds.isEmpty()) return@mapNotNull null
            CanonicalMediaBlock.Audio(audioIds = block.audioIds)
        }
        MediaLayoutBlock.Song -> CanonicalMediaBlock.Song
        MediaLayoutBlock.Map -> CanonicalMediaBlock.Map
    }
}

fun canonicalForComparison(
    images: List<String>,
    audios: List<JournalAudio>,
    songDetails: SongDetails?,
    location: JournalLocation?,
    layout: List<MediaLayoutBlock>?
): List<CanonicalMediaBlock> =
    reconcileMediaLayout(images, audios, songDetails, location, layout)
        .toLayoutBlocks()
        .toCanonicalBlocks()

fun isEquivalentToDefault(
    images: List<String>,
    audios: List<JournalAudio>,
    songDetails: SongDetails?,
    location: JournalLocation?,
    candidateLayout: List<MediaLayoutBlock>?
): Boolean {
    if (candidateLayout == null) return true
    val defaultCanonical = canonicalForComparison(images, audios, songDetails, location, null)
    val candidateCanonical = canonicalForComparison(images, audios, songDetails, location, candidateLayout)
    return defaultCanonical == candidateCanonical
}

fun normalizeMediaLayoutForSync(layout: List<MediaLayoutBlock>?): List<MediaLayoutBlock>? {
    if (layout == null) return null
    val normalized = layout.mapNotNull { block ->
        when (block) {
            is MediaLayoutBlock.MediaGroup -> {
                val keys = block.items.map { if (isTransientMediaKey(it)) it else File(it).name }
                if (keys.isEmpty()) null else block.copy(
                    items = keys,
                    layout = block.layout.normalizedFor(keys.size)
                )
            }
            is MediaLayoutBlock.Audio -> if (block.audioIds.isEmpty()) null else block
            MediaLayoutBlock.Song -> MediaLayoutBlock.Song
            MediaLayoutBlock.Map -> MediaLayoutBlock.Map
        }
    }
    return normalized.ifEmpty { null }
}

fun moveBlock(
    blocks: List<MediaLayoutBlock>,
    fromIndex: Int,
    gapIndex: Int
): List<MediaLayoutBlock> {
    if (fromIndex !in blocks.indices || gapIndex !in 0..blocks.size) return blocks
    val targetIndex = (if (gapIndex > fromIndex) gapIndex - 1 else gapIndex).coerceIn(0, blocks.lastIndex)
    if (targetIndex == fromIndex) return blocks
    val mutable = blocks.toMutableList()
    val moved = mutable.removeAt(fromIndex)
    mutable.add(targetIndex, moved)
    return mutable
}

fun snapDockSlots(resultCount: Int): List<SnapDockSlot> = when (resultCount) {
    2 -> listOf(
        SnapDockSlot(MediaSnapZone.START, 0.06f, 0.25f, 0.30f, 0.75f),
        SnapDockSlot(MediaSnapZone.END, 0.70f, 0.25f, 0.94f, 0.75f),
        SnapDockSlot(MediaSnapZone.TOP, 0.35f, 0.17f, 0.65f, 0.47f),
        SnapDockSlot(MediaSnapZone.BOTTOM, 0.35f, 0.53f, 0.65f, 0.83f),
    )
    3 -> listOf(
        SnapDockSlot(MediaSnapZone.START, 0.06f, 0.25f, 0.30f, 0.75f),
        SnapDockSlot(MediaSnapZone.END, 0.70f, 0.25f, 0.94f, 0.75f),
        SnapDockSlot(MediaSnapZone.TOP, 0.35f, 0.17f, 0.65f, 0.36f),
        SnapDockSlot(MediaSnapZone.CENTER, 0.35f, 0.405f, 0.65f, 0.595f),
        SnapDockSlot(MediaSnapZone.BOTTOM, 0.35f, 0.64f, 0.65f, 0.83f),
    )
    else -> emptyList()
}

fun computeSnapZone(
    xFraction: Float,
    yFraction: Float,
    sourceCount: Int,
    targetCount: Int,
    isRtl: Boolean = false,
    cardAspect: Float = 1.7f
): MediaSnapZone? {
    if (xFraction !in 0f..1f || yFraction !in 0.16f..0.84f) return null
    if (sourceCount !in 1..2 || targetCount !in 1..2) return null
    val resultCount = sourceCount + targetCount
    if (resultCount > MAX_MEDIA_GROUP_SIZE) return null

    val slots = snapDockSlots(resultCount)
    if (slots.isEmpty()) return null
    val x = if (isRtl) 1f - xFraction else xFraction

    slots.firstOrNull { x in it.left..it.right && yFraction in it.top..it.bottom }?.let { return it.zone }

    return slots.minByOrNull { slot ->
        val dx = (x - slot.centerX) * cardAspect
        val dy = yFraction - slot.centerY
        dx * dx + dy * dy
    }?.zone
}

fun previewSnapMerge(
    sourceCount: Int,
    targetCount: Int,
    zone: MediaSnapZone
): SnapPreview? {
    if (sourceCount !in 1..2 || targetCount !in 1..2 || sourceCount + targetCount > MAX_MEDIA_GROUP_SIZE) return null
    val (layout, items) = combineMediaItems(
        sourceItems = List(sourceCount) { "s$it" },
        targetItems = List(targetCount) { "t$it" },
        zone = zone
    )
    val sourceIndices = items.mapIndexedNotNull { idx, key -> if (key.startsWith("s")) idx else null }.toSet()
    return SnapPreview(layout, sourceIndices)
}

fun swapMediaItems(
    blocks: List<MediaLayoutBlock>,
    blockIndex: Int,
    firstIndex: Int,
    secondIndex: Int
): List<MediaLayoutBlock> {
    if (firstIndex == secondIndex) return blocks
    val block = blocks.getOrNull(blockIndex) as? MediaLayoutBlock.MediaGroup ?: return blocks
    if (firstIndex !in block.items.indices || secondIndex !in block.items.indices) return blocks
    val swapped = block.items.toMutableList().apply {
        val temp = this[firstIndex]
        this[firstIndex] = this[secondIndex]
        this[secondIndex] = temp
    }
    return blocks.toMutableList().apply {
        set(blockIndex, block.copy(items = swapped))
    }
}

fun snapMergeMedia(
    blocks: List<MediaLayoutBlock>,
    source: MediaDragSource,
    targetBlockIndex: Int,
    zone: MediaSnapZone
): List<MediaLayoutBlock> {
    if (targetBlockIndex !in blocks.indices) return blocks
    val targetBlock = blocks[targetBlockIndex] as? MediaLayoutBlock.MediaGroup ?: return blocks

    when (source) {
        is MediaDragSource.PhotoTile -> {
            val sourceBlock = blocks.getOrNull(source.blockIndex) as? MediaLayoutBlock.MediaGroup ?: return blocks
            if (source.itemIndex !in sourceBlock.items.indices) return blocks

            if (source.blockIndex == targetBlockIndex) {
                if (sourceBlock.items.size <= 1) return blocks
                val draggedKey = sourceBlock.items[source.itemIndex]
                val remaining = sourceBlock.items.toMutableList().apply { removeAt(source.itemIndex) }
                val (newLayout, newItems) = combineMediaItems(listOf(draggedKey), remaining, zone)
                if (newLayout == sourceBlock.layout && newItems == sourceBlock.items) return blocks
                return blocks.toMutableList().apply {
                    set(targetBlockIndex, sourceBlock.copy(items = newItems, layout = newLayout))
                }
            }

            if (targetBlock.items.size + 1 > MAX_MEDIA_GROUP_SIZE) return blocks
            val draggedKey = sourceBlock.items[source.itemIndex]
            val (newLayout, newItems) = combineMediaItems(listOf(draggedKey), targetBlock.items, zone)

            val mutable = blocks.toMutableList()
            mutable[targetBlockIndex] = targetBlock.copy(items = newItems, layout = newLayout)
            val remainingSource = sourceBlock.items.toMutableList().apply { removeAt(source.itemIndex) }
            if (remainingSource.isEmpty()) {
                mutable.removeAt(source.blockIndex)
            } else {
                mutable[source.blockIndex] = sourceBlock.copy(
                    items = remainingSource,
                    layout = sourceBlock.layout.normalizedFor(remainingSource.size)
                )
            }
            return mutable
        }

        is MediaDragSource.WholeCard -> {
            if (source.blockIndex == targetBlockIndex) return blocks
            val sourceBlock = blocks.getOrNull(source.blockIndex) as? MediaLayoutBlock.MediaGroup ?: return blocks
            if (sourceBlock.items.size + targetBlock.items.size > MAX_MEDIA_GROUP_SIZE) return blocks

            val (newLayout, newItems) = combineMediaItems(sourceBlock.items, targetBlock.items, zone)
            val mutable = blocks.toMutableList()
            mutable[targetBlockIndex] = targetBlock.copy(items = newItems, layout = newLayout)
            mutable.removeAt(source.blockIndex)
            return mutable
        }
    }
}

private fun combineMediaItems(
    sourceItems: List<String>,
    targetItems: List<String>,
    zone: MediaSnapZone
): Pair<MediaGroupLayout, List<String>> = when {
    sourceItems.size == 1 && targetItems.size == 1 -> {
        val s = sourceItems[0]
        val t = targetItems[0]
        when (zone) {
            MediaSnapZone.START -> MediaGroupLayout.COLUMNS to listOf(s, t)
            MediaSnapZone.END, MediaSnapZone.CENTER -> MediaGroupLayout.COLUMNS to listOf(t, s)
            MediaSnapZone.TOP -> MediaGroupLayout.ROWS to listOf(s, t)
            MediaSnapZone.BOTTOM -> MediaGroupLayout.ROWS to listOf(t, s)
        }
    }
    sourceItems.size == 1 && targetItems.size == 2 -> {
        val s = sourceItems[0]
        val t0 = targetItems[0]
        val t1 = targetItems[1]
        when (zone) {
            MediaSnapZone.START -> MediaGroupLayout.HERO_START to listOf(s, t0, t1)
            MediaSnapZone.END -> MediaGroupLayout.HERO_END to listOf(s, t0, t1)
            MediaSnapZone.TOP -> MediaGroupLayout.HERO_TOP to listOf(s, t0, t1)
            MediaSnapZone.BOTTOM -> MediaGroupLayout.HERO_BOTTOM to listOf(s, t0, t1)
            MediaSnapZone.CENTER -> MediaGroupLayout.COLUMNS to listOf(t0, s, t1)
        }
    }
    sourceItems.size == 2 && targetItems.size == 1 -> {
        val s0 = sourceItems[0]
        val s1 = sourceItems[1]
        val t = targetItems[0]
        when (zone) {
            MediaSnapZone.START -> MediaGroupLayout.HERO_END to listOf(t, s0, s1)
            MediaSnapZone.END -> MediaGroupLayout.HERO_START to listOf(t, s0, s1)
            MediaSnapZone.TOP -> MediaGroupLayout.HERO_BOTTOM to listOf(t, s0, s1)
            MediaSnapZone.BOTTOM -> MediaGroupLayout.HERO_TOP to listOf(t, s0, s1)
            MediaSnapZone.CENTER -> MediaGroupLayout.COLUMNS to listOf(s0, t, s1)
        }
    }
    else -> MediaGroupLayout.AUTO.normalizedFor((sourceItems + targetItems).size) to (sourceItems + targetItems)
}

fun extractMediaItem(
    blocks: List<MediaLayoutBlock>,
    blockIndex: Int,
    itemIndex: Int,
    gapIndex: Int
): List<MediaLayoutBlock> {
    val block = blocks.getOrNull(blockIndex) as? MediaLayoutBlock.MediaGroup ?: return blocks
    if (block.items.size <= 1 || itemIndex !in block.items.indices) return blocks
    if (gapIndex !in 0..blocks.size) return blocks

    val extractedKey = block.items[itemIndex]
    val remaining = block.items.toMutableList().apply { removeAt(itemIndex) }
    val mutable = blocks.toMutableList()
    mutable[blockIndex] = block.copy(
        items = remaining,
        layout = block.layout.normalizedFor(remaining.size)
    )
    val newBlock = MediaLayoutBlock.MediaGroup(
        id = newMediaBlockId(),
        items = listOf(extractedKey),
        layout = MediaGroupLayout.SINGLE
    )
    mutable.add(gapIndex.coerceIn(0, mutable.size), newBlock)
    return mutable
}

fun applyAudioOrder(
    blocks: List<MediaLayoutBlock>?,
    newOrderedIds: List<String>
): List<MediaLayoutBlock>? {
    if (blocks == null) return null
    val queue = ArrayDeque(newOrderedIds)
    return blocks.mapNotNull { block ->
        when (block) {
            is MediaLayoutBlock.Audio -> {
                val refilled = mutableListOf<String>()
                repeat(block.audioIds.size) {
                    val next = queue.removeFirstOrNull()
                    if (next != null) refilled.add(next)
                }
                if (refilled.isEmpty()) null else block.copy(audioIds = refilled)
            }
            else -> block
        }
    }.let { updated ->
        if (queue.isEmpty()) updated
        else updated + queue.map { id -> MediaLayoutBlock.Audio(id = "a_$id", audioIds = listOf(id)) }
    }.ifEmpty { null }
}

fun splitBlock(
    blocks: List<MediaLayoutBlock>,
    blockIndex: Int
): List<MediaLayoutBlock> {
    val block = blocks.getOrNull(blockIndex) ?: return blocks
    val replacement: List<MediaLayoutBlock> = when (block) {
        is MediaLayoutBlock.MediaGroup -> {
            if (block.items.size <= 1) return blocks
            block.items.mapIndexed { idx, key ->
                MediaLayoutBlock.MediaGroup(
                    id = if (idx == 0) block.id else newMediaBlockId(),
                    items = listOf(key),
                    layout = MediaGroupLayout.SINGLE
                )
            }
        }
        is MediaLayoutBlock.Audio -> {
            if (block.audioIds.size <= 1) return blocks
            block.audioIds.mapIndexed { idx, id ->
                MediaLayoutBlock.Audio(
                    id = if (idx == 0) block.id else newMediaBlockId(),
                    audioIds = listOf(id)
                )
            }
        }
        MediaLayoutBlock.Song, MediaLayoutBlock.Map -> return blocks
    }
    return blocks.toMutableList().apply {
        removeAt(blockIndex)
        addAll(blockIndex, replacement)
    }
}

fun setGroupLayout(
    blocks: List<MediaLayoutBlock>,
    blockIndex: Int,
    layout: MediaGroupLayout
): List<MediaLayoutBlock> {
    val block = blocks.getOrNull(blockIndex) as? MediaLayoutBlock.MediaGroup ?: return blocks
    val normalized = layout.normalizedFor(block.items.size)
    if (normalized == block.layout) return blocks
    return blocks.toMutableList().apply {
        set(blockIndex, block.copy(layout = normalized))
    }
}

fun replaceMediaKey(
    layout: List<MediaLayoutBlock>?,
    oldKey: String,
    newKey: String
): List<MediaLayoutBlock>? {
    if (layout == null) return null
    val normalizedOld = mediaKey(oldKey)
    val normalizedNew = mediaKey(newKey)
    var changed = false
    val updated = layout.map { block ->
        if (block is MediaLayoutBlock.MediaGroup) {
            val newItems = block.items.map { item ->
                if (item == oldKey || mediaKey(item) == normalizedOld) {
                    changed = true
                    normalizedNew
                } else {
                    item
                }
            }
            if (newItems != block.items) block.copy(items = newItems) else block
        } else {
            block
        }
    }
    return if (changed) updated else layout
}

fun remapMediaKeys(
    layout: List<MediaLayoutBlock>?,
    keyMap: Map<String, String>
): List<MediaLayoutBlock>? {
    if (layout == null || keyMap.isEmpty()) return layout
    var changed = false
    val updated = layout.map { block ->
        if (block is MediaLayoutBlock.MediaGroup) {
            val newItems = block.items.map { rawKey ->
                val mapped = keyMap[rawKey] ?: keyMap[mediaKey(rawKey)]
                if (mapped != null) {
                    val normalizedMapped = mediaKey(mapped)
                    if (normalizedMapped != rawKey) changed = true
                    normalizedMapped
                } else {
                    rawKey
                }
            }
            if (newItems != block.items) block.copy(items = newItems) else block
        } else {
            block
        }
    }
    return if (changed) updated else layout
}

fun replaceAudioId(
    layout: List<MediaLayoutBlock>?,
    oldId: String,
    newId: String
): List<MediaLayoutBlock>? {
    if (layout == null || oldId == newId) return layout
    var changed = false
    val updated = layout.map { block ->
        if (block is MediaLayoutBlock.Audio) {
            val newIds = block.audioIds.map { id ->
                if (id == oldId) {
                    changed = true
                    newId
                } else {
                    id
                }
            }.distinct()
            if (newIds != block.audioIds) block.copy(audioIds = newIds) else block
        } else {
            block
        }
    }
    return if (changed) updated else layout
}

fun pruneRemovedMedia(
    layout: List<MediaLayoutBlock>?,
    removedPath: String
): List<MediaLayoutBlock>? {
    if (layout == null) return null
    val targetKey = mediaKey(removedPath)
    var removedOne = false
    val updated = layout.mapNotNull { block ->
        if (block is MediaLayoutBlock.MediaGroup && !removedOne) {
            val idx = block.items.indexOfFirst { it == removedPath || mediaKey(it) == targetKey }
            if (idx != -1) {
                removedOne = true
                val remaining = block.items.toMutableList().apply { removeAt(idx) }
                if (remaining.isEmpty()) null else block.copy(
                    items = remaining,
                    layout = block.layout.normalizedFor(remaining.size)
                )
            } else {
                block
            }
        } else {
            block
        }
    }
    return updated.ifEmpty { null }
}

fun pruneRemovedAudio(
    layout: List<MediaLayoutBlock>?,
    audioId: String
): List<MediaLayoutBlock>? {
    if (layout == null) return null
    val updated = layout.mapNotNull { block ->
        if (block is MediaLayoutBlock.Audio && audioId in block.audioIds) {
            val remaining = block.audioIds.filterNot { it == audioId }
            if (remaining.isEmpty()) null else block.copy(audioIds = remaining)
        } else {
            block
        }
    }
    return updated.ifEmpty { null }
}

fun pruneRemovedSong(layout: List<MediaLayoutBlock>?): List<MediaLayoutBlock>? {
    if (layout == null) return null
    return layout.filterNot { it is MediaLayoutBlock.Song }.ifEmpty { null }
}

fun pruneRemovedLocation(layout: List<MediaLayoutBlock>?): List<MediaLayoutBlock>? {
    if (layout == null) return null
    return layout.filterNot { it is MediaLayoutBlock.Map }.ifEmpty { null }
}

fun stripTransientMediaKeys(layout: List<MediaLayoutBlock>?): List<MediaLayoutBlock>? {
    if (layout == null) return null
    val updated = layout.mapNotNull { block ->
        if (block is MediaLayoutBlock.MediaGroup) {
            val remaining = block.items.filterNot(::isTransientMediaKey)
            if (remaining.isEmpty()) null else block.copy(
                items = remaining,
                layout = block.layout.normalizedFor(remaining.size)
            )
        } else {
            block
        }
    }
    return updated.ifEmpty { null }
}
