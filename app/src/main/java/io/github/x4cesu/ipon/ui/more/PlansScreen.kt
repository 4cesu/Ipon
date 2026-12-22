package io.github.x4cesu.ipon.ui.more

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.x4cesu.ipon.data.Category
import io.github.x4cesu.ipon.data.EntryType
import io.github.x4cesu.ipon.data.Goal
import io.github.x4cesu.ipon.data.RepeatingRule
import io.github.x4cesu.ipon.data.Wallet
import io.github.x4cesu.ipon.domain.Repeat
import io.github.x4cesu.ipon.domain.neededPerMonth
import io.github.x4cesu.ipon.domain.percentUsed
import io.github.x4cesu.ipon.ui.EmptyText
import io.github.x4cesu.ipon.ui.LocalApp
import io.github.x4cesu.ipon.ui.LocalData
import io.github.x4cesu.ipon.ui.Screen
import io.github.x4cesu.ipon.ui.components.AmountInput
import io.github.x4cesu.ipon.ui.components.ConfirmDialog
import io.github.x4cesu.ipon.ui.components.DateRow
import io.github.x4cesu.ipon.ui.components.FormDialog
import io.github.x4cesu.ipon.ui.components.Hint
import io.github.x4cesu.ipon.ui.components.Line
import io.github.x4cesu.ipon.ui.components.LinkRow
import io.github.x4cesu.ipon.ui.components.MAX_NOTE
import io.github.x4cesu.ipon.ui.components.MainButton
import io.github.x4cesu.ipon.ui.components.Meter
import io.github.x4cesu.ipon.ui.components.PickRow
import io.github.x4cesu.ipon.ui.components.QuietButton
import io.github.x4cesu.ipon.ui.components.Section
import io.github.x4cesu.ipon.ui.components.Segments
import io.github.x4cesu.ipon.ui.components.SubPage
import io.github.x4cesu.ipon.ui.components.SwitchRow
import io.github.x4cesu.ipon.ui.components.TextInput
import io.github.x4cesu.ipon.ui.components.colors
import io.github.x4cesu.ipon.ui.components.longDate
import io.github.x4cesu.ipon.ui.components.rememberText
import io.github.x4cesu.ipon.ui.components.type
import io.github.x4cesu.ipon.ui.home.BudgetMeter
import java.time.LocalDate

private val LATEST_DATE: LocalDate = LocalDate.of(2100, 1, 1)

// Savings goals

@Composable
fun GoalsPage() {
    val app = LocalApp.current
    val data = LocalData.current
    SubPage("Savings goals", app::back, { MainButton("Add") { app.open(Screen.GOAL_FORM) } }) {
        if (data.goals.isEmpty()) EmptyText("Pick something to save up for. Ipon shows how far you are, and how much to save each month.")
        Column(Modifier.padding(top = 12.dp)) {
            data.goals.forEachIndexed { index, goal ->
                if (index > 0) Line()
                GoalRow(goal) { app.open(Screen.GOAL_FORM, goal.walletId) }
            }
        }
    }
}

@Composable
private fun GoalRow(goal: Goal, onClick: () -> Unit) {
    val data = LocalData.current
    val wallet = data.wallet(goal.walletId) ?: return
    val percent = percentUsed(wallet.balance.coerceAtLeast(0), goal.target)
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(wallet.wallet.name, Modifier.weight(1f), style = type.titleMedium)
            Text("$percent%", style = type.titleMedium)
        }
        Meter(percent / 100f, colors.chartIn, Modifier.padding(vertical = 7.dp))
        Hint("${data.show(wallet.balance)} of ${data.show(goal.target)}")
        Hint(goalAdvice(goal, wallet.balance, data.today, data::show))
    }
}

private fun goalAdvice(goal: Goal, saved: Long, today: LocalDate, show: (Long) -> String): String {
    val date = goal.targetDate
    return when {
        saved >= goal.target -> "Reached. Well done!"
        date == null -> "${show(goal.target - saved)} to go"
        date < today -> "The date has passed, with ${show(goal.target - saved)} to go"
        else -> "Save ${show(neededPerMonth(goal.target, saved, today, date))} each month to get there by ${longDate(date)}"
    }
}

@Composable
fun GoalForm(id: Long) {
    val app = LocalApp.current
    val data = LocalData.current
    val old = remember(id) { data.goals.firstOrNull { it.walletId == id } }
    val free = data.activeWallets.map { it.wallet }.filter { it.isSavings && data.goals.none { goal -> goal.walletId == it.id } }
    // Zero means: make a new wallet for this goal.
    var walletId by rememberSaveable { mutableLongStateOf(0) }
    var name by rememberText()
    var target by rememberText(old?.target?.let(data.money::plain).orEmpty())
    var day by rememberSaveable { mutableStateOf(old?.targetDate?.toEpochDay()) }
    var deleting by remember { mutableStateOf(false) }
    val amount = data.money.parse(target) ?: 0

    SubPage(if (old == null) "Add goal" else data.wallet(id)?.wallet?.name.orEmpty(), app::back) {
        if (old == null) {
            PickRow("Saved in", listOf(0L) + free.map { it.id }, walletId, { pick -> free.firstOrNull { it.id == pick }?.name ?: "A new savings wallet" }) { walletId = it }
        }
        Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(12.dp)) {
            if (old == null && walletId == 0L) TextInput("What are you saving for?", name) { name = it }
            AmountInput("Target amount", target, data.money) { target = it }
        }
        DateRow("Target date, if you have one", day?.let(LocalDate::ofEpochDay), data.today..LATEST_DATE, data.today.plusMonths(6)) { day = it.toEpochDay() }
        if (day != null) QuietButton("Remove date") { day = null }
        Hint("Progress is the balance of that wallet. Move money into it with a transfer.", Modifier.padding(top = 12.dp))
        MainButton("Save goal", Modifier.fillMaxWidth().padding(top = 28.dp), amount > 0 && (old != null || walletId != 0L || name.isNotBlank())) {
            app.change(onDone = app::back) {
                val wallet = Wallet(id = old?.walletId ?: walletId, name = name, isSavings = true, icon = "savings", color = data.wallets.size)
                app.ledger.saveGoal(Goal(wallet.id, amount, day?.let(LocalDate::ofEpochDay)), newWallet = wallet.takeIf { it.id == 0L })
            }
        }
        if (old != null) QuietButton("Delete goal", Modifier.fillMaxWidth().padding(top = 10.dp), danger = true) { deleting = true }
    }
    if (deleting) {
        ConfirmDialog("Delete this goal?", "The wallet and its money stay.", "Delete", true, { deleting = false }) {
            app.change(onDone = app::back) { app.ledger.deleteGoal(id) }
        }
    }
}

// Budgets

@Composable
fun BudgetsPage() {
    val app = LocalApp.current
    val data = LocalData.current
    var editing by remember { mutableStateOf<Category?>(null) }
    val spending = data.categories(income = false)
    SubPage("Budgets", app::back) {
        Hint("A limit for each calendar month. Ipon warns you at 80% and 100%.", Modifier.padding(top = 4.dp))
        Column(Modifier.padding(top = 12.dp)) {
            data.budgets.forEach { use ->
                BudgetMeter(use, data, Modifier.clickable(role = Role.Button) { editing = data.categories.firstOrNull { it.id == use.budget.categoryId } })
            }
        }
        val without = spending.filter { category -> data.budgets.none { it.budget.categoryId == category.id } }
        if (without.isNotEmpty()) {
            Section("No limit yet") {
                without.sortedBy { it.name }.forEachIndexed { index, category ->
                    if (index > 0) Line()
                    LinkRow(category.name) { editing = category }
                }
            }
        }
    }
    editing?.let { BudgetDialog(it) { editing = null } }
}

@Composable
private fun BudgetDialog(category: Category, onClose: () -> Unit) {
    val app = LocalApp.current
    val data = LocalData.current
    val old = data.budgets.firstOrNull { it.budget.categoryId == category.id }?.budget?.monthlyLimit
    var text by rememberText(old?.let(data.money::plain).orEmpty())
    val limit = data.money.parse(text) ?: 0
    FormDialog("${category.name} budget", enabled = limit > 0, onDismiss = onClose, onConfirm = { app.change(onClose) { app.ledger.setBudget(category.id, limit) } }) {
        AmountInput("Limit for each month", text, data.money) { text = it }
        if (old != null) QuietButton("Remove limit", danger = true) { app.change(onClose) { app.ledger.setBudget(category.id, null) } }
    }
}

// Repeating entries

@Composable
fun RulesPage() {
    val app = LocalApp.current
    val data = LocalData.current
    SubPage("Repeating entries", app::back, { MainButton("Add") { app.open(Screen.RULE_FORM) } }) {
        Hint("For money that moves by itself, such as salary or a subscription. For something you pay by hand, add a bill instead.", Modifier.padding(top = 4.dp))
        Column(Modifier.padding(top = 12.dp)) {
            data.rules.forEachIndexed { index, rule ->
                if (index > 0) Line()
                val next = when {
                    rule.paused -> "Paused"
                    rule.nextDate == null -> "Ended"
                    else -> "Next on ${longDate(rule.nextDate)}"
                }
                val name = rule.note.ifBlank { data.categories.firstOrNull { it.id == rule.categoryId }?.name ?: rule.type.label }
                LinkRow(name, "${data.show(rule.amount)}, ${rule.repeat.label.lowercase()}. $next") { app.open(Screen.RULE_FORM, rule.id) }
            }
        }
    }
}

@Composable
fun RuleForm(id: Long) {
    val app = LocalApp.current
    val data = LocalData.current
    val old = remember(id) { data.rules.firstOrNull { it.id == id } }
    val spendingWallet = data.activeWallets.firstOrNull { !it.wallet.isSavings } ?: data.activeWallets.firstOrNull()
    var kind by rememberSaveable { mutableStateOf(old?.type ?: EntryType.INCOME) }
    var amount by rememberText(old?.amount?.let(data.money::plain).orEmpty())
    var walletId by rememberSaveable { mutableLongStateOf(old?.walletId ?: spendingWallet?.wallet?.id ?: 0) }
    var toWalletId by rememberSaveable { mutableLongStateOf(old?.toWalletId ?: 0) }
    var categoryId by rememberSaveable { mutableLongStateOf(old?.categoryId ?: 0) }
    var note by rememberText(old?.note.orEmpty())
    var repeat by rememberSaveable { mutableStateOf(old?.repeat ?: Repeat.MONTHLY) }
    var startDay by rememberSaveable { mutableLongStateOf((old?.startDate ?: data.today).toEpochDay()) }
    var endDay by rememberSaveable { mutableStateOf(old?.endDate?.toEpochDay()) }
    val value = data.money.parse(amount) ?: 0
    val start = LocalDate.ofEpochDay(startDay)
    val transfer = kind == EntryType.TRANSFER

    SubPage(if (old == null) "Add repeating entry" else "Edit repeating entry", app::back) {
        Column(Modifier.padding(top = 16.dp), Arrangement.spacedBy(12.dp)) {
            Segments(EntryType.entries, kind, { it.label }) { kind = it; categoryId = 0 }
            AmountInput("Amount", amount, data.money) { amount = it }
            TextInput("Note, such as Salary", note, max = MAX_NOTE) { note = it }
        }
        PickRow(if (kind == EntryType.INCOME) "Into" else "From", data.activeWallets, data.wallet(walletId), { it.wallet.name }) { walletId = it.wallet.id }
        if (transfer) {
            PickRow("To", data.activeWallets.filter { it.wallet.id != walletId }, data.wallet(toWalletId), { it.wallet.name }) { toWalletId = it.wallet.id }
        } else {
            val choices = data.categories(kind == EntryType.INCOME)
            PickRow("Category", choices, data.categories.firstOrNull { it.id == categoryId }, { it.name }) { categoryId = it.id }
        }
        PickRow("Repeats", Repeat.entries - Repeat.ONCE, repeat, { it.label }) { repeat = it }
        DateRow("First date", start, data.today.minusYears(1)..LATEST_DATE, data.today) { startDay = it.toEpochDay() }
        DateRow("Last date, if it ends", endDay?.let(LocalDate::ofEpochDay), start..LATEST_DATE, start) { endDay = it.toEpochDay() }
        if (endDay != null) QuietButton("Remove last date") { endDay = null }
        Hint("Starts today or later. Entries you already have do not change.", Modifier.padding(top = 12.dp))
        MainButton("Save", Modifier.fillMaxWidth().padding(top = 28.dp), value > 0) {
            val rule = RepeatingRule(
                id, kind, value, walletId, toWalletId.takeIf { transfer && it != 0L }, categoryId.takeIf { !transfer && it != 0L }, note,
                repeat, start, endDay?.let(LocalDate::ofEpochDay), start, old?.paused ?: false,
            )
            app.change(onDone = app::back) {
                app.ledger.saveRule(rule)
                app.ledger.addDueRepeats()
            }
        }
        if (old != null) RuleActions(old)
    }
}

@Composable
private fun RuleActions(rule: RepeatingRule) {
    val app = LocalApp.current
    var deleting by remember { mutableStateOf(false) }
    val paused = LocalData.current.rules.firstOrNull { it.id == rule.id }?.paused ?: rule.paused
    SwitchRow("Paused", "Dates that pass while paused are skipped", paused) { on -> app.change { app.ledger.setRulePaused(rule.id, on) } }
    QuietButton("Delete", Modifier.fillMaxWidth().padding(top = 10.dp), danger = true) { deleting = true }
    if (deleting) {
        ConfirmDialog("Delete this repeating entry?", "Entries it already added stay in History.", "Delete", true, { deleting = false }) {
            app.change(onDone = app::back) { app.ledger.deleteRule(rule.id) }
        }
    }
}
