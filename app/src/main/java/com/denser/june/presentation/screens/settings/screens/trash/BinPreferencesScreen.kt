package com.denser.june.presentation.screens.settings.screens.trash

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.denser.june.core.R
import com.denser.june.core.domain.model.enums.BinRetention
import com.denser.june.presentation.components.*
import com.denser.june.presentation.navigation.AppNavigator
import com.denser.june.presentation.screens.settings.components.SettingSection
import com.denser.june.presentation.screens.settings.components.SettingsItem
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BinPreferencesScreen() {
    val viewModel: BinPreferencesVM = koinViewModel()
    val navigator = koinInject<AppNavigator>()
    val activeRetention by viewModel.binRetention.collectAsStateWithLifecycle()
    val pendingConfirmation by viewModel.pendingConfirmation.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    JuneScaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            JuneTopAppBar(
                type = JuneAppBarType.Large,
                title = { Text(stringResource(R.string.bin_preferences)) },
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    JuneBackButton(onClick = { navigator.navigateBack() })
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 24.dp)
            ) {
                Text(
                    text = stringResource(R.string.bin_preferences_desc),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.size(24.dp))

            SettingSection(
                title = stringResource(R.string.auto_delete_after)
            ) {
                BinRetention.entries.forEach { option ->
                    val isSelected = activeRetention == option
                    val iconRes = if (option == BinRetention.NEVER) R.drawable.all_inclusive_24px else R.drawable.schedule_24px
                    SettingsItem(
                        title = binRetentionLabel(option),
                        selected = isSelected,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        leadingContent = {
                            Icon(
                                painter = painterResource(iconRes),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        },
                        trailingContent = {
                            RadioButton(
                                selected = isSelected,
                                onClick = { viewModel.onSelectRetention(option) }
                            )
                        },
                        onClick = { viewModel.onSelectRetention(option) }
                    )
                }
            }

            Spacer(modifier = Modifier.size(24.dp))

            Box(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .padding(16.dp)
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painter = painterResource(R.drawable.info_24px),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.important),
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = stringResource(R.string.bin_auto_delete_info),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(32.dp + padding.calculateBottomPadding()))
        }
    }

    pendingConfirmation?.let { pending ->
        val days = pending.targetRetention.days?.toInt() ?: 0
        JuneActionSheet(
            onDismiss = { viewModel.dismissConfirmation() },
            onConfirm = { viewModel.confirmRetentionChange() },
            title = stringResource(R.string.permanently_delete),
            description = pluralStringResource(
                R.plurals.bin_shorten_confirm_desc,
                pending.expiredCount,
                pending.expiredCount,
                days
            ),
            confirmButtonText = stringResource(R.string.action_delete),
            isDestructive = true,
            icon = R.drawable.delete_forever_24px
        )
    }
}
