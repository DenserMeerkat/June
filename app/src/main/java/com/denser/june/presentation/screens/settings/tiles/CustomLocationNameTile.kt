package com.denser.june.presentation.screens.settings.tiles

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.denser.june.core.R
import com.denser.june.core.domain.preferences.JournalPreferences
import com.denser.june.presentation.components.JuneSwitchTile
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
fun CustomLocationNameTile() {
    val journalPreferences = koinInject<JournalPreferences>()
    val scope = rememberCoroutineScope()
    val enabled by journalPreferences.isCustomLocationNameEnabled()
        .collectAsStateWithLifecycle(initialValue = true)

    JuneSwitchTile(
        title = stringResource(R.string.custom_location_name),
        iconRes = R.drawable.edit_24px,
        checked = enabled,
        onCheckedChange = { checked ->
            scope.launch { journalPreferences.setCustomLocationNameEnabled(checked) }
        }
    )
}
