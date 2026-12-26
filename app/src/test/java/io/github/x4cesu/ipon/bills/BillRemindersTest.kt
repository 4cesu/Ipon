package io.github.x4cesu.ipon.bills

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import io.github.x4cesu.ipon.IponApplication
import io.github.x4cesu.ipon.R
import io.github.x4cesu.ipon.container
import io.github.x4cesu.ipon.data.Bill
import io.github.x4cesu.ipon.data.FakeTime
import io.github.x4cesu.ipon.data.Utang
import io.github.x4cesu.ipon.data.Wallet
import io.github.x4cesu.ipon.domain.Repeat
import io.github.x4cesu.ipon.lock.AppLock
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class BillRemindersTest {
    private val app = ApplicationProvider.getApplicationContext<IponApplication>()
    private val container = app.container
    private val notifications = app.getSystemService(NotificationManager::class.java)
    private val alarms = shadowOf(app.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
    private val time = FakeTime()
    private val reminders = BillReminders(app, container.ledger, container.settings, container.notifier, time)
    private val due = LocalDate.of(2026, 12, 26)

    @Before
    fun setUp() = runBlocking {
        // Only this test's clock may set reminders, not the app's own.
        container.ledger.onChanged = {}
        container.ledger.start(listOf(Wallet(name = "Cash", startingBalance = 1000_00)))
        container.settings.update { it.copy(started = true, currency = "PHP") }
        time.date = LocalDate.of(2026, 12, 20)
    }

    private suspend fun addBill(amount: Long? = 200_00): Bill {
        val data = container.ledger.read()
        container.ledger.saveBill(
            Bill(name = "Internet", amount = amount, walletId = data.wallets[0].id, categoryId = data.categories[0].id, repeat = Repeat.MONTHLY, startDate = due, nextDue = due),
        )
        // The app uses the real clock for "last reminded", so it is set to the test's day here.
        val saved = container.ledger.read().let { it.copy(bills = it.bills.map { bill -> bill.copy(nextDue = due, lastRemindedAt = time.now().toEpochMilli()) }) }
        container.ledger.replaceAll(saved)
        return saved.bills.single()
    }

    private fun shown() = notifications.activeNotifications.map { it.notification }
    private fun Notification.title() = extras.getString(Notification.EXTRA_TITLE)
    private fun press(notification: Notification, title: String) =
        BillReceiver().onReceive(app, shadowOf(notification.actions.first { it.title == title }.actionIntent).savedIntent)

    private suspend fun waitFor(condition: suspend () -> Boolean) = withTimeout(5_000) { while (!condition()) delay(20) }

    @Test
    fun `sets the alarm for the next reminder and shows it when it is due`() = runBlocking {
        addBill()
        reminders.refresh()
        assertTrue(shown().isEmpty())
        val first = LocalDate.of(2026, 12, 23).atTime(9, 0).atZone(time.zone()).toInstant()
        assertEquals(first, Instant.ofEpochMilli(checkNotNull(alarms.peekNextScheduledAlarm()).triggerAtTime))

        time.date = LocalDate.of(2026, 12, 23)
        reminders.refresh()
        val notification = shown().single()
        assertEquals("Internet", notification.title())
        assertEquals("₱200.00, Due in 3 days", notification.extras.getString(Notification.EXTRA_TEXT))
    }

    @Test
    fun `wallets are kept when the settings file is lost`() = runBlocking {
        container.settings.clear()
        container.catchUp()
        assertTrue(container.settings.current().started)
        assertEquals(1, container.ledger.read().wallets.size)
    }

    @Test
    fun `the lock screen shows no name or amount`() = runBlocking {
        addBill()
        time.date = due
        reminders.refresh()
        val notification = shown().single()
        assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility)
        assertEquals("A bill needs your attention", notification.publicVersion.title())
    }

    @Test
    fun `mark as paid in the notification pays once, also after a double tap`() = runBlocking {
        val bill = addBill()
        time.date = due
        reminders.refresh()
        val notification = shown().single()
        press(notification, "Mark as paid")
        press(notification, "Mark as paid")
        waitFor { container.ledger.bill(bill.id)?.nextDue == LocalDate.of(2027, 1, 26) }
        delay(300)
        assertEquals(1, container.ledger.read().entries.size)
        assertEquals(800_00L, container.ledger.wallets.first().single().balance)
        assertFalse(shown().any { it.title() == "Internet" })
    }

    @Test
    fun `with app lock on, paying from the notification opens the app instead`() = runBlocking {
        addBill()
        container.settings.update { it.copy(appLock = true) }
        time.date = due
        reminders.refresh()
        val button = shown().single().actions.first { it.title == "Mark as paid" }
        assertTrue(shadowOf(button.actionIntent).isActivityIntent)
        // An old button from before the lock was turned on must not pay either.
        val bill = container.ledger.activeBills().single()
        BillReceiver().onReceive(app, shadowOf(BillReceiver.pay(app, bill)).savedIntent)
        delay(500)
        assertTrue(container.ledger.read().entries.isEmpty())
    }

    @Test
    fun `a bill with a changing amount opens the app`() = runBlocking {
        addBill(amount = null)
        time.date = due
        reminders.refresh()
        assertTrue(shadowOf(shown().single().actions.first { it.title == "Mark as paid" }.actionIntent).isActivityIntent)
    }

    @Test
    fun `a reminder disappears when the bill is paid or snoozed`() = runBlocking {
        val bill = addBill()
        time.date = due
        reminders.refresh()
        container.ledger.payBill(bill.id, due)
        reminders.refresh()
        assertTrue(shown().isEmpty())
    }

    @Test
    fun `the widget hides the balance unless it is allowed`() = runBlocking {
        fun balance() = runBlocking { container.widget.views() }.apply(app, FrameLayout(app)).findViewById<TextView>(R.id.widget_balance).text.toString()
        assertEquals("••••••", balance())
        container.settings.update { it.copy(widgetBalance = true) }
        assertEquals("₱1,000.00", balance())
        container.settings.update { it.copy(appLock = true) }
        assertEquals("••••••", balance())
        assertEquals(View.VISIBLE, container.widget.views().apply(app, FrameLayout(app)).findViewById<View>(R.id.widget_add).visibility)
    }

    @Test
    fun `utang reminds on its due date and stops when it is paid`() = runBlocking {
        val wallet = container.ledger.read().wallets[0].id
        container.ledger.utang.save("Ana", Utang(owedToMe = true, amount = 250_00, date = time.date, note = "Lunch", dueDate = due), wallet)
        // The app uses the real clock for "last reminded", so it is set to the test's day here.
        val data = container.ledger.read()
        container.ledger.replaceAll(data.copy(utangs = data.utangs.map { it.copy(lastRemindedAt = time.now().toEpochMilli()) }))
        reminders.refresh()
        assertTrue(shown().isEmpty())
        time.date = due
        reminders.refresh()
        assertEquals("Ana owes you", shown().single().title())
        assertFalse(shown().single().publicVersion.title().orEmpty().contains("Ana"))
        container.ledger.utang.pay(data.utangs.single().id, 250_00, wallet)
        reminders.refresh()
        assertTrue(shown().isEmpty())
    }
}

class AppLockTest {
    private var now = 0L
    private val lock = AppLock { now }

    @Test
    fun `starts locked and locks again after a minute away`() {
        assertFalse(lock.unlocked.value)
        lock.unlock()
        lock.onLeave()
        now += 59_000
        lock.onReturn()
        assertTrue(lock.unlocked.value)
        lock.onLeave()
        now += 60_000
        lock.onReturn()
        assertFalse(lock.unlocked.value)
    }
}
