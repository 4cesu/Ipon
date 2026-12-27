package io.github.x4cesu.ipon.ui.entry

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.x4cesu.ipon.data.Entry
import io.github.x4cesu.ipon.data.EntryType
import io.github.x4cesu.ipon.data.WalletBalance
import io.github.x4cesu.ipon.ui.LocalApp
import io.github.x4cesu.ipon.ui.LocalData
import io.github.x4cesu.ipon.ui.components.Banknote
import io.github.x4cesu.ipon.ui.components.BigAmount
import io.github.x4cesu.ipon.ui.components.Chip
import io.github.x4cesu.ipon.ui.components.DateDialog
import io.github.x4cesu.ipon.ui.components.Hint
import io.github.x4cesu.ipon.ui.components.IponIcons
import io.github.x4cesu.ipon.ui.components.LocalWide
import io.github.x4cesu.ipon.ui.components.MAX_NOTE
import io.github.x4cesu.ipon.ui.components.MainButton
import io.github.x4cesu.ipon.ui.components.PickDialog
import io.github.x4cesu.ipon.ui.components.RoundIcon
import io.github.x4cesu.ipon.ui.components.Segments
import io.github.x4cesu.ipon.ui.components.TextInput
import io.github.x4cesu.ipon.ui.components.colors
import io.github.x4cesu.ipon.ui.components.dayText
import io.github.x4cesu.ipon.ui.components.noteColor
import io.github.x4cesu.ipon.ui.components.type
import java.time.LocalDate

private val OLDEST: LocalDate = LocalDate.of(2000, 1, 1)

/** What is being typed. An id of 0 means "not chosen yet". */
private data class Draft(
    val type: EntryType, val digits: String, val walletId: Long, val toWalletId: Long, val categoryId: Long, val day: Long, val note: String,
)

/** Keeps the typed values through a rotation. */
private val DraftSaver = listSaver<Draft, Any>(
    save = { listOf(it.type.name, it.digits, it.walletId, it.toWalletId, it.categoryId, it.day, it.note) },
    restore = {
        Draft(EntryType.valueOf(it[0] as String), it[1] as String, it[2] as Long, it[3] as Long, it[4] as Long, it[5] as Long, it[6] as String)
    },
)

@Composable
fun EntryScreen(id: Long) {
    val app = LocalApp.current
    val data = LocalData.current
    if (id == 0L) {
        val wallets = data.activeWallets
        val first = wallets.firstOrNull { it.wallet.id == data.settings.lastWalletId } ?: wallets.firstOrNull() ?: return
        EntryForm(Draft(EntryType.EXPENSE, "", first.wallet.id, 0, 0, data.today.toEpochDay(), ""), null)
    } else {
        val details by remember(id) { app.ledger.entry(id) }.collectAsStateWithLifecycle(null)
        val old = details?.entry ?: return
        val digits = data.money.plain(old.amount).let { if ('.' in it) it.trimEnd('0').trimEnd('.') else it }
        EntryForm(Draft(old.type, digits, old.walletId, old.toWalletId ?: 0, old.categoryId ?: 0, old.date.toEpochDay(), old.note), old)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntryForm(start: Draft, old: Entry?) {
    val app = LocalApp.current
    val money = LocalData.current.money
    var draft by rememberSaveable(stateSaver = DraftSaver) { mutableStateOf(start) }
    val amount = money.parse(draft.digits.trimEnd('.')) ?: 0
    val save = {
        app.act(onDone = app::back) {
            val entry = draft.toEntry(old, amount)
            val undo = app.ledger.save(entry)
            app.container.settings.update { it.copy(lastWalletId = entry.walletId) }
            undo
        }
    }
    val head = @Composable { Head(if (old == null) "Add entry" else "Edit entry", draft.type) { draft = draft.copy(type = it, categoryId = 0) } }
    val pad = @Composable { NumberPad { draft = draft.copy(digits = if (it == null) draft.digits.dropLast(1) else money.type(draft.digits, it)) } }
    val button = @Composable { MainButton("Save ${draft.type.label.lowercase()}", Modifier.fillMaxWidth().heightIn(min = 56.dp), amount > 0) { save() } }
    val total = @Composable {
        BigAmount(
            money.formatTyped(draft.digits), Modifier.padding(vertical = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
            type.displayMedium.copy(textAlign = TextAlign.Center),
        )
    }

    BoxWithConstraints(Modifier.fillMaxSize().imePadding().navigationBarsPadding()) {
        val wide = LocalWide.current
        // A phone on its side is wide but not tall, so both sides can scroll.
        val low = maxHeight < 560.dp
        val sides = if (wide) PaddingValues(horizontal = 40.dp, vertical = if (low) 8.dp else 28.dp) else PaddingValues(horizontal = 20.dp, vertical = 12.dp)
        val scroll = rememberScrollState()
        // The fields keep their place when the device turns, and with it open pop-ups.
        Row(Modifier.fillMaxSize().padding(sides), Arrangement.spacedBy(48.dp)) {
            Column(Modifier.weight(1f).then(if (wide) Modifier.verticalScroll(scroll) else Modifier), Arrangement.spacedBy(if (wide) 16.dp else 10.dp)) {
                head()
                if (!wide) total()
                Column(if (wide) Modifier else Modifier.weight(1f).verticalScroll(scroll), Arrangement.spacedBy(12.dp)) { EntryFields(draft, old, amount) { draft = it } }
                // The device keyboard needs the room while a note is typed.
                if (!wide && !WindowInsets.isImeVisible) pad()
                if (!wide) button()
            }
            if (wide) Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(if (low) 6.dp else 16.dp)) { total(); pad(); button() }
        }
    }
}

private fun Draft.toEntry(old: Entry?, amount: Long): Entry {
    val transfer = type == EntryType.TRANSFER
    val day = LocalDate.ofEpochDay(day)
    return (old ?: Entry(type = type, amount = amount, walletId = walletId, date = day, createdAt = 0)).copy(
        type = type, amount = amount, walletId = walletId, date = day, note = note.trim(),
        toWalletId = toWalletId.takeIf { transfer && it != 0L },
        categoryId = categoryId.takeIf { !transfer && it != 0L },
    )
}

@Composable
private fun Head(title: String, selected: EntryType, onType: (EntryType) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(IponIcons.Close, "Close", onClick = LocalApp.current::back)
            Text(title, Modifier.weight(1f).padding(end = 48.dp).semantics { heading() }, style = type.titleMedium, textAlign = TextAlign.Center)
        }
        Segments(EntryType.basic, selected, { it.label }, onSelect = onType)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntryFields(draft: Draft, old: Entry?, amount: Long, onChange: (Draft) -> Unit) {
    val data = LocalData.current
    val wallets = data.wallets.filter { !it.wallet.archived || it.wallet.id == draft.walletId || it.wallet.id == draft.toWalletId }
    val income = draft.type == EntryType.INCOME
    // While editing, the old amount is already part of the balance.
    fun before(id: Long) = (data.wallet(id)?.balance ?: 0) - (old?.effectOn(id) ?: 0)
    val after = before(draft.walletId) + if (income) amount else -amount
    WalletNote(if (income) "Into" else "From", data.wallet(draft.walletId), wallets, after) { onChange(draft.copy(walletId = it)) }
    if (after < 0) Hint("This wallet will go below zero.", color = colors.bad)
    if (draft.type == EntryType.TRANSFER) {
        val others = wallets.filter { it.wallet.id != draft.walletId }
        WalletNote("To", data.wallet(draft.toWalletId), others, before(draft.toWalletId) + amount) { onChange(draft.copy(toWalletId = it)) }
    } else {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            data.categories.filter { it.isIncome == income && (!it.archived || it.id == draft.categoryId) }.forEach { category ->
                Chip(category.name, category.id == draft.categoryId, icon = IponIcons.named(category.icon)) { onChange(draft.copy(categoryId = category.id)) }
            }
        }
    }
    var pickDate by remember { mutableStateOf(false) }
    val date = LocalDate.ofEpochDay(draft.day)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.Bottom) {
        Chip(dayText(date, data.today), false, Modifier.heightIn(min = 56.dp), icon = IponIcons.Calendar) { pickDate = true }
        TextInput("Note", draft.note, Modifier.weight(1f), MAX_NOTE) { onChange(draft.copy(note = it)) }
    }
    if (pickDate) DateDialog(date, OLDEST..data.today, { pickDate = false }) { onChange(draft.copy(day = it.toEpochDay())) }
}

/** How much this entry changed the balance of one wallet. */
private fun Entry.effectOn(wallet: Long): Long = when {
    toWalletId == wallet -> amount
    walletId != wallet -> 0
    type == EntryType.INCOME -> amount
    else -> -amount
}

@Composable
private fun WalletNote(word: String, wallet: WalletBalance?, options: List<WalletBalance>, after: Long, onPick: (Long) -> Unit) {
    val data = LocalData.current
    var open by remember { mutableStateOf(false) }
    Banknote(noteColor(wallet?.wallet?.color ?: 3), Modifier.heightIn(min = 76.dp), onClick = { open = true }) {
        Column(Modifier.weight(1f)) {
            Text(if (wallet == null) "$word which wallet?" else "$word ${wallet.wallet.name}", style = type.titleMedium)
            Text(if (wallet == null) "Tap to choose" else "Tap to change", style = type.bodyMedium)
        }
        if (wallet != null) {
            Column(horizontalAlignment = Alignment.End) {
                Text("Balance after", style = type.bodyMedium)
                Text(data.show(after), style = type.titleMedium)
            }
        }
    }
    if (open) {
        PickDialog("$word which wallet?", options, wallet, { "${it.wallet.name}, ${data.show(it.balance)}" }, { open = false }) { onPick(it.wallet.id) }
    }
}

/** Null means delete the last digit. */
@Composable
private fun NumberPad(onKey: (Char?) -> Unit) {
    val decimals = LocalData.current.money.decimals > 0
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("123", "456", "789", ".0<").forEach { keys ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                keys.forEach { key ->
                    if (key == '.' && !decimals) Box(Modifier.weight(1f)) else PadKey(key, Modifier.weight(1f)) { onKey(key.takeIf { it != '<' }) }
                }
            }
        }
    }
}

@Composable
private fun PadKey(key: Char, modifier: Modifier, onClick: () -> Unit) = Box(
    modifier.clip(RoundedCornerShape(8.dp)).background(colors.bar).clickable(role = Role.Button, onClick = onClick).heightIn(min = 52.dp),
    Alignment.Center,
) { if (key == '<') Icon(IponIcons.Erase, "Delete digit") else Text(key.toString(), style = type.headlineSmall) }
