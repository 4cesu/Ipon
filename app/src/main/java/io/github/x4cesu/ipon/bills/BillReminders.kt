package io.github.x4cesu.ipon.bills

import android.app.AlarmManager
import android.content.Context
import io.github.x4cesu.ipon.data.Bill
import io.github.x4cesu.ipon.data.Ledger
import io.github.x4cesu.ipon.data.SettingsRepository
import io.github.x4cesu.ipon.data.TimeSource
import io.github.x4cesu.ipon.domain.BillTiming
import io.github.x4cesu.ipon.domain.isReminderDue
import io.github.x4cesu.ipon.domain.nextReminder
import java.time.Instant
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Shows bill reminders that are due and sets one alarm for the next one. */
class BillReminders(
    private val context: Context,
    private val ledger: Ledger,
    private val settings: SettingsRepository,
    private val notifier: Notifier,
    private val time: TimeSource,
) {
    private val lock = Mutex()

    /** Safe to call at any time. Runs after every change, alarm, restart and clock change. */
    suspend fun refresh() = lock.withLock {
        val settings = settings.current()
        val now = time.now()
        val today = time.today()
        val bills = ledger.activeBills()
        notifier.keepOnly(bills.filter { bill -> bill.snoozedUntil?.let { it <= today } ?: true })
        val timings = bills.associateWith { it.timing(now) }
        timings.filterValues { it.isReminderDue(now, settings.reminderTime, time.zone()) }.keys.forEach { bill ->
            notifier.showBill(bill, settings, today)
            ledger.markReminded(bill.id)
        }
        setAlarm(timings.values.mapNotNull { it.nextReminder(now, settings.reminderTime, time.zone()) }.minOrNull())
    }

    private fun setAlarm(at: Instant?) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val intent = BillReceiver.alarm(context)
        if (at == null) alarms.cancel(intent) else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), intent)
    }

    /** A last reminder in the future means the clock was set back. */
    private fun Bill.timing(now: Instant) =
        BillTiming(nextDue, daysBefore, snoozedUntil, minOf(Instant.ofEpochMilli(lastRemindedAt), now))
}
