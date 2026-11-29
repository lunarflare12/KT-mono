package dev.dd.taskssidebar.model

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Форматирует время обновления как на макете: «Today 15:24», «Yesterday 18:47», «Nov 27, 19:03».
 */
object RelativeTime {
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")
    private val dateFormat = DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.ENGLISH)

    fun formatUpdated(
        instant: Instant,
        clock: Clock,
        zone: ZoneId,
    ): String {
        val nowDate = clock.instant().atZone(zone).toLocalDate()
        val zoned = instant.atZone(zone)
        val date = zoned.toLocalDate()
        val time = zoned.toLocalTime().format(timeFormat)
        return when (ChronoUnit.DAYS.between(date, nowDate)) {
            0L -> "Today $time"
            1L -> "Yesterday $time"
            else -> zoned.format(dateFormat)
        }
    }

    fun formatDue(date: java.time.LocalDate?): String {
        if (date == null) {
            return "None"
        }
        return date.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH))
    }
}
