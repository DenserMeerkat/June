package com.denser.june.presentation.utils

import android.content.Context
import com.denser.june.BuildConfig
import com.denser.june.core.domain.preferences.PrivacyPreferences
import com.denser.june.core.utils.Constants
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class InternetDisabledException : Exception("Internet access is disabled in the app settings.")
class DebugUpdateUnavailableException : Exception("In-app updates are not available in debug builds. The Google Play Store requires a published release version matching this application ID to check for updates.")

interface UpdateChecker {
    fun checkForUpdates(
        context: Context,
        onUpdateAvailable: (versionName: String, changelog: String, downloadUrl: String) -> Unit,
        onNoUpdate: () -> Unit,
        onError: (Throwable) -> Unit
    )
}

class MockableUpdateChecker(
    private val delegate: UpdateChecker,
    private val privacyPreferences: PrivacyPreferences
) : UpdateChecker {

    override fun checkForUpdates(
        context: Context,
        onUpdateAvailable: (versionName: String, changelog: String, downloadUrl: String) -> Unit,
        onNoUpdate: () -> Unit,
        onError: (Throwable) -> Unit
    ) {
        CoroutineScope(Dispatchers.IO).launch {
            val simulateUpdate = privacyPreferences.getSimulateUpdateEnabledFlow().first()
            if (!simulateUpdate) {
                delegate.checkForUpdates(context, onUpdateAvailable, onNoUpdate, onError)
                return@launch
            }

            val isInternetAllowed = privacyPreferences.getIsInternetAllowedFlow().first()
            if (!isInternetAllowed) {
                launch(Dispatchers.Main) {
                    onError(InternetDisabledException())
                }
                return@launch
            }

            delay(600L)

            launch(Dispatchers.Main) {
                if (BuildConfig.FLAVOR == "play") {
                    onUpdateAvailable(
                        "9.9.9",
                        "A new version is available on the Google Play Store.",
                        "market://details?id=${context.packageName}"
                    )
                } else {
                    onUpdateAvailable(
                        "v9.9.9",
                        "- Simulated GitHub release for UI debugging.\n- Preview update badges, release notes, and download flow.",
                        Constants.GITHUB_URL
                    )
                }
            }
        }
    }
}
