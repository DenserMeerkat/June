package com.denser.june.presentation.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.denser.june.core.R
import com.denser.june.core.domain.preferences.PrivacyPreferences
import com.denser.june.presentation.components.overlay.JuneBottomSheet
import com.denser.june.presentation.theme.LocalInternetAllowed
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
fun InternetAccessSheet(
    onDismissRequest: () -> Unit,
) {
    val privacyPreferences = koinInject<PrivacyPreferences>()
    val isInternetAllowed by privacyPreferences.getIsInternetAllowedFlow()
        .collectAsStateWithLifecycle(initialValue = LocalInternetAllowed.current)
    val scope = rememberCoroutineScope()

    JuneBottomSheet(
        onDismiss = onDismissRequest,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                painter = painterResource(
                    if (isInternetAllowed) R.drawable.wifi_24px else R.drawable.wifi_off_24px
                ),
                contentDescription = null,
                tint = if (isInternetAllowed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(48.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.internet_access_disabled),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(20.dp))
            JuneSwitchTile(
                title = stringResource(R.string.internet_access),
                iconRes = R.drawable.wifi_24px,
                checked = isInternetAllowed,
                onCheckedChange = { allowed ->
                    scope.launch { privacyPreferences.updateIsInternetAllowed(allowed) }
                },
                shape = RoundedCornerShape(20.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            )
            Spacer(modifier = Modifier.height(24.dp))
            JuneFloatingActionBar(
                modifier = Modifier.wrapContentWidth()
            ) {
                JuneFloatingAction(
                    label = stringResource(R.string.action_done),
                    onClick = { dismiss() },
                    selected = null
                )
            }
        }
    }
}

@Composable
fun InternetRestrictedIndicator(
    modifier: Modifier = Modifier,
    title: String = stringResource(R.string.internet_access_disabled),
    description: String = stringResource(R.string.internet_restricted_desc)
) {
    var showDialog by remember { mutableStateOf(false) }

    if (showDialog) {
        InternetAccessSheet(
            onDismissRequest = { showDialog = false }
        )
    }

    Column(
        modifier = modifier.padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.wifi_off_24px),
            contentDescription = null,
            modifier = Modifier.size(32.dp),
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = { showDialog = true }
        ) {
            Text(stringResource(R.string.enable))
        }
    }
}

@Composable
fun InternetRestrictedBanner(
    modifier: Modifier = Modifier,
    description: String = stringResource(R.string.internet_access_disabled)
) {
    var showDialog by remember { mutableStateOf(false) }

    if (showDialog) {
        InternetAccessSheet(
            onDismissRequest = { showDialog = false }
        )
    }

    JuneBanner(
        icon = R.drawable.wifi_off_24px,
        message = description,
        actionIcon = R.drawable.settings_b_roll_24px,
        actionContentDescription = stringResource(R.string.label_settings),
        onAction = { showDialog = true },
        onClick = { showDialog = true },
        modifier = modifier
    )
}
