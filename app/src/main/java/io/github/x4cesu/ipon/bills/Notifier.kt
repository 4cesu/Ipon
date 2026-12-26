package io.github.x4cesu.ipon.bills

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import io.github.x4cesu.ipon.MainActivity
import io.github.x4cesu.ipon.R
import io.github.x4cesu.ipon.data.Bill
import io.github.x4cesu.ipon.data.BudgetWarning
import io.github.x4cesu.ipon.data.Settings
import io.github.x4cesu.ipon.data.UtangDetails
import io.github.x4cesu.ipon.domain.BUDGET_FULL
import io.github.x4cesu.ipon.domain.MoneyFormat
import io.github.x4cesu.ipon.domain.dueText
import java.time.LocalDate

private enum class Channel(val id: String, val title: String, val description: String) {
    BILLS("bills", "Bill reminders", "Tells you when a bill has to be paid"),
    UTANG("utang", "Utang reminders", "Tells you when utang is due"),
    BUDGETS("budgets", "Budget warnings", "Tells you when a budget is almost or fully used"),
    BACKUP("backup", "Backup problems", "Tells you when the automatic backup did not work"),
}

/** Everything Ipon shows in the notification bar. The lock screen never shows names or amounts. */
class Notifier(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun canShowBills(): Boolean {
        createChannel(Channel.BILLS)
        return manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(Channel.BILLS.id).importance != NotificationManager.IMPORTANCE_NONE
    }

    fun showBill(bill: Bill, settings: Settings, today: LocalDate) {
        val amount = bill.amount?.let { MoneyFormat(settings.currency).format(it) }
        // With app lock on, or with an unknown amount, paying needs the app.
        val pay = if (settings.appLock || bill.amount == null) {
            MainActivity.payIntent(context, bill)
        } else {
            BillReceiver.pay(context, bill)
        }
        val notification = builder(Channel.BILLS, "A bill needs your attention")
            .setContentTitle(bill.name)
            .setContentText(listOfNotNull(amount, dueText(bill.nextDue, today)).joinToString(", "))
            .setCategory(Notification.CATEGORY_REMINDER)
            .setContentIntent(MainActivity.billsIntent(context))
            .addAction(action("Mark as paid", pay))
            .addAction(action("Remind me tomorrow", BillReceiver.snooze(context, bill)))
            .build()
        manager.notify(tag(bill), BILL_ID, notification)
    }

    fun showUtang(details: UtangDetails, settings: Settings, today: LocalDate) {
        val utang = details.utang
        val due = utang.dueDate ?: return
        val notification = builder(Channel.UTANG, "An utang is due")
            .setContentTitle(if (utang.owedToMe) "${details.person.name} owes you" else "You owe ${details.person.name}")
            .setContentText(listOf(MoneyFormat(settings.currency).format(details.left), dueText(due, today)).joinToString(", "))
            .setCategory(Notification.CATEGORY_REMINDER)
            .setContentIntent(MainActivity.utangIntent(context))
            .build()
        manager.notify(tag(details), UTANG_ID, notification)
    }

    fun showPaid(bill: Bill, settings: Settings) {
        val amount = bill.amount?.let { MoneyFormat(settings.currency).format(it) }.orEmpty()
        val notification = builder(Channel.BILLS, "Bill paid")
            .setContentTitle("${bill.name} is paid")
            .setContentText("$amount was subtracted from your wallet.")
            .setContentIntent(MainActivity.billsIntent(context))
            .setTimeoutAfter(PAID_VISIBLE_MILLIS)
            .setOnlyAlertOnce(true)
            .build()
        manager.notify("paid:${bill.id}", BILL_ID, notification)
    }

    /** Removes reminders for bills and utang that were paid, moved, snoozed or deleted. */
    fun keepOnly(bills: List<Bill>, utangs: List<UtangDetails> = emptyList()) {
        val open = bills.map(::tag).toSet() + utangs.map(::tag)
        manager.activeNotifications.filter { (it.id == UTANG_ID || it.tag?.startsWith(BILL_TAG) == true) && it.tag !in open }.forEach { manager.cancel(it.tag, it.id) }
    }

    fun showBudget(warning: BudgetWarning, money: MoneyFormat) {
        val title = if (warning.level >= BUDGET_FULL) "${warning.categoryName} budget is used up" else "${warning.categoryName} budget is almost used up"
        val notification = builder(Channel.BUDGETS, "A budget needs your attention")
            .setContentTitle(title)
            .setContentText("${money.format(warning.spent)} of ${money.format(warning.limit)} spent this month.")
            .setContentIntent(MainActivity.openIntent(context))
            .build()
        manager.notify("budget:${warning.categoryId}", BUDGET_ID, notification)
    }

    fun showBackupProblem(problem: String) {
        val notification = builder(Channel.BACKUP, "Backup problem")
            .setContentTitle("Automatic backup did not work")
            .setContentText(problem)
            .setStyle(Notification.BigTextStyle().bigText(problem))
            .setContentIntent(MainActivity.openIntent(context))
            .build()
        manager.notify("backup", BACKUP_ID, notification)
    }

    fun clear() = manager.cancelAll()

    private fun builder(channel: Channel, lockScreenText: String): Notification.Builder {
        createChannel(channel)
        fun base() = Notification.Builder(context, channel.id)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(context.getColor(R.color.notification_accent))
        return base()
            .setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(base().setContentTitle(lockScreenText).build())
    }

    private fun createChannel(channel: Channel) = manager.createNotificationChannel(
        NotificationChannel(channel.id, channel.title, NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = channel.description
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        },
    )

    private fun action(title: String, intent: PendingIntent) = Notification.Action.Builder(null, title, intent).build()

    private fun tag(bill: Bill) = "$BILL_TAG${bill.id}:${bill.nextDue}"

    private fun tag(details: UtangDetails) = "utang:${details.utang.id}:${details.utang.dueDate}"

    private companion object {
        const val BILL_TAG = "bill:"
        const val BILL_ID = 1
        const val BUDGET_ID = 2
        const val BACKUP_ID = 3
        const val UTANG_ID = 4
        const val PAID_VISIBLE_MILLIS = 10_000L
    }
}
