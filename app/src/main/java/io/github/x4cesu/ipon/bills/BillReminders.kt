package io.github.x4cesu.ipon.bills

import android.app.AlarmManager
import android.content.Context
import io.github.x4cesu.ipon.data.Bill
import io.github.x4cesu.ipon.data.Ledger
import io.github.x4cesu.ipon.data.SettingsRepository
import io.github.x4cesu.ipon.data.TimeSource
import io.github.x4cesu.ipon.data.Utang
import io.github.x4cesu.ipon.domain.BillTiming
import io.github.x4cesu.ipon.domain.isReminderDue
import io.github.x4cesu.ipon.domain.nextReminder
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The shortest one Android allows without a special permission. */
private val WINDOW: Duration = Duration.ofMinutes(10)

/** Shows bill and utang reminders that are due and sets one alarm for the next one. */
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
        val utangs = ledger.utang.withDueDate()
        notifier.keepOnly(bills.filter { bill -> bill.snoozedUntil?.let { it <= today } ?: true }, utangs)
        val timings = bills.associateWith { it.timing(now) }
        timings.filterValues { it.isReminderDue(now, settings.reminderTime, time.zone()) }.keys.forEach { bill ->
            notifier.showBill(bill, settings, today)
            ledger.markReminded(bill.id)
        }
        val utangTimings = utangs.associateWith { it.utang.timing(now) }
        utangTimings.filterValues { it.isReminderDue(now, settings.reminderTime, time.zone()) }.keys.forEach {
            notifier.showUtang(it, settings, today)
            ledger.utang.markReminded(it.utang.id)
        }
        setAlarm((timings.values + utangTimings.values).mapNotNull { it.nextReminder(now, settings.reminderTime, time.zone()) }.minOrNull())
    }

    /** Two alarms for one moment, because neither is good at both. Whichever comes first does the work, and the other finds nothing to do. */
    private fun setAlarm(at: Instant?) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val asleep = BillReceiver.alarm(context, awake = false)
        val awake = BillReceiver.alarm(context, awake = true)
        alarms.cancel(asleep)
        alarms.cancel(awake)
        if (at == null) return
        // Also works while the phone sleeps, but Android may take up to an hour.
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), asleep)
        alarms.setWindow(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), WINDOW.toMillis(), awake)
    }

    /** On the due date, then for a few days like an unpaid bill. */
    private fun Utang.timing(now: Instant) =
        BillTiming(requireNotNull(dueDate), setOf(0), null, minOf(Instant.ofEpochMilli(lastRemindedAt), now))

    /** A last reminder in the future means the clock was set back. */
    private fun Bill.timing(now: Instant) =
        BillTiming(nextDue, daysBefore, snoozedUntil, minOf(Instant.ofEpochMilli(lastRemindedAt), now))
}
