package com.denser.june.presentation.components.tags

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.denser.june.core.R
import com.denser.june.core.domain.model.Tag
import com.denser.june.core.domain.model.enums.TagCategory
import com.denser.june.presentation.components.*
import com.denser.june.presentation.utils.TagUiUtils

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TagCategorySelector(
    selectedCategory: TagCategory,
    onSelect: (TagCategory) -> Unit,
    modifier: Modifier = Modifier
) {
    val categorySpec = TagUiUtils.getCategoryUiSpec(selectedCategory)

    JuneConnectedButtonGroup(
        options = TagCategory.entries,
        selected = { it == selectedCategory },
        onSelect = onSelect,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        buttonModifier = Modifier.height(34.dp),
        colors = ToggleButtonDefaults.toggleButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            checkedContainerColor = categorySpec.containerColor,
            checkedContentColor = categorySpec.color
        )
    ) { cat, isSelected ->
        Icon(
            painter = painterResource(if (isSelected) cat.filledIconRes else cat.iconRes),
            contentDescription = cat.singularLabel,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
fun TagAvatarPreview(
    tag: Tag,
    size: Dp,
    hasCustomAvatar: Boolean,
    onSelectIcon: () -> Unit,
    onPickImage: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showAvatarMenu by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .padding(end = 6.dp, bottom = 6.dp)
            .wrapContentSize(),
        contentAlignment = Alignment.Center
    ) {
        TagAvatar(
            tag = tag,
            size = size,
            respectPlusGating = false,
            modifier = Modifier.clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                showAvatarMenu = true
            }
        )

        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 6.dp, y = 6.dp)
        ) {
            Surface(
                onClick = { showAvatarMenu = true },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.size(30.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(R.drawable.more_vert_24px),
                        contentDescription = stringResource(R.string.cd_more_options),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            JuneDropdownMenu(
                modifier = Modifier.defaultMinSize(minWidth = 160.dp),
                expanded = showAvatarMenu,
                onDismissRequest = { showAvatarMenu = false },
                offset = DpOffset(x = 0.dp, y = 4.dp)
            ) {
                JuneDropdownMenuItem(
                    text = { Text(stringResource(R.string.icon)) },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.mood_24px),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = {
                        showAvatarMenu = false
                        onSelectIcon()
                    }
                )
                JuneDropdownMenuItem(
                    text = { Text(stringResource(R.string.image)) },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.add_photo_alternate_24px),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = {
                        showAvatarMenu = false
                        onPickImage()
                    }
                )
                if (hasCustomAvatar) {
                    JuneDropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.action_remove),
                                color = MaterialTheme.colorScheme.error
                            )
                        },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.delete_24px),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        onClick = {
                            showAvatarMenu = false
                            onClear()
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun TagEditorInputs(
    category: TagCategory,
    accentColor: Color,
    displayNameInput: String,
    handleInput: String,
    resolvedCanonical: String?,
    isDuplicate: Boolean,
    onDisplayNameChange: (String) -> Unit,
    onSpaceHandleChange: (String) -> Unit,
    onPrefixedHandleChange: (String) -> Unit,
    onClearHandle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sheetTextFieldColors = OutlinedTextFieldDefaults.colors(
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        errorContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
        unfocusedBorderColor = Color.Transparent,
        focusedBorderColor = accentColor.copy(alpha = 0.5f),
        errorBorderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.5f),
        disabledBorderColor = Color.Transparent,
        disabledTextColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
        disabledPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    )
    val compactFieldPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
    val compactFieldHeight = 42.dp
    val compactTextStyle = MaterialTheme.typography.bodyMedium
    val topFieldShape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
    val bottomFieldShape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 12.dp, bottomEnd = 12.dp)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (category == TagCategory.Spaces) {
            JuneTextField(
                value = handleInput,
                onValueChange = onSpaceHandleChange,
                placeholder = stringResource(R.string.name),
                placeholderStyle = compactTextStyle,
                textStyle = compactTextStyle,
                colors = sheetTextFieldColors,
                contentPadding = compactFieldPadding,
                minHeight = compactFieldHeight,
                shape = topFieldShape,
                isError = isDuplicate,
                trailingIcon = if (handleInput.isNotEmpty()) {
                    { JuneClearIconButton(onClick = onClearHandle) }
                } else null
            )

            JuneTextField(
                value = resolvedCanonical.orEmpty(),
                onValueChange = {},
                enabled = false,
                placeholder = stringResource(R.string.handle),
                placeholderStyle = compactTextStyle,
                textStyle = compactTextStyle,
                colors = sheetTextFieldColors,
                contentPadding = compactFieldPadding,
                minHeight = compactFieldHeight,
                shape = bottomFieldShape
            )
        } else {
            JuneTextField(
                value = displayNameInput,
                onValueChange = onDisplayNameChange,
                placeholder = stringResource(R.string.display_name),
                placeholderStyle = compactTextStyle,
                textStyle = compactTextStyle,
                colors = sheetTextFieldColors,
                contentPadding = compactFieldPadding,
                minHeight = compactFieldHeight,
                shape = topFieldShape,
                imeAction = ImeAction.Next,
                trailingIcon = if (displayNameInput.isNotEmpty()) {
                    { JuneClearIconButton(onClick = { onDisplayNameChange("") }) }
                } else null
            )

            JuneTextField(
                value = handleInput,
                onValueChange = onPrefixedHandleChange,
                placeholder = stringResource(R.string.handle),
                placeholderStyle = compactTextStyle,
                textStyle = compactTextStyle,
                colors = sheetTextFieldColors,
                contentPadding = compactFieldPadding,
                minHeight = compactFieldHeight,
                shape = bottomFieldShape,
                isError = isDuplicate,
                prefix = {
                    Text(
                        text = category.prefix.orEmpty(),
                        style = compactTextStyle,
                        color = accentColor,
                        fontWeight = FontWeight.Bold
                    )
                },
                trailingIcon = if (handleInput.isNotEmpty()) {
                    { JuneClearIconButton(onClick = onClearHandle) }
                } else null
            )
        }
    }
}

@Composable
fun TagValidationBanner(
    isDuplicate: Boolean,
    isCategoryChanged: Boolean,
    targetCategoryLabel: String,
    modifier: Modifier = Modifier
) {
    when {
        isDuplicate -> {
            JuneBanner(
                icon = R.drawable.warning_24px,
                message = stringResource(R.string.already_exists),
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                iconTint = MaterialTheme.colorScheme.onErrorContainer,
                shape = RoundedCornerShape(14.dp),
                shadowElevation = 0.dp,
                modifier = modifier
            )
        }
        isCategoryChanged -> {
            JuneBanner(
                icon = R.drawable.swap_horiz_24px,
                message = stringResource(R.string.move_to_tab_warning, targetCategoryLabel),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                shape = RoundedCornerShape(14.dp),
                shadowElevation = 0.dp,
                modifier = modifier
            )
        }
    }
}
