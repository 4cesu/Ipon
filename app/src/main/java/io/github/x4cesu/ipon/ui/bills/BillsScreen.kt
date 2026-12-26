package io.github.x4cesu.ipon.ui.bills

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.x4cesu.ipon.data.Bill
import io.github.x4cesu.ipon.data.BillDetails
import io.github.x4cesu.ipon.domain.Repeat
import io.github.x4cesu.ipon.domain.dueText
import io.github.x4cesu.ipon.ui.EmptyText
import io.github.x4cesu.ipon.ui.LocalApp
import io.github.x4cesu.ipon.ui.LocalData
import io.github.x4cesu.ipon.ui.Screen
import io.github.x4cesu.ipon.ui.components.AmountInput
import io.github.x4cesu.ipon.ui.components.BigAmount
import io.github.x4cesu.ipon.ui.components.Chip
import io.github.x4cesu.ipon.ui.components.ConfirmDialog
import io.github.x4cesu.ipon.ui.components.DateRow
import io.github.x4cesu.ipon.ui.components.FactRow
import io.github.x4cesu.ipon.ui.components.FormDialog
import io.github.x4cesu.ipon.ui.components.Hint
import io.github.x4cesu.ipon.ui.components.Line
import io.github.x4cesu.ipon.ui.components.LocalWide
import io.github.x4cesu.ipon.ui.components.MainButton
import io.github.x4cesu.ipon.ui.components.PickRow
import io.github.x4cesu.ipon.ui.components.QuietButton
import io.github.x4cesu.ipon.ui.components.ScreenTitle
import io.github.x4cesu.ipon.ui.components.Section
import io.github.x4cesu.ipon.ui.components.SubPage
import io.github.x4cesu.ipon.ui.components.SwitchRow
import io.github.x4cesu.ipon.ui.components.TextInput
import io.github.x4cesu.ipon.ui.components.colors
import io.github.x4cesu.ipon.ui.components.edge
import io.github.x4cesu.ipon.ui.components.rememberMovable
import io.github.x4cesu.ipon.ui.components.longDate
import io.github.x4cesu.ipon.ui.components.rememberText
import io.github.x4cesu.ipon.ui.components.type
import io.github.x4cesu.ipon.ui.history.DetailPane
import io.github.x4cesu.ipon.ui.home.SOON_DAYS
import io.github.x4cesu.ipon.ui.more.clockText
import java.time.LocalDate

private val LATEST_DATE: LocalDate = LocalDate.of(2100, 1, 1)

@Composable
fun BillsScreen() {
    val app = LocalApp.current
    val data = LocalData.current
    var picked by rememberSaveable { mutableLongStateOf(0) }
    val wide = LocalWide.current
    val list = rememberMovable { BillList { if (wide) picked = it else app.open(Screen.BILL, it) } }
    if (!wide) {
        list()
        return
    }
    val shown = data.bills.firstOrNull { it.bill.id == picked } ?: data.bills.firstOrNull()
    Row(Modifier.fillMaxSize(), Arrangement.spacedBy(16.dp)) {
        Box(Modifier.weight(1.05f)) { list() }
        Box(Modifier.weight(1f).padding(top = 28.dp, end = edge)) { if (shown != null) DetailPane { BillFacts(shown) } }
    }
}

@Composable
private fun BillList(onPick: (Long) -> Unit) {
    val app = LocalApp.current
    val data = LocalData.current
    val soon = data.today.plusDays(SOON_DAYS)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = edge).padding(top = 24.dp, bottom = 40.dp)) {
        ScreenTitle("Bills") { MainButton("Add bill") { app.open(Screen.BILL_FORM) } }
        if (data.bills.isEmpty()) {
            EmptyText("Add rent, electricity or anything else you pay by hand. Ipon reminds you, and subtracts the money when you mark it as paid.")
            return@Column
        }
        NotificationWarning()
        val due = data.bills.filter { it.bill.nextDue <= soon }
        if (due.isNotEmpty()) {
            val unknown = if (due.any { it.bill.amount == null }) ", plus bills without a fixed amount" else ""
            Hint("${data.show(due.sumOf { it.bill.amount ?: 0 })} to pay in the next 7 days$unknown", Modifier.padding(top = 4.dp))
        }
        BillGroup("Overdue", data.bills.filter { it.bill.nextDue < data.today }, onPick)
        BillGroup("Next 7 days", data.bills.filter { it.bill.nextDue in data.today..soon }, onPick)
        BillGroup("Later", data.bills.filter { it.bill.nextDue > soon }, onPick)
    }
}

@Composable
private fun BillGroup(title: String, bills: List<BillDetails>, onPick: (Long) -> Unit) {
    if (bills.isEmpty()) return
    Section(title) {
        bills.forEachIndexed { index, bill ->
            if (index > 0) Line()
            BillRow(bill) { onPick(bill.bill.id) }
        }
    }
}

@Composable
fun BillRow(details: BillDetails, onClick: () -> Unit) {
    val data = LocalData.current
    val bill = details.bill
    val late = bill.nextDue < data.today
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f).clickable(role = Role.Button, onClick = onClick)) {
            Text(bill.name, style = type.titleMedium)
            Hint(bill.amount?.let(data::show) ?: "Amount changes")
            Hint(dueText(bill.nextDue, data.today), color = if (late) colors.bad else colors.soft)
        }
        PayButton(bill)
    }
}

@Composable
private fun PayButton(bill: Bill, onPaid: () -> Unit = {}) {
    val app = LocalApp.current
    MainButton("Mark as paid") {
        if (bill.amount == null) app.payRequest.value = bill.id else app.pay(bill, onPaid)
    }
}

/** For bills whose amount changes, and for payments that start from a notification. */
@Composable
fun PayDialog(bill: Bill, onClose: () -> Unit) {
    val app = LocalApp.current
    val data = LocalData.current
    var amount by rememberText(bill.amount?.let(data.money::plain).orEmpty())
    var walletId by rememberSaveable { mutableLongStateOf(bill.walletId) }
    val value = data.money.parse(amount) ?: 0
    FormDialog("Pay ${bill.name}", "Mark as paid", value > 0, onClose, { app.act(onClose) { app.ledger.payBill(bill.id, bill.nextDue, value, walletId) } }) {
        Hint(dueText(bill.nextDue, data.today))
        AmountInput("How much did you pay?", amount, data.money) { amount = it }
        PickRow("Paid from", data.activeWallets, data.wallet(walletId), { it.wallet.name }) { walletId = it.wallet.id }
    }
}

@Composable
fun BillDetailPage(id: Long) {
    val app = LocalApp.current
    val bill = LocalData.current.bills.firstOrNull { it.bill.id == id }
    SubPage(bill?.bill?.name ?: "Bill", app::back) {
        if (bill == null) EmptyText("This bill is paid or deleted.") else BillFacts(bill, onPaid = app::back)
    }
}

@Composable
private fun BillFacts(details: BillDetails, onPaid: () -> Unit = {}) {
    val app = LocalApp.current
    val data = LocalData.current
    val bill = details.bill
    if (LocalWide.current) Hint(bill.name)
    BigAmount(bill.amount?.let(data::show) ?: "Amount changes")
    Hint(dueText(bill.nextDue, data.today), color = if (bill.nextDue < data.today) colors.bad else colors.soft)
    Column(Modifier.padding(top = 20.dp)) {
        FactRow("Due", longDate(bill.nextDue))
        FactRow("Paid from", details.walletName)
        FactRow("Category", details.categoryName)
        FactRow("Repeats", bill.repeat.label)
        FactRow("Reminders", reminderText(bill.daysBefore) + ", " + clockText(data.settings.reminderTime))
        FactRow("Last paid", details.lastPaid?.let(::longDate) ?: "Not yet")
    }
    Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(10.dp)) {
        PayButton(bill, onPaid)
        QuietButton("Edit") { app.open(Screen.BILL_FORM, bill.id) }
    }
}

private val REMINDER_CHOICES = listOf(7, 3, 1, 0)

private fun reminderName(days: Int) = when (days) {
    0 -> "On the day"
    1 -> "1 day before"
    else -> "$days days before"
}

private fun reminderText(days: Set<Int>) = if (days.isEmpty()) "Only when overdue" else days.sortedDescending().joinToString(", ", transform = ::reminderName)

@Composable
private fun NotificationWarning() {
    val app = LocalApp.current
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(app.container.notifier.canShowBills()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = app.container.notifier.canShowBills() }
    if (allowed) return
    Column(Modifier.fillMaxWidth().padding(top = 14.dp).background(colors.bar, RoundedCornerShape(10.dp)).padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Text("Notifications are off, so Ipon cannot remind you about bills.")
        MainButton("Turn on") {
            context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        }
    }
}

/** Asks for permission to show reminders when needed, then runs [save] whatever the answer is. */
@Composable
fun askingToNotify(save: () -> Unit): () -> Unit {
    val app = LocalApp.current
    val askFirst = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { save() }
    return {
        val mustAsk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !app.container.notifier.canShowBills()
        if (mustAsk) askFirst.launch(Manifest.permission.POST_NOTIFICATIONS) else save()
    }
}

@Composable
fun BillForm(id: Long) {
    val app = LocalApp.current
    val data = LocalData.current
    val old = remember(id) { data.bills.firstOrNull { it.bill.id == id }?.bill }
    val spending = data.categories(income = false)
    var name by rememberText(old?.name.orEmpty())
    var changes by rememberSaveable { mutableStateOf(old != null && old.amount == null) }
    var amount by rememberText(old?.amount?.let(data.money::plain).orEmpty())
    var walletId by rememberSaveable { mutableLongStateOf(old?.walletId ?: data.activeWallets.firstOrNull { !it.wallet.isSavings }?.wallet?.id ?: 0) }
    var categoryId by rememberSaveable { mutableLongStateOf(old?.categoryId ?: spending.firstOrNull { it.name == "Bills" }?.id ?: 0) }
    var repeat by rememberSaveable { mutableStateOf(old?.repeat ?: Repeat.MONTHLY) }
    var dueDay by rememberSaveable { mutableLongStateOf((old?.nextDue ?: data.today).toEpochDay()) }
    var reminders by rememberText(old?.reminderDays ?: "3,1,0")

    val save = {
        val due = LocalDate.ofEpochDay(dueDay)
        // An unchanged date keeps the first date, so a bill on the 31st stays on the 31st.
        val start = if (old != null && due == old.nextDue && repeat == old.repeat) old.startDate else due
        val bill = Bill(old?.id ?: 0, name, data.money.parse(amount).takeIf { !changes }, walletId, categoryId, repeat, start, due, reminders)
        app.change(onDone = app::back) { app.ledger.saveBill(bill, due) }
    }
    val askThenSave = askingToNotify(save)

    SubPage(if (old == null) "Add bill" else "Edit bill", app::back) {
        Column(Modifier.padding(top = 16.dp), Arrangement.spacedBy(12.dp)) {
            TextInput("Name, such as Electricity", name) { name = it }
            if (!changes) AmountInput("Amount", amount, data.money) { amount = it }
        }
        SwitchRow("Amount changes each time", "You type it when you pay", changes) { changes = it }
        DateRow("Due date", LocalDate.ofEpochDay(dueDay), data.today.minusYears(1)..LATEST_DATE, data.today) { dueDay = it.toEpochDay() }
        PickRow("Repeats", Repeat.entries, repeat, { it.label }) { repeat = it }
        PickRow("Paid from", data.activeWallets, data.wallet(walletId), { it.wallet.name }) { walletId = it.wallet.id }
        PickRow("Category", spending, data.categories.firstOrNull { it.id == categoryId }, { it.name }) { categoryId = it.id }
        ReminderPicker(reminders) { reminders = it }
        MainButton("Save bill", Modifier.fillMaxWidth().padding(top = 28.dp), name.isNotBlank() && (changes || (data.money.parse(amount) ?: 0) > 0)) { askThenSave() }
        if (old != null) DeleteBill(old)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReminderPicker(reminders: String, onChange: (String) -> Unit) = Section("Remind me") {
    val chosen = reminders.split(',').mapNotNull { it.toIntOrNull() }.toSet()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        REMINDER_CHOICES.forEach { days ->
            Chip(reminderName(days), days in chosen) {
                onChange((if (days in chosen) chosen - days else chosen + days).sortedDescending().joinToString(","))
            }
        }
    }
    val time = clockText(LocalData.current.settings.reminderTime)
    Hint("At $time. An unpaid bill also reminds you for 3 days after its due date.", Modifier.padding(top = 8.dp))
}

@Composable
private fun DeleteBill(bill: Bill) {
    val app = LocalApp.current
    var asking by remember { mutableStateOf(false) }
    QuietButton("Delete bill", Modifier.fillMaxWidth().padding(top = 10.dp), danger = true) { asking = true }
    if (asking) {
        ConfirmDialog("Delete ${bill.name}?", "Its reminders stop. Payments you already made stay in History.", "Delete", true, { asking = false }) {
            app.change(onDone = { app.back(); app.closeBill(bill.id) }) { app.ledger.deleteBill(bill.id) }
        }
    }
}
