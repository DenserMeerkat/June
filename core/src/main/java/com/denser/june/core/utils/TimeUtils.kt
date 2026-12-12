package com.denser.june.core.utils

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

private val formatterCache = ConcurrentHashMap<Pair<String, Locale>, DateTimeFormatter>()

private fun cachedFormatter(pattern: String): DateTimeFormatter {
    val locale = Locale.getDefault()
    return formatterCache.getOrPut(pattern to locale) {
        DateTimeFormatter.ofPattern(pattern, locale)
    }
}

private fun Long.formatWith(pattern: String): String =
    Instant.ofEpochMilli(this)
        .atZone(ZoneId.systemDefault())
        .format(cachedFormatter(pattern))

fun Long.toYearMonth(): YearMonth {
    val localDate = Instant.ofEpochMilli(this)
        .atZone(ZoneId.systemDefault())
        .toLocalDate()
    return YearMonth.from(localDate)
}

fun Long.toShortMonth(): String = formatWith("MMM")

fun Long.toDayOfMonth(): String = formatWith("dd")

fun Long.toDateWithDay(): String = formatWith("EEE, MMM dd, yyyy")

fun Long.toFullDate(): String = formatWith("MMMM dd, yyyy")

fun Long.toMonthDay(): String = formatWith("MMM dd")

fun Long.toMediumDate(): String = formatWith("MMM d, yyyy")

fun Long.toCompactDate(referenceYear: Int = LocalDate.now().year): String {
    val date = this.toLocalDate()
    return if (date.year == referenceYear) formatWith("MMM d") else formatWith("MMM d, yy")
}

fun formatCompactDateRange(
    startDateMillis: Long?,
    endDateMillis: Long?,
    fallback: String = ""
): String {
    val from = startDateMillis?.toCompactDate()
    val to = endDateMillis?.toCompactDate()
    return when {
        from != null && to != null -> "$from – $to"
        from != null -> "$from – …"
        to != null -> "… – $to"
        else -> fallback
    }
}

fun Long.toExifDateTimeDisplay(): String {
    val timeStr = formatWith("HH:mm")
    return if (timeStr == "00:00") {
        formatWith("EEE, MMM d, yyyy")
    } else {
        formatWith("EEE, MMM d, yyyy   •   HH:mm")
    }
}

fun Long.toMonthDayTime(is24Hour: Boolean = false): String {
    val pattern = if (is24Hour) "MMM dd '•' HH:mm" else "MMM dd '•' hh:mm a"
    return formatWith(pattern)
}

fun Long.toFullDateTime(is24Hour: Boolean = false): String {
    val pattern = if (is24Hour) "MMM dd, yyyy 'at' HH:mm" else "MMM dd, yyyy 'at' hh:mm a"
    return formatWith(pattern)
}

fun Long.toHoursMinutesSeconds(): String {
    val totalSeconds = this / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60

    return if (hours > 0) {
        String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
    }
}

fun Long.toSongTimestamp(): String {
    val totalSeconds = (this.coerceAtLeast(0L) + 500) / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.getDefault(), "%d:%02d", minutes, seconds)
}

fun Long.toSongDurationString(): String {
    val totalSeconds = (this.coerceAtLeast(0L) + 500) / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return when {
        minutes > 0 && seconds > 0 -> "${minutes}m ${seconds}s"
        minutes > 0 -> "${minutes}m"
        else -> "${seconds}s"
    }
}

fun Long.toAudioTimestamp(): String {
    val totalMs = this.coerceAtLeast(0L)
    val totalSeconds = totalMs / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.getDefault(), "%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
    }
}

fun formatAudioTimestamp(ms: Long): String = ms.toAudioTimestamp()


fun YearMonth.getDaysInMonthGrid(startOfWeek: DayOfWeek = DayOfWeek.SUNDAY): List<LocalDate?> {
    val firstDay = this.atDay(1)
    val totalDays = this.lengthOfMonth()
    val firstDayOfWeek = firstDay.dayOfWeek.value
    val startDayValue = startOfWeek.value

    val startOffset = (firstDayOfWeek - startDayValue + 7) % 7
    val list = mutableListOf<LocalDate?>()
    repeat(startOffset) { list.add(null) }
    for (i in 1..totalDays) {
        list.add(this.atDay(i))
    }
    return list
}

fun Long.isMidnight(): Boolean {
    return this.toLocalTime() == LocalTime.MIDNIGHT
}

fun Long.toLocalDate(): LocalDate =
    Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()

fun Long.toLocalTime(): LocalTime =
    Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalTime()

fun LocalDate.toFullDate(): String =
    this.format(cachedFormatter("MMMM dd, yyyy"))

fun LocalTime.toFullTime(is24Hour: Boolean = false): String {
    val pattern = if (is24Hour) "HH:mm" else "hh:mm a"
    return this.format(cachedFormatter(pattern))
}

fun combineDateAndTime(date: LocalDate, time: LocalTime?): Long {
    val dateTime = if (time != null) {
        LocalDateTime.of(date, time)
    } else {
        date.atStartOfDay()
    }
    return dateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
}

fun getTodayAtMidnight(): Long {
    return LocalDate.now()
        .atStartOfDay(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()
}

fun getWeeksInMonth(yearMonth: YearMonth, startOfWeek: DayOfWeek = DayOfWeek.SUNDAY): Int {
    return yearMonth.getDaysInMonthGrid(startOfWeek).chunked(7).size
}

