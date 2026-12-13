package com.denser.june

import com.denser.june.core.domain.model.enums.UpdateCheckFrequency
import com.denser.june.presentation.utils.ChangelogParser
import com.denser.june.presentation.utils.UpdateManager
import com.denser.june.presentation.utils.VersionReleaseType
import com.denser.june.presentation.utils.VersionUtils
import com.denser.june.presentation.utils.parseAnnouncements
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import java.util.concurrent.TimeUnit

class ChangelogAndUpdateUtilsTest {

    @Test
    fun classifyReleaseType_identifiesMajorMinorPatchAndBeta() {
        assertEquals(VersionReleaseType.MAJOR, VersionUtils.classifyReleaseType("v2.0.0"))
        assertEquals(VersionReleaseType.MAJOR, VersionUtils.classifyReleaseType("v1.0.0"))
        assertEquals(VersionReleaseType.MINOR, VersionUtils.classifyReleaseType("v2.3.0"))
        assertEquals(VersionReleaseType.MINOR, VersionUtils.classifyReleaseType("v0.9.0"))
        assertEquals(VersionReleaseType.PATCH, VersionUtils.classifyReleaseType("v2.2.2"))
        assertEquals(VersionReleaseType.PATCH, VersionUtils.classifyReleaseType("v1.0.1"))
        assertEquals(VersionReleaseType.BETA, VersionUtils.classifyReleaseType("v1.0.0-beta04"))
        assertEquals(VersionReleaseType.BETA, VersionUtils.classifyReleaseType("v0.1.0-beta"))
    }

    @Test
    fun versionMatching_handlesFlavorAndBuildSuffixes() {
        assertTrue(VersionUtils.isSameVersion("2.3.0-dev", "v2.3.0"))
        assertTrue(VersionUtils.isSameVersion("2.3.0-play-dev", "v2.3.0"))
        assertTrue(VersionUtils.isSameVersion("2.3.0-play", "v2.3.0"))
        assertTrue(VersionUtils.isSameVersion("2.3.0-beta", "v2.3.0"))
        assertFalse(VersionUtils.isSameVersion("2.2.2", "v2.3.0"))
    }

    @Test
    fun isNewerVersion_comparesSemanticVersionsCorrectly() {
        assertTrue(VersionUtils.isNewerVersion("2.3.0", "v2.3.1"))
        assertTrue(VersionUtils.isNewerVersion("2.3.0", "v2.4.0"))
        assertTrue(VersionUtils.isNewerVersion("2.3.0", "v3.0.0"))
        assertTrue(VersionUtils.isNewerVersion("1.0.0-beta04", "v1.0.0"))
        assertFalse(VersionUtils.isNewerVersion("2.3.0", "v2.3.0"))
        assertFalse(VersionUtils.isNewerVersion("2.3.0", "v2.2.2"))
        assertFalse(
            VersionUtils.isNewerVersion(
                VersionUtils.normalizeInstalledVersion("2.3.0-dev"),
                "v2.3.0"
            )
        )
    }

    @Test
    fun formatReleaseDate_formatsIsoDate() {
        val formatted = VersionUtils.formatReleaseDate("2026-12-08", Locale.US)
        assertNotNull(formatted)
        assertTrue(formatted!!.contains("2026"))
        assertTrue(formatted.contains("8"))
    }

    @Test
    fun updateCheckFrequency_defaultsToDaily() {
        assertEquals(UpdateCheckFrequency.DAILY, UpdateCheckFrequency.fromName(null))
        assertEquals(UpdateCheckFrequency.DAILY, UpdateCheckFrequency.fromName("unknown"))
        assertEquals(UpdateCheckFrequency.WEEKLY, UpdateCheckFrequency.fromName("weekly"))
        assertEquals(UpdateCheckFrequency.MANUAL, UpdateCheckFrequency.fromName("MANUAL"))
    }

    @Test
    fun isCachedUpdateNewer_handlesSemverAndVersionCode() {
        assertTrue(VersionUtils.isCachedUpdateNewer("v9.9.9", "2.3.0-dev", 203000))
        assertFalse(VersionUtils.isCachedUpdateNewer("v2.3.0", "2.3.0-dev", 203000))
        assertFalse(VersionUtils.isCachedUpdateNewer("v2.2.2", "2.3.0-dev", 203000))
        assertTrue(VersionUtils.isCachedUpdateNewer("204000", "2.3.0-play", 203000))
        assertFalse(VersionUtils.isCachedUpdateNewer("203000", "2.3.0-play", 203000))
        assertFalse(VersionUtils.isCachedUpdateNewer("202000", "2.3.0-play", 203000))
    }

    @Test
    fun shouldRunStartupCheck_respectsFrequencyInternetAndIntervals() {
        val oneDayMs = TimeUnit.DAYS.toMillis(1L)
        val oneWeekMs = TimeUnit.DAYS.toMillis(7L)
        val now = 1_700_000_000_000L

        assertFalse(
            UpdateManager.shouldRunStartupCheck(
                frequency = UpdateCheckFrequency.MANUAL,
                isInternetAllowed = true,
                lastCheckTime = 0L,
                now = now
            )
        )
        assertFalse(
            UpdateManager.shouldRunStartupCheck(
                frequency = UpdateCheckFrequency.ON_LAUNCH,
                isInternetAllowed = false,
                lastCheckTime = 0L,
                now = now
            )
        )
        assertTrue(
            UpdateManager.shouldRunStartupCheck(
                frequency = UpdateCheckFrequency.ON_LAUNCH,
                isInternetAllowed = true,
                lastCheckTime = now,
                now = now
            )
        )
        assertTrue(
            UpdateManager.shouldRunStartupCheck(
                frequency = UpdateCheckFrequency.DAILY,
                isInternetAllowed = true,
                lastCheckTime = 0L,
                now = now
            )
        )
        assertFalse(
            UpdateManager.shouldRunStartupCheck(
                frequency = UpdateCheckFrequency.DAILY,
                isInternetAllowed = true,
                lastCheckTime = now - (oneDayMs - 60_000L),
                now = now
            )
        )
        assertTrue(
            UpdateManager.shouldRunStartupCheck(
                frequency = UpdateCheckFrequency.DAILY,
                isInternetAllowed = true,
                lastCheckTime = now - oneDayMs,
                now = now
            )
        )
        assertFalse(
            UpdateManager.shouldRunStartupCheck(
                frequency = UpdateCheckFrequency.WEEKLY,
                isInternetAllowed = true,
                lastCheckTime = now - (oneWeekMs - 60_000L),
                now = now
            )
        )
        assertTrue(
            UpdateManager.shouldRunStartupCheck(
                frequency = UpdateCheckFrequency.WEEKLY,
                isInternetAllowed = true,
                lastCheckTime = now - oneWeekMs,
                now = now
            )
        )
    }
}
