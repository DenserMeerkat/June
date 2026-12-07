package com.denser.june.presentation.components.tags

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.denser.june.core.R
import com.denser.june.presentation.components.JuneDropdownMenu
import com.denser.june.presentation.components.JuneDropdownMenuItem

@Composable
fun ColumnScope.TagActionMenuItems(
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    JuneDropdownMenuItem(
        text = { Text(stringResource(R.string.action_edit)) },
        leadingIcon = {
            Icon(
                painter = painterResource(R.drawable.edit_24px),
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
        },
        onClick = {
            onDismiss()
            onEdit()
        }
    )
    JuneDropdownMenuItem(
        text = {
            Text(
                text = stringResource(R.string.action_delete),
                color = MaterialTheme.colorScheme.error
            )
        },
        leadingIcon = {
            Icon(
                painter = painterResource(R.drawable.delete_24px),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.error
            )
        },
        onClick = {
            onDismiss()
            onDelete()
        }
    )
}

@Composable
fun TagActionsDropdownMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    JuneDropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss
    ) {
        TagActionMenuItems(
            onDismiss = onDismiss,
            onEdit = onEdit,
            onDelete = onDelete
        )
    }
}
