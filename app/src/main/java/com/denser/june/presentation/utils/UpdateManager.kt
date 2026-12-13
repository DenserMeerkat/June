package com.denser.june.presentation.utils

import android.content.Context
import com.denser.june.core.domain.model.enums.UpdateCheckFrequency
import com.denser.june.core.domain.preferences.CachedUpdate
import com.denser.june.core.domain.preferences.PrivacyPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

data class AvailableUpdate(
    val versionName: String,
    val changelog: String,
    val downloadUrl: String
)

sealed interface UpdateStatus {
    data object Idle : UpdateStatus
    data object Checking : UpdateStatus
    data object UpToDate : UpdateStatus
    data class UpdateAvailable(val update: AvailableUpdate) : UpdateStatus
    data object InternetDisabled : UpdateStatus
    data class Error(val message: String) : UpdateStatus
}

class UpdateManager(
    private val context: Context,
    private val updateChecker: UpdateChecker,
    private val privacyPrefs: PrivacyPreferences
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val startupCheckAttempted = AtomicBoolean(false)
    private val pendingResultCallbacks = mutableListOf<(UpdateStatus) -> Unit>()

    private val _status = MutableStateFlow<UpdateStatus>(UpdateStatus.Idle)
    val status: StateFlow<UpdateStatus> = _status.asStateFlow()

    private val _availableUpdate = MutableStateFlow<AvailableUpdate?>(null)
    val availableUpdate: StateFlow<AvailableUpdate?> = _availableUpdate.asStateFlow()

    val hasUpdateAvailable: StateFlow<Boolean> = _availableUpdate
        .map { it != null }
        .stateIn(scope, SharingStarted.Eagerly, false)

    init {
        scope.launch {
            val cached = privacyPrefs.getCachedUpdateFlow().first()
            if (cached != null) {
                if (!VersionUtils.isCachedUpdateNewer(cached.versionName)) {
                    privacyPrefs.updateCachedUpdate(null)
                } else if (_availableUpdate.value == null) {
                    _availableUpdate.value = AvailableUpdate(
                        versionName = cached.versionName,
                        changelog = cached.changelog,
                        downloadUrl = cached.downloadUrl
                    )
                }
            }
        }
    }

    fun clearAvailableUpdate() {
        _availableUpdate.value = null
        _status.value = UpdateStatus.Idle
        scope.launch {
            privacyPrefs.updateCachedUpdate(null)
        }
    }

    fun clearInternetDisabled() {
        if (_status.value is UpdateStatus.InternetDisabled) {
            _status.value = _availableUpdate.value?.let { UpdateStatus.UpdateAvailable(it) } ?: UpdateStatus.Idle
        }
    }

    companion object {
        internal fun shouldRunStartupCheck(
            frequency: UpdateCheckFrequency,
            isInternetAllowed: Boolean,
            lastCheckTime: Long,
            now: Long
        ): Boolean {
            if (frequency == UpdateCheckFrequency.MANUAL) return false
            if (!isInternetAllowed) return false
            if (frequency == UpdateCheckFrequency.ON_LAUNCH) return true
            return now - lastCheckTime >= frequency.intervalMillis
        }
    }

    suspend fun checkOnStartupIfDue() {
        if (!startupCheckAttempted.compareAndSet(false, true)) return

        val frequency = privacyPrefs.getUpdateCheckFrequencyFlow().first()
        val isInternetAllowed = privacyPrefs.getIsInternetAllowedFlow().first()
        val lastCheckTime = privacyPrefs.getLastUpdateCheckTimeFlow().first()
        val now = System.currentTimeMillis()
        if (!shouldRunStartupCheck(frequency, isInternetAllowed, lastCheckTime, now)) {
            return
        }

        withContext(Dispatchers.Main.immediate) {
            if (_status.value is UpdateStatus.Checking) return@withContext
            performCheck(isAutomatic = true)
        }
    }

    fun checkNow(onResult: ((UpdateStatus) -> Unit)? = null) {
        scope.launch {
            onResult?.let { pendingResultCallbacks.add(it) }
            if (_status.value is UpdateStatus.Checking) return@launch
            performCheck(isAutomatic = false)
        }
    }

    private fun deliverResult(status: UpdateStatus) {
        if (pendingResultCallbacks.isEmpty()) return
        val callbacks = pendingResultCallbacks.toList()
        pendingResultCallbacks.clear()
        callbacks.forEach { it(status) }
    }

    private fun performCheck(isAutomatic: Boolean) {
        if (!isAutomatic) {
            _status.value = UpdateStatus.Checking
        }

        updateChecker.checkForUpdates(
            context = context,
            onUpdateAvailable = { versionName, changelog, downloadUrl ->
                scope.launch {
                    val update = AvailableUpdate(
                        versionName = versionName,
                        changelog = changelog,
                        downloadUrl = downloadUrl
                    )
                    _availableUpdate.value = update
                    val resultStatus = UpdateStatus.UpdateAvailable(update)
                    _status.value = resultStatus
                    if (!isAutomatic) {
                        deliverResult(resultStatus)
                    }
                    privacyPrefs.updateLastUpdateCheckTime(System.currentTimeMillis())
                    privacyPrefs.updateCachedUpdate(
                        CachedUpdate(
                            versionName = versionName,
                            changelog = changelog,
                            downloadUrl = downloadUrl
                        )
                    )
                }
            },
            onNoUpdate = {
                scope.launch {
                    _availableUpdate.value = null
                    _status.value = UpdateStatus.UpToDate
                    if (!isAutomatic) {
                        deliverResult(UpdateStatus.UpToDate)
                    }
                    privacyPrefs.updateLastUpdateCheckTime(System.currentTimeMillis())
                    privacyPrefs.updateCachedUpdate(null)
                }
            },
            onError = { throwable ->
                if (isAutomatic) {
                    return@checkForUpdates
                }

                scope.launch {
                    val resultStatus = when (throwable) {
                        is InternetDisabledException -> UpdateStatus.InternetDisabled
                        else -> UpdateStatus.Error(throwable.message ?: "An unknown error occurred")
                    }
                    _status.value = resultStatus
                    deliverResult(resultStatus)
                }
            }
        )
    }
}
