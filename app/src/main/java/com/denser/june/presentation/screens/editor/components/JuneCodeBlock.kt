package com.denser.june.presentation.screens.editor.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.denser.hyphen.ui.code.CodeHighlight
import com.denser.hyphen.ui.code.CodeHighlighter
import com.denser.hyphen.ui.interaction.CodeBlockScope
import com.denser.hyphen.ui.interaction.HyphenSpanPopover
import com.denser.june.core.R
import com.denser.june.presentation.components.JuneMenuItemShape
import com.denser.june.presentation.components.JuneMenuShape
import dev.snipme.highlights.Highlights
import dev.snipme.highlights.model.BoldHighlight
import dev.snipme.highlights.model.ColorHighlight
import dev.snipme.highlights.model.SyntaxLanguage
import dev.snipme.highlights.model.SyntaxThemes
import kotlinx.coroutines.delay

object JuneCodeHighlighter {
    private const val MAX_HIGHLIGHT_CHARS = 8_000

    private val lightHighlighter = create(dark = false)
    private val darkHighlighter = create(dark = true)

    fun forTheme(dark: Boolean): CodeHighlighter = if (dark) darkHighlighter else lightHighlighter

    private fun create(dark: Boolean): CodeHighlighter {
        val theme = SyntaxThemes.atom(darkMode = dark)
        return CodeHighlighter { code, language ->
            if (code.isEmpty() || code.length > MAX_HIGHLIGHT_CHARS) return@CodeHighlighter emptyList()
            val syntaxLanguage = mapLanguage(language) ?: return@CodeHighlighter emptyList()
            val highlights = Highlights.Builder()
                .code(code)
                .theme(theme)
                .language(syntaxLanguage)
                .build()
                .getHighlights()
            val result = ArrayList<CodeHighlight>(highlights.size)
            for (h in highlights) {
                val start = h.location.start
                val end = h.location.end
                if (start >= end) continue
                when (h) {
                    is ColorHighlight -> result += CodeHighlight(
                        start = start,
                        end = end,
                        style = SpanStyle(color = Color(h.rgb or 0xFF000000.toInt())),
                    )
                    is BoldHighlight -> result += CodeHighlight(
                        start = start,
                        end = end,
                        style = SpanStyle(fontWeight = FontWeight.Bold),
                    )
                }
            }
            result
        }
    }

    private fun mapLanguage(name: String): SyntaxLanguage? = when (name.trim().lowercase()) {
        "kotlin", "kt" -> SyntaxLanguage.KOTLIN
        "java" -> SyntaxLanguage.JAVA
        "python", "py" -> SyntaxLanguage.PYTHON
        "javascript", "js" -> SyntaxLanguage.JAVASCRIPT
        "typescript", "ts" -> SyntaxLanguage.TYPESCRIPT
        "c" -> SyntaxLanguage.C
        "cpp", "c++" -> SyntaxLanguage.CPP
        "csharp", "c#", "cs" -> SyntaxLanguage.CSHARP
        "go", "golang" -> SyntaxLanguage.GO
        "rust", "rs" -> SyntaxLanguage.RUST
        "swift" -> SyntaxLanguage.SWIFT
        "dart" -> SyntaxLanguage.DART
        "bash", "sh", "shell", "zsh" -> SyntaxLanguage.SHELL
        "ruby", "rb" -> SyntaxLanguage.RUBY
        "php" -> SyntaxLanguage.PHP
        "perl", "pl" -> SyntaxLanguage.PERL
        "coffeescript" -> SyntaxLanguage.COFFEESCRIPT
        else -> null
    }
}

@Composable
fun JuneCodeLanguagePicker(scope: CodeBlockScope) {
    val interactive = scope.enabled && !scope.isReadOnly
    var expanded by remember(scope.span) { mutableStateOf(false) }

    LaunchedEffect(scope.span, interactive) {
        if (!interactive) expanded = false
    }

    val colorScheme = MaterialTheme.colorScheme
    val displayLabel = scope.displayLanguage
    val ghostShape = RoundedCornerShape(8.dp)
    val contentColor = colorScheme.onSurfaceVariant.copy(alpha = 0.8f)

    Box {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier
                .height(scope.maxHeight)
                .clip(ghostShape)
                .then(if (interactive) Modifier.clickable { expanded = !expanded } else Modifier)
                .padding(horizontal = 8.dp),
        ) {
            Text(
                text = displayLabel,
                color = contentColor,
                fontSize = 12.sp,
                lineHeight = 14.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            if (interactive) {
                Icon(
                    painter = painterResource(R.drawable.keyboard_arrow_down_24px),
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(15.dp),
                )
            }
        }

        if (expanded && interactive) {
            HyphenSpanPopover(
                onDismiss = { expanded = false },
                focusable = true,
            ) {
                Surface(
                    shape = JuneMenuShape,
                    color = colorScheme.surfaceContainer,
                    tonalElevation = 6.dp,
                    shadowElevation = 6.dp,
                    border = BorderStroke(0.5.dp, colorScheme.outlineVariant.copy(alpha = 0.4f)),
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(min = 148.dp, max = 200.dp)
                            .heightIn(max = 280.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        scope.languages.forEach { lang ->
                            val isSelected = lang.equals(displayLabel, ignoreCase = true)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(JuneMenuItemShape)
                                    .background(
                                        if (isSelected) colorScheme.primaryContainer.copy(alpha = 0.55f)
                                        else Color.Transparent
                                    )
                                    .clickable {
                                        expanded = false
                                        scope.setLanguage(lang)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                            ) {
                                Text(
                                    text = lang,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (isSelected) colorScheme.primary else colorScheme.onSurface,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                )
                                if (isSelected) {
                                    Icon(
                                        painter = painterResource(R.drawable.check_24px),
                                        contentDescription = null,
                                        tint = colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun JuneCodeCopyButton(scope: CodeBlockScope) {
    var copied by remember(scope.code) { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1500L)
            copied = false
        }
    }

    val colorScheme = MaterialTheme.colorScheme
    val ghostShape = RoundedCornerShape(8.dp)
    val contentColor = if (copied) colorScheme.primary else colorScheme.onSurfaceVariant.copy(alpha = 0.8f)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .height(scope.maxHeight)
            .clip(ghostShape)
            .then(
                if (scope.enabled && scope.code.isNotEmpty()) {
                    Modifier.clickable {
                        scope.copyCode()
                        copied = true
                    }
                } else Modifier
            )
            .padding(horizontal = 8.dp),
    ) {
        Icon(
            painter = painterResource(if (copied) R.drawable.check_24px else R.drawable.content_copy_24px),
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = if (copied) "Copied" else "Copy",
            color = contentColor,
            fontSize = 12.sp,
            lineHeight = 14.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}
