package com.denser.june.presentation.navigation

import androidx.compose.runtime.*
import com.denser.june.presentation.screens.editor.EditorVM
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

@Stable
class EditorSwitchCoordinator(
    private val scope: CoroutineScope
) {
    var activeEditorVM: EditorVM? by mutableStateOf(null)
        private set

    var activeJournalId: String? by mutableStateOf(null)

    var pendingSwitchRoute: Route.Editor? by mutableStateOf(null)
        private set

    var showUnsavedSwitchPrompt: Boolean by mutableStateOf(false)
        private set

    var focusNextEditor: Boolean = false

    private val _focusRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val focusRequests = _focusRequests.asSharedFlow()

    private var pendingExecuteSwitch: ((Route.Editor?) -> Unit)? = null
    private var switchJob: Job? = null

    fun setActiveEditor(vm: EditorVM?) {
        activeEditorVM = vm
        if (vm == null) {
            activeJournalId = null
        }
    }

    fun requestFocus() {
        _focusRequests.tryEmit(Unit)
    }

    fun consumeFocusNextEditor(): Boolean {
        val shouldFocus = focusNextEditor
        focusNextEditor = false
        return shouldFocus
    }

    fun isActiveEditorPristineBlank(): Boolean =
        activeEditorVM?.state?.value?.isPristineBlank == true

    fun isActiveEditorDirtyOrSaved(): Boolean {
        val state = activeEditorVM?.state?.value ?: return false
        return state.journalId != null || state.isDirty
    }

    fun requestSwitchOrClose(
        target: Route.Editor?,
        onAlreadyOpen: () -> Unit = {},
        onExecuteSwitch: (Route.Editor?) -> Unit
    ) {
        if (target != null && target.journalId != null && target.journalId == activeJournalId) {
            onAlreadyOpen()
            return
        }

        val vm = activeEditorVM
        if (vm == null) {
            onExecuteSwitch(target)
            return
        }

        val currentState = vm.state.value
        if (!currentState.isDraft && currentState.isDirty) {
            pendingSwitchRoute = target
            pendingExecuteSwitch = onExecuteSwitch
            showUnsavedSwitchPrompt = true
            return
        }

        switchJob?.cancel()
        if (currentState.isDraft && currentState.isDirty) {
            switchJob = scope.launch {
                vm.flushDraftAndWait()
                onExecuteSwitch(target)
            }
        } else {
            switchJob = null
            onExecuteSwitch(target)
        }
    }

    fun completePendingSwitch() {
        val target = pendingSwitchRoute
        val execute = pendingExecuteSwitch
        showUnsavedSwitchPrompt = false
        pendingSwitchRoute = null
        pendingExecuteSwitch = null
        execute?.invoke(target)
    }

    fun cancelPendingSwitch() {
        showUnsavedSwitchPrompt = false
        pendingSwitchRoute = null
        pendingExecuteSwitch = null
    }
}

val LocalEditorSwitchCoordinator = compositionLocalOf<EditorSwitchCoordinator?> { null }
