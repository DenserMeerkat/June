package com.denser.june.presentation.screens.settings.screens

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.denser.june.core.R
import com.denser.june.core.domain.billing.BillingHandler
import com.denser.june.core.domain.logging.AppLogger
import com.denser.june.core.domain.preferences.PrivacyPreferences
import com.denser.june.core.domain.preferences.SyncPreferences
import com.denser.june.presentation.components.*
import com.denser.june.presentation.navigation.AppNavigator
import com.denser.june.presentation.navigation.Route
import com.denser.june.presentation.screens.settings.components.SettingSection
import com.denser.june.presentation.screens.settings.components.SettingsItem
import com.denser.june.presentation.utils.StartupManager
import com.denser.june.presentation.utils.UpdateManager
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeveloperSettingsScreen() {
    val navigator = koinInject<AppNavigator>()
    val syncPrefs = koinInject<SyncPreferences>()
    val privacyPrefs = koinInject<PrivacyPreferences>()
    val startupManager = koinInject<StartupManager>()
    val updateManager = koinInject<UpdateManager>()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    val devOptionsDisabledMsg = stringResource(R.string.developer_options_disabled)
    val plusStatusResetMsg = stringResource(R.string.plus_status_reset)
    val whatsNewResetMsg = stringResource(R.string.whats_new_reset)

    val isSyncLoggingEnabled by syncPrefs.getSyncLoggingEnabled().collectAsState(initial = false)
    val isBackupLoggingEnabled by syncPrefs.getBackupLoggingEnabled().collectAsState(initial = false)
    val isDatabaseLoggingEnabled by syncPrefs.getDatabaseLoggingEnabled().collectAsState(initial = false)
    val isSimulatedUpdateEnabled by privacyPrefs.getSimulateUpdateEnabledFlow()
        .collectAsStateWithLifecycle(initialValue = false)

    JuneScaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            JuneTopAppBar(
                type = JuneAppBarType.Large,
                scrollBehavior = scrollBehavior,
                title = { Text(stringResource(R.string.developer_options)) },
                navigationIcon = {
                    JuneBackButton(onClick = { navigator.navigateBack() })
                },
                actions = {
                    Switch(
                        checked = true,
                        onCheckedChange = { isEnabled ->
                            if (!isEnabled) {
                                scope.launch {
                                    syncPrefs.setDeveloperModeEnabled(false)
                                    syncPrefs.setSyncLoggingEnabled(false)
                                    syncPrefs.setBackupLoggingEnabled(false)
                                    syncPrefs.setDatabaseLoggingEnabled(false)
                                    val wasSimulating = isSimulatedUpdateEnabled
                                    privacyPrefs.updateSimulateUpdateEnabled(false)
                                    if (wasSimulating) {
                                        updateManager.clearAvailableUpdate()
                                    }
                                    AppLogger.clearBufferedLogs()
                                    navigator.navigateBack()
                                    Toast.makeText(context, devOptionsDisabledMsg, Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .scale(0.85f),
                        thumbContent = {
                            Icon(
                                painterResource(R.drawable.code_24px),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            contentPadding = PaddingValues(bottom = 32.dp + innerPadding.calculateBottomPadding())
        ) {
            item {
                SettingSection(stringResource(R.string.logging)) {
                    JuneSwitchTile(
                        title = stringResource(R.string.sync_logging),
                        iconRes = R.drawable.sync_24px,
                        checked = isSyncLoggingEnabled,
                        onCheckedChange = { enabled ->
                            scope.launch { syncPrefs.setSyncLoggingEnabled(enabled) }
                        }
                    )

                    JuneSwitchTile(
                        title = stringResource(R.string.backup_logging),
                        iconRes = R.drawable.drive_folder_upload_24px,
                        checked = isBackupLoggingEnabled,
                        onCheckedChange = { enabled ->
                            scope.launch { syncPrefs.setBackupLoggingEnabled(enabled) }
                        }
                    )

                    JuneSwitchTile(
                        title = stringResource(R.string.database_logging),
                        iconRes = R.drawable.database_24px,
                        checked = isDatabaseLoggingEnabled,
                        onCheckedChange = { enabled ->
                            scope.launch { syncPrefs.setDatabaseLoggingEnabled(enabled) }
                        }
                    )

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = JuneConnectedItemShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(JuneConnectedItemShape)
                            .clickable {
                                navigator.navigateTo(Route.ConsoleLogs)
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.console_logs),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                painter = painterResource(R.drawable.open_in_new_24px),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            item {
                SettingSection(stringResource(R.string.options)) {
                    val billingHandler = koinInject<BillingHandler>()
                    SettingsItem(
                        title = stringResource(R.string.reset_plus_status),
                        onClick = {
                            billingHandler.resetPlusForTesting()
                            Toast.makeText(context, plusStatusResetMsg, Toast.LENGTH_SHORT).show()
                        },
                        leadingContent = {
                            Icon(
                                painter = painterResource(R.drawable.flower_24px_fill),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }
                    )

                    SettingsItem(
                        title = stringResource(R.string.reset_whats_new),
                        onClick = {
                            scope.launch {
                                startupManager.resetWhatsNewForTesting()
                                Toast.makeText(context, whatsNewResetMsg, Toast.LENGTH_SHORT).show()
                            }
                        },
                        leadingContent = {
                            Icon(
                                painter = painterResource(R.drawable.newspaper_24px),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }
                    )

                    JuneSwitchTile(
                        title = stringResource(R.string.simulate_update),
                        iconRes = R.drawable.download_24px,
                        checked = isSimulatedUpdateEnabled,
                        onCheckedChange = { enabled ->
                            scope.launch {
                                privacyPrefs.updateSimulateUpdateEnabled(enabled)
                                if (enabled) {
                                    privacyPrefs.updateLastUpdateCheckTime(0L)
                                } else {
                                    updateManager.clearAvailableUpdate()
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}
