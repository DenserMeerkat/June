package com.denser.june.presentation.components.font

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.denser.hyphen.state.HyphenTextState
import com.denser.hyphen.ui.interaction.hyphenInteractions
import com.denser.hyphen.ui.material3.HyphenTextField
import com.denser.hyphen.ui.style.BulletListStyle
import com.denser.hyphen.ui.style.HyphenStyleConfig
import com.denser.hyphen.ui.style.OrderedListStyle
import com.denser.hyphen.ui.style.PillStyle
import com.denser.june.core.R
import com.denser.june.core.domain.model.FontVariationConfig
import com.denser.june.core.domain.model.Journal
import com.denser.june.core.domain.model.JournalLocation
import com.denser.june.presentation.screens.editor.components.EditorMetadataBar
import com.denser.june.presentation.screens.editor.components.JuneCodeCopyButton
import com.denser.june.presentation.screens.editor.components.JuneCodeHighlighter
import com.denser.june.presentation.screens.editor.components.JuneCodeLanguagePicker
import com.denser.june.presentation.screens.home.timeline.components.journal.TimelineJournalCard
import com.denser.june.presentation.theme.provideTypography
import com.denser.june.presentation.utils.UiUtils
import java.time.LocalDateTime
import java.time.ZoneId

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TypographyPreview(
    modifier: Modifier = Modifier,
    fontName: String,
    variation: FontVariationConfig? = null,
    contentBottomPadding: androidx.compose.ui.unit.Dp = 0.dp
) {
    val previewTypography = provideTypography(
        font = fontName,
        variation = variation
    )

    val sampleTitle = "Do not open before..."
    val sampleMarkdown = """
I don't even know why I'm writing this. Maybe because my therapist said keeping a journal would help me process things after Dad left in June. But **nothing makes sense anymore**. Today changed *everything*.

> "My question is not how, but when."

Things felt weird the second we stepped outside tonight:
- The woods were dead silent
- Flashlights started flickering near the #caves entrance
- A low hum in the air, like vibrating wire

~~Maybe it was just the wind.~~ No, it definitely wasn't.

Bartosz said we were just chasing an adventure, but @Martha and I knew better. Now @Mikkel is gone. We searched for hours in the pouring rain, but he simply vanished into thin air outside #Winden. I can't shake the feeling that whatever happened at `22:13` is tied to everything we thought we understood.
    """.trimIndent()

    val hyphenState = remember {
        HyphenTextState(
            initialTriggerConfigs = listOf(
                com.denser.hyphen.model.TriggerConfig(trigger = "@", scheme = "person"),
                com.denser.hyphen.model.TriggerConfig(trigger = "#", scheme = "topic")
            )
        ).apply {
            setMarkdown(sampleMarkdown)
        }
    }

    val sampleJournal = remember {
        val date = LocalDateTime.of(2019, 11, 4, 22, 14)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        Journal(
            id = "preview_dark_journal",
            title = sampleTitle,
            content = sampleMarkdown,
            emoji = "⏳",
            tags = listOf("Therapy", "@Martha", "#Winden"),
            location = JournalLocation(
                address = "Winden Caves, Germany",
                latitude = 48.1351,
                longitude = 11.5820
            ),
            createdAt = date,
            updatedAt = date,
            dateTime = date,
            isBookmarked = true,
            isDraft = false
        )
    }

    MaterialTheme(typography = previewTypography) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = contentBottomPadding)
        ) {
            TimelineJournalCard(
                journal = sampleJournal,
                onJournalClick = {},
                onToggleBookmark = {},
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )

            var titleText by remember { mutableStateOf(sampleTitle) }
            val titleTextStyle = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.SemiBold
            )

            TextField(
                value = titleText,
                onValueChange = { titleText = it },
                readOnly = true,
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text(
                        stringResource(R.string.add_title),
                        style = titleTextStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    )
                },
                textStyle = titleTextStyle,
                colors = UiUtils.getTransparentTextFieldColors()
            )

            EditorMetadataBar(
                emoji = "⏳",
                formattedDate = "Mon, Nov 4",
                formattedTime = "10:13 PM",
                tags = listOf("Therapy", "@Martha", "#Winden"),
                availableTags = emptyList(),
                onEmojiClick = {},
                onDatePickerOpen = {},
                onTimePickerOpen = {},
                onTagsClick = {}
            )

            Box(modifier = Modifier.fillMaxWidth()) {
                val colorScheme = MaterialTheme.colorScheme
                val isDark = colorScheme.background.luminance() < 0.5f
                val codeHighlighter = remember(isDark) { JuneCodeHighlighter.forTheme(isDark) }
                val previewInteractions = remember {
                    hyphenInteractions {
                        codeBlock = codeBlock.copy(
                            headerEnd = { scope -> JuneCodeLanguagePicker(scope) },
                            footerEnd = { scope -> JuneCodeCopyButton(scope) },
                        )
                    }
                }
                HyphenTextField(
                    state = hyphenState,
                    interactions = previewInteractions,
                    showDefaultSuggestionsPopup = false,
                    triggerPopup = {},
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodyLarge,
                    placeholder = {
                        Text(
                            stringResource(R.string.whats_on_your_mind),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    },
                    keyboardOptions = KeyboardOptions.Default,
                    colors = UiUtils.getTransparentTextFieldColors().copy(
                        unfocusedPlaceholderColor = colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        focusedPlaceholderColor = colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        unfocusedTextColor = colorScheme.onSurface.copy(alpha = 0.8f),
                        focusedTextColor = colorScheme.onSurface.copy(alpha = 0.8f)
                    ),
                    styleConfig = HyphenStyleConfig.system {
                        inline = inline.copy(
                            bold = SpanStyle(
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.onSurface,
                            ),
                            italic = SpanStyle(
                                fontStyle = FontStyle.Italic,
                                color = colorScheme.primary,
                            ),
                            strikethrough = SpanStyle(
                                textDecoration = TextDecoration.LineThrough,
                                color = colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            ),
                            highlight = SpanStyle(
                                color = colorScheme.onSecondaryContainer,
                            ),
                            highlightPill = PillStyle(
                                backgroundColor = colorScheme.secondaryContainer.copy(alpha = 0.6f),
                            ),
                        )
                        code = code.copy(
                            inlineStyle = SpanStyle(
                                color = colorScheme.onSurfaceVariant,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 14.sp,
                            ),
                            inlinePill = PillStyle(
                                backgroundColor = colorScheme.surfaceVariant,
                            ),
                            blockBackground = colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            blockCornerRadius = 12.sp,
                            fenceMarkerColor = colorScheme.onSurfaceVariant,
                            highlighter = codeHighlighter,
                        )
                        blockquote = blockquote.copy(
                            textStyle = SpanStyle(
                                fontStyle = FontStyle.Italic,
                                color = colorScheme.onSurfaceVariant,
                            ),
                            backgroundColor = colorScheme.surfaceContainerHighest.copy(alpha = 0.6f),
                            barColor = colorScheme.primary,
                        )
                        headings = headings.copy(
                            h1 = SpanStyle(fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = colorScheme.onSurface),
                            h2 = SpanStyle(fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = colorScheme.onSurface),
                            h3 = SpanStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = colorScheme.onSurface),
                            h4 = SpanStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = colorScheme.onSurface),
                            h5 = SpanStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = colorScheme.onSurface),
                            h6 = SpanStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = colorScheme.onSurfaceVariant, letterSpacing = 0.5.sp),
                        )
                        lists = lists.copy(
                            bullet = BulletListStyle(prefixStyle = SpanStyle(color = colorScheme.primary)),
                            ordered = OrderedListStyle(prefixStyle = SpanStyle(color = colorScheme.primary)),
                        )
                        divider = divider.copy(
                            color = colorScheme.outlineVariant,
                            revealedTextColor = colorScheme.onSurfaceVariant,
                        )
                        link = SpanStyle(
                            color = colorScheme.primary,
                            textDecoration = TextDecoration.Underline,
                        )
                        mentions = mentions.copy(
                            byScheme = mapOf(
                                "person" to SpanStyle(
                                    color = colorScheme.primary,
                                    fontWeight = FontWeight.Medium,
                                ),
                                "topic" to SpanStyle(
                                    color = colorScheme.tertiary,
                                    fontWeight = FontWeight.Medium,
                                ),
                            ),
                        )
                    },
                )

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
