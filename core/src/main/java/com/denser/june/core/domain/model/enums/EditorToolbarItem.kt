package com.denser.june.core.domain.model.enums

import kotlinx.serialization.Serializable

enum class EditorToolbarGroup {
    INLINE,
    BLOCK,
    LIST,
    HEADING,
}

@Serializable
enum class EditorToolbarItem(val group: EditorToolbarGroup) {
    BOLD(EditorToolbarGroup.INLINE),
    ITALIC(EditorToolbarGroup.INLINE),
    UNDERLINE(EditorToolbarGroup.INLINE),
    STRIKETHROUGH(EditorToolbarGroup.INLINE),
    HIGHLIGHT(EditorToolbarGroup.INLINE),
    INLINE_CODE(EditorToolbarGroup.INLINE),
    LINK(EditorToolbarGroup.INLINE),
    BLOCKQUOTE(EditorToolbarGroup.BLOCK),
    CODE_BLOCK(EditorToolbarGroup.BLOCK),
    HORIZONTAL_RULE(EditorToolbarGroup.BLOCK),
    BULLET_LIST(EditorToolbarGroup.LIST),
    ORDERED_LIST(EditorToolbarGroup.LIST),
    TASK_LIST(EditorToolbarGroup.LIST),
    TOGGLE_CHECKBOX(EditorToolbarGroup.LIST),
    H1(EditorToolbarGroup.HEADING),
    H2(EditorToolbarGroup.HEADING),
    H3(EditorToolbarGroup.HEADING),
    H4(EditorToolbarGroup.HEADING),
    H5(EditorToolbarGroup.HEADING),
    H6(EditorToolbarGroup.HEADING);

    companion object {
        val DEFAULT_ORDER: List<EditorToolbarItem> = entries
    }
}

@Serializable
data class EditorToolbarItemState(
    val item: EditorToolbarItem,
    val enabled: Boolean = true,
)

@Serializable
data class EditorToolbarConfig(
    val sectionOrder: List<EditorToolbarGroup> = EditorToolbarGroup.entries,
    val items: List<EditorToolbarItemState> = EditorToolbarItem.DEFAULT_ORDER.map {
        EditorToolbarItemState(item = it, enabled = true)
    },
) {
    fun normalize(): EditorToolbarConfig {
        val normalizedSections = (sectionOrder + EditorToolbarGroup.entries).distinct()
        val seenItems = mutableSetOf<EditorToolbarItem>()
        val byGroup = EditorToolbarGroup.entries.associateWith { mutableListOf<EditorToolbarItemState>() }

        for (entry in items) {
            if (seenItems.add(entry.item)) {
                byGroup.getValue(entry.item.group).add(entry)
            }
        }
        // Newly added enum entries default to enabled at the end of their own section.
        for (item in EditorToolbarItem.DEFAULT_ORDER) {
            if (seenItems.add(item)) {
                byGroup.getValue(item.group).add(EditorToolbarItemState(item = item, enabled = true))
            }
        }
        return EditorToolbarConfig(
            sectionOrder = normalizedSections,
            items = normalizedSections.flatMap { byGroup.getValue(it) }
        )
    }

    fun itemsIn(group: EditorToolbarGroup): List<EditorToolbarItemState> =
        items.filter { it.item.group == group }

    fun enabledSections(): List<List<EditorToolbarItem>> =
        sectionOrder.mapNotNull { group ->
            items.filter { it.item.group == group && it.enabled }
                .map { it.item }
                .takeIf { it.isNotEmpty() }
        }

    val activeCount: Int get() = items.count { it.enabled }

    fun withItemEnabled(item: EditorToolbarItem, enabled: Boolean): EditorToolbarConfig =
        copy(items = items.map { if (it.item == item) it.copy(enabled = enabled) else it })

    fun withMovedItemInSection(
        group: EditorToolbarGroup,
        fromIndex: Int,
        toIndex: Int,
    ): EditorToolbarConfig {
        val section = itemsIn(group).toMutableList()
        if (fromIndex !in section.indices || toIndex !in section.indices || fromIndex == toIndex) return this
        val moved = section.removeAt(fromIndex)
        section.add(toIndex, moved)
        return copy(items = sectionOrder.flatMap { g -> if (g == group) section else itemsIn(g) })
    }

    fun withMovedSection(fromIndex: Int, toIndex: Int): EditorToolbarConfig {
        val sections = sectionOrder.toMutableList()
        if (fromIndex !in sections.indices || toIndex !in sections.indices || fromIndex == toIndex) return this
        val moved = sections.removeAt(fromIndex)
        sections.add(toIndex, moved)
        return copy(
            sectionOrder = sections,
            items = sections.flatMap { itemsIn(it) }
        )
    }

    companion object {
        val DEFAULT: EditorToolbarConfig = EditorToolbarConfig()
    }
}
