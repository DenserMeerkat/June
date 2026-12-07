package com.denser.june.presentation.components.pickers

import androidx.annotation.DrawableRes
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.denser.june.core.R
import com.denser.june.presentation.components.JuneClearIconButton
import com.denser.june.presentation.components.JuneConnectedButtonGroup
import com.denser.june.presentation.components.JuneDropdownMenu
import com.denser.june.presentation.components.JuneDropdownMenuItem
import kotlinx.coroutines.delay

@Composable
fun rememberDebouncedQuery(
    query: String,
    delayMillis: Long = 180L
): String {
    var debouncedQuery by rememberSaveable { mutableStateOf(query.trim()) }
    LaunchedEffect(query, delayMillis) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            debouncedQuery = ""
        } else {
            delay(delayMillis)
            debouncedQuery = trimmed
        }
    }
    return debouncedQuery
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PickerLoadingBox(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        ContainedLoadingIndicator()
    }
}

private val PickerSearchBarShape = RoundedCornerShape(14.dp)

@Composable
fun PickerSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
    shape: Shape = PickerSearchBarShape,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    shadowElevation: Dp = 0.dp
) {
    val focusManager = LocalFocusManager.current

    Surface(
        modifier = modifier.height(height),
        shape = shape,
        color = containerColor,
        shadowElevation = shadowElevation
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(R.drawable.search_24px),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface
                ),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                decorationBox = { innerTextField ->
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (query.isEmpty()) {
                            Text(
                                text = placeholder,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        }
                        innerTextField()
                    }
                },
                modifier = Modifier.weight(1f)
            )
            if (query.isNotEmpty()) {
                JuneClearIconButton(
                    onClick = { onQueryChange("") },
                    buttonSize = 30.dp,
                    iconSize = 18.dp
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun <T> PickerCategoryBar(
    categories: List<T>,
    selectedCategoryKey: String,
    categoryKey: (T) -> String,
    iconRes: (item: T, isSelected: Boolean) -> Int,
    label: @Composable (T) -> String,
    onCategoryClick: (T) -> Unit,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    buttonWidth: Dp = 42.dp
) {
    JuneConnectedButtonGroup(
        options = categories,
        selected = { categoryKey(it) == selectedCategoryKey },
        onSelect = onCategoryClick,
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        contentPadding = PaddingValues(0.dp),
        buttonModifier = Modifier
            .height(36.dp)
            .width(buttonWidth),
        horizontalArrangement = Arrangement.spacedBy(
            ButtonGroupDefaults.ConnectedSpaceBetween,
            Alignment.Start
        ),
        colors = ToggleButtonDefaults.toggleButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            checkedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
            checkedContentColor = MaterialTheme.colorScheme.onTertiaryContainer
        )
    ) { category, isSelected ->
        Icon(
            painter = painterResource(iconRes(category, isSelected)),
            contentDescription = label(category),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
fun PickerEmptyState(
    message: String,
    modifier: Modifier = Modifier,
    @DrawableRes iconRes: Int = R.drawable.search_24px
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(40.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun PickerRemoveRecentMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    onRemove: () -> Unit
) {
    JuneDropdownMenu(
        modifier = Modifier.defaultMinSize(minWidth = 200.dp),
        expanded = expanded,
        onDismissRequest = onDismissRequest
    ) {
        JuneDropdownMenuItem(
            text = { Text(stringResource(R.string.action_remove)) },
            onClick = {
                onDismissRequest()
                onRemove()
            },
            leadingIcon = {
                Icon(painterResource(R.drawable.delete_24px), null)
            }
        )
    }
}
