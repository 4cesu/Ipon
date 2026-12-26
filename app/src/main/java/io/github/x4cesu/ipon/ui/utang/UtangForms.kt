package io.github.x4cesu.ipon.ui.utang

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.x4cesu.ipon.data.Share
import io.github.x4cesu.ipon.data.Utang
import io.github.x4cesu.ipon.data.UtangDetails
import io.github.x4cesu.ipon.domain.splitEqually
import io.github.x4cesu.ipon.ui.AppData
import io.github.x4cesu.ipon.ui.EmptyText
import io.github.x4cesu.ipon.ui.LocalApp
import io.github.x4cesu.ipon.ui.LocalData
import io.github.x4cesu.ipon.ui.bills.askingToNotify
import io.github.x4cesu.ipon.ui.components.AmountInput
import io.github.x4cesu.ipon.ui.components.Chip
import io.github.x4cesu.ipon.ui.components.ConfirmDialog
import io.github.x4cesu.ipon.ui.components.DateRow
import io.github.x4cesu.ipon.ui.components.Hint
import io.github.x4cesu.ipon.ui.components.ItemRow
import io.github.x4cesu.ipon.ui.components.Line
import io.github.x4cesu.ipon.ui.components.MainButton
import io.github.x4cesu.ipon.ui.components.PickRow
import io.github.x4cesu.ipon.ui.components.QuietButton
import io.github.x4cesu.ipon.ui.components.Section
import io.github.x4cesu.ipon.ui.components.Segments
import io.github.x4cesu.ipon.ui.components.SubPage
import io.github.x4cesu.ipon.ui.components.TextInput
import io.github.x4cesu.ipon.ui.components.colors
import io.github.x4cesu.ipon.ui.components.rememberText
import io.github.x4cesu.ipon.ui.components.type
import java.time.LocalDate

private val OLDEST: LocalDate = LocalDate.of(2000, 1, 1)
private val LATEST_DUE: LocalDate = LocalDate.of(2100, 1, 1)

/** Decides which wallet changes, and when. */
private enum class Origin(val lent: String?, val borrowed: String) {
    CASH("I lent them money", "They lent me money"),
    PAID_FOR_ME(null, "They paid for something for me"),
    OLD("From before, no wallet changes now", "From before, no wallet changes now"),
}

private fun AppData.names() = utangs.map { it.person.name }.distinct().sortedBy { it.lowercase() }

private fun firstWallet(data: AppData) = data.activeWallets.firstOrNull { !it.wallet.isSavings }?.wallet?.id ?: 0

private fun foodId(data: AppData) = data.categories(income = false).let { all -> all.firstOrNull { it.name == "Food" } ?: all.firstOrNull() }?.id ?: 0

@Composable
private fun DueRow(due: Long?, from: LocalDate, today: LocalDate, onChange: (Long?) -> Unit) {
    DateRow("Due date (optional)", due?.let(LocalDate::ofEpochDay), from..LATEST_DUE, today) { onChange(it.toEpochDay()) }
    if (due != null) QuietButton("Remove due date") { onChange(null) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NameChips(names: List<String>, chosen: (String) -> Boolean, onPick: (String) -> Unit) {
    if (names.isEmpty()) return
    FlowRow(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { names.forEach { Chip(it, chosen(it)) { onPick(it) } } }
}

/** [id] is an utang to edit. Zero is a new one, and a negative id is a new one with that person. */
@Composable
fun UtangForm(id: Long) {
    val app = LocalApp.current
    val data = LocalData.current
    val old = remember(id) { data.utangs.firstOrNull { it.utang.id == id } }
    val known = remember(id) { data.utangs.firstOrNull { it.person.id == -id }?.person?.name.orEmpty() }
    var owedToMe by rememberSaveable { mutableStateOf(old?.utang?.owedToMe ?: true) }
    var name by rememberText(old?.person?.name ?: known)
    var amount by rememberText(old?.utang?.amount?.let(data.money::plain).orEmpty())
    var note by rememberText(old?.utang?.note.orEmpty())
    var origin by rememberSaveable { mutableStateOf(if (old == null || old.start != null) Origin.CASH else if (old.utang.categoryId != null) Origin.PAID_FOR_ME else Origin.OLD) }
    var walletId by rememberSaveable { mutableLongStateOf(old?.start?.walletId ?: firstWallet(data)) }
    var categoryId by rememberSaveable { mutableLongStateOf(old?.utang?.categoryId ?: foodId(data)) }
    var day by rememberSaveable { mutableLongStateOf((old?.utang?.date ?: data.today).toEpochDay()) }
    var due by rememberSaveable { mutableStateOf(old?.utang?.dueDate?.toEpochDay()) }
    val value = data.money.parse(amount) ?: 0
    val date = LocalDate.ofEpochDay(day)

    fun save() = app.act(app::back) {
        val utang = Utang(
            old?.utang?.id ?: 0, owedToMe = owedToMe, amount = value, date = date, note = note, dueDate = due?.let(LocalDate::ofEpochDay),
            categoryId = categoryId.takeIf { origin == Origin.PAID_FOR_ME },
        )
        app.ledger.utang.save(name, utang, walletId.takeIf { origin == Origin.CASH })
    }
    val askThenSave = askingToNotify(::save)

    SubPage(if (old == null) "Add utang" else "Change utang", app::back) {
        if (id > 0 && old == null) {
            EmptyText("This utang was deleted.")
            return@SubPage
        }
        if (old == null) {
            Segments(listOf(true, false), owedToMe, { if (it) "They owe me" else "I owe them" }, Modifier.padding(vertical = 12.dp)) {
                owedToMe = it
                if (it && origin == Origin.PAID_FOR_ME) origin = Origin.CASH
            }
            TextInput("Name", name) { name = it }
            NameChips(data.names(), { it.equals(name.trim(), ignoreCase = true) }) { name = it }
        } else {
            Hint(if (owedToMe) "${old.person.name} owes you" else "You owe ${old.person.name}", Modifier.padding(vertical = 8.dp))
        }
        AmountInput("Amount", amount, data.money, Modifier.padding(top = 12.dp)) { amount = it }
        TextInput("What for (optional)", note, Modifier.padding(top = 12.dp)) { note = it }
        fun label(choice: Origin) = (if (owedToMe) choice.lent else choice.borrowed).orEmpty()
        if (old == null) PickRow("What happened", Origin.entries.filter { !owedToMe || it.lent != null }, origin, ::label) { origin = it }
        when (origin) {
            Origin.CASH -> {
                PickRow(if (owedToMe) "Money came from" else "Money went into", data.activeWallets, data.wallet(walletId), { it.wallet.name }) { walletId = it.wallet.id }
                if (owedToMe && (data.wallet(walletId)?.balance ?: 0) + (old?.start?.amount ?: 0) < value) Hint("This wallet will go below zero.", color = colors.bad)
            }
            Origin.PAID_FOR_ME -> if (old == null) {
                val spending = data.categories(income = false)
                PickRow("Category", spending, spending.firstOrNull { it.id == categoryId }, { it.name }) { categoryId = it.id }
                Hint("It counts as spending when you pay them back.")
            }
            Origin.OLD -> Unit
        }
        DateRow("Date", date, OLDEST..data.today, data.today) { day = it.toEpochDay() }
        DueRow(due, date, data.today) { due = it }
        MainButton("Save utang", Modifier.fillMaxWidth().padding(top = 28.dp), name.isNotBlank() && value > 0) { if (due != null) askThenSave() else save() }
        if (old != null) CloseUtang(old)
    }
}

@Composable
private fun CloseUtang(details: UtangDetails) {
    val app = LocalApp.current
    val id = details.utang.id
    var deleting by remember { mutableStateOf(false) }
    if (details.utang.forgiven || details.left > 0) {
        QuietButton(if (details.utang.forgiven) "Open again" else "Forgive what is left", Modifier.fillMaxWidth().padding(top = 28.dp)) {
            app.act(app::back) { app.ledger.utang.setForgiven(id, !details.utang.forgiven) }
        }
    }
    QuietButton("Delete utang", Modifier.fillMaxWidth().padding(top = 10.dp), danger = true) { deleting = true }
    if (deleting) {
        ConfirmDialog(
            "Delete this utang?", "Use this for mistakes. The utang and its payments leave your history, and your wallets change back.",
            "Delete", true, { deleting = false },
        ) { app.act(app::back) { app.ledger.utang.delete(id) } }
    }
}

@Composable
fun SplitForm() {
    val app = LocalApp.current
    val data = LocalData.current
    var total by rememberText()
    var note by rememberText()
    var payer by rememberSaveable { mutableStateOf<String?>(null) }
    var walletId by rememberSaveable { mutableLongStateOf(firstWallet(data)) }
    var categoryId by rememberSaveable { mutableLongStateOf(foodId(data)) }
    var added by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var joined by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var typed by rememberText()
    var equal by rememberSaveable { mutableStateOf(true) }
    var exact by rememberSaveable { mutableStateOf(emptyMap<String, String>()) }
    var day by rememberSaveable { mutableLongStateOf(data.today.toEpochDay()) }
    var due by rememberSaveable { mutableStateOf<Long?>(null) }

    val names = (data.names() + added).distinctBy { it.lowercase() }
    val bill = data.money.parse(total) ?: 0
    // Whoever paid is always part of the split.
    val others = joined.filter { it != payer }
    val shares = splitEqually(bill, others.size + if (payer == null) 1 else 2)
    val owed = others.mapIndexed { index, name -> Share(name, if (equal) shares[index + 1] else data.money.parse(exact[name].orEmpty()) ?: 0) }
    // Someone else paid: only the user's own part matters here.
    val mine = if (payer == null) bill - owed.sumOf { it.amount } else if (equal) shares.last() else data.money.parse(exact[ME].orEmpty()) ?: 0
    val date = LocalDate.ofEpochDay(day)
    val problem = when {
        bill <= 0 -> "Type the total of the bill."
        typed.isNotBlank() -> "Tap Add to include ${typed.trim()}, or clear the name."
        payer == null && others.isEmpty() -> "Pick who joined."
        payer == null && owed.any { it.amount <= 0 } -> "Type how much each person owes."
        payer == null && mine < 0 -> "The shares are ${data.money.format(-mine)} more than the bill."
        payer != null && mine !in 1..bill -> "Type your share of the bill."
        else -> null
    }

    fun save() = app.act(app::back) {
        val dueDate = due?.let(LocalDate::ofEpochDay)
        val paidBy = payer
        if (paidBy == null) {
            app.ledger.utang.split(bill, note, walletId, categoryId, date, dueDate, owed)
        } else {
            app.ledger.utang.save(paidBy, Utang(owedToMe = false, amount = mine, date = date, note = note, dueDate = dueDate, categoryId = categoryId), null)
        }
    }
    val askThenSave = askingToNotify(::save)

    SubPage("Split a bill", app::back) {
        AmountInput("Total", total, data.money, Modifier.padding(top = 12.dp)) { total = it }
        TextInput("What for, such as Lunch", note, Modifier.padding(top = 12.dp)) { note = it }
        Section("Who joined, besides you") {
            NameChips(names, { it in joined || it == payer }) { name -> if (name != payer) joined = if (name in joined) joined - name else joined + name }
            Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                TextInput("Add a name", typed, Modifier.weight(1f)) { typed = it }
                QuietButton("Add", enabled = typed.isNotBlank()) {
                    val name = names.firstOrNull { it.equals(typed.trim(), ignoreCase = true) } ?: typed.trim()
                    added = added + name
                    joined = (joined + name).distinct()
                    typed = ""
                }
            }
        }
        PickRow("Paid by", listOf(ME) + names, payer ?: ME, { if (it == ME) "Me" else it }) { name -> payer = name.takeIf { it != ME } }
        if (payer == null) {
            PickRow("From", data.activeWallets, data.wallet(walletId), { it.wallet.name }) { walletId = it.wallet.id }
            if (bill > (data.wallet(walletId)?.balance ?: 0)) Hint("This wallet will go below zero.", color = colors.bad)
        }
        val spending = data.categories(income = false)
        val category = spending.firstOrNull { it.id == categoryId }
        PickRow("Category of your share", spending, category, { it.name }) { categoryId = it.id }
        DateRow("Date", date, OLDEST..data.today, data.today) { day = it.toEpochDay() }
        DueRow(due, date, data.today) { due = it }

        Section("Shares") {
            Segments(listOf(true, false), equal, { if (it) "Equal" else "Exact amounts" }) { equal = it }
            val counts = "Counts as ${category?.name.orEmpty()} spending" + if (payer == null) "" else " when you pay $payer back"
            if (payer != null && !equal) {
                AmountInput("My share", exact[ME].orEmpty(), data.money, Modifier.padding(top = 12.dp)) { exact = exact + (ME to it) }
            } else {
                ItemRow("Me", counts) { Text(data.money.format(mine), color = if (mine < 0) colors.bad else colors.ink, style = type.titleMedium) }
            }
            if (payer == null) {
                owed.forEach { share ->
                    Line()
                    if (equal) {
                        ItemRow(share.name, "Owes me") { Text(data.money.format(share.amount), style = type.titleMedium) }
                    } else {
                        AmountInput("${share.name} owes me", exact[share.name].orEmpty(), data.money, Modifier.padding(vertical = 8.dp)) { exact = exact + (share.name to it) }
                    }
                }
            } else {
                Hint("Only what you owe $payer is saved.", Modifier.padding(top = 6.dp))
            }
        }
        if (problem != null) Hint(problem, Modifier.padding(top = 20.dp))
        MainButton("Save split", Modifier.fillMaxWidth().padding(top = 12.dp), problem == null) { if (due != null) askThenSave() else save() }
    }
}

/** Not a possible name, because names are trimmed. */
private const val ME = " "
