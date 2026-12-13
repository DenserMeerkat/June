package com.denser.june.presentation.screens.settings.screens

import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.denser.june.core.R
import com.denser.june.core.domain.preferences.SyncPreferences
import com.denser.june.presentation.components.*
import com.denser.june.presentation.navigation.*
import com.denser.june.presentation.screens.settings.components.*
import com.denser.june.presentation.screens.settings.components.sheets.*
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AboutSettingsScreen() {
    val navigator = koinInject<AppNavigator>()
    val syncPrefs = koinInject<SyncPreferences>()
    var showLicenseSheet by remember { mutableStateOf(false) }
    var showMapCreditsSheet by remember { mutableStateOf(false) }
    var showFontCreditsSheet by remember { mutableStateOf(false) }
    var showAboutLibrariesSheet by remember { mutableStateOf(false) }
    var showUpdatesChangelogSheet by remember { mutableStateOf(false) }
    var showDiagnosticsDialog by remember { mutableStateOf(false) }

    val runQuickUpdateCheck = rememberQuickUpdateChecker()

    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    val isDockedSecondaryPane = LocalIsDockedSecondaryPane.current

    JuneScaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            val isDevMode by syncPrefs.isDeveloperModeEnabled().collectAsState(initial = false)
            JuneTopAppBar(
                type = JuneAppBarType.Small,
                scrollBehavior = scrollBehavior,
                title = { Text(text = "About") },
                navigationIcon = {
                    if (!isDockedSecondaryPane) {
                        JuneBackButton(onClick = { navigator.navigateBack() })
                    }
                },
                actions = {
                    AnimatedVisibility(
                        visible = isDevMode,
                        enter = fadeIn() + scaleIn(),
                        exit = fadeOut() + scaleOut()
                    ) {
                        FilledIconButton(
                            onClick = { navigator.navigateTo(Route.DeveloperSettings) },
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                            ),
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.code_24px),
                                contentDescription = stringResource(R.string.developer_options)
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        val triggers = remember {
            SettingsTriggers(
                onAboutHeaderClick = { showDiagnosticsDialog = true },
                onLicenseClick = { showLicenseSheet = true },
                onMapAttributionsClick = { showMapCreditsSheet = true },
                onFontCreditsClick = { showFontCreditsSheet = true },
                onAboutLibrariesClick = { showAboutLibrariesSheet = true },
                onChangelogClick = {
                    showUpdatesChangelogSheet = true
                },
                onCheckForUpdatesClick = runQuickUpdateCheck,
                onCheckForUpdatesLongClick = {
                    showUpdatesChangelogSheet = true
                }
            )
        }

        CompositionLocalProvider(LocalSettingsTriggers provides triggers) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = innerPadding
            ) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        SettingsTileRegistry.getTile("ABOUT_HEADER")?.content?.invoke()

                        SettingSection {
                            SettingsTileRegistry.getTile("DEVELOPER")?.content?.invoke()
                        }



                        SettingSection {
                            SettingsTileRegistry.getTile("MAP_CREDITS")?.content?.invoke()
                            SettingsTileRegistry.getTile("FONT_CREDITS")?.content?.invoke()
                            SettingsTileRegistry.getTile("ABOUT_LIBRARIES")?.content?.invoke()
                        }
                    }
                }
                item {
                    Spacer(modifier = Modifier.height(32.dp))
                }
            }
        }
    }

    if (showLicenseSheet) {
        LicenseBottomSheet(
            setShowSheet = { showLicenseSheet = it }
        )
    }

    if (showMapCreditsSheet) {
        MapCreditsBottomSheet(
            setShowSheet = { showMapCreditsSheet = it }
        )
    }

    if (showFontCreditsSheet) {
        FontCreditsBottomSheet(
            setShowSheet = { showFontCreditsSheet = it }
        )
    }

    if (showAboutLibrariesSheet) {
        AboutLibrariesBottomSheet(
            setShowSheet = { showAboutLibrariesSheet = it }
        )
    }

    if (showUpdatesChangelogSheet) {
        UpdatesChangelogBottomSheet(
            onDismiss = { showUpdatesChangelogSheet = false }
        )
    }

    if (showDiagnosticsDialog) {
        DiagnosticsBottomSheet(
            onDismissRequest = { showDiagnosticsDialog = false }
        )
    }
}
