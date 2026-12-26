package io.github.x4cesu.ipon.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.x4cesu.ipon.data.EntryDetails
import io.github.x4cesu.ipon.data.EntryFilter
import io.github.x4cesu.ipon.data.EntryType
import io.github.x4cesu.ipon.ui.EmptyText
import io.github.x4cesu.ipon.ui.LocalApp
import io.github.x4cesu.ipon.ui.LocalData
import io.github.x4cesu.ipon.ui.Screen
import io.github.x4cesu.ipon.ui.components.AmountInput
import io.github.x4cesu.ipon.ui.components.BigAmount
import io.github.x4cesu.ipon.ui.components.Chip
import io.github.x4cesu.ipon.ui.components.DateRow
import io.github.x4cesu.ipon.ui.components.FactRow
import io.github.x4cesu.ipon.ui.components.FormDialog
import io.github.x4cesu.ipon.ui.components.Hint
import io.github.x4cesu.ipon.ui.components.IponIcons
import io.github.x4cesu.ipon.ui.components.ItemRow
import io.github.x4cesu.ipon.ui.components.LocalWide
import io.github.x4cesu.ipon.ui.components.MainButton
import io.github.x4cesu.ipon.ui.components.PickDialog
import io.github.x4cesu.ipon.ui.components.QuietButton
import io.github.x4cesu.ipon.ui.components.RoundIcon
import io.github.x4cesu.ipon.ui.components.ScreenTitle
import io.github.x4cesu.ipon.ui.components.SubPage
import io.github.x4cesu.ipon.ui.components.colors
import io.github.x4cesu.ipon.ui.components.dayText
import io.github.x4cesu.ipon.ui.components.edge
import io.github.x4cesu.ipon.ui.components.longDate
import io.github.x4cesu.ipon.ui.components.rememberMovable
import io.github.x4cesu.ipon.ui.components.type
import java.time.LocalDate

/** Loads the next page this many rows before the end of the list. */
private const val LOAD_AHEAD = 20

@Composable
fun HistoryScreen() {
    val app = LocalApp.current
    val entries by app.history.collectAsStateWithLifecycle()
    var picked by rememberSaveable { mutableLongStateOf(0) }
    val wide = LocalWide.current
    val shown = if (wide) entries?.firstOrNull { it.entry.id == picked } ?: entries?.firstOrNull() else null
    val list = rememberMovable { EntryList(entries, shown?.entry?.id ?: 0) { if (wide) picked = it else app.open(Screen.ENTRY, it) } }
    if (!wide) {
        Box(Modifier.padding(horizontal = edge)) { list() }
        return
    }
    Row(Modifier.fillMaxSize().padding(horizontal = edge), Arrangement.spacedBy(52.dp)) {
        Box(Modifier.weight(1.05f)) { list() }
        Box(Modifier.weight(1f).padding(top = 28.dp)) { if (shown != null) DetailPane { EntryFacts(shown) } }
    }
}

/** The right half of a tablet: details of what is selected on the left. */
@Composable
fun DetailPane(content: @Composable () -> Unit) = Column(
    Modifier.fillMaxWidth().background(colors.bar, RoundedCornerShape(14.dp)).verticalScroll(rememberScrollState()).padding(24.dp),
) { content() }

@Composable
private fun EntryList(entries: List<EntryDetails>?, selected: Long, onPick: (Long) -> Unit) {
    val app = LocalApp.current
    val data = LocalData.current
    val filter by app.filter.collectAsStateWithLifecycle()
    val totals by app.historyTotals.collectAsStateWithLifecycle()
    val state = rememberLazyListState()
    LoadMore(state)
    val days = remember(entries) { entries.orEmpty().groupBy { it.entry.date } }
    LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(top = 24.dp, bottom = 104.dp)) {
        item(key = "top") {
            ScreenTitle("History")
            SearchBox(filter.text) { text -> app.setFilter { it.copy(text = text) } }
            FilterChips(filter)
            Hint("${totals.count} ${if (totals.count == 1) "entry" else "entries"}. In ${data.show(totals.income)}, out ${data.show(totals.expense)}")
            if (entries?.isEmpty() == true) {
                EmptyText(if (filter == EntryFilter()) "Nothing here yet. Tap + to add your first expense." else "No entries match. Try another word or filter.")
            }
        }
        days.forEach { (date, list) ->
            item(key = "day-$date") {
                Hint(dayText(date, data.today), Modifier.padding(top = 16.dp, bottom = 2.dp).semantics { heading() })
            }
            items(list, key = { it.entry.id }) { entry ->
                SwipeToDelete(entry.entry.id) { EntryRow(entry, selected = entry.entry.id == selected) { onPick(entry.entry.id) } }
            }
        }
    }
}

@Composable
private fun LoadMore(state: LazyListState) {
    val app = LocalApp.current
    LaunchedEffect(state) {
        snapshotFlow { state.layoutInfo.let { (it.visibleItemsInfo.lastOrNull()?.index ?: 0) to it.totalItemsCount } }
            .collect { (last, count) -> if (count > 0 && last >= count - LOAD_AHEAD) app.loadMore() }
    }
}

@Composable
private fun SwipeToDelete(id: Long, content: @Composable () -> Unit) {
    val app = LocalApp.current
    val state = rememberSwipeToDismissBoxState(positionalThreshold = { it * 0.4f })
    LaunchedEffect(state.currentValue) {
        if (state.currentValue == SwipeToDismissBoxValue.EndToStart) {
            app.act { app.ledger.delete(id) }
            // If the row stays, or comes back with Undo, it must not still be swiped away.
            state.snapTo(SwipeToDismissBoxValue.Settled)
        }
    }
    SwipeToDismissBox(
        state, enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(Modifier.fillMaxSize().background(colors.bad).padding(horizontal = 20.dp), Alignment.CenterEnd) {
                Text("Delete", color = colors.bar, style = type.titleMedium)
            }
        },
    ) { Box(Modifier.background(colors.background)) { content() } }
}

@Composable
fun EntryRow(details: EntryDetails, showDay: Boolean = false, selected: Boolean = false, onClick: () -> Unit) {
    val data = LocalData.current
    val entry = details.entry
    val transfer = entry.type == EntryType.TRANSFER
    val place = when {
        transfer -> "${details.walletName} to ${details.toWalletName}"
        entry.type.isDebt -> "${entry.type.label}, ${details.walletName}"
        entry.note.isBlank() -> details.walletName
        else -> "${details.categoryName}, ${details.walletName}"
    }
    val sign = when {
        data.settings.hideAmounts || transfer -> ""
        entry.type == EntryType.INCOME || entry.type == EntryType.DEBT_IN -> "+"
        else -> "−"
    }
    ItemRow(
        if (transfer && entry.note.isBlank()) "Transfer" else details.title,
        if (showDay) "$place. ${dayText(entry.date, data.today)}" else place,
        if (selected) Modifier.background(colors.bar, RoundedCornerShape(8.dp)).padding(horizontal = 12.dp) else Modifier,
        icon = if (transfer) IponIcons.Transfer else if (entry.type.isDebt) IponIcons.People else IponIcons.named(details.categoryIcon),
        onClick = onClick,
    ) { Text(sign + data.show(entry.amount), color = if (entry.type == EntryType.INCOME) colors.good else colors.ink, style = type.titleMedium) }
}

@Composable
fun EntryDetailPage(id: Long) {
    val app = LocalApp.current
    val entry by remember(id) { app.ledger.entry(id) }.collectAsStateWithLifecycle(null)
    SubPage("Entry", app::back) { entry?.let { EntryFacts(it, onDeleted = app::back) } }
}

@Composable
private fun EntryFacts(details: EntryDetails, onDeleted: () -> Unit = {}) {
    val app = LocalApp.current
    val data = LocalData.current
    val entry = details.entry
    Hint(entry.type.label)
    BigAmount(data.show(entry.amount))
    if (entry.note.isNotBlank()) Text(entry.note, style = type.titleMedium)
    Column(Modifier.padding(top = 20.dp)) {
        if (entry.type == EntryType.TRANSFER) {
            FactRow("From", details.walletName)
            FactRow("To", details.toWalletName.orEmpty())
        } else {
            FactRow("Wallet", details.walletName)
            if (details.categoryName != null) FactRow("Category", details.categoryName)
        }
        FactRow("Date", longDate(entry.date))
        if (entry.ruleId != null) FactRow("Added by", "Repeating entry")
    }
    val utang = data.utangs.firstOrNull { it.start?.id == entry.id || it.payments.any { paid -> paid.id == entry.id } }
    if (utang != null) {
        MainButton("Open utang", Modifier.padding(top = 16.dp)) { app.open(Screen.PERSON, utang.person.id) }
        return
    }
    Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(10.dp)) {
        MainButton("Edit") { app.open(Screen.ENTRY_FORM, entry.id) }
        QuietButton("Delete") { app.act(onDeleted) { app.ledger.delete(entry.id) } }
    }
}

@Composable
private fun SearchBox(text: String, onChange: (String) -> Unit) = OutlinedTextField(
    text, { onChange(it.take(100)) }, Modifier.fillMaxWidth().padding(top = 14.dp), singleLine = true, shape = RoundedCornerShape(10.dp),
    label = { Text("Search notes or categories") }, leadingIcon = { Icon(IponIcons.Search, null) },
    trailingIcon = { if (text.isNotEmpty()) RoundIcon(IponIcons.Close, "Clear search") { onChange("") } },
)

private enum class FilterKind { DATE, WALLET, CATEGORY, AMOUNT }

@Composable
private fun FilterChips(filter: EntryFilter) {
    val app = LocalApp.current
    val data = LocalData.current
    var open by remember { mutableStateOf<FilterKind?>(null) }
    val wallet = data.wallet(filter.walletId)?.wallet
    val category = data.categories.firstOrNull { it.id == filter.categoryId }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
        if (filter.hasDetails) Chip("Clear filters", false, icon = IponIcons.Close) { app.setFilter { EntryFilter(it.text, it.type) } }
        Chip("All", filter.type == null) { app.setFilter { it.copy(type = null) } }
        EntryType.entries.forEach { kind -> Chip(kind.label, filter.type == kind) { app.setFilter { it.copy(type = kind) } } }
        Chip(rangeLabel("Dates", filter.from?.let(::longDate), filter.to?.let(::longDate)), filter.from != null || filter.to != null) { open = FilterKind.DATE }
        Chip(wallet?.name ?: "Wallet", wallet != null) { open = FilterKind.WALLET }
        Chip(category?.name ?: "Category", category != null) { open = FilterKind.CATEGORY }
        Chip(
            rangeLabel("Amount", filter.minAmount?.let(data.money::format), filter.maxAmount?.let(data.money::format)),
            filter.minAmount != null || filter.maxAmount != null,
        ) { open = FilterKind.AMOUNT }
    }
    val close = { open = null }
    when (open) {
        null -> Unit
        FilterKind.DATE -> DateFilter(filter, close)
        FilterKind.WALLET -> PickDialog("Wallet", listOf(null) + data.wallets.map { it.wallet }, wallet, { it?.name ?: "All wallets" }, close) { pick ->
            app.setFilter { it.copy(walletId = pick?.id) }
        }
        FilterKind.CATEGORY -> PickDialog("Category", listOf(null) + data.categories, category, { it?.name ?: "All categories" }, close) { pick ->
            app.setFilter { it.copy(categoryId = pick?.id) }
        }
        FilterKind.AMOUNT -> AmountFilter(filter, close)
    }
}

private fun rangeLabel(empty: String, from: String?, to: String?) = when {
    from != null && to != null -> "$from to $to"
    from != null -> "From $from"
    to != null -> "Up to $to"
    else -> empty
}

@Composable
private fun DateFilter(filter: EntryFilter, onClose: () -> Unit) {
    val app = LocalApp.current
    val today = LocalData.current.today
    var from by remember { mutableStateOf(filter.from) }
    var to by remember { mutableStateOf(filter.to) }
    val oldest = LocalDate.of(2000, 1, 1)
    FormDialog("Dates", "Show", onDismiss = onClose, onConfirm = { onClose(); app.setFilter { it.copy(from = from, to = to) } }) {
        val month = today.withDayOfMonth(1)
        QuietButton("This month", Modifier.fillMaxWidth()) { from = month; to = today }
        QuietButton("Last month", Modifier.fillMaxWidth()) { from = month.minusMonths(1); to = month.minusDays(1) }
        QuietButton("All dates", Modifier.fillMaxWidth()) { from = null; to = null }
        DateRow("First day", from, oldest..(to ?: today), to ?: today) { from = it }
        DateRow("Last day", to, (from ?: oldest)..today, today) { to = it }
    }
}

@Composable
private fun AmountFilter(filter: EntryFilter, onClose: () -> Unit) {
    val app = LocalApp.current
    val money = LocalData.current.money
    var low by remember { mutableStateOf(filter.minAmount?.let(money::plain).orEmpty()) }
    var high by remember { mutableStateOf(filter.maxAmount?.let(money::plain).orEmpty()) }
    FormDialog("Amount", "Show", onDismiss = onClose, onConfirm = {
        onClose()
        app.setFilter { it.copy(minAmount = money.parse(low), maxAmount = money.parse(high)) }
    }) {
        AmountInput("At least", low, money) { low = it }
        AmountInput("At most", high, money) { high = it }
    }
}
