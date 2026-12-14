package com.denser.june.presentation.screens.settings.screens.sync

import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.denser.june.core.R
import com.denser.june.core.domain.model.enums.TimeFormat
import com.denser.june.core.domain.sync.SyncStatus
import com.denser.june.presentation.components.*
import com.denser.june.presentation.navigation.AppNavigator
import com.denser.june.presentation.screens.settings.components.SettingSection
import com.denser.june.presentation.screens.settings.components.SettingsItem
import com.denser.june.presentation.screens.settings.screens.sync.components.SyncCategory
import com.denser.june.presentation.screens.settings.screens.sync.components.SyncOverviewSheet
import com.denser.june.presentation.screens.settings.screens.sync.sections.*
import com.denser.june.presentation.theme.LocalInternetAllowed
import com.denser.june.presentation.utils.UiUtils
import com.denser.june.presentation.utils.rememberJuneHaptics
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@OptIn(
    ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    ExperimentalMaterial3ExpressiveApi::class
)
@Composable
fun SyncScreen() {
    val syncVM: SyncVM = koinViewModel()
    val state by syncVM.state.collectAsStateWithLifecycle()
    val navigator = koinInject<AppNavigator>()
    val context = LocalContext.current
    val haptics = rememberJuneHaptics()
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val lazyListState = rememberLazyListState()
    val isInternetAllowed = LocalInternetAllowed.current
    var selectedCategoryForDetails by remember { mutableStateOf<SyncCategory?>(null) }

    val rotationAngle by animateFloatAsState(
        targetValue = if (state.showAdvancedOptions) 180f else 0f,
        label = "Caret Rotation"
    )

    LaunchedEffect(Unit) {
        syncVM.effect.collect { effect ->
            when (effect) {
                is SyncEffect.ShowToast -> {
                    Toast.makeText(context, effect.message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    JuneScaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            JuneTopAppBar(
                type = JuneAppBarType.Small,
                scrollBehavior = scrollBehavior,
                title = { Text(stringResource(R.string.cloud_sync)) },
                titleMaxWidth = UiUtils.READABLE_CONTENT_MAX_WIDTH,
                navigationIcon = {
                    JuneBackButton(onClick = { navigator.navigateBack() })
                },
                actions = {
                    AnimatedVisibility(
                        visible = state.isEnabled,
                        enter = fadeIn() + scaleIn(
                            initialScale = 0.8f,
                            animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy)
                        ),
                        exit = fadeOut() + scaleOut(targetScale = 0.8f)
                    ) {
                        Switch(
                            checked = state.isEnabled,
                            onCheckedChange = { syncVM.toggleSync(it) },
                            enabled = isInternetAllowed,
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .scale(0.85f),
                            thumbContent = {
                                Icon(
                                    painterResource(if (state.isEnabled) R.drawable.cloud_24px else R.drawable.cloud_off_24px),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                state = lazyListState,
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(bottom = 24.dp + innerPadding.calculateBottomPadding())
            ) {
                if (!isInternetAllowed) {
                    item {
                        InternetRestrictedBanner(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }

                item {
                    AnimatedVisibility(
                        visible = !state.isEnabled,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        SettingSection {
                            SettingsItem(
                                title = stringResource(R.string.enable_cloud_sync),
                                leadingContent = {
                                    Icon(
                                        painterResource(R.drawable.cloud_off_24px),
                                        null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                    )
                                },
                                trailingContent = {
                                    Switch(
                                        checked = state.isEnabled,
                                        onCheckedChange = {
                                            haptics.toggle(it)
                                            syncVM.toggleSync(it)
                                        },
                                        enabled = isInternetAllowed
                                    )
                                },
                                onClick = { if (isInternetAllowed) syncVM.toggleSync(true) }
                            )
                        }
                    }
                }

                stickyHeader {
                    SyncStatusCard(
                        status = state.status,
                        lastSyncTime = state.lastSyncTime,
                        isVisible = state.isEnabled && isInternetAllowed,
                        is24Hour = state.timeFormat == TimeFormat.TWENTY_FOUR_HOUR,
                        horizontalPadding = 16.dp,
                        cornerRadius = 24.dp,
                        modifier = Modifier
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.surface,
                                        MaterialTheme.colorScheme.surface,
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                }

                item {
                    SyncGeneralSettings(
                        isVisible = state.isEnabled && isInternetAllowed,
                        isAutoSyncOn = state.isAutoSyncOn,
                        syncOnlyOnWifi = state.syncOnlyOnWifi,
                        onToggleAutoSync = { syncVM.toggleAutoSync(it) },
                        onToggleWifiOnly = { syncVM.toggleSyncOnlyOnWifi(it) }
                    )
                }

                if (state.isEnabled && isInternetAllowed && state.availableProviders.size > 1) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp)
                                .padding(top = 4.dp, bottom = 0.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            state.availableProviders.forEach { provider ->
                                val isSelected = state.selectedProvider == provider
                                val providerDisplayName =
                                    if (provider == "GoogleDrive") "Google Drive" else provider
                                val iconRes =
                                    if (provider == "GoogleDrive") R.drawable.drive_export_24px else R.drawable.cloud_24px

                                JunePill(
                                    label = providerDisplayName,
                                    selected = isSelected,
                                    onClick = { syncVM.selectProvider(provider) },
                                    leadingIcon = painterResource(iconRes),
                                    trailingIcon = if (isSelected) painterResource(R.drawable.check_circle_24px_fill) else null,
                                    trailingIconDescription = if (isSelected) "Active" else null,
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    selectedContentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                if (state.isEnabled && isInternetAllowed) {
                    item {
                        AnimatedContent(
                            targetState = state.selectedProvider,
                            transitionSpec = {
                                val providers = state.availableProviders
                                val initialIndex = providers.indexOf(initialState)
                                val targetIndex = providers.indexOf(targetState)

                                if (targetIndex < initialIndex) {
                                    (slideInHorizontally { width -> -width } + fadeIn()) togetherWith
                                            (slideOutHorizontally { width -> width } + fadeOut())
                                } else {
                                    (slideInHorizontally { width -> width } + fadeIn()) togetherWith
                                            (slideOutHorizontally { width -> -width } + fadeOut())
                                }.using(
                                    SizeTransform(clip = false)
                                )
                            },
                            label = "ConfigSectionTransition"
                        ) { provider ->
                            when (provider) {
                                "GoogleDrive" -> {
                                    GoogleDriveConfigSection(
                                        isVisible = true,
                                        isConnected = state.isGoogleDriveConnected,
                                        onRefresh = { syncVM.analyzeSync() }
                                    )
                                }

                                else -> {
                                    WebDavConfigSection(
                                        isVisible = true,
                                        webDavUrl = state.webDavUrl,
                                        webDavUser = state.webDavUser,
                                        webDavPass = state.webDavPass,
                                        isConfigLocked = state.isConfigLocked,
                                        status = state.status,
                                        urlError = state.webDavUrlError,
                                        userError = state.webDavUserError,
                                        passError = state.webDavPassError,
                                        onUrlChange = { syncVM.updateUrl(it) },
                                        onUserChange = { syncVM.updateUser(it) },
                                        onPassChange = { syncVM.updatePass(it) },
                                        onToggleLock = { syncVM.toggleConfigLock() }
                                    )
                                }
                            }
                        }
                    }

                    val showCommonSyncControls =
                        state.selectedProvider != "GoogleDrive" || state.isGoogleDriveConnected
                    if (showCommonSyncControls) {
                        item {
                            val isSyncing =
                                state.status is SyncStatus.Syncing || state.status is SyncStatus.Preparing
                            val isAnyBusy = isSyncing || state.isTestingConnection
                            val interactionSources =
                                remember { List(2) { MutableInteractionSource() } }

                            ButtonGroup(
                                overflowIndicator = {},
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .padding(horizontal = 16.dp)
                            ) {
                                customItem(
                                    buttonGroupContent = {
                                        FilledTonalButton(
                                            onClick = { syncVM.testConnection() },
                                            enabled = !isAnyBusy,
                                            interactionSource = interactionSources[0],
                                            shape = CircleShape,
                                            contentPadding = PaddingValues(horizontal = 16.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .animateWidth(interactionSources[0])
                                        ) {
                                            if (state.isTestingConnection) {
                                                CircularWavyProgressIndicator(
                                                    modifier = Modifier.size(18.dp),
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    stringResource(R.string.testing_connection),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            } else {
                                                Icon(
                                                    painterResource(R.drawable.cable_24px),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    stringResource(R.string.test_connection),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    },
                                    menuContent = {}
                                )

                                customItem(
                                    buttonGroupContent = {
                                        Button(
                                            onClick = {
                                                if (isSyncing) {
                                                    syncVM.stopSync()
                                                } else {
                                                    syncVM.manualSync()
                                                }
                                            },
                                            enabled = if (isSyncing) true else !state.isTestingConnection,
                                            interactionSource = interactionSources[1],
                                            shape = CircleShape,
                                            colors = if (isSyncing) {
                                                ButtonDefaults.buttonColors(
                                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                                    contentColor = MaterialTheme.colorScheme.error
                                                )
                                            } else {
                                                ButtonDefaults.buttonColors()
                                            },
                                            contentPadding = PaddingValues(horizontal = 16.dp),
                                            modifier = Modifier
                                                .weight(1.8f)
                                                .fillMaxHeight()
                                                .animateWidth(interactionSources[1])
                                        ) {
                                            if (isSyncing) {
                                                Icon(
                                                    painterResource(R.drawable.close_24px),
                                                    contentDescription = stringResource(R.string.stop_sync),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    stringResource(R.string.stop_sync),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            } else {
                                                Icon(
                                                    painterResource(R.drawable.sync_24px),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    stringResource(R.string.sync_now),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    },
                                    menuContent = {}
                                )
                            }
                        }
                    }
                }

                item {
                    SyncAdvancedSection(
                        isVisible = state.isEnabled && isInternetAllowed,
                        showAdvancedOptions = state.showAdvancedOptions,
                        isAnalyzing = state.isAnalyzing,
                        status = state.status,
                        analysis = state.analysis,
                        rotationAngle = rotationAngle,
                        onToggleAdvanced = { syncVM.toggleAdvancedOptions() },
                        onAnalyze = { syncVM.analyzeSync() },
                        onRebuildManifest = { syncVM.requestRebuildManifest() },
                        onRepairSync = { syncVM.requestRepairSync() },
                        onViewDetails = { category ->
                            selectedCategoryForDetails = category
                            syncVM.setShowAnalysisDetails(true)
                        }
                    )
                }
            }

            if (state.showAnalysisDetails && state.analysis != null) {
                SyncOverviewSheet(
                    analysis = state.analysis!!,
                    initialCategory = selectedCategoryForDetails,
                    onDismiss = {
                        syncVM.setShowAnalysisDetails(false)
                        selectedCategoryForDetails = null
                    }
                )
            }

            if (state.showProviderSwitchDialog) {
                val targetName =
                    if (state.pendingProvider == "GoogleDrive") "Google Drive" else state.pendingProvider
                        ?: "Cloud Target"
                JuneActionSheet(
                    onDismiss = { syncVM.dismissProviderSwitchDialog() },
                    onConfirm = { syncVM.confirmProviderSwitch() },
                    title = stringResource(R.string.switch_provider_title),
                    description = stringResource(R.string.switch_provider_desc, targetName),
                    confirmButtonText = stringResource(R.string.switch_provider),
                    isDestructive = false,
                    icon = R.drawable.cloud_sync_24px
                )
            }

            if (state.showRebuildManifestConfirmationDialog) {
                JuneActionSheet(
                    onDismiss = { syncVM.dismissRebuildManifestConfirmationDialog() },
                    onConfirm = { syncVM.confirmRebuildManifest(context) },
                    title = stringResource(R.string.rebuild_manifest),
                    description = stringResource(R.string.rebuild_manifest_desc),
                    confirmButtonText = stringResource(R.string.action_rebuild),
                    isDestructive = true,
                    icon = R.drawable.article_24px
                )
            }

            if (state.showRepairConfirmationDialog) {
                JuneActionSheet(
                    onDismiss = { syncVM.dismissRepairConfirmationDialog() },
                    onConfirm = { syncVM.confirmRepairSync(context) },
                    title = stringResource(R.string.repair_sync_title),
                    description = stringResource(R.string.repair_sync_desc),
                    confirmButtonText = stringResource(R.string.repair_sync),
                    isDestructive = true,
                    icon = R.drawable.reset_wrench_24px
                )
            }
        }
    }
}



