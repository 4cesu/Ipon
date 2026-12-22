package io.github.x4cesu.ipon.ui.more

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.x4cesu.ipon.data.EntryFilter
import io.github.x4cesu.ipon.data.Wallet
import io.github.x4cesu.ipon.data.WalletBalance
import io.github.x4cesu.ipon.ui.LocalApp
import io.github.x4cesu.ipon.ui.LocalData
import io.github.x4cesu.ipon.ui.Screen
import io.github.x4cesu.ipon.ui.components.AmountInput
import io.github.x4cesu.ipon.ui.components.BigAmount
import io.github.x4cesu.ipon.ui.components.Chip
import io.github.x4cesu.ipon.ui.components.FormDialog
import io.github.x4cesu.ipon.ui.components.Hint
import io.github.x4cesu.ipon.ui.components.IconPicker
import io.github.x4cesu.ipon.ui.components.IponIcons
import io.github.x4cesu.ipon.ui.components.ItemRow
import io.github.x4cesu.ipon.ui.components.Line
import io.github.x4cesu.ipon.ui.components.LinkRow
import io.github.x4cesu.ipon.ui.components.MainButton
import io.github.x4cesu.ipon.ui.components.NOTE_COLORS
import io.github.x4cesu.ipon.ui.components.QuietButton
import io.github.x4cesu.ipon.ui.components.Section
import io.github.x4cesu.ipon.ui.components.Segments
import io.github.x4cesu.ipon.ui.components.SubPage
import io.github.x4cesu.ipon.ui.components.TextInput
import io.github.x4cesu.ipon.ui.components.rememberText
import io.github.x4cesu.ipon.ui.components.type

@Composable
fun WalletsPage() {
    val app = LocalApp.current
    val data = LocalData.current
    SubPage("Wallets", app::back, { MainButton("Add") { app.open(Screen.WALLET_FORM) } }) {
        WalletGroup("Spending", data.activeWallets.filter { !it.wallet.isSavings })
        WalletGroup("Savings", data.activeWallets.filter { it.wallet.isSavings })
        WalletGroup("Archived", data.wallets.filter { it.wallet.archived })
    }
}

@Composable
private fun WalletGroup(title: String, wallets: List<WalletBalance>) {
    val app = LocalApp.current
    val data = LocalData.current
    if (wallets.isEmpty()) return
    Section(title) {
        wallets.forEachIndexed { index, item ->
            if (index > 0) Line()
            ItemRow(item.wallet.name, icon = IponIcons.named(item.wallet.icon), onClick = { app.open(Screen.WALLET_FORM, item.wallet.id) }) {
                Text(data.show(item.balance), style = type.titleMedium)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorPicker(selected: Int, onPick: (Int) -> Unit) {
    Column(Modifier.padding(top = 12.dp)) {
        Text("Note colour", style = type.titleMedium)
        FlowRow(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
            NOTE_COLORS.forEachIndexed { index, color ->
                Box(contentAlignment = Alignment.CenterStart) {
                    Chip("      ${color.name}", index == selected.mod(NOTE_COLORS.size)) { onPick(index) }
                    Box(Modifier.padding(start = 12.dp).size(18.dp).background(color.paper, RoundedCornerShape(5.dp)))
                }
            }
        }
    }
}

@Composable
fun WalletForm(id: Long) {
    val app = LocalApp.current
    val data = LocalData.current
    val current = data.wallet(id)
    val old = remember(id) { current?.wallet }
    var name by rememberText(old?.name.orEmpty())
    var savings by rememberSaveable { mutableStateOf(old?.isSavings ?: false) }
    var color by rememberSaveable { mutableIntStateOf(old?.color ?: data.wallets.size) }
    var icon by rememberText(old?.icon ?: "wallet")
    var start by rememberText()

    SubPage(if (old == null) "Add wallet" else "Edit wallet", app::back) {
        if (current != null) CurrentBalance(current)
        Column(Modifier.padding(top = 16.dp), Arrangement.spacedBy(12.dp)) {
            TextInput("Name", name) { name = it }
            Segments(listOf(false, true), savings, { if (it) "Savings" else "Spending" }) { savings = it }
            if (old == null) AmountInput("How much is in it now?", start, data.money, allowNegative = true) { start = it }
        }
        ColorPicker(color) { color = it }
        IconPicker(icon) { icon = it }
        MainButton("Save wallet", Modifier.fillMaxWidth().padding(top = 28.dp), name.isNotBlank()) {
            app.change(onDone = app::back) {
                // Read again, because Fix balance may have changed the starting balance meanwhile.
                val base = app.ledger.wallet(id) ?: Wallet(name = name, startingBalance = data.money.parse(start) ?: 0)
                app.ledger.saveWallet(base.copy(name = name, isSavings = savings, color = color, icon = icon))
            }
        }
        if (old != null && current != null) {
            val archived = current.wallet.archived
            QuietButton(if (archived) "Use this wallet again" else "Archive wallet", Modifier.fillMaxWidth().padding(top = 10.dp)) {
                app.change(onDone = app::back) { app.ledger.setWalletArchived(id, !archived) }
            }
            if (!archived) Hint("Archiving hides an empty wallet. Its history is kept.", Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun CurrentBalance(current: WalletBalance) {
    val app = LocalApp.current
    val data = LocalData.current
    var fixing by remember { mutableStateOf(false) }
    Hint("Balance", Modifier.padding(top = 12.dp))
    BigAmount(data.show(current.balance))
    LinkRow("Fix balance", "If the real amount is different") { fixing = true }
    Line()
    LinkRow("See its history") {
        app.setFilter { EntryFilter(walletId = current.wallet.id) }
        app.open(Screen.HISTORY)
    }
    if (fixing) FixBalanceDialog(current) { fixing = false }
}

@Composable
private fun FixBalanceDialog(current: WalletBalance, onClose: () -> Unit) {
    val app = LocalApp.current
    val money = LocalData.current.money
    var text by rememberText()
    val real = money.parse(text)
    FormDialog("Fix balance", enabled = real != null, onDismiss = onClose, onConfirm = {
        if (real != null) app.change(onDone = { onClose(); app.say("Balance fixed") }) { app.ledger.fixBalance(current.wallet.id, real) }
    }) {
        Text("Type how much is really in ${current.wallet.name}. This does not add an expense or income.")
        AmountInput("Real amount", text, money, allowNegative = true) { text = it }
    }
}
