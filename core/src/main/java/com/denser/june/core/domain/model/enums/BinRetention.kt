package com.denser.june.core.domain.model.enums

import java.util.concurrent.TimeUnit

enum class BinRetention(val days: Long?) {
    SEVEN_DAYS(7L),
    THIRTY_DAYS(30L),
    NINETY_DAYS(90L),
    NEVER(null);

    val retentionMillis: Long?
        get() = days?.let { TimeUnit.DAYS.toMillis(it) }

    fun cutoffTimestamp(now: Long = System.currentTimeMillis()): Long? =
        retentionMillis?.let { now - it }

    fun remainingDays(deletedAt: Long, now: Long = System.currentTimeMillis()): Int? {
        val totalMillis = retentionMillis ?: return null
        val remainingMillis = (deletedAt + totalMillis) - now
        if (remainingMillis <= 0L) return 0
        val dayMillis = TimeUnit.DAYS.toMillis(1L)
        return ((remainingMillis + dayMillis - 1L) / dayMillis).toInt()
    }

    companion object {
        fun fromName(name: String?): BinRetention {
            return entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: THIRTY_DAYS
        }
    }
}
