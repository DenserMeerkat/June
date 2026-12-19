package com.denser.june.presentation.screens.editor.components

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.*
import com.denser.hyphen.model.MarkupStyleRange
import com.denser.hyphen.state.HyphenTextState
import com.denser.hyphen.ui.link.HyphenLinkConfig
import com.denser.hyphen.ui.material3.HyphenTextField
import com.denser.hyphen.ui.style.*
import com.denser.june.core.R
import com.denser.june.core.domain.model.enums.EditorLayoutDirection
import com.denser.june.core.utils.LanguageHelper
import com.denser.june.presentation.utils.UiUtils
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun JournalContentEditor(
    modifier: Modifier = Modifier,
    state: HyphenTextState,
    plainTextState: TextFieldState,
    onContentChange: (String) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    focusRequester: FocusRequester,
    isMarkdownEnabled: Boolean = true,
    isKeyboardAutocorrectEnabled: Boolean = true,
    isKeyboardCapitalizationEnabled: Boolean = true,
    editorLayoutDirection: EditorLayoutDirection = EditorLayoutDirection.AUTO,
    fontFamily: FontFamily? = null,
    readOnly: Boolean = false,
) {
    val layoutDirectionOverride = when (editorLayoutDirection) {
        EditorLayoutDirection.AUTO -> null
        EditorLayoutDirection.LTR -> LayoutDirection.Ltr
        EditorLayoutDirection.RTL -> LayoutDirection.Rtl
    }

    val editorDirection = when (editorLayoutDirection) {
        EditorLayoutDirection.AUTO -> if (LanguageHelper.isCurrentLocaleRtl()) LayoutDirection.Rtl else LayoutDirection.Ltr
        EditorLayoutDirection.LTR -> LayoutDirection.Ltr
        EditorLayoutDirection.RTL -> LayoutDirection.Rtl
    }

    CompositionLocalProvider(LocalLayoutDirection provides editorDirection) {
        val linkConfig = remember {
            HyphenLinkConfig(
                dropdownContent = { span, menuOffset, onDismiss, onEditRequest ->
                    JuneLinkMenu(
                        span = span,
                        menuOffset = menuOffset,
                        onDismiss = onDismiss,
                        onEditRequest = onEditRequest
                    )
                },
                dialogContent = { span, onDismiss, onConfirm ->
                    JuneLinkSheet(
                        span = span,
                        initialText = state.text.substring(span.start, span.end),
                        onDismiss = onDismiss,
                        onConfirm = onConfirm
                    )
                }
            )
        }

        val keyboardController = LocalSoftwareKeyboardController.current
        val focusManager = LocalFocusManager.current

        val activeLink = state.activeLinkForEditing
        var linkSpanToShowDialog by remember { mutableStateOf<MarkupStyleRange?>(null) }

        LaunchedEffect(activeLink) {
            if (activeLink != null) {
                keyboardController?.hide()
                focusManager.clearFocus()
                delay(200.milliseconds)
                linkSpanToShowDialog = activeLink
            } else {
                linkSpanToShowDialog = null
            }
        }

        val refocusEditor = {
            focusRequester.requestFocus()
            keyboardController?.show()
        }

        val activeLinkToShow = linkSpanToShowDialog
        if (activeLinkToShow != null) {
            val currentText = remember(activeLinkToShow, state.text) {
                state.text.substring(
                    activeLinkToShow.start.coerceAtMost(state.text.length),
                    activeLinkToShow.end.coerceAtMost(state.text.length)
                )
            }
            JuneLinkSheet(
                span = activeLinkToShow,
                initialText = currentText,
                onDismiss = {
                    state.activeLinkForEditing = null
                    linkSpanToShowDialog = null
                    refocusEditor()
                },
                onConfirm = { newText, newUrl ->
                    state.updateLink(activeLinkToShow, newText, newUrl)
                    state.activeLinkForEditing = null
                    linkSpanToShowDialog = null
                    refocusEditor()
                }
            )
        }

        val keyboardOptions = KeyboardOptions(
            capitalization = if (isKeyboardCapitalizationEnabled) KeyboardCapitalization.Sentences else KeyboardCapitalization.None,
            autoCorrectEnabled = isKeyboardAutocorrectEnabled
        )

        val interactionSource = remember { MutableInteractionSource() }

        val boxModifier = if (!readOnly) {
            modifier.clickable(
                interactionSource = interactionSource,
                indication = null
            ) {
                focusRequester.requestFocus()
                keyboardController?.show()
            }
        } else {
            modifier
        }

        Box(
            modifier = boxModifier
        ) {
            val resolvedTextStyle = MaterialTheme.typography.bodyLarge.copy(
                fontFamily = fontFamily ?: MaterialTheme.typography.bodyLarge.fontFamily
            )
            val fieldModifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .onFocusChanged { focusState ->
                    onFocusChanged(focusState.isFocused)
                }
            val placeholderContent: @Composable () -> Unit = {
                Text(
                    stringResource(R.string.whats_on_your_mind),
                    style = resolvedTextStyle,
                )
            }
            val baseColors = UiUtils.getTransparentTextFieldColors().copy(
                unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            )

            if (!isMarkdownEnabled) {
                val currentOnContentChange by rememberUpdatedState(onContentChange)

                LaunchedEffect(plainTextState) {
                    snapshotFlow { plainTextState.text.toString() }
                        .collect { currentOnContentChange(it) }
                }

                TextField(
                    state = plainTextState,
                    readOnly = readOnly,
                    modifier = fieldModifier,
                    placeholder = placeholderContent,
                    keyboardOptions = keyboardOptions,
                    colors = baseColors,
                    textStyle = resolvedTextStyle,
                )
            } else {
                HyphenTextField(
                    state = state,
                    readOnly = readOnly,
                    layoutDirection = layoutDirectionOverride,
                    linkConfig = linkConfig,
                    showDefaultSuggestionsPopup = false,
                    triggerPopup = {},
                    onMarkdownChange = onContentChange,
                    modifier = fieldModifier,
                    textStyle = resolvedTextStyle,
                    placeholder = placeholderContent,
                    keyboardOptions = keyboardOptions,
                    colors = baseColors.copy(
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                        focusedTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                    ),
                    styleConfig = HyphenStyleConfig(
                        boldStyle = SpanStyle(
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        italicStyle = SpanStyle(
                            fontStyle = FontStyle.Italic,
                            color = MaterialTheme.colorScheme.primary
                        ),
                        strikethroughStyle = SpanStyle(
                            textDecoration = TextDecoration.LineThrough,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        ),
                        highlightStyle = SpanStyle(
                            background = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        inlineCodeStyle = SpanStyle(
                            background = MaterialTheme.colorScheme.surfaceVariant,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 14.sp
                        ),
                        blockquoteSpanStyle = SpanStyle(
                            fontStyle = FontStyle.Italic,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        blockquoteStyle = BlockquoteStyle(
                            backgroundColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f),
                            borderColor = MaterialTheme.colorScheme.primary,
                        ),
                        h1Style = SpanStyle(fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface),
                        h2Style = SpanStyle(fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface),
                        h3Style = SpanStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface),
                        h4Style = SpanStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface),
                        h5Style = SpanStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface),
                        h6Style = SpanStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 0.5.sp),
                        bulletListStyle = ListItemStyle(
                            prefixStyle = SpanStyle(
                                color = MaterialTheme.colorScheme.primary
                            )
                        ),
                        orderedListStyle = ListItemStyle(
                            prefixStyle = SpanStyle(
                                color = MaterialTheme.colorScheme.primary
                            )
                        ),
                        linkStyle = SpanStyle(
                            color = MaterialTheme.colorScheme.primary,
                            textDecoration = TextDecoration.Underline,
                        ),
                        mentionStyles = mapOf(
                            "person" to SpanStyle(
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                            ),
                            "topic" to SpanStyle(
                                color = MaterialTheme.colorScheme.tertiary,
                                fontWeight = FontWeight.Medium,
                            )
                        )
                    )
                )
            }

            if (readOnly) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                )
            }
        }
    }
}
