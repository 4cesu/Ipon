package io.github.x4cesu.ipon.ui.utang

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.x4cesu.ipon.data.Person
import io.github.x4cesu.ipon.data.UtangDetails
import io.github.x4cesu.ipon.domain.dueText
import io.github.x4cesu.ipon.ui.AppData
import io.github.x4cesu.ipon.ui.EmptyText
import io.github.x4cesu.ipon.ui.LocalApp
import io.github.x4cesu.ipon.ui.LocalData
import io.github.x4cesu.ipon.ui.Screen
import io.github.x4cesu.ipon.ui.components.AmountInput
import io.github.x4cesu.ipon.ui.components.Banknote
import io.github.x4cesu.ipon.ui.components.BigAmount
import io.github.x4cesu.ipon.ui.components.DateRow
import io.github.x4cesu.ipon.ui.components.FormDialog
import io.github.x4cesu.ipon.ui.components.Hint
import io.github.x4cesu.ipon.ui.components.IponIcons
import io.github.x4cesu.ipon.ui.components.ItemRow
import io.github.x4cesu.ipon.ui.components.Line
import io.github.x4cesu.ipon.ui.components.MainButton
import io.github.x4cesu.ipon.ui.components.NOTE_COLORS
import io.github.x4cesu.ipon.ui.components.PickRow
import io.github.x4cesu.ipon.ui.components.QuietButton
import io.github.x4cesu.ipon.ui.components.RoundIcon
import io.github.x4cesu.ipon.ui.components.Section
import io.github.x4cesu.ipon.ui.components.SubPage
import io.github.x4cesu.ipon.ui.components.TextInput
import io.github.x4cesu.ipon.ui.components.colors
import io.github.x4cesu.ipon.ui.components.longDate
import io.github.x4cesu.ipon.ui.components.rememberText
import io.github.x4cesu.ipon.ui.components.type
import java.time.LocalDate

private val ORANGE = NOTE_COLORS[0]
private val GREEN = NOTE_COLORS[2]
private const val MAX_MESSAGE = 500

/** One line for Home and More. */
fun utangText(data: AppData): String {
    val parts = listOf("owed to you" to data.unpaid(true), "you owe" to data.unpaid(false)).filter { it.second > 0 }
    return if (parts.isEmpty()) "Track who owes whom" else parts.joinToString(", ") { (label, amount) -> "${data.show(amount)} $label" }
}

/** Above zero when they owe the user more than the other way around. */
private fun net(utangs: List<UtangDetails>) = utangs.sumOf { if (it.utang.owedToMe) it.left else -it.left }

private fun netText(utangs: List<UtangDetails>) = when {
    utangs.all { it.left == 0L } -> "Settled"
    net(utangs) > 0 -> "Owes you"
    net(utangs) < 0 -> "You owe"
    else -> "Even"
}

private fun signed(data: AppData, amount: Long) = when {
    amount == 0L || data.settings.hideAmounts -> data.show(amount)
    amount > 0 -> "+" + data.show(amount)
    else -> data.show(amount)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UtangPage() {
    val app = LocalApp.current
    val data = LocalData.current
    SubPage("Utang", app::back) {
        Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(10.dp)) {
            listOf(Triple("Owed to me", GREEN, true), Triple("I owe", ORANGE, false)).forEach { (label, note, mine) ->
                Banknote(note) {
                    Text(label, Modifier.weight(1f), style = type.titleMedium)
                    Text(data.show(data.unpaid(mine)), style = type.titleLarge)
                }
            }
        }
        FlowRow(Modifier.padding(vertical = 18.dp), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(10.dp)) {
            MainButton("Add utang") { app.open(Screen.UTANG_FORM) }
            QuietButton("Split a bill") { app.open(Screen.SPLIT_FORM) }
        }
        if (data.utangs.isEmpty()) EmptyText("Lent money, borrowed some, or shared a bill? Add it here and Ipon keeps track of what is left.")
        // Open ones first, with the nearest due date on top.
        val people = data.utangs.groupBy { it.person }.toList().sortedWith(
            compareBy({ (_, all) -> all.all { it.left == 0L } }, { (_, all) -> nextDue(all) ?: LocalDate.MAX }, { (person, _) -> person.name.lowercase() }),
        )
        people.forEach { (person, all) ->
            PersonRow(person, all, data) { app.open(Screen.PERSON, person.id) }
            Line()
        }
    }
}

private fun nextDue(utangs: List<UtangDetails>) = utangs.filter { it.left > 0 }.mapNotNull { it.utang.dueDate }.minOrNull()

@Composable
private fun PersonRow(person: Person, utangs: List<UtangDetails>, data: AppData, onClick: () -> Unit) {
    val open = utangs.filter { it.left > 0 }
    val due = nextDue(open)
    val only = open.singleOrNull()
    val sum = net(open)
    val direction = netText(open).takeIf { open.isNotEmpty() }
    val what = when {
        open.isEmpty() -> "Settled"
        only != null && only.paid > 0 -> "${data.show(only.paid)} of ${data.show(only.utang.amount)} paid"
        only != null -> only.utang.note.ifBlank { null }
        else -> "${open.size} open"
    }
    val late = due != null && due < data.today
    ItemRow(
        person.name, listOfNotNull(direction, what, due?.let { dueText(it, data.today) }).joinToString(", "),
        detailColor = if (late) colors.bad else colors.soft, onClick = onClick,
    ) {
        Text(signed(data, sum), color = if (sum > 0) colors.good else colors.ink, style = type.titleMedium)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PersonPage(id: Long) {
    val app = LocalApp.current
    val data = LocalData.current
    val all = data.utangs.filter { it.person.id == id }
    val person = all.firstOrNull()?.person
    var renaming by rememberSaveable { mutableStateOf(false) }
    var reminding by rememberSaveable { mutableStateOf(false) }
    SubPage(person?.name ?: "Utang", app::back, action = { if (person != null) RoundIcon(IponIcons.Edit, "Change name") { renaming = true } }) {
        if (person == null) {
            EmptyText("There is no utang here anymore.")
            return@SubPage
        }
        val sum = net(all)
        Hint(netText(all))
        BigAmount(data.show(kotlin.math.abs(sum)))
        val owed = all.filter { it.utang.owedToMe && it.left > 0 }
        FlowRow(Modifier.padding(top = 16.dp), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(10.dp)) {
            // A negative id means a new utang with this person.
            MainButton("Add utang") { app.open(Screen.UTANG_FORM, -id) }
            if (owed.isNotEmpty()) QuietButton("Send reminder") { reminding = true }
        }
        all.filter { it.left > 0 }.forEach { UtangBlock(it, data) }
        all.filter { it.left == 0L }.forEach { UtangBlock(it, data) }
        if (renaming) RenameDialog(person) { renaming = false }
        if (reminding) MessageDialog(reminderMessage(person.name, owed, data)) { reminding = false }
    }
}

@Composable
private fun ColumnScope.UtangBlock(details: UtangDetails, data: AppData) {
    val app = LocalApp.current
    val utang = details.utang
    var paying by rememberSaveable(utang.id) { mutableStateOf(false) }
    val due = utang.dueDate?.takeIf { details.left > 0 }
    val state = when {
        utang.forgiven -> "Forgiven"
        details.left == 0L -> "Paid"
        details.paid > 0 -> "${data.show(details.paid)} of ${data.show(utang.amount)} paid"
        else -> null
    }
    Section(utang.note.ifBlank { if (utang.owedToMe) "They owe you" else "You owe" }) {
        ItemRow(
            listOfNotNull(if (utang.owedToMe) "Owed to you" else "You owe", state).joinToString(", "),
            listOfNotNull("From ${longDate(utang.date)}", due?.let { dueText(it, data.today) }).joinToString(". "),
            detailColor = if (due != null && due < data.today) colors.bad else colors.soft, onClick = { app.open(Screen.UTANG_FORM, utang.id) },
        ) { Text(data.show(if (details.left > 0) details.left else utang.amount), color = if (details.left > 0) colors.ink else colors.soft, style = type.titleMedium) }
        details.payments.forEach { paid ->
            Line()
            ItemRow("Payment", longDate(paid.date), onClick = { app.open(Screen.ENTRY, paid.id) }) { Text(data.show(paid.amount)) }
        }
        if (details.left > 0) MainButton(if (utang.owedToMe) "They paid" else "I paid", Modifier.padding(top = 6.dp)) { paying = true }
    }
    if (paying) PayUtangDialog(details, data) { paying = false }
}

@Composable
private fun PayUtangDialog(details: UtangDetails, data: AppData, onClose: () -> Unit) {
    val app = LocalApp.current
    val utang = details.utang
    var amount by rememberText(data.money.plain(details.left))
    val usual = data.activeWallets.firstOrNull { it.wallet.id == details.start?.walletId } ?: data.activeWallets.firstOrNull()
    var walletId by rememberSaveable { mutableLongStateOf(usual?.wallet?.id ?: 0) }
    var day by rememberSaveable { mutableLongStateOf(data.today.toEpochDay()) }
    val value = data.money.parse(amount) ?: 0
    FormDialog(if (utang.owedToMe) "${details.person.name} paid" else "Pay ${details.person.name}", "Save payment", value in 1..details.left, onClose, {
        app.act(onClose) { app.ledger.utang.pay(utang.id, value, walletId, LocalDate.ofEpochDay(day)) }
    }) {
        AmountInput("Amount", amount, data.money) { amount = it }
        Hint(if (value > details.left) "Only ${data.money.format(details.left)} is left." else "${data.money.format(details.left)} is left. A part of it is fine too.", color = if (value > details.left) colors.bad else colors.soft)
        PickRow(if (utang.owedToMe) "Into" else "From", data.activeWallets, data.wallet(walletId), { it.wallet.name }) { walletId = it.wallet.id }
        if (!utang.owedToMe && value > (data.wallet(walletId)?.balance ?: 0)) Hint("This wallet will go below zero.", color = colors.bad)
        DateRow("Date", LocalDate.ofEpochDay(day), minOf(utang.date, data.today)..data.today, data.today) { day = it.toEpochDay() }
        data.categories.firstOrNull { it.id == utang.categoryId }?.let { Hint("Counts as ${it.name} spending.") }
    }
}

@Composable
private fun RenameDialog(person: Person, onClose: () -> Unit) {
    val app = LocalApp.current
    var name by rememberText(person.name)
    FormDialog("Change name", "Save", name.isNotBlank(), onClose, { app.act(onClose) { app.ledger.utang.rename(person.id, name) } }) {
        TextInput("Name", name) { name = it }
    }
}

/** Friendly on purpose. The user can change every word before sending. */
private fun reminderMessage(name: String, owed: List<UtangDetails>, data: AppData): String {
    val amount = data.money.format(owed.sumOf { it.left })
    val what = owed.map { it.utang.note.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(", ")
    return if (what.isEmpty()) "Hi $name, paalala lang sa utang na $amount. Salamat!" else "Hi $name, paalala lang sa $amount para sa $what. Salamat!"
}

@Composable
private fun MessageDialog(start: String, onClose: () -> Unit) {
    val context = LocalContext.current
    var text by rememberText(start)
    FormDialog("Send reminder", "Choose app", text.isNotBlank(), onClose, {
        onClose()
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Send reminder"))
    }) {
        OutlinedTextField(text, { text = it.take(MAX_MESSAGE) }, label = { Text("Message") }, minLines = 3)
        Hint("You pick the app and the person. Ipon does not send anything by itself.")
    }
}
