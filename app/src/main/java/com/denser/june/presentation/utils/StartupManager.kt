package com.denser.june.presentation.utils

import android.content.Context
import com.denser.june.core.domain.preferences.PrivacyPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class StartupManager(
    private val context: Context,
    private val privacyPrefs: PrivacyPreferences,
    private val updateManager: UpdateManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _pendingWhatsChanged = MutableStateFlow<VersionEntry?>(null)
    val pendingWhatsChanged: Flow<VersionEntry?> = _pendingWhatsChanged

    private val _pendingAnnouncements = MutableStateFlow<List<AnnouncementEntry>>(emptyList())
    val pendingAnnouncements: Flow<List<AnnouncementEntry>> = _pendingAnnouncements

    suspend fun checkStartupFlows() {
        val latestEntry = ChangelogParser.loadFromAssets(context).firstOrNull()

        if (latestEntry != null) {
            val lastShown = privacyPrefs.getLastChangelogShownFlow().first()
            if (lastShown != latestEntry.version) {
                _pendingWhatsChanged.value = latestEntry
            }
        }

        checkAnnouncements()

        scope.launch {
            updateManager.checkOnStartupIfDue()
        }
    }

    private suspend fun checkAnnouncements() {
        val matchingAnnouncements = try {
            val jsonString = context.assets.open("announcements.json").bufferedReader().use { it.readText() }
            parseAnnouncements(jsonString)
        } catch (_: Exception) {
            emptyList()
        }

        if (matchingAnnouncements.isNotEmpty()) {
            val dismissedIds = privacyPrefs.getDismissedAnnouncementIdsFlow().first()
            val unseen = matchingAnnouncements.filter { it.id !in dismissedIds }
            if (unseen.isNotEmpty()) {
                _pendingAnnouncements.value = unseen
            }
        }
    }

    suspend fun dismissWhatsChanged(version: String) {
        privacyPrefs.updateLastChangelogShown(version)
        _pendingWhatsChanged.value = null
    }

    suspend fun dismissAnnouncements(ids: Collection<String>) {
        privacyPrefs.addDismissedAnnouncementIds(ids)
        _pendingAnnouncements.value = emptyList()
    }

    suspend fun resetWhatsNewForTesting() {
        privacyPrefs.clearLastChangelogShown()
        privacyPrefs.clearDismissedAnnouncements()
    }
}
