package com.denser.june.presentation.screens.settings.tiles

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.denser.june.core.R
import com.denser.june.presentation.screens.editor.components.ToolbarSheet
import com.denser.june.presentation.screens.settings.*
import com.denser.june.presentation.screens.settings.components.SettingsItem
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun EditorToolbarTile() {
    val viewModel: SettingsVM = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showSheet by remember { mutableStateOf(false) }

    val enabled = state.isMarkdownEnabled

    SettingsItem(
        title = stringResource(R.string.edit_toolbar),
        enabled = enabled,
        leadingContent = {
            Icon(
                painter = painterResource(R.drawable.format_underlined_squiggle_24px),
                contentDescription = null,
                tint = if (enabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
            )
        },
        trailingContent = {
            Icon(
                painter = painterResource(R.drawable.chevron_right_24px),
                contentDescription = null,
                tint = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            )
        },
        onClick = { showSheet = true }
    )

    if (showSheet) {
        ToolbarSheet(
            config = state.editorToolbarConfig,
            onConfigChange = { viewModel.onAction(SettingsAction.OnEditorToolbarConfigChange(it)) },
            onReset = { viewModel.onAction(SettingsAction.OnResetEditorToolbarConfig) },
            onDismiss = { showSheet = false }
        )
    }
}
