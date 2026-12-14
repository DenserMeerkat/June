package com.denser.june.presentation.screens.settings.screens
import com.denser.june.presentation.components.JuneBackButton

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.denser.june.presentation.navigation.AppNavigator
import com.denser.june.presentation.navigation.LocalIsDockedSecondaryPane
import com.denser.june.presentation.components.*
import com.denser.june.presentation.screens.settings.components.SettingSection
import com.denser.june.presentation.screens.settings.components.*
import org.koin.compose.koinInject
import com.denser.june.core.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GeneralSettingsScreen() {
    val navigator = koinInject<AppNavigator>()
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    val isDockedSecondaryPane = LocalIsDockedSecondaryPane.current

    JuneScaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            JuneTopAppBar(
                type = JuneAppBarType.Large,
                scrollBehavior = scrollBehavior,
                title = { Text(text = stringResource(R.string.general)) },
                navigationIcon = {
                    if (!isDockedSecondaryPane) {
                        JuneBackButton(onClick = { navigator.navigateBack() })
                    }
                }
            )
        }
    ) { innerPadding ->
        val generalTiles = SettingsTileRegistry.getTilesForCategory("General").associateBy { it.key }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = innerPadding
        ) {
            val timeGroup = listOfNotNull(
                generalTiles["START_OF_WEEK"],
                generalTiles["TIME_FORMAT"],
                generalTiles["INCLUDE_TIME"]
            )
            if (timeGroup.isNotEmpty()) {
                item {
                    SettingSection {
                        timeGroup.forEach { it.content() }
                    }
                }
            }

            val othersGroup = listOfNotNull(
                generalTiles["REMINDERS"],
                generalTiles["MAP_SETTINGS"],
                generalTiles["HAPTIC_FEEDBACK"]
            )
            if (othersGroup.isNotEmpty()) {
                item {
                    SettingSection {
                        othersGroup.forEach { it.content() }
                    }
                }
            }

            val compressionGroup = listOfNotNull(
                generalTiles["COMPRESS_PHOTOS"],
                generalTiles["COMPRESS_VIDEOS"],
                generalTiles["COMPRESS_AUDIO"]
            )
            if (compressionGroup.isNotEmpty()) {
                item {
                    SettingSection {
                        compressionGroup.forEach { it.content() }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}
