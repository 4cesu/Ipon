package io.github.x4cesu.ipon.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.x4cesu.ipon.data.BudgetUse
import io.github.x4cesu.ipon.domain.BUDGET_CLOSE
import io.github.x4cesu.ipon.domain.BUDGET_FULL
import io.github.x4cesu.ipon.domain.percentUsed
import io.github.x4cesu.ipon.ui.AppData
import io.github.x4cesu.ipon.ui.LocalApp
import io.github.x4cesu.ipon.ui.LocalData
import io.github.x4cesu.ipon.ui.Screen
import io.github.x4cesu.ipon.ui.bills.BillRow
import io.github.x4cesu.ipon.ui.components.BigAmount
import io.github.x4cesu.ipon.ui.components.Hint
import io.github.x4cesu.ipon.ui.components.IponIcons
import io.github.x4cesu.ipon.ui.components.Line
import io.github.x4cesu.ipon.ui.components.LinkRow
import io.github.x4cesu.ipon.ui.components.LocalWide
import io.github.x4cesu.ipon.ui.components.Meter
import io.github.x4cesu.ipon.ui.components.NoteStack
import io.github.x4cesu.ipon.ui.components.RoundIcon
import io.github.x4cesu.ipon.ui.components.Section
import io.github.x4cesu.ipon.ui.components.colors
import io.github.x4cesu.ipon.ui.components.edge
import io.github.x4cesu.ipon.ui.components.type
import io.github.x4cesu.ipon.ui.history.EntryRow
import io.github.x4cesu.ipon.ui.more.UpdateCard
import io.github.x4cesu.ipon.ui.utang.utangText

/** Bills due within this many days are shown as "to pay". */
const val SOON_DAYS = 7L

@Composable
fun HomeScreen() {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = edge).padding(top = 24.dp, bottom = 104.dp)) {
        UpdateCard(Modifier.padding(bottom = 20.dp))
        if (LocalWide.current) {
            Row(horizontalArrangement = Arrangement.spacedBy(52.dp)) {
                Column(Modifier.weight(1.05f)) { Balances() }
                Column(Modifier.weight(1f)) { Plans() }
            }
        } else {
            Balances()
            Plans()
        }
    }
}

@Composable
private fun Balances() {
    val app = LocalApp.current
    val data = LocalData.current
    val hidden = data.settings.hideAmounts
    Row {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
            Hint("Total balance")
            BigAmount(data.show(data.activeWallets.sumOf { it.balance }))
            Hint("${data.show(data.activeWallets.filter { it.wallet.isSavings }.sumOf { it.balance })} of this is savings")
        }
        RoundIcon(if (hidden) IponIcons.EyeOff else IponIcons.Eye, if (hidden) "Show amounts" else "Hide amounts") {
            app.set { it.copy(hideAmounts = !hidden) }
        }
    }
    NoteStack(data.activeWallets, data::show, { app.open(Screen.WALLET_FORM, it) }, Modifier.padding(top = 20.dp))
    Row(Modifier.padding(top = 20.dp), Arrangement.spacedBy(28.dp)) {
        Column(Modifier.semantics(mergeDescendants = true) {}) {
            Hint("In this month")
            Text(data.show(data.month.income), color = colors.good, style = type.titleLarge)
        }
        Column(Modifier.semantics(mergeDescendants = true) {}) {
            Hint("Out this month")
            Text(data.show(data.month.expense), style = type.titleLarge)
        }
    }
}

@Composable
private fun Plans() {
    val app = LocalApp.current
    val data = LocalData.current
    val bills = data.bills.filter { it.bill.nextDue <= data.today.plusDays(SOON_DAYS) }
    Section("Bills to pay") {
        bills.forEachIndexed { index, bill ->
            if (index > 0) Line()
            BillRow(bill) { app.open(Screen.BILL, bill.bill.id) }
        }
        if (bills.isEmpty()) Hint(if (data.bills.isEmpty()) "No bills yet. Add them under Bills to get reminders." else "Nothing due in the next 7 days.")
    }
    if (data.utangs.any { it.left > 0 }) {
        Section("Utang") { LinkRow(utangText(data), "Not part of your total balance", IponIcons.People) { app.open(Screen.UTANG) } }
    }
    val close = data.budgets.filter { percentUsed(it.spent, it.budget.monthlyLimit) >= BUDGET_CLOSE }
    if (close.isNotEmpty()) Section("Budgets to watch") { close.forEach { BudgetMeter(it, data) } }
    Section("Latest") {
        data.latest.forEachIndexed { index, entry ->
            if (index > 0) Line()
            EntryRow(entry, showDay = true) { app.open(Screen.ENTRY, entry.entry.id) }
        }
        if (data.latest.isEmpty()) Hint("Nothing here yet. Tap + to add your first expense.")
    }
}

@Composable
fun BudgetMeter(use: BudgetUse, data: AppData, modifier: Modifier = Modifier) {
    val limit = use.budget.monthlyLimit
    val left = limit - use.spent
    val percent = percentUsed(use.spent, limit)
    Column(modifier.fillMaxWidth().padding(vertical = 8.dp).semantics(mergeDescendants = true) {}) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(use.categoryName, Modifier.weight(1f), style = type.titleMedium)
            Text(
                if (left < 0) "${data.show(-left)} over" else "${data.show(left)} left",
                color = if (left < 0) colors.bad else colors.ink, style = if (left < 0) type.titleMedium else type.bodyLarge,
            )
        }
        Meter(percent / 100f, if (percent > BUDGET_FULL) colors.bad else colors.warn, Modifier.padding(top = 7.dp, bottom = 5.dp))
        Hint("$percent% of ${data.show(limit)} used")
    }
}
