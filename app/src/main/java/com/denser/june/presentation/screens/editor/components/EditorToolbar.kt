package com.denser.june.presentation.screens.editor.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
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
import com.denser.june.presentation.components.tags.TagPill
import com.denser.june.presentation.components.tags.rememberResolvedTags
import com.denser.june.presentation.utils.TagUiUtils

@Composable
fun EditorToolbar(
    state: HyphenTextState,
    modifier: Modifier = Modifier,
    activeTrigger: TriggerState? = null,
    tagSuggestions: List<String> = emptyList(),
    currentTags: List<String> = emptyList(),
    availableTags: List<Tag> = emptyList(),
    onTagSelect: (tag: String) -> Unit = {},
    onFormatAction: () -> Unit = {},
) {
    val triggerPrefix = activeTrigger?.config?.trigger
    val isTagMode = triggerPrefix == "@" || triggerPrefix == "#"

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 3.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f).height(40.dp)) {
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
                    FormatButtonsContent(state = state, onFormatAction = onFormatAction)
                }
            }

            VerticalDivider(
                modifier = Modifier
                    .height(24.dp)
                    .padding(horizontal = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )

            IconButton(
                onClick = {
                    state.undo()
                    onFormatAction()
                },
                enabled = state.canUndo,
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
                onClick = {
                    state.redo()
                    onFormatAction()
                },
                enabled = state.canRedo,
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
private fun FormatButtonsContent(
    state: HyphenTextState,
    onFormatAction: () -> Unit,
) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FormatToggleButton(
            icon = R.drawable.format_bold_24px,
            contentDescription = "Bold",
            isActive = state.hasStyle(MarkupStyle.Bold),
            onClick = {
                state.toggleStyle(MarkupStyle.Bold)
                onFormatAction()
            }
        )
        FormatToggleButton(
            icon = R.drawable.format_italic_24px,
            contentDescription = "Italic",
            isActive = state.hasStyle(MarkupStyle.Italic),
            onClick = {
                state.toggleStyle(MarkupStyle.Italic)
                onFormatAction()
            }
        )
        FormatToggleButton(
            icon = R.drawable.format_underlined_24px,
            contentDescription = "Underline",
            isActive = state.hasStyle(MarkupStyle.Underline),
            onClick = {
                state.toggleStyle(MarkupStyle.Underline)
                onFormatAction()
            }
        )
        FormatToggleButton(
            icon = R.drawable.strikethrough_s_24px,
            contentDescription = "Strikethrough",
            isActive = state.hasStyle(MarkupStyle.Strikethrough),
            onClick = {
                state.toggleStyle(MarkupStyle.Strikethrough)
                onFormatAction()
            }
        )
        FormatToggleButton(
            icon = R.drawable.format_ink_highlighter_24px,
            contentDescription = "Highlight",
            isActive = state.hasStyle(MarkupStyle.Highlight),
            onClick = {
                state.toggleStyle(MarkupStyle.Highlight)
                onFormatAction()
            }
        )
        FormatToggleButton(
            icon = R.drawable.link_24px,
            contentDescription = "Link",
            isActive = state.hasStyle(MarkupStyle.Link("")),
            onClick = {
                state.toggleLink()
                onFormatAction()
            }
        )

        VerticalDivider(
            modifier = Modifier.height(16.dp).padding(horizontal = 2.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )

        FormatToggleButton(
            icon = R.drawable.format_quote_24px,
            contentDescription = "Blockquote",
            isActive = state.hasStyle(MarkupStyle.Blockquote),
            onClick = {
                state.toggleStyle(MarkupStyle.Blockquote)
                onFormatAction()
            }
        )
        FormatToggleButton(
            icon = R.drawable.code_24px,
            contentDescription = "Inline Code",
            isActive = state.hasStyle(MarkupStyle.InlineCode),
            onClick = {
                state.toggleStyle(MarkupStyle.InlineCode)
                onFormatAction()
            }
        )
        FormatToggleButton(
            icon = R.drawable.code_blocks_24px,
            contentDescription = "Code Block",
            isActive = state.isInCodeBlock(),
            onClick = {
                state.toggleCodeBlock()
                onFormatAction()
            }
        )
        FormatToggleButton(
            icon = R.drawable.horizontal_rule_24px,
            contentDescription = "Horizontal Rule",
            isActive = false,
            onClick = {
                state.insertHorizontalRule()
                onFormatAction()
            }
        )
        FormatToggleButton(
            icon = R.drawable.format_list_bulleted_24px,
            contentDescription = "Bullet List",
            isActive = state.hasStyle(MarkupStyle.BulletList),
            onClick = {
                state.toggleStyle(MarkupStyle.BulletList)
                onFormatAction()
            }
        )
        FormatToggleButton(
            icon = R.drawable.format_list_numbered_24px,
            contentDescription = "Ordered List",
            isActive = state.hasStyle(MarkupStyle.OrderedList),
            onClick = {
                state.toggleStyle(MarkupStyle.OrderedList)
                onFormatAction()
            }
        )
        FormatToggleButton(
            icon = R.drawable.checklist_24px,
            contentDescription = "Task List",
            isActive = state.hasStyle(MarkupStyle.CheckboxUnchecked) || state.hasStyle(MarkupStyle.CheckboxChecked),
            onClick = {
                state.toggleStyle(MarkupStyle.CheckboxUnchecked)
                onFormatAction()
            }
        )
        val isCheckboxChecked = state.hasStyle(MarkupStyle.CheckboxChecked)
        FormatToggleButton(
            icon = R.drawable.check_box_24px,
            contentDescription = if (isCheckboxChecked) "Mark as Undone" else "Mark as Done",
            isActive = isCheckboxChecked,
            onClick = {
                state.toggleCheckbox()
                onFormatAction()
            },
            enabled = state.hasStyle(MarkupStyle.CheckboxUnchecked) || isCheckboxChecked,
        )

        VerticalDivider(
            modifier = Modifier.height(16.dp).padding(horizontal = 2.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )

        FormatToggleButton(
            icon = R.drawable.format_h1_24px,
            contentDescription = "Heading 1",
            isActive = state.hasStyle(MarkupStyle.H1),
            onClick = {
                state.toggleStyle(MarkupStyle.H1)
                onFormatAction()
            }
        )
        FormatToggleButton(
            icon = R.drawable.format_h2_24px,
            contentDescription = "Heading 2",
            isActive = state.hasStyle(MarkupStyle.H2),
            onClick = {
                state.toggleStyle(MarkupStyle.H2)
                onFormatAction()
            }
        )
        FormatToggleButton(
            icon = R.drawable.format_h3_24px,
            contentDescription = "Heading 3",
            isActive = state.hasStyle(MarkupStyle.H3),
            onClick = {
                state.toggleStyle(MarkupStyle.H3)
                onFormatAction()
            }
        )
        FormatToggleButton(
            icon = R.drawable.format_h4_24px,
            contentDescription = "Heading 4",
            isActive = state.hasStyle(MarkupStyle.H4),
            onClick = {
                state.toggleStyle(MarkupStyle.H4)
                onFormatAction()
            }
        )
        FormatToggleButton(
            icon = R.drawable.format_h5_24px,
            contentDescription = "Heading 5",
            isActive = state.hasStyle(MarkupStyle.H5),
            onClick = {
                state.toggleStyle(MarkupStyle.H5)
                onFormatAction()
            }
        )
        FormatToggleButton(
            icon = R.drawable.format_h6_24px,
            contentDescription = "Heading 6",
            isActive = state.hasStyle(MarkupStyle.H6),
            onClick = {
                state.toggleStyle(MarkupStyle.H6)
                onFormatAction()
            }
        )

        Spacer(Modifier.width(4.dp))
    }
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