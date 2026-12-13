package com.denser.june.core.domain.model

import com.denser.june.core.domain.model.enums.BinRetention
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.concurrent.TimeUnit

class BinRetentionTest {

    private val dayMillis = TimeUnit.DAYS.toMillis(1L)

    @Test
    fun `fromName resolves known options case-insensitively and defaults to 30 days`() {
        assertEquals(BinRetention.SEVEN_DAYS, BinRetention.fromName("SEVEN_DAYS"))
        assertEquals(BinRetention.SEVEN_DAYS, BinRetention.fromName("seven_days"))
        assertEquals(BinRetention.THIRTY_DAYS, BinRetention.fromName("THIRTY_DAYS"))
        assertEquals(BinRetention.NINETY_DAYS, BinRetention.fromName("ninety_days"))
        assertEquals(BinRetention.NEVER, BinRetention.fromName("NEVER"))
        assertEquals(BinRetention.THIRTY_DAYS, BinRetention.fromName(null))
        assertEquals(BinRetention.THIRTY_DAYS, BinRetention.fromName("UNKNOWN"))
    }

    @Test
    fun `cutoffTimestamp computes expected thresholds and null for NEVER`() {
        val now = 100L * dayMillis
        assertEquals(now - 7L * dayMillis, BinRetention.SEVEN_DAYS.cutoffTimestamp(now))
        assertEquals(now - 30L * dayMillis, BinRetention.THIRTY_DAYS.cutoffTimestamp(now))
        assertEquals(now - 90L * dayMillis, BinRetention.NINETY_DAYS.cutoffTimestamp(now))
        assertNull(BinRetention.NEVER.cutoffTimestamp(now))
    }

    @Test
    fun `remainingDays rounds up partial days and returns zero when expired`() {
        val deletedAt = 100L * dayMillis
        val retention = BinRetention.THIRTY_DAYS

        // Immediately after soft-delete -> 30 days remaining
        assertEquals(30, retention.remainingDays(deletedAt, now = deletedAt))
        // 1 hour after soft-delete -> still 30 days remaining
        assertEquals(30, retention.remainingDays(deletedAt, now = deletedAt + TimeUnit.HOURS.toMillis(1)))
        // 29 days + 12 hours after soft-delete -> 1 day remaining
        assertEquals(1, retention.remainingDays(deletedAt, now = deletedAt + 29L * dayMillis + TimeUnit.HOURS.toMillis(12)))
        // Exactly at 30 days -> 0 (deletes today / expired)
        assertEquals(0, retention.remainingDays(deletedAt, now = deletedAt + 30L * dayMillis))
        // Past 30 days -> 0
        assertEquals(0, retention.remainingDays(deletedAt, now = deletedAt + 35L * dayMillis))
        // NEVER -> null
        assertNull(BinRetention.NEVER.remainingDays(deletedAt, now = deletedAt + 500L * dayMillis))
    }
}
