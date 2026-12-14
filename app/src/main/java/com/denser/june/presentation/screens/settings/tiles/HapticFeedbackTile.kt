package com.denser.june.presentation.screens.settings.tiles

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.denser.june.core.R
import com.denser.june.presentation.components.JuneSwitchTile
import com.denser.june.presentation.screens.settings.SettingsAction
import com.denser.june.presentation.screens.settings.SettingsVM
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun HapticFeedbackTile() {
    val viewModel: SettingsVM = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()

    JuneSwitchTile(
        title = stringResource(R.string.haptic_feedback),
        iconRes = R.drawable.touch_app_24px,
        checked = state.isHapticFeedbackEnabled,
        onCheckedChange = { viewModel.onAction(SettingsAction.OnHapticFeedbackToggle(it)) }
    )
}
