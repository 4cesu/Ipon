package io.github.x4cesu.ipon.bills

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import io.github.x4cesu.ipon.AppContainer
import io.github.x4cesu.ipon.container
import io.github.x4cesu.ipon.data.Bill
import io.github.x4cesu.ipon.data.LedgerException
import java.time.LocalDate
import java.time.format.DateTimeParseException
import kotlinx.coroutines.launch

/** Alarms, notification buttons, and restarts or clock changes, which all need the reminders set again. */
class BillReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = context.container
        val pending = goAsync()
        container.scope.launch {
            try {
                handle(container, intent)
                container.refresh()
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun handle(container: AppContainer, intent: Intent) {
        // Such as ipon://bill/3/2026-12-31
        val (id, due) = intent.data?.pathSegments?.takeIf { it.size == 2 } ?: return
        val bill = id.toLongOrNull()?.let { container.ledger.bill(it) } ?: return
        try {
            when (intent.action) {
                PAY -> {
                    val settings = container.settings.current()
                    // The lock may have been turned on after this notification was shown.
                    if (settings.appLock) {
                        // Shows the reminder again, now with a button that opens the app.
                        if (bill.active && bill.nextDue.toString() == due) container.notifier.showBill(bill, settings, container.time.today())
                        return
                    }
                    if (container.ledger.payBill(bill.id, LocalDate.parse(due)) != null) container.notifier.showPaid(bill, settings)
                }
                SNOOZE -> container.ledger.snoozeBill(bill.id)
            }
        } catch (e: LedgerException) {
            Log.w("IponBills", "Could not handle ${intent.action}", e)
        } catch (e: DateTimeParseException) {
            Log.w("IponBills", "Bad due date", e)
        }
    }

    companion object {
        private const val ALARM = "io.github.x4cesu.ipon.ALARM"
        private const val ALARM_AWAKE = "io.github.x4cesu.ipon.ALARM_AWAKE"
        private const val PAY = "io.github.x4cesu.ipon.PAY"
        private const val SNOOZE = "io.github.x4cesu.ipon.SNOOZE"

        fun alarm(context: Context, awake: Boolean) = pending(context, if (awake) ALARM_AWAKE else ALARM, null)
        fun pay(context: Context, bill: Bill) = pending(context, PAY, billUri(bill))
        fun snooze(context: Context, bill: Bill) = pending(context, SNOOZE, billUri(bill))

        /** Keeps the buttons of different bills and due dates apart. */
        fun billUri(bill: Bill): Uri = Uri.parse("ipon://bill/${bill.id}/${bill.nextDue}")

        private fun pending(context: Context, action: String, data: Uri?) = PendingIntent.getBroadcast(
            context, 0, Intent(context, BillReceiver::class.java).setAction(action).setData(data),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
