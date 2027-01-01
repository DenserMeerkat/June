package com.denser.june.presentation.components

import androidx.compose.animation.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.*
import androidx.compose.foundation.text.input.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.denser.june.core.R

@Composable
private fun JuneInputContainer(
    modifier: Modifier = Modifier,
    label: String = "",
    errorText: String? = null,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (label.isNotBlank()) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.9f),
                modifier = Modifier.padding(start = 4.dp)
            )
        }
        content()
        AnimatedVisibility(
            visible = errorText != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            errorText?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(start = 8.dp, top = 2.dp)
                )
            }
        }
    }
}

@Composable
fun defaultJuneTextFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    errorContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    unfocusedBorderColor = Color.Transparent,
    focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
    errorBorderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
)

@Composable
private fun createPlaceholder(
    text: String,
    style: TextStyle
): @Composable () -> Unit = {
    Text(
        text = text,
        style = style,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        softWrap = false
    )
}

@Composable
private fun createLeadingIcon(
    iconRes: Int?,
    isError: Boolean
): (@Composable () -> Unit)? = iconRes?.let { icon ->
    {
        Icon(
            painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
fun JuneClearIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    buttonSize: Dp = 24.dp,
    iconSize: Dp = 16.dp
) {
    Box(
        modifier = modifier
            .size(buttonSize)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.close_24px),
            contentDescription = stringResource(R.string.action_clear),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(iconSize)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JuneTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String = "",
    modifier: Modifier = Modifier,
    leadingIcon: Int? = null,
    prefix: @Composable (() -> Unit)? = null,
    placeholder: String = "",
    placeholderStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    isError: Boolean = false,
    errorText: String? = null,
    supportingText: @Composable (() -> Unit)? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Done,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    shape: Shape = RoundedCornerShape(12.dp),
    interactionSource: MutableInteractionSource? = null,
    colors: TextFieldColors = defaultJuneTextFieldColors(),
    contentPadding: PaddingValues? = null,
    minHeight: Dp? = null,
    trailingIcon: @Composable (() -> Unit)? = null
) {
    val hasError = isError || errorText != null
    val effectiveInteractionSource = interactionSource ?: remember { MutableInteractionSource() }
    val textColor = when {
        !enabled -> colors.disabledTextColor
        hasError -> colors.errorTextColor
        else -> colors.unfocusedTextColor
    }
    val cursorColor = when {
        readOnly -> Color.Transparent
        hasError -> colors.errorCursorColor
        else -> colors.cursorColor
    }

    JuneInputContainer(
        modifier = modifier,
        label = label,
        errorText = errorText
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (minHeight != null) Modifier.height(minHeight)
                    else Modifier.defaultMinSize(
                        minWidth = OutlinedTextFieldDefaults.MinWidth,
                        minHeight = OutlinedTextFieldDefaults.MinHeight
                    )
                ),
            enabled = enabled,
            readOnly = readOnly,
            singleLine = true,
            textStyle = textStyle.merge(TextStyle(color = textColor)),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
            keyboardActions = keyboardActions,
            visualTransformation = visualTransformation,
            interactionSource = effectiveInteractionSource,
            cursorBrush = SolidColor(cursorColor),
            decorationBox = { innerTextField ->
                OutlinedTextFieldDefaults.DecorationBox(
                    value = value,
                    innerTextField = innerTextField,
                    enabled = enabled,
                    singleLine = true,
                    visualTransformation = visualTransformation,
                    interactionSource = effectiveInteractionSource,
                    isError = hasError,
                    placeholder = createPlaceholder(placeholder, placeholderStyle),
                    leadingIcon = createLeadingIcon(leadingIcon, hasError),
                    prefix = prefix,
                    trailingIcon = trailingIcon,
                    supportingText = supportingText,
                    colors = colors,
                    contentPadding = contentPadding ?: OutlinedTextFieldDefaults.contentPadding(),
                    container = {
                        OutlinedTextFieldDefaults.Container(
                            enabled = enabled,
                            isError = hasError,
                            interactionSource = effectiveInteractionSource,
                            colors = colors,
                            shape = shape
                        )
                    }
                )
            }
        )
    }
}

@Composable
fun JuneSecureTextField(
    state: TextFieldState,
    modifier: Modifier = Modifier,
    label: String = "",
    leadingIcon: Int? = null,
    placeholder: String = "",
    placeholderStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    enabled: Boolean = true,
    isError: Boolean = false,
    errorText: String? = null,
    textObfuscationMode: TextObfuscationMode = TextObfuscationMode.Hidden,
    keyboardOptions: KeyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    onKeyboardAction: KeyboardActionHandler? = null,
    shape: Shape = RoundedCornerShape(12.dp),
    interactionSource: MutableInteractionSource? = null,
    colors: TextFieldColors = defaultJuneTextFieldColors(),
    trailingIcon: @Composable (() -> Unit)? = null
) {
    JuneInputContainer(
        modifier = modifier,
        label = label,
        errorText = errorText
    ) {
        val hasError = isError || errorText != null
        OutlinedSecureTextField(
            state = state,
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            isError = hasError,
            textObfuscationMode = textObfuscationMode,
            interactionSource = interactionSource,
            placeholder = createPlaceholder(placeholder, placeholderStyle),
            leadingIcon = createLeadingIcon(leadingIcon, hasError),
            trailingIcon = trailingIcon,
            textStyle = MaterialTheme.typography.bodyLarge,
            keyboardOptions = keyboardOptions,
            onKeyboardAction = onKeyboardAction,
            shape = shape,
            colors = colors
        )
    }
}
