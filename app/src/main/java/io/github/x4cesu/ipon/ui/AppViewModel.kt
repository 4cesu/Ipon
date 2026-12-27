package io.github.x4cesu.ipon.ui

import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.x4cesu.ipon.AppContainer
import io.github.x4cesu.ipon.backup.BackupException
import io.github.x4cesu.ipon.data.Bill
import io.github.x4cesu.ipon.data.BillDetails
import io.github.x4cesu.ipon.data.BudgetUse
import io.github.x4cesu.ipon.data.Category
import io.github.x4cesu.ipon.data.EntryDetails
import io.github.x4cesu.ipon.data.EntryFilter
import io.github.x4cesu.ipon.data.Goal
import io.github.x4cesu.ipon.data.LedgerException
import io.github.x4cesu.ipon.data.RepeatingRule
import io.github.x4cesu.ipon.data.Settings
import io.github.x4cesu.ipon.data.Totals
import io.github.x4cesu.ipon.data.Undo
import io.github.x4cesu.ipon.data.UtangDetails
import io.github.x4cesu.ipon.data.WalletBalance
import io.github.x4cesu.ipon.domain.MoneyFormat
import java.time.LocalDate
import java.time.YearMonth
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen {
    HOME, HISTORY, BILLS, REPORTS, MORE,
    ENTRY_FORM, ENTRY, BILL_FORM, BILL, WALLETS, WALLET_FORM, GOALS, GOAL_FORM, BUDGETS, RULES, RULE_FORM, CATEGORIES,
    BACKUP, RESTORE, AUTO_BACKUP, UTANG, PERSON, UTANG_FORM, SPLIT_FORM;

    val isTab get() = this <= MORE
    /** Pages where something may be half typed. */
    val isForm get() = name.endsWith("_FORM") || this in BACKUP..AUTO_BACKUP
}

/** [id] is the thing to show or edit. Zero means a new one. */
data class Page(val screen: Screen, val id: Long = 0)

class Message(val text: String, val undo: Undo? = null)

/** What most screens need. */
data class AppData(
    val settings: Settings,
    val today: LocalDate,
    val wallets: List<WalletBalance> = emptyList(),
    val categories: List<Category> = emptyList(),
    val bills: List<BillDetails> = emptyList(),
    val budgets: List<BudgetUse> = emptyList(),
    val goals: List<Goal> = emptyList(),
    val rules: List<RepeatingRule> = emptyList(),
    val latest: List<EntryDetails> = emptyList(),
    val month: Totals = Totals(),
    val utangs: List<UtangDetails> = emptyList(),
) {
    val money = MoneyFormat(settings.currency)
    val activeWallets = wallets.filter { !it.wallet.archived }

    /** For amounts on screens, which the user can hide. */
    fun show(amount: Long): String = if (settings.hideAmounts) "${money.symbol} ••••" else money.format(amount)

    /** Unpaid utang in one direction. It is never part of the total balance. */
    fun unpaid(owedToMe: Boolean) = utangs.filter { it.utang.owedToMe == owedToMe }.sumOf { it.left }

    fun wallet(id: Long?) = wallets.firstOrNull { it.wallet.id == id }
    fun categories(income: Boolean) = categories.filter { it.isIncome == income && !it.archived }
}

private const val PAGE_SIZE = 100
private const val LATEST = 5

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(val container: AppContainer, private val saved: SavedStateHandle) : ViewModel() {
    val ledger = container.ledger

    // Pages, kept as text so that they survive when Android closes the app in the background.
    val pages: StateFlow<List<String>> = saved.getStateFlow(PAGES, listOf(Page(Screen.HOME).encode()))

    fun open(screen: Screen, id: Long = 0) {
        val page = Page(screen, id).encode()
        val current = pages.value
        if (current.last() == page) return
        // Home stays below the other tabs, so Back always goes there first.
        saved[PAGES] = if (screen.isTab) listOf(Page(Screen.HOME).encode(), page).distinct() else current + page
    }

    fun back() {
        if (pages.value.size > 1) saved[PAGES] = pages.value.dropLast(1)
    }

    fun home() {
        saved[PAGES] = listOf(Page(Screen.HOME).encode())
    }

    /** After deleting a bill, its detail page has nothing left to show. */
    fun closeBill(id: Long) {
        if (pages.value.last() == Page(Screen.BILL, id).encode()) back()
    }

    /** The bill whose payment dialog is open. */
    val payRequest = MutableStateFlow<Long?>(null)

    // Data

    private val today = flow {
        while (true) {
            emit(container.time.today())
            delay(20_000)
        }
    }.distinctUntilChanged()

    val data: StateFlow<AppData?> = today.flatMapLatest(::load).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun load(today: LocalDate): Flow<AppData> {
        val month = YearMonth.from(today)
        val totals = ledger.totals(EntryFilter(from = month.atDay(1), to = month.atEndOfMonth()))
        val base = combine(container.settings.settings, ledger.wallets, ledger.categories, ledger.budgets(month), ledger.goals) { settings, wallets, categories, budgets, goals ->
            AppData(settings, today, wallets, categories, budgets = budgets, goals = goals)
        }
        return combine(base, ledger.bills, ledger.rules, ledger.entries(EntryFilter(), LATEST), totals) { data, bills, rules, latest, sum ->
            data.copy(bills = bills, rules = rules, latest = latest, month = sum)
        }.combine(ledger.utang.all) { data, utangs -> data.copy(utangs = utangs) }
    }

    // History

    val filter = MutableStateFlow(EntryFilter())
    private val historyLimit = MutableStateFlow(PAGE_SIZE)

    val history: StateFlow<List<EntryDetails>?> = combine(filter, historyLimit, ::Pair).flatMapLatest { (filter, limit) -> ledger.entries(filter, limit) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val historyTotals: StateFlow<Totals> = filter.flatMapLatest(ledger::totals)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Totals())

    fun setFilter(change: (EntryFilter) -> EntryFilter) {
        historyLimit.value = PAGE_SIZE
        filter.update(change)
    }

    fun loadMore() {
        if ((history.value?.size ?: 0) >= historyLimit.value) historyLimit.update { it + PAGE_SIZE }
    }

    // Changes

    private val _messages = Channel<Message>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()
    private val busy = AtomicBoolean(false)

    fun say(text: String) {
        _messages.trySend(Message(text))
    }

    /**
     * Runs one change at a time, so a double tap saves once. It finishes even when the screen closes.
     * [onDone] runs only after success. The returned [Undo] is offered to the user.
     */
    fun act(onDone: () -> Unit = {}, block: suspend () -> Undo?) {
        if (!busy.compareAndSet(false, true)) return
        container.scope.launch {
            try {
                val undo = block()
                withContext(Dispatchers.Main) { onDone() }
                if (undo != null) _messages.send(Message(undo.message, undo))
            } catch (e: CancellationException) {
                throw e
            } catch (e: LedgerException) {
                say(e.message.orEmpty())
            } catch (e: BackupException) {
                say(e.message.orEmpty())
            } catch (e: Exception) {
                Log.e("Ipon", "A change failed", e)
                say("Something went wrong. Check your entries, then try again.")
            } finally {
                busy.set(false)
            }
        }
    }

    private var lastPaidAt = -PAY_PAUSE_MILLIS

    /** After a payment the button already shows the next due date, so a slow double tap would pay that too. */
    fun pay(bill: Bill, onPaid: () -> Unit) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastPaidAt < PAY_PAUSE_MILLIS) return
        lastPaidAt = now
        act(onPaid) { ledger.payBill(bill.id, bill.nextDue) }
    }

    /** For changes that need no undo. */
    fun change(onDone: () -> Unit = {}, block: suspend () -> Unit) = act(onDone) {
        block()
        null
    }

    /** Settings can change what reminders, notifications and the widget show. */
    fun set(change: (Settings) -> Settings) = change {
        container.settings.update(change)
        container.refresh()
    }

    private companion object {
        const val PAGES = "pages"
        const val PAY_PAUSE_MILLIS = 1_500L
    }
}

private fun Page.encode() = "${screen.name}/$id"

fun decodePage(text: String): Page = Page(Screen.valueOf(text.substringBefore('/')), text.substringAfter('/').toLong())

val LocalApp = staticCompositionLocalOf<AppViewModel> { error("No app") }

// Compared by content, so only screens whose data changed are drawn again.
val LocalData = compositionLocalOf<AppData> { error("No data") }
