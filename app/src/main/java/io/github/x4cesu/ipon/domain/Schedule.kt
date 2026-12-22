package io.github.x4cesu.ipon.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

enum class Repeat(val label: String) {
    ONCE("One time"),
    DAILY("Every day"),
    WEEKLY("Every week"),
    MONTHLY("Every month"),
    YEARLY("Every year"),
}

/**
 * Always counts from [start], so a schedule on the 31st uses the last day of a short month
 * and then goes back to the 31st.
 */
private fun Repeat.occurrence(start: LocalDate, index: Long): LocalDate = when (this) {
    Repeat.ONCE -> start
    Repeat.DAILY -> start.plusDays(index)
    Repeat.WEEKLY -> start.plusWeeks(index)
    Repeat.MONTHLY -> start.plusMonths(index)
    Repeat.YEARLY -> start.plusYears(index)
}

/** Null when a one-time date is already over. */
fun Repeat.firstOnOrAfter(start: LocalDate, date: LocalDate): LocalDate? {
    if (start >= date) return start
    val unit = when (this) {
        Repeat.ONCE -> return null
        Repeat.DAILY -> ChronoUnit.DAYS
        Repeat.WEEKLY -> ChronoUnit.WEEKS
        Repeat.MONTHLY -> ChronoUnit.MONTHS
        Repeat.YEARLY -> ChronoUnit.YEARS
    }
    val before = unit.between(start, date)
    return generateSequence(before) { it + 1 }.map { occurrence(start, it) }.first { it >= date }
}

fun Repeat.next(start: LocalDate, after: LocalDate): LocalDate? = firstOnOrAfter(start, after.plusDays(1))

/** How many days an unpaid bill keeps reminding after its due date. */
private const val OVERDUE_REMINDER_DAYS = 3

data class BillTiming(
    val due: LocalDate,
    val daysBefore: Set<Int>,
    val snoozedUntil: LocalDate?,
    val lastRemindedAt: Instant,
)

private fun BillTiming.reminders(time: LocalTime, zone: ZoneId): List<Instant> {
    val planned = daysBefore.map { due.minusDays(it.toLong()) } + (1L..OVERDUE_REMINDER_DAYS).map(due::plusDays)
    val dates = if (snoozedUntil == null) planned else planned.filter { it > snoozedUntil } + snoozedUntil
    return dates.map { it.atTime(time).atZone(zone).toInstant() }.sorted()
}

/** True when a reminder time has passed that the user has not seen yet, also after the phone was off. */
fun BillTiming.isReminderDue(now: Instant, time: LocalTime, zone: ZoneId): Boolean =
    reminders(time, zone).any { it > lastRemindedAt && it <= now }

fun BillTiming.nextReminder(now: Instant, time: LocalTime, zone: ZoneId): Instant? =
    reminders(time, zone).firstOrNull { it > now }

fun dueText(due: LocalDate, today: LocalDate): String {
    val days = ChronoUnit.DAYS.between(today, due)
    return when {
        days < -1 -> "${-days} days overdue"
        days == -1L -> "1 day overdue"
        days == 0L -> "Due today"
        days == 1L -> "Due tomorrow"
        else -> "Due in $days days"
    }
}
