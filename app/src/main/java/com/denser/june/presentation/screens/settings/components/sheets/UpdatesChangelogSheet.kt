package com.denser.june.presentation.screens.settings.components.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.denser.june.BuildConfig
import com.denser.june.core.R
import com.denser.june.core.domain.model.enums.UpdateCheckFrequency
import com.denser.june.core.domain.preferences.PrivacyPreferences
import com.denser.june.presentation.components.*
import com.denser.june.presentation.components.overlay.JuneBottomSheet
import com.denser.june.presentation.components.overlay.JuneFullPaneOverlay
import com.denser.june.presentation.navigation.AppNavigator
import com.denser.june.presentation.plus.LocalPlusSheetController
import com.denser.june.presentation.screens.settings.components.VersionChangelogCard
import com.denser.june.presentation.theme.LocalInternetAllowed
import com.denser.june.presentation.utils.*
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun UpdatesChangelogBottomSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val navigator = koinInject<AppNavigator>()
    val updateManager = koinInject<UpdateManager>()
    val privacyPrefs = koinInject<PrivacyPreferences>()
    val plusSheetController = LocalPlusSheetController.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()

    val updateStatus by updateManager.status.collectAsStateWithLifecycle()
    val availableUpdate by updateManager.availableUpdate.collectAsStateWithLifecycle()
    val checkFrequency by privacyPrefs.getUpdateCheckFrequencyFlow()
        .collectAsStateWithLifecycle(initialValue = UpdateCheckFrequency.DAILY)
    var localFrequency by remember(checkFrequency) { mutableStateOf(checkFrequency) }
    val isInternetAllowed = LocalInternetAllowed.current

    var showFrequencySheet by remember { mutableStateOf(false) }
    var showInternetDialog by remember { mutableStateOf(false) }
    var selectedUpdateForSheet by remember { mutableStateOf<AvailableUpdate?>(null) }
    val runQuickUpdateCheck = rememberQuickUpdateChecker(updateManager)

    val changelogs = remember {
        ChangelogParser.loadFromAssets(context)
    }

    val announcements = remember {
        try {
            val jsonString = context.assets.open("announcements.json").bufferedReader().use { it.readText() }
            parseAnnouncements(jsonString)
        } catch (_: Exception) {
            emptyList()
        }
    }

    val expandedVersions = remember(changelogs) {
        mutableStateMapOf<String, Boolean>().apply {
            changelogs.forEachIndexed { index, entry ->
                val isCurrent = VersionUtils.isSameVersion(BuildConfig.VERSION_NAME, entry.version)
                this[entry.version] = (index == 0) || isCurrent
            }
        }
    }

    JuneFullPaneOverlay(
        onDismiss = onDismiss,
        dismissOnBackPress = !showFrequencySheet && !showInternetDialog && selectedUpdateForSheet == null,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
    ) { requestDismiss ->
        Column(modifier = Modifier.fillMaxSize()) {
            JuneTopAppBar(
                type = JuneAppBarType.Small,
                title = { Text(text = stringResource(R.string.changelog)) },
                navigationIcon = {
                    FilledIconButton(
                        onClick = requestDismiss,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.close_24px),
                            contentDescription = stringResource(R.string.action_close)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = 32.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .widthIn(max = UiUtils.READABLE_CONTENT_MAX_WIDTH)
                        .fillMaxSize()
                        .navigationBarsPadding()
                ) {
                    if (!isInternetAllowed) {
                        item {
                            JuneBanner(
                                icon = R.drawable.wifi_off_24px,
                                message = stringResource(R.string.internet_restricted_desc),
                                actionText = stringResource(R.string.enable),
                                onAction = { showInternetDialog = true }
                            )
                        }
                    }

                    item {
                        CompactUpdatesBar(
                            status = updateStatus,
                            availableUpdate = availableUpdate,
                            frequency = localFrequency,
                            onCheckNow = runQuickUpdateCheck,
                            onOpenFrequencySettings = { showFrequencySheet = true },
                            onUpdateClick = { selectedUpdateForSheet = it }
                        )
                    }

                    if (announcements.isNotEmpty()) {
                        item {
                            AnnouncementsCarousel(
                                announcements = announcements,
                                onActionClick = { announcement ->
                                    announcement.action?.let { action ->
                                        if (action.type == AnnouncementActionType.IN_APP_ROUTE) {
                                            requestDismiss()
                                        }
                                        handleAnnouncementAction(
                                            action = action,
                                            navigator = navigator,
                                            uriHandler = uriHandler,
                                            onOpenPlus = { plusSheetController.show() }
                                        )
                                    }
                                }
                            )
                        }
                    }

                    if (changelogs.isNotEmpty()) {
                        itemsIndexed(
                            items = changelogs,
                            key = { _, entry -> entry.version }
                        ) { index, entry ->
                            val isCurrent = remember(entry.version) {
                                VersionUtils.isSameVersion(BuildConfig.VERSION_NAME, entry.version)
                            }
                            val isExpanded = expandedVersions[entry.version] ?: (index == 0 || isCurrent)

                            VersionChangelogCard(
                                entry = entry,
                                isExpanded = isExpanded,
                                onToggleExpand = {
                                    expandedVersions[entry.version] = !isExpanded
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showFrequencySheet) {
        UpdateCheckFrequencyBottomSheet(
            selectedFrequency = localFrequency,
            onSelectFrequency = { newFreq ->
                localFrequency = newFreq
                scope.launch {
                    privacyPrefs.updateUpdateCheckFrequency(newFreq)
                }
                showFrequencySheet = false
            },
            onDismiss = { showFrequencySheet = false }
        )
    }

    if (showInternetDialog) {
        InternetAccessSheet(
            onDismissRequest = { showInternetDialog = false }
        )
    }

    selectedUpdateForSheet?.let { update ->
        UpdateBottomSheet(
            state = UpdateSheetState(
                updateInfo = Triple(update.versionName, update.changelog, update.downloadUrl)
            ),
            onDismissChecking = {},
            onDismissUpdateInfo = { selectedUpdateForSheet = null },
            onDismissNoUpdate = {},
            onDismissError = {},
            onDismissInternetDisabled = {}
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CompactUpdatesBar(
    status: UpdateStatus,
    availableUpdate: AvailableUpdate?,
    frequency: UpdateCheckFrequency,
    onCheckNow: () -> Unit,
    onOpenFrequencySettings: () -> Unit,
    onUpdateClick: (AvailableUpdate) -> Unit
) {
    val activeUpdate = (status as? UpdateStatus.UpdateAvailable)?.update ?: availableUpdate
    val isChecking = status is UpdateStatus.Checking
    val isPlayStoreUpdate = activeUpdate?.let {
        it.downloadUrl.startsWith("market:") || it.downloadUrl.contains("play.google.com")
    } ?: false

    val frequencyLabel = when (frequency) {
        UpdateCheckFrequency.MANUAL -> stringResource(R.string.manual)
        UpdateCheckFrequency.ON_LAUNCH -> stringResource(R.string.every_launch)
        UpdateCheckFrequency.DAILY -> stringResource(R.string.interval_daily)
        UpdateCheckFrequency.WEEKLY -> stringResource(R.string.interval_weekly)
    }

    val topContainerColor = if (activeUpdate != null && !isChecking) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }

    val topShape = RoundedCornerShape(
        topStart = 20.dp,
        topEnd = 20.dp,
        bottomStart = 4.dp,
        bottomEnd = 4.dp
    )
    val bottomShape = RoundedCornerShape(
        topStart = 4.dp,
        topEnd = 4.dp,
        bottomStart = 20.dp,
        bottomEnd = 20.dp
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Surface(
            shape = topShape,
            color = topContainerColor,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                    when {
                        isChecking -> {
                            CircularWavyProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        status is UpdateStatus.Error -> {
                            Icon(
                                painter = painterResource(R.drawable.warning_24px),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        activeUpdate != null -> {
                            Icon(
                                painter = painterResource(R.drawable.download_24px),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        status is UpdateStatus.UpToDate -> {
                            Icon(
                                painter = painterResource(R.drawable.check_circle_24px),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        else -> {
                            Icon(
                                painter = painterResource(R.drawable.sync_24px),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    val titleLine = when {
                        isChecking -> stringResource(R.string.checking_for_updates)
                        status is UpdateStatus.Error -> stringResource(R.string.update_check_failed)
                        activeUpdate != null -> if (isPlayStoreUpdate) {
                            stringResource(R.string.update_available)
                        } else {
                            "${activeUpdate.versionName} available"
                        }
                        status is UpdateStatus.UpToDate -> stringResource(R.string.up_to_date)
                        else -> "v${BuildConfig.VERSION_NAME}"
                    }

                    Text(
                        text = titleLine,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    when {
                        activeUpdate != null && !isChecking -> {
                            Button(
                                onClick = { onUpdateClick(activeUpdate) },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Text(
                                    text = "Update",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                        else -> {
                            FilledTonalButton(
                                onClick = onCheckNow,
                                enabled = !isChecking,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Text(
                                    text = stringResource(if (status is UpdateStatus.Error) R.string.action_retry else R.string.action_check),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
        }

        Spacer(modifier = Modifier.height(2.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(bottomShape)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .clickable(onClick = onOpenFrequencySettings)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.manage_history),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.auto_check),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = frequencyLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Icon(
                    painter = painterResource(R.drawable.chevron_right_24px),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun UpdateCheckFrequencyBottomSheet(
    selectedFrequency: UpdateCheckFrequency,
    onSelectFrequency: (UpdateCheckFrequency) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(
        UpdateCheckFrequency.MANUAL to stringResource(R.string.manual),
        UpdateCheckFrequency.ON_LAUNCH to stringResource(R.string.every_launch),
        UpdateCheckFrequency.DAILY to stringResource(R.string.interval_daily),
        UpdateCheckFrequency.WEEKLY to stringResource(R.string.interval_weekly)
    )

    JuneBottomSheet(
        onDismiss = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.auto_check),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))

            JuneConnectedList(
                spacing = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                options.forEachIndexed { index, (frequency, title) ->
                    JuneRadioTile(
                        selected = selectedFrequency == frequency,
                        title = title,
                        onClick = { onSelectFrequency(frequency) },
                        selectedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        unselectedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        index = index,
                        count = options.size
                    )
                }
            }
        }
    }
}
