package com.denser.june.presentation.screens.settings.screens.trash

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.denser.june.core.R
import com.denser.june.core.domain.model.enums.BinRetention

fun binRetentionLabel(context: Context, retention: BinRetention): String {
    val days = retention.days?.toInt()
    return if (days != null) {
        context.resources.getQuantityString(R.plurals.days_count, days, days)
    } else {
        context.getString(R.string.never)
    }
}

@Composable
fun binRetentionLabel(retention: BinRetention): String {
    val days = retention.days?.toInt()
    return if (days != null) {
        pluralStringResource(R.plurals.days_count, days, days)
    } else {
        stringResource(R.string.never)
    }
}

@Composable
fun binRetentionNoticeText(retention: BinRetention): String = when (retention) {
    BinRetention.THIRTY_DAYS -> stringResource(R.string.bin_retention_notice)
    BinRetention.NEVER -> stringResource(R.string.bin_retention_never_notice)
    else -> stringResource(R.string.bin_retention_days_notice, retention.days!!.toInt())
}

fun formatBinCardRemainingBadge(
    context: Context,
    deletedAt: Long?,
    retention: BinRetention,
    now: Long = System.currentTimeMillis()
): String? {
    val ts = deletedAt ?: return null
    val remaining = retention.remainingDays(ts, now) ?: return null
    return if (remaining <= 0) {
        context.getString(R.string.today)
    } else {
        context.getString(R.string.days_left, remaining)
    }
}

@Composable
fun binAutoDeleteMetadataText(
    deletedAt: Long?,
    retention: BinRetention,
    now: Long = System.currentTimeMillis()
): String {
    if (deletedAt == null || retention == BinRetention.NEVER) {
        return stringResource(R.string.never)
    }
    val remaining = retention.remainingDays(deletedAt, now) ?: return stringResource(R.string.never)
    return if (remaining <= 0) {
        stringResource(R.string.today)
    } else {
        pluralStringResource(R.plurals.in_days, remaining, remaining)
    }
}
