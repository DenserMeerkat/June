package com.denser.june.presentation.screens.settings.tiles

import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.denser.june.core.R
import com.denser.june.presentation.components.JuneSwitchTile
import com.denser.june.presentation.screens.settings.*
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun MarkdownEditorTile() {
    val viewModel: SettingsVM = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()

    JuneSwitchTile(
        title = stringResource(R.string.markdown),
        iconRes = R.drawable.markdown_24px,
        checked = state.isMarkdownEnabled,
        onCheckedChange = { viewModel.onAction(SettingsAction.OnMarkdownToggle(it)) }
    )
}
