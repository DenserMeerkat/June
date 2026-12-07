package com.denser.june.presentation.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.denser.june.core.R

enum class JuneAppBarType {
    Small,
    CenterAligned,
    Medium,
    Large
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JuneTopAppBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    type: JuneAppBarType = JuneAppBarType.Small,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    colors: TopAppBarColors = TopAppBarDefaults.topAppBarColors(
        containerColor = MaterialTheme.colorScheme.surface,
        scrolledContainerColor = MaterialTheme.colorScheme.surface
    ),
    scrollBehavior: TopAppBarScrollBehavior? = null,
    windowInsets: WindowInsets = TopAppBarDefaults.windowInsets.add(
        WindowInsets(left = 8.dp, right = 8.dp)
    ),
    titleMaxWidth: Dp? = null,
) {
    val constrainedTitle: @Composable () -> Unit = if (titleMaxWidth != null) {
        {
            Box(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .widthIn(max = titleMaxWidth)
                        .fillMaxWidth()
                        .align(Alignment.Center)
                ) {
                    title()
                }
            }
        }
    } else {
        title
    }

    when (type) {
        JuneAppBarType.Small -> {
            TopAppBar(
                title = constrainedTitle,
                navigationIcon = navigationIcon,
                actions = actions,
                colors = colors,
                scrollBehavior = scrollBehavior,
                windowInsets = windowInsets,
                modifier = modifier
            )
        }

        JuneAppBarType.CenterAligned -> {
            CenterAlignedTopAppBar(
                title = title,
                navigationIcon = navigationIcon,
                actions = actions,
                colors = colors,
                scrollBehavior = scrollBehavior,
                windowInsets = windowInsets,
                modifier = modifier
            )
        }

        JuneAppBarType.Medium -> {
            MediumTopAppBar(
                title = constrainedTitle,
                navigationIcon = navigationIcon,
                actions = actions,
                colors = colors,
                scrollBehavior = scrollBehavior,
                windowInsets = windowInsets,
                modifier = modifier
            )
        }

        JuneAppBarType.Large -> {
            LargeTopAppBar(
                title = constrainedTitle,
                navigationIcon = navigationIcon,
                actions = actions,
                colors = colors,
                scrollBehavior = scrollBehavior,
                windowInsets = windowInsets,
                modifier = modifier
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JuneTooltip(
    text: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
        tooltip = { PlainTooltip { Text(text) } },
        state = rememberTooltipState(),
        modifier = modifier,
        content = content
    )
}

@Composable
fun JuneBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    colors: IconButtonColors = IconButtonDefaults.filledIconButtonColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
    ),
    contentDescription: String = stringResource(R.string.action_back)
) {
    JuneTooltip(text = contentDescription, modifier = modifier) {
        FilledIconButton(
            onClick = onClick,
            colors = colors
        ) {
            Icon(
                painter = painterResource(R.drawable.arrow_back_24px),
                contentDescription = contentDescription
            )
        }
    }
}

@Composable
fun JuneCloseButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    colors: IconButtonColors = IconButtonDefaults.filledIconButtonColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
    ),
    contentDescription: String = stringResource(R.string.action_close)
) {
    JuneTooltip(text = contentDescription, modifier = modifier) {
        FilledIconButton(
            onClick = onClick,
            colors = colors
        ) {
            Icon(
                painter = painterResource(R.drawable.close_24px),
                contentDescription = contentDescription
            )
        }
    }
}

@Composable
fun JuneMoreOptionsButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    colors: IconButtonColors = IconButtonDefaults.filledIconButtonColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
    ),
    contentDescription: String = stringResource(R.string.options)
) {
    JuneTooltip(text = contentDescription, modifier = modifier) {
        FilledIconButton(
            onClick = onClick,
            shape = RoundedCornerShape(percent = 50),
            colors = colors,
            modifier = Modifier
                .width(32.dp)
                .height(40.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.more_vert_24px),
                contentDescription = contentDescription,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun JuneTopBarConfirmButton(
    @DrawableRes iconRes: Int,
    @StringRes labelRes: Int,
    isPrimary: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val content: @Composable RowScope.() -> Unit = {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(stringResource(labelRes))
    }

    if (isPrimary) {
        Button(
            onClick = onClick,
            enabled = enabled,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
            modifier = modifier.padding(end = 8.dp),
            content = content
        )
    } else {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
            modifier = modifier.padding(end = 8.dp),
            content = content
        )
    }
}