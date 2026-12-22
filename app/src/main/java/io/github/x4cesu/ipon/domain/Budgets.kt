package io.github.x4cesu.ipon.domain

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

const val BUDGET_CLOSE = 80
const val BUDGET_FULL = 100

fun percentUsed(spent: Long, limit: Long): Int =
    if (limit <= 0) 0 else (spent.toBigInteger() * 100.toBigInteger() / limit.toBigInteger()).toInt()

/** 0, 80 or 100. A higher level than the one already shown this month deserves a new warning. */
fun warningLevel(spent: Long, limit: Long): Int = when {
    percentUsed(spent, limit) >= BUDGET_FULL -> BUDGET_FULL
    percentUsed(spent, limit) >= BUDGET_CLOSE -> BUDGET_CLOSE
    else -> 0
}

/** What to put aside each month to reach the goal in time, rounded up. This month counts. Zero when reached. */
fun neededPerMonth(target: Long, saved: Long, today: LocalDate, targetDate: LocalDate): Long {
    val missing = (target - saved).coerceAtLeast(0)
    val months = ChronoUnit.MONTHS.between(YearMonth.from(today), YearMonth.from(targetDate)).coerceAtLeast(0) + 1
    return (missing + months - 1) / months
}
