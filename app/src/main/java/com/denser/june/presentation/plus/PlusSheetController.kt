package com.denser.june.presentation.plus

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

val LocalIsPlus = compositionLocalOf { false }
val LocalPlusSheetController = compositionLocalOf<PlusSheetController> {
    error("No PlusSheetController provided")
}

@Stable
class PlusSheetController {
    var isVisible by mutableStateOf(false)
        private set

    private var pendingUnlockCallback: (() -> Unit)? = null
    private var pendingDismissCallback: (() -> Unit)? = null

    fun show(
        onPlusUnlocked: (() -> Unit)? = null,
        onDismiss: (() -> Unit)? = null
    ) {
        pendingUnlockCallback = onPlusUnlocked
        pendingDismissCallback = onDismiss
        isVisible = true
    }

    fun dismiss(isUnlocked: Boolean = false) {
        val unlockCallback = pendingUnlockCallback
        val dismissCallback = pendingDismissCallback
        isVisible = false
        pendingUnlockCallback = null
        pendingDismissCallback = null
        if (isUnlocked) {
            unlockCallback?.invoke()
        } else {
            dismissCallback?.invoke()
        }
    }

    fun onPlusUnlockedSuccess() {
        dismiss(isUnlocked = true)
    }
}

@Composable
fun rememberPlusSheetController(): PlusSheetController {
    return remember { PlusSheetController() }
}
