package com.denser.june.presentation.screens.editor.components

import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.*
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.relocation.BringIntoViewModifierNode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.denser.hyphen.state.HyphenTextState
import com.denser.hyphen.ui.interaction.HyphenLinkScope
import com.denser.hyphen.ui.interaction.hyphenInteractions
import com.denser.hyphen.ui.material3.HyphenTextField
import com.denser.hyphen.ui.style.*
import com.denser.june.core.R
import com.denser.june.core.domain.model.Tag
import com.denser.june.core.domain.model.enums.EditorLayoutDirection
import com.denser.june.core.utils.LanguageHelper
import com.denser.june.presentation.utils.UiUtils
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ContentEditor(
    modifier: Modifier = Modifier,
    state: HyphenTextState,
    plainTextState: TextFieldState,
    onTextActivity: (hasText: Boolean) -> Unit,
    onPlainTextChanged: (text: String, selection: TextRange) -> Unit = { _, _ -> },
    onFocusChanged: (Boolean) -> Unit,
    focusRequester: FocusRequester,
    isMarkdownEnabled: Boolean = true,
    isKeyboardAutocorrectEnabled: Boolean = true,
    isKeyboardCapitalizationEnabled: Boolean = true,
    editorLayoutDirection: EditorLayoutDirection = EditorLayoutDirection.AUTO,
    fontFamily: FontFamily? = null,
    readOnly: Boolean = false,
    blockAllTouch: Boolean = false,
    isReadMode: Boolean = false,
    availableTags: List<Tag> = emptyList(),
    onTagClick: ((Tag) -> Unit)? = null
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
        val keyboardController = LocalSoftwareKeyboardController.current
        val focusManager = LocalFocusManager.current
        val uriHandler = LocalUriHandler.current
        val currentOnTextActivity by rememberUpdatedState(onTextActivity)
        val currentOnPlainTextChanged by rememberUpdatedState(onPlainTextChanged)
        val currentAvailableTags by rememberUpdatedState(availableTags)
        val currentOnTagClick by rememberUpdatedState(onTagClick)
        val currentUriHandler by rememberUpdatedState(uriHandler)
        var activeLink by remember(state) { mutableStateOf<HyphenLinkScope?>(null) }

        LaunchedEffect(readOnly) {
            activeLink = null
        }

        val refocusEditor = {
            focusRequester.requestFocus()
            keyboardController?.show()
        }

        val hasTagClickHandler = onTagClick != null
        val interactions = remember(keyboardController, focusManager, focusRequester, readOnly, hasTagClickHandler) {
            hyphenInteractions {
                links = links.copy(
                    defaultUi = false,
                    overlayContent = null,
                    onFollow = { url -> safeOpenUri(currentUriHandler, url) },
                    onTap = { link ->
                        keyboardController?.hide()
                        focusManager.clearFocus()
                        activeLink = link
                        true
                    },
                    editDialogContent = { link ->
                        if (readOnly) {
                            LaunchedEffect(link.span) { link.dismiss() }
                        } else {
                            var ready by remember(link.span) { mutableStateOf(false) }
                            LaunchedEffect(link.span) {
                                keyboardController?.hide()
                                focusManager.clearFocus()
                                delay(200.milliseconds)
                                ready = true
                            }
                            if (ready) {
                                EditorLinkSheet(
                                    link = link,
                                    readOnly = false,
                                    onTextChanged = { currentOnTextActivity(state.text.isNotBlank()) },
                                    onClose = {
                                        link.dismiss()
                                        refocusEditor()
                                    }
                                )
                            }
                        }
                    }
                )
                mentions = mentions.copy(
                    onTap = if (readOnly && hasTagClickHandler) onMentionTap@{ mention ->
                        val prefix = when (mention.scheme) {
                            "person" -> "@"
                            "topic" -> "#"
                            else -> return@onMentionTap false
                        }
                        val target = "$prefix${mention.id}"
                        val matched = currentAvailableTags.firstOrNull { it.name.equals(target, ignoreCase = true) }
                            ?: return@onMentionTap false
                        currentOnTagClick?.invoke(matched)
                        true
                    } else null
                )
                codeBlock = codeBlock.copy(
                    headerEnd = { scope -> JuneCodeLanguagePicker(scope) },
                    footerEnd = { scope -> JuneCodeCopyButton(scope) }
                )
            }
        }

        val keyboardOptions = KeyboardOptions(
            capitalization = if (isKeyboardCapitalizationEnabled) KeyboardCapitalization.Sentences else KeyboardCapitalization.None,
            autoCorrectEnabled = isKeyboardAutocorrectEnabled
        )

        val interactionSource = remember { MutableInteractionSource() }
        val boxModifier = when {
            !readOnly && !blockAllTouch -> modifier.clickable(
                interactionSource = interactionSource,
                indication = null
            ) {
                focusRequester.requestFocus()
                keyboardController?.show()
            }
            readOnly -> modifier.suppressBringIntoView()
            else -> modifier
        }

        Box(modifier = boxModifier) {
            val resolvedTextStyle = MaterialTheme.typography.bodyLarge.copy(
                fontFamily = fontFamily ?: MaterialTheme.typography.bodyLarge.fontFamily,
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.None
                )
            )
            val fieldModifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .onFocusChanged { focusState ->
                    onFocusChanged(focusState.isFocused)
                }
            val placeholderText = stringResource(R.string.whats_on_your_mind)
            val placeholderContent: (@Composable () -> Unit)? = if (isReadMode) null else {
                remember(placeholderText, resolvedTextStyle) {
                    { Text(placeholderText, style = resolvedTextStyle) }
                }
            }
            val baseColors = UiUtils.getTransparentTextFieldColors().copy(
                unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            )

            if (!isMarkdownEnabled) {
                LaunchedEffect(plainTextState) {
                    var isFirst = true
                    snapshotFlow { plainTextState.text.toString() to plainTextState.selection }
                        .collect { (text, selection) ->
                            if (isFirst) {
                                isFirst = false
                                return@collect
                            }
                            currentOnPlainTextChanged(text, selection)
                            currentOnTextActivity(text.isNotBlank())
                        }
                }

                TextField(
                    state = plainTextState,
                    readOnly = readOnly,
                    modifier = fieldModifier,
                    placeholder = placeholderContent,
                    keyboardOptions = keyboardOptions,
                    colors = baseColors,
                    textStyle = resolvedTextStyle
                )
            } else {
                val colorScheme = MaterialTheme.colorScheme
                val isDark = colorScheme.background.luminance() < 0.5f
                val codeHighlighter = remember(isDark) { JuneCodeHighlighter.forTheme(isDark) }
                val checkboxColors = CheckboxDefaults.colors(
                    checkedColor = colorScheme.primary,
                    uncheckedColor = colorScheme.onSurfaceVariant,
                    checkmarkColor = colorScheme.onPrimary,
                    disabledCheckedColor = colorScheme.primary,
                    disabledUncheckedColor = colorScheme.onSurfaceVariant,
                    disabledIndeterminateColor = colorScheme.primary
                )
                val styleConfig = remember(isDark, colorScheme, codeHighlighter, checkboxColors) {
                    val overrides: HyphenStyleConfigBuilder.() -> Unit = {
                        inline = inline.copy(
                            bold = SpanStyle(fontWeight = FontWeight.SemiBold, color = colorScheme.onSurface),
                            italic = SpanStyle(fontStyle = FontStyle.Italic, color = colorScheme.primary),
                            strikethrough = SpanStyle(
                                textDecoration = TextDecoration.LineThrough,
                                color = colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            ),
                            highlight = SpanStyle(color = colorScheme.onSecondaryContainer),
                            highlightPill = PillStyle(backgroundColor = colorScheme.secondaryContainer.copy(alpha = 0.6f))
                        )
                        code = code.copy(
                            inlineStyle = SpanStyle(
                                color = colorScheme.onSurfaceVariant,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 14.sp
                            ),
                            inlinePill = PillStyle(backgroundColor = colorScheme.surfaceVariant),
                            blockBackground = colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            blockCornerRadius = 12.sp,
                            fenceMarkerColor = colorScheme.onSurfaceVariant,
                            highlighter = codeHighlighter
                        )
                        blockquote = blockquote.copy(
                            textStyle = SpanStyle(
                                fontStyle = FontStyle.Italic,
                                color = colorScheme.onSurfaceVariant
                            ),
                            backgroundColor = colorScheme.surfaceContainerHighest.copy(alpha = 0.6f),
                            barColor = colorScheme.primary
                        )
                        headings = headings.copy(
                            h1 = SpanStyle(fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = colorScheme.onSurface),
                            h2 = SpanStyle(fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = colorScheme.onSurface),
                            h3 = SpanStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = colorScheme.onSurface),
                            h4 = SpanStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = colorScheme.onSurface),
                            h5 = SpanStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = colorScheme.onSurface),
                            h6 = SpanStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = colorScheme.onSurfaceVariant, letterSpacing = 0.5.sp)
                        )
                        lists = lists.copy(
                            bullet = BulletListStyle(prefixStyle = SpanStyle(color = colorScheme.primary)),
                            ordered = OrderedListStyle(prefixStyle = SpanStyle(color = colorScheme.primary)),
                            checkbox = lists.checkbox.copy(colors = checkboxColors)
                        )
                        divider = divider.copy(
                            color = colorScheme.outlineVariant,
                            revealedTextColor = colorScheme.onSurfaceVariant
                        )
                        link = SpanStyle(
                            color = colorScheme.primary,
                            textDecoration = TextDecoration.Underline
                        )
                        mentions = mentions.copy(
                            byScheme = mapOf(
                                "person" to SpanStyle(color = colorScheme.primary, fontWeight = FontWeight.Medium),
                                "topic" to SpanStyle(color = colorScheme.tertiary, fontWeight = FontWeight.Medium)
                            )
                        )
                    }
                    if (isDark) HyphenStyleConfig.dark(overrides) else HyphenStyleConfig.light(overrides)
                }
                HyphenTextField(
                    state = state,
                    readOnly = readOnly,
                    layoutDirection = layoutDirectionOverride,
                    interactions = interactions,
                    showDefaultSuggestionsPopup = false,
                    triggerPopup = {},
                    onTextChange = { text -> currentOnTextActivity(text.isNotBlank()) },
                    onMarkdownChange = null,
                    modifier = fieldModifier,
                    textStyle = resolvedTextStyle,
                    placeholder = placeholderContent,
                    keyboardOptions = keyboardOptions,
                    colors = baseColors.copy(
                        unfocusedTextColor = colorScheme.onSurface.copy(alpha = 0.8f),
                        focusedTextColor = colorScheme.onSurface.copy(alpha = 0.8f)
                    ),
                    styleConfig = styleConfig
                )
            }

            if (blockAllTouch) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clearAndSetSemantics {}
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                                }
                            }
                        }
                )
            }

            activeLink?.let { link ->
                EditorLinkSheet(
                    link = link,
                    readOnly = readOnly,
                    onTextChanged = { currentOnTextActivity(state.text.isNotBlank()) },
                    onClose = { activeLink = null }
                )
            }
        }
    }
}

@Composable
private fun EditorLinkSheet(
    link: HyphenLinkScope,
    readOnly: Boolean,
    onTextChanged: () -> Unit,
    onClose: () -> Unit
) {
    JuneLinkSheet(
        span = link.span,
        initialText = link.displayText,
        readOnly = readOnly,
        onOpen = {
            link.follow()
            onClose()
        },
        onCopy = {
            link.copyUrl()
            onClose()
        },
        onRemove = {
            link.unlink()
            onTextChanged()
            onClose()
        },
        onDismiss = onClose,
        onConfirm = { newText, newUrl ->
            link.update(newText, newUrl)
            onTextChanged()
            onClose()
        }
    )
}

private fun safeOpenUri(uriHandler: UriHandler, rawUrl: String) {
    val normalized = normalizeUrl(rawUrl)
    if (normalized.isEmpty()) return
    runCatching { uriHandler.openUri(normalized) }
}

internal fun Modifier.suppressBringIntoView(): Modifier = this then SuppressBringIntoViewElement

private data object SuppressBringIntoViewElement : ModifierNodeElement<SuppressBringIntoViewNode>() {
    override fun create() = SuppressBringIntoViewNode()
    override fun update(node: SuppressBringIntoViewNode) = Unit
    override fun InspectorInfo.inspectableProperties() {
        name = "suppressBringIntoView"
    }
}

private class SuppressBringIntoViewNode : Modifier.Node(), BringIntoViewModifierNode {
    override suspend fun bringIntoView(
        childCoordinates: LayoutCoordinates,
        boundsProvider: () -> Rect?
    ) = Unit
}
