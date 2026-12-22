package io.github.x4cesu.ipon.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyFormatTest {
    private val peso = MoneyFormat("PHP")
    private val yen = MoneyFormat("JPY")

    @Test
    fun `formats whole centavos without rounding`() {
        assertEquals("₱54,545.50", peso.format(5_454_550))
        assertEquals("−₱0.05", peso.format(-5))
        assertEquals("¥1,500", yen.format(1500))
    }

    @Test
    fun `reads amounts exactly`() {
        assertEquals(10L, peso.parse("0.1"))
        assertEquals(123_456L, peso.parse("1,234.56"))
        assertEquals(-500L, peso.parse("-5"))
        assertEquals(1500L, yen.parse("1500"))
    }

    @Test
    fun `refuses text that is not an amount in the currency`() {
        listOf("", "abc", "1.234", "1e5", "9999999999", "--1").forEach { assertNull(it, peso.parse(it)) }
        assertNull(yen.parse("1.5"))
    }

    @Test
    fun `number pad ignores impossible keys`() {
        assertEquals("145.50", "145.505".fold("") { text, key -> peso.type(text, key) })
        assertEquals("0.", peso.type("", '.'))
        assertEquals("5", peso.type("0", '5'))
        assertEquals("1.", peso.type("1.", '.'))
        assertEquals("12", yen.type("12", '.'))
        assertEquals("999999999", peso.type("999999999", '9'))
    }

    @Test
    fun `shows the amount while typing`() {
        assertEquals("₱0", peso.formatTyped(""))
        assertEquals("₱1,234.", peso.formatTyped("1234."))
    }

    @Test
    fun `every offered currency works`() {
        currencyCodes().forEach { code -> assertEquals(code, 0L, MoneyFormat(code).parse(MoneyFormat(code).plain(0))) }
        assertEquals(currencyCodes().size, currencyCodes().toSet().size)
    }
}

class ScheduleTest {
    private val jan31 = LocalDate.of(2026, 1, 31)

    @Test
    fun `monthly on the 31st uses short months and then returns to the 31st`() {
        val dates = generateSequence(jan31) { Repeat.MONTHLY.next(jan31, it) }.take(4).toList()
        assertEquals(listOf("2026-01-31", "2026-02-28", "2026-03-31", "2026-04-30"), dates.map { it.toString() })
    }

    @Test
    fun `yearly on 29 February returns to it in leap years`() {
        val start = LocalDate.of(2024, 2, 29)
        assertEquals(LocalDate.of(2025, 2, 28), Repeat.YEARLY.next(start, start))
        assertEquals(LocalDate.of(2028, 2, 29), Repeat.YEARLY.firstOnOrAfter(start, LocalDate.of(2027, 3, 1)))
    }

    @Test
    fun `daily and weekly step forward and one time ends`() {
        assertEquals(jan31.plusDays(1), Repeat.DAILY.next(jan31, jan31))
        assertEquals(jan31.plusDays(14), Repeat.WEEKLY.firstOnOrAfter(jan31, jan31.plusDays(8)))
        assertNull(Repeat.ONCE.next(jan31, jan31))
        assertEquals(jan31, Repeat.ONCE.firstOnOrAfter(jan31, jan31.minusDays(5)))
    }
}

class BillTimingTest {
    private val zone = ZoneId.of("Asia/Manila")
    private val nine = LocalTime.of(9, 0)
    private val due = LocalDate.of(2026, 12, 26)
    private fun at(day: Int, hour: Int): Instant = LocalDate.of(2026, 12, day).atTime(hour, 0).atZone(zone).toInstant()
    private val timing = BillTiming(due, setOf(3, 1, 0), null, at(20, 12))

    @Test
    fun `reminds 3 days before, 1 day before, on the day and 3 days after`() {
        val days = generateSequence(at(20, 12)) { timing.nextReminder(it, nine, zone) }.drop(1).toList()
        assertEquals(listOf(23, 25, 26, 27, 28, 29).map { at(it, 9) }, days)
    }

    @Test
    fun `a reminder missed while the phone was off is still due once`() {
        assertFalse(timing.isReminderDue(at(23, 8), nine, zone))
        assertTrue(timing.isReminderDue(at(24, 15), nine, zone))
        assertFalse(timing.copy(lastRemindedAt = at(24, 15)).isReminderDue(at(24, 16), nine, zone))
    }

    @Test
    fun `remind me tomorrow replaces earlier reminders`() {
        val snoozed = timing.copy(snoozedUntil = LocalDate.of(2026, 12, 24), lastRemindedAt = at(23, 9))
        assertEquals(at(24, 9), snoozed.nextReminder(at(23, 10), nine, zone))
        assertEquals(at(25, 9), snoozed.nextReminder(at(24, 10), nine, zone))
    }

    @Test
    fun `due text is plain`() {
        assertEquals("2 days overdue", dueText(due, due.plusDays(2)))
        assertEquals("1 day overdue", dueText(due, due.plusDays(1)))
        assertEquals("Due today", dueText(due, due))
        assertEquals("Due tomorrow", dueText(due, due.minusDays(1)))
        assertEquals("Due in 3 days", dueText(due, due.minusDays(3)))
    }
}

class BudgetsTest {
    @Test
    fun `warns at 80 and 100 percent`() {
        assertEquals(0, warningLevel(79_99, 100_00))
        assertEquals(80, warningLevel(80_00, 100_00))
        assertEquals(100, warningLevel(100_00, 100_00))
        assertEquals(0, warningLevel(5, 0))
    }

    @Test
    fun `goal amount per month is rounded up and counts this month`() {
        val today = LocalDate.of(2026, 12, 23)
        assertEquals(3334L, neededPerMonth(10_000, 0, today, LocalDate.of(2027, 2, 1)))
        assertEquals(0L, neededPerMonth(10_000, 12_000, today, LocalDate.of(2027, 2, 1)))
        assertEquals(10_000L, neededPerMonth(10_000, 0, today, LocalDate.of(2026, 1, 1)))
    }
}
