package com.denser.june.presentation.screens.editor.components

import android.content.Intent
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.denser.hyphen.model.MarkupStyle
import com.denser.hyphen.model.MarkupStyleRange
import com.denser.june.core.R
import com.denser.june.presentation.components.*
import com.denser.june.presentation.components.overlay.JuneBottomSheet

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun JuneLinkSheet(
    span: MarkupStyleRange,
    initialText: String,
    readOnly: Boolean = false,
    onOpen: (url: String) -> Unit = {},
    onCopy: (url: String) -> Unit = {},
    onRemove: () -> Unit = {},
    onDismiss: () -> Unit,
    onConfirm: (newText: String, newUrl: String) -> Unit,
) {
    val context = LocalContext.current
    val initialUrl = remember(span.style) { (span.style as? MarkupStyle.Link).getDisplayUrl() }
    val isNewLink = !readOnly && initialUrl.isBlank()
    var url by remember(span, initialUrl) { mutableStateOf(initialUrl) }
    var text by remember(span, initialText) { mutableStateOf(initialText) }
    val hasChanges = text != initialText || url != initialUrl
    val interactionSources = remember { List(4) { MutableInteractionSource() } }

    JuneBottomSheet(
        onDismiss = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        showCloseButton = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painterResource(R.drawable.link_24px),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(
                        when {
                            isNewLink -> R.string.add_link
                            readOnly -> R.string.link
                            else -> R.string.edit_link
                        }
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (!isNewLink) {
                val openDesc = stringResource(R.string.open_link)
                val copyDesc = stringResource(R.string.copy_url)
                val shareDesc = stringResource(R.string.action_share)
                val removeDesc = stringResource(R.string.remove_link)
                val colorScheme = MaterialTheme.colorScheme
                ButtonGroup(
                    overflowIndicator = {},
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    customItem(
                        buttonGroupContent = {
                            JuneSheetActionButton(
                                onClick = { onOpen(initialUrl) },
                                iconRes = R.drawable.open_in_new_24px,
                                contentDescription = openDesc,
                                interactionSource = interactionSources[0],
                                containerColor = colorScheme.primaryContainer,
                                contentColor = colorScheme.onPrimaryContainer,
                                enabled = initialUrl.isNotBlank(),
                                modifier = Modifier
                                    .weight(1f)
                                    .animateWidth(interactionSources[0])
                            )
                        },
                        menuContent = {}
                    )
                    customItem(
                        buttonGroupContent = {
                            JuneSheetActionButton(
                                onClick = { onCopy(initialUrl) },
                                iconRes = R.drawable.content_copy_24px,
                                contentDescription = copyDesc,
                                interactionSource = interactionSources[1],
                                enabled = initialUrl.isNotBlank(),
                                modifier = Modifier
                                    .weight(1f)
                                    .animateWidth(interactionSources[1])
                            )
                        },
                        menuContent = {}
                    )
                    customItem(
                        buttonGroupContent = {
                            JuneSheetActionButton(
                                onClick = {
                                    val normalized = normalizeUrl(initialUrl)
                                    val sendIntent = Intent().apply {
                                        action = Intent.ACTION_SEND
                                        putExtra(Intent.EXTRA_TEXT, normalized)
                                        type = "text/plain"
                                    }
                                    runCatching { context.startActivity(Intent.createChooser(sendIntent, null)) }
                                    onDismiss()
                                },
                                iconRes = R.drawable.share_24px,
                                contentDescription = shareDesc,
                                interactionSource = interactionSources[2],
                                enabled = initialUrl.isNotBlank(),
                                modifier = Modifier
                                    .weight(1f)
                                    .animateWidth(interactionSources[2])
                            )
                        },
                        menuContent = {}
                    )
                    if (!readOnly) {
                        customItem(
                            buttonGroupContent = {
                                JuneSheetActionButton(
                                    onClick = onRemove,
                                    iconRes = R.drawable.link_off_24px,
                                    contentDescription = removeDesc,
                                    interactionSource = interactionSources[3],
                                    contentColor = colorScheme.error,
                                    modifier = Modifier
                                        .weight(1f)
                                        .animateWidth(interactionSources[3])
                                )
                            },
                            menuContent = {}
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                JuneTextField(
                    value = text,
                    onValueChange = { if (!readOnly) text = it },
                    readOnly = readOnly,
                    placeholder = stringResource(R.string.display_text_placeholder),
                    leadingIcon = R.drawable.edit_note_24px
                )

                JuneTextField(
                    value = url,
                    onValueChange = { if (!readOnly) url = it },
                    readOnly = readOnly,
                    placeholder = stringResource(R.string.link_url_placeholder),
                    leadingIcon = R.drawable.link_24px
                )
            }

            if (!readOnly) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    JuneFloatingActionBar {
                        JuneFloatingAction(
                            onClick = onDismiss,
                            label = stringResource(R.string.action_cancel),
                            icon = { Icon(painterResource(R.drawable.close_24px), null, Modifier.size(20.dp)) },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        JuneFloatingAction(
                            onClick = { onConfirm(text, url) },
                            label = stringResource(if (isNewLink) R.string.action_confirm else R.string.action_save),
                            icon = { Icon(painterResource(R.drawable.check_24px), null, Modifier.size(20.dp)) },
                            enabled = url.isNotBlank() && (isNewLink || hasChanges)
                        )
                    }
                }
            }
        }
    }
}

internal fun normalizeUrl(rawUrl: String): String {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return ""
    return if ("://" in trimmed || trimmed.startsWith("mailto:") || trimmed.startsWith("tel:")) {
        trimmed
    } else {
        "https://$trimmed"
    }
}

internal fun MarkupStyle.Link?.getDisplayUrl(): String {
    val trimmed = this?.url?.trim() ?: return ""
    val bracketIndex = trimmed.lastIndexOf(']')
    if (bracketIndex == -1) return trimmed

    val parenStart = trimmed.indexOf('(', bracketIndex)
    val parenEnd = trimmed.lastIndexOf(')')

    return if (parenStart != -1 && parenEnd > parenStart) {
        trimmed.substring(parenStart + 1, parenEnd)
    } else {
        trimmed
    }
}
