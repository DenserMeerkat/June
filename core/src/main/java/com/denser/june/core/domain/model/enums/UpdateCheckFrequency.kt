package com.denser.june.core.domain.model.enums

import java.util.concurrent.TimeUnit

enum class UpdateCheckFrequency(val intervalMillis: Long) {
    MANUAL(-1L),
    ON_LAUNCH(0L),
    DAILY(TimeUnit.DAYS.toMillis(1L)),
    WEEKLY(TimeUnit.DAYS.toMillis(7L));

    companion object {
        fun fromName(name: String?): UpdateCheckFrequency {
            return entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: DAILY
        }
    }
}
