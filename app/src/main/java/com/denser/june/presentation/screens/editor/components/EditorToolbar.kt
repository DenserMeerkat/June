package com.denser.june.presentation.screens.editor.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.denser.hyphen.model.MarkupStyle
import com.denser.hyphen.model.TriggerState
import com.denser.hyphen.state.HyphenTextState
import com.denser.june.core.R
import com.denser.june.core.domain.model.Tag
import com.denser.june.core.domain.model.enums.EditorToolbarConfig
import com.denser.june.core.domain.model.enums.EditorToolbarGroup
import com.denser.june.core.domain.model.enums.EditorToolbarItem
import com.denser.june.presentation.components.tags.TagPill
import com.denser.june.presentation.components.tags.rememberResolvedTags
import com.denser.june.presentation.utils.TagUiUtils

val EditorToolbarGroup.title: String
    get() = when (this) {
        EditorToolbarGroup.INLINE -> "Inline"
        EditorToolbarGroup.BLOCK -> "Blocks"
        EditorToolbarGroup.LIST -> "Lists"
        EditorToolbarGroup.HEADING -> "Headings"
    }

@get:DrawableRes
val EditorToolbarItem.iconRes: Int
    get() = when (this) {
        EditorToolbarItem.BOLD -> R.drawable.format_bold_24px
        EditorToolbarItem.ITALIC -> R.drawable.format_italic_24px
        EditorToolbarItem.UNDERLINE -> R.drawable.format_underlined_24px
        EditorToolbarItem.STRIKETHROUGH -> R.drawable.strikethrough_s_24px
        EditorToolbarItem.HIGHLIGHT -> R.drawable.format_ink_highlighter_24px
        EditorToolbarItem.LINK -> R.drawable.link_24px
        EditorToolbarItem.BLOCKQUOTE -> R.drawable.format_quote_24px
        EditorToolbarItem.INLINE_CODE -> R.drawable.code_24px
        EditorToolbarItem.CODE_BLOCK -> R.drawable.code_blocks_24px
        EditorToolbarItem.HORIZONTAL_RULE -> R.drawable.horizontal_rule_24px
        EditorToolbarItem.BULLET_LIST -> R.drawable.format_list_bulleted_24px
        EditorToolbarItem.ORDERED_LIST -> R.drawable.format_list_numbered_24px
        EditorToolbarItem.TASK_LIST -> R.drawable.checklist_24px
        EditorToolbarItem.TOGGLE_CHECKBOX -> R.drawable.check_box_24px
        EditorToolbarItem.H1 -> R.drawable.format_h1_24px
        EditorToolbarItem.H2 -> R.drawable.format_h2_24px
        EditorToolbarItem.H3 -> R.drawable.format_h3_24px
        EditorToolbarItem.H4 -> R.drawable.format_h4_24px
        EditorToolbarItem.H5 -> R.drawable.format_h5_24px
        EditorToolbarItem.H6 -> R.drawable.format_h6_24px
    }

val EditorToolbarItem.label: String
    get() = when (this) {
        EditorToolbarItem.BOLD -> "Bold"
        EditorToolbarItem.ITALIC -> "Italic"
        EditorToolbarItem.UNDERLINE -> "Underline"
        EditorToolbarItem.STRIKETHROUGH -> "Strikethrough"
        EditorToolbarItem.HIGHLIGHT -> "Highlight"
        EditorToolbarItem.LINK -> "Link"
        EditorToolbarItem.BLOCKQUOTE -> "Blockquote"
        EditorToolbarItem.INLINE_CODE -> "Inline Code"
        EditorToolbarItem.CODE_BLOCK -> "Code Block"
        EditorToolbarItem.HORIZONTAL_RULE -> "Horizontal Rule"
        EditorToolbarItem.BULLET_LIST -> "Bullet List"
        EditorToolbarItem.ORDERED_LIST -> "Ordered List"
        EditorToolbarItem.TASK_LIST -> "Task List"
        EditorToolbarItem.TOGGLE_CHECKBOX -> "Toggle Checkbox"
        EditorToolbarItem.H1 -> "Heading 1"
        EditorToolbarItem.H2 -> "Heading 2"
        EditorToolbarItem.H3 -> "Heading 3"
        EditorToolbarItem.H4 -> "Heading 4"
        EditorToolbarItem.H5 -> "Heading 5"
        EditorToolbarItem.H6 -> "Heading 6"
    }

private val EditorToolbarItem.markupStyle: MarkupStyle?
    get() = when (this) {
        EditorToolbarItem.BOLD -> MarkupStyle.Bold
        EditorToolbarItem.ITALIC -> MarkupStyle.Italic
        EditorToolbarItem.UNDERLINE -> MarkupStyle.Underline
        EditorToolbarItem.STRIKETHROUGH -> MarkupStyle.Strikethrough
        EditorToolbarItem.HIGHLIGHT -> MarkupStyle.Highlight
        EditorToolbarItem.BLOCKQUOTE -> MarkupStyle.Blockquote
        EditorToolbarItem.INLINE_CODE -> MarkupStyle.InlineCode
        EditorToolbarItem.BULLET_LIST -> MarkupStyle.BulletList
        EditorToolbarItem.ORDERED_LIST -> MarkupStyle.OrderedList
        EditorToolbarItem.H1 -> MarkupStyle.H1
        EditorToolbarItem.H2 -> MarkupStyle.H2
        EditorToolbarItem.H3 -> MarkupStyle.H3
        EditorToolbarItem.H4 -> MarkupStyle.H4
        EditorToolbarItem.H5 -> MarkupStyle.H5
        EditorToolbarItem.H6 -> MarkupStyle.H6
        EditorToolbarItem.LINK,
        EditorToolbarItem.CODE_BLOCK,
        EditorToolbarItem.HORIZONTAL_RULE,
        EditorToolbarItem.TASK_LIST,
        EditorToolbarItem.TOGGLE_CHECKBOX -> null
    }

@Composable
fun EditorToolbar(
    state: HyphenTextState,
    modifier: Modifier = Modifier,
    toolbarConfig: EditorToolbarConfig = EditorToolbarConfig.DEFAULT,
    activeTrigger: TriggerState? = null,
    tagSuggestions: List<String> = emptyList(),
    currentTags: List<String> = emptyList(),
    availableTags: List<Tag> = emptyList(),
    onTagSelect: (tag: String) -> Unit = {},
    onFormatAction: () -> Unit = {},
) {
    val triggerPrefix = activeTrigger?.config?.trigger
    val isTagMode = triggerPrefix == "@" || triggerPrefix == "#"
    val sections = remember(toolbarConfig) { toolbarConfig.enabledSections() }

    ToolbarChrome(
        canUndo = state.canUndo,
        canRedo = state.canRedo,
        onUndo = {
            state.undo()
            onFormatAction()
        },
        onRedo = {
            state.redo()
            onFormatAction()
        },
        applyNavBarPadding = true,
        modifier = modifier,
    ) {
        if (isTagMode) {
            TagChipsContent(
                trigger = activeTrigger,
                tagSuggestions = tagSuggestions,
                currentTags = currentTags,
                availableTags = availableTags,
                hyphenState = state,
                onTagSelect = onTagSelect,
            )
        } else {
            ToolbarSectionItems(sections = sections) { item ->
                EditorToolbarItemButton(
                    state = state,
                    item = item,
                    onFormatAction = onFormatAction,
                )
            }
        }
    }
}

@Composable
fun EditorToolbarPreview(
    config: EditorToolbarConfig,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
) {
    var previewActiveItem by remember { mutableStateOf<EditorToolbarItem?>(null) }
    val sections = remember(config) { config.enabledSections() }

    ToolbarChrome(
        canUndo = true,
        canRedo = false,
        onUndo = {},
        onRedo = {},
        shape = shape,
        modifier = modifier,
    ) {
        if (sections.isEmpty()) {
            Text(
                text = "No formatting tools shown",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        } else {
            ToolbarSectionItems(sections = sections) { item ->
                val isSelected = previewActiveItem == item
                FormatToggleButton(
                    icon = item.iconRes,
                    contentDescription = item.label,
                    isActive = isSelected,
                    onClick = { previewActiveItem = if (isSelected) null else item }
                )
            }
        }
    }
}

@Composable
private fun ToolbarChrome(
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = androidx.compose.ui.graphics.RectangleShape,
    applyNavBarPadding: Boolean = false,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 3.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (applyNavBarPadding) Modifier.navigationBarsPadding() else Modifier)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                content()
            }

            UndoRedoControls(
                canUndo = canUndo,
                canRedo = canRedo,
                onUndo = onUndo,
                onRedo = onRedo,
            )
        }
    }
}

@Composable
private fun ToolbarSectionItems(
    sections: List<List<EditorToolbarItem>>,
    itemContent: @Composable (EditorToolbarItem) -> Unit,
) {
    if (sections.isEmpty()) return

    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        sections.forEachIndexed { sectionIndex, section ->
            if (sectionIndex > 0) {
                VerticalDivider(
                    modifier = Modifier
                        .height(16.dp)
                        .padding(horizontal = 2.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
            }
            section.forEach { item -> itemContent(item) }
        }

        Spacer(Modifier.width(4.dp))
    }
}

@Composable
private fun UndoRedoControls(
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
) {
    VerticalDivider(
        modifier = Modifier
            .height(24.dp)
            .padding(horizontal = 4.dp),
        color = MaterialTheme.colorScheme.outlineVariant,
    )

    IconButton(
        onClick = onUndo,
        enabled = canUndo,
        modifier = Modifier.size(36.dp),
        colors = IconButtonDefaults.iconButtonColors(
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
        ),
    ) {
        Icon(
            painterResource(R.drawable.undo_24px),
            contentDescription = "Undo",
            modifier = Modifier.size(20.dp),
        )
    }

    IconButton(
        onClick = onRedo,
        enabled = canRedo,
        modifier = Modifier.size(36.dp),
        colors = IconButtonDefaults.iconButtonColors(
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
        ),
    ) {
        Icon(
            painterResource(R.drawable.redo_24px),
            contentDescription = "Redo",
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun TagChipsContent(
    trigger: TriggerState,
    tagSuggestions: List<String>,
    currentTags: List<String>,
    availableTags: List<Tag>,
    hyphenState: HyphenTextState,
    onTagSelect: (tag: String) -> Unit,
) {
    val prefix = trigger.config.trigger
    val query = trigger.query.trim()
    val fullTag = "$prefix$query"

    val combinedSuggestions = remember(tagSuggestions, currentTags) {
        (tagSuggestions + currentTags).distinct()
    }

    val filtered = remember(combinedSuggestions, prefix, query) {
        combinedSuggestions
            .filter { it.startsWith(prefix) }
            .filter { query.isBlank() || it.removePrefix(prefix).contains(query, ignoreCase = true) }
    }
    val resolvedSuggestions = rememberResolvedTags(filtered, availableTags)

    val showCreate = query.isNotBlank() &&
            filtered.none { it.equals(fullTag, ignoreCase = true) }

    Row(
        modifier = Modifier
            .fillMaxHeight()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        resolvedSuggestions.forEach { resolvedTag ->
            val cleanId = resolvedTag.name.removePrefix(prefix)
            TagPill(
                tag = resolvedTag,
                avatarSize = 18.dp,
                onClick = {
                    onTagSelect(resolvedTag.name)
                    hyphenState.completeMention(
                        id = cleanId,
                        display = cleanId,
                        trigger = trigger,
                    )
                }
            )
        }

        if (filtered.isEmpty() && !showCreate) {
            Text(
                text = "Type to search…",
                style = TextStyle(
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                ),
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        if (showCreate) {
            SuggestionChip(
                onClick = {
                    onTagSelect(fullTag)
                    hyphenState.completeMention(
                        id = query,
                        display = fullTag,
                        trigger = trigger,
                    )
                },
                label = {
                    Text(
                        fullTag,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                colors = TagUiUtils.getTagSuggestionChipColors(fullTag),
                border = null,
                shape = CircleShape,
            )
        }
    }
}

@Composable
private fun EditorToolbarItemButton(
    state: HyphenTextState,
    item: EditorToolbarItem,
    onFormatAction: () -> Unit,
) {
    if (item == EditorToolbarItem.TOGGLE_CHECKBOX) {
        val isCheckboxChecked = state.hasStyle(MarkupStyle.CheckboxChecked)
        FormatToggleButton(
            icon = item.iconRes,
            contentDescription = if (isCheckboxChecked) "Mark as Undone" else "Mark as Done",
            isActive = isCheckboxChecked,
            onClick = {
                state.toggleCheckbox()
                onFormatAction()
            },
            enabled = state.hasStyle(MarkupStyle.CheckboxUnchecked) || isCheckboxChecked,
        )
        return
    }

    val (isActive, onClick) = when (item) {
        EditorToolbarItem.LINK ->
            state.hasStyle(MarkupStyle.Link("")) to {
                state.toggleLink()
                onFormatAction()
            }
        EditorToolbarItem.CODE_BLOCK ->
            state.isInCodeBlock() to {
                state.toggleCodeBlock()
                onFormatAction()
            }
        EditorToolbarItem.HORIZONTAL_RULE ->
            false to {
                state.insertHorizontalRule()
                onFormatAction()
            }
        EditorToolbarItem.TASK_LIST ->
            (state.hasStyle(MarkupStyle.CheckboxUnchecked) || state.hasStyle(MarkupStyle.CheckboxChecked)) to {
                state.toggleStyle(MarkupStyle.CheckboxUnchecked)
                onFormatAction()
            }
        else -> {
            val style = item.markupStyle ?: return
            state.hasStyle(style) to {
                state.toggleStyle(style)
                onFormatAction()
            }
        }
    }

    FormatToggleButton(
        icon = item.iconRes,
        contentDescription = item.label,
        isActive = isActive,
        onClick = onClick,
    )
}

@Composable
private fun FormatToggleButton(
    isActive: Boolean,
    onClick: () -> Unit,
    icon: Int,
    contentDescription: String? = null,
    enabled: Boolean = true,
) {
    IconToggleButton(
        checked = isActive,
        onCheckedChange = { onClick() },
        enabled = enabled,
        modifier = Modifier
            .size(40.dp)
            .focusProperties { canFocus = false },
        shape = RoundedCornerShape(12.dp),
        colors = IconButtonDefaults.iconToggleButtonColors(
            checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
            checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
    ) {
        Icon(
            painterResource(icon),
            contentDescription = contentDescription,
            modifier = Modifier.size(20.dp)
        )
    }
}
