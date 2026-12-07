package com.denser.june.presentation.components.font

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.denser.june.core.R
import com.denser.june.core.domain.model.enums.Fonts
import com.denser.june.core.utils.FontUtils
import com.denser.june.presentation.components.JuneRadioTile
import com.denser.june.presentation.components.JuneRadioTilePosition
import com.denser.june.presentation.components.plus.PlusBadge
import com.denser.june.presentation.components.plus.PlusFeatureSwitchTile
import com.denser.june.presentation.components.InternetRestrictedBanner
import com.denser.june.presentation.plus.LocalIsPlus
import com.denser.june.presentation.theme.LocalInternetAllowed
import com.denser.june.presentation.theme.SYSTEM_FONT_NAME
import com.denser.june.presentation.theme.getAppFontFamily
import com.denser.june.presentation.theme.googleFontsMetadata

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FontListTab(
    modifier: Modifier = Modifier,
    selectedFontName: String?,
    onFontSelect: (String?) -> Unit,
    showAppDefault: Boolean = false,
    bottomPadding: Dp = 0.dp
) {
    val bundledFonts = remember { Fonts.entries }
    val allFontNames = remember {
        listOf(SYSTEM_FONT_NAME) + bundledFonts.map { it.fullName } + googleFontsMetadata.map { it.name }
    }

    val isPlus = LocalIsPlus.current
    val isInternetAllowed = LocalInternetAllowed.current
    val isJournalFontActive = selectedFontName != null
    val fontsEnabled = !showAppDefault || isJournalFontActive

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            top = 8.dp,
            end = 16.dp,
            bottom = 8.dp + bottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (!isInternetAllowed) {
            item(key = "__internet_restricted_banner__") {
                InternetRestrictedBanner(
                    description = stringResource(R.string.internet_maybe_required),
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
        }
        if (showAppDefault) {
            item(key = "__app_font_switch__") {
                PlusFeatureSwitchTile(
                    title = if (isJournalFontActive) {
                        stringResource(R.string.custom_font)
                    } else {
                        stringResource(R.string.default_font)
                    },
                    checked = isJournalFontActive,
                    onCheckedChange = { checked ->
                        if (checked) {
                            onFontSelect(Fonts.GOOGLE_SANS_FLEX.fullName)
                        } else {
                            onFontSelect(null)
                        }
                    },
                    showPlusLeading = !isPlus,
                    defaultStartPadding = 20.dp,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
        }

        itemsIndexed(allFontNames, key = { _, name -> name }) { index, name ->
            val fontFamily = getAppFontFamily(name)
            val isVariableFont = remember(name) {
                FontUtils.isVariableFont(name)
            }

            val isProFont = remember(name) {
                name == Fonts.RECURSIVE.fullName || name == Fonts.SHANTELL_SANS.fullName
            }

            JuneRadioTile(
                selected = fontsEnabled && name == selectedFontName,
                enabled = fontsEnabled,
                title = name,
                index = index,
                count = allFontNames.size,
                prefixContent = if (isProFont && !isPlus) {
                    {
                        PlusBadge(
                            size = 20.dp,
                            iconSize = 12.dp
                        )
                    }
                } else null,
                badge = null,
                badgeContent = if (isVariableFont) {
                    {
                        Icon(
                            painter = painterResource(R.drawable.tune_24px),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                alpha = if (fontsEnabled) 0.7f else 0.38f
                            )
                        )
                    }
                } else null,
                titleTextStyle = TextStyle(
                    fontFamily = fontFamily,
                    fontSize = 16.sp
                ),
                radioPosition = JuneRadioTilePosition.Trailing,
                onClick = { onFontSelect(name) }
            )
        }
    }
}
