package io.github.x4cesu.ipon.data

import androidx.room.withTransaction
import io.github.x4cesu.ipon.domain.firstOnOrAfter
import io.github.x4cesu.ipon.domain.next
import io.github.x4cesu.ipon.domain.warningLevel
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

interface TimeSource {
    fun now(): Instant
    fun zone(): ZoneId
    fun today(): LocalDate = now().atZone(zone()).toLocalDate()
}

object DeviceTime : TimeSource {
    override fun now(): Instant = Instant.now()
    override fun zone(): ZoneId = ZoneId.systemDefault()
}

/** The user asked for something that is not possible. [message] is shown as it is. */
class LedgerException(message: String) : Exception(message)

/** A finished change that can be taken back. */
class Undo(val message: String, val run: suspend () -> Unit)

data class BudgetWarning(val categoryId: Long, val categoryName: String, val level: Int, val spent: Long, val limit: Long)

/** The only place that changes money. Each change is saved completely or not at all. */
class Ledger(private val database: IponDatabase, private val time: TimeSource) {
    private val dao = database.ledgerDao()

    val utang = UtangBook(this, dao, time)

    /** Runs after every change, to update reminders and the widget. */
    var onChanged: suspend () -> Unit = {}

    val wallets: Flow<List<WalletBalance>> = dao.observeWallets()
    val categories: Flow<List<Category>> = dao.observeCategories()
    val bills: Flow<List<BillDetails>> = dao.observeBills()
    val rules: Flow<List<RepeatingRule>> = dao.observeRules()
    val goals: Flow<List<Goal>> = dao.observeGoals()

    fun entries(filter: EntryFilter, limit: Int) = with(filter) {
        dao.observeEntries(text.trim(), type, walletId, categoryId, from, to, minAmount, maxAmount, limit)
    }

    fun totals(filter: EntryFilter) = with(filter) {
        dao.observeTotals(text.trim(), type, walletId, categoryId, from, to, minAmount, maxAmount)
    }

    fun entry(id: Long) = dao.observeEntry(id)
    fun budgets(month: YearMonth) = dao.observeBudgets(month.atDay(1), month.atEndOfMonth())
    fun spending(month: YearMonth) = dao.observeSpending(month.atDay(1), month.atEndOfMonth())
    fun months(from: YearMonth, to: YearMonth) = dao.observeMonths(from.atDay(1), to.atEndOfMonth())
    suspend fun hasEntries() = dao.entryCount() > 0

    // Entries

    suspend fun save(entry: Entry): Undo {
        val undo = transaction {
            // After travelling west, an entry from today can be dated tomorrow. It must stay editable.
            check(entry, dateIsNew = entry.id == 0L || dao.entry(entry.id)?.date != entry.date)
            if (entry.type.isDebt || dao.startsUtang(entry.id) || dao.utangPaymentFor(entry.id) != null) throw LedgerException(IN_UTANG)
            if (entry.id == 0L) {
                val id = dao.insert(entry.copy(createdAt = time.now().toEpochMilli()))
                Undo("${entry.type.label} saved") { delete(id) }
            } else {
                val old = dao.entry(entry.id) ?: throw LedgerException("This entry was already deleted.")
                dao.update(entry)
                Undo("Changes saved") { change { dao.update(old) } }
            }
        }
        onChanged()
        return undo
    }

    /** Also makes the bill or utang unpaid again when the entry was a payment. */
    suspend fun delete(id: Long): Undo? {
        val undo = transaction {
            val entry = dao.entry(id) ?: return@transaction null
            if (dao.startsUtang(id)) throw LedgerException(IN_UTANG)
            val utangPayment = dao.utangPaymentFor(id)
            val payment = dao.paymentFor(id)
            val bill = payment?.let { dao.bill(it.billId) }
            dao.deleteEntry(id)
            if (bill != null) dao.upsert(bill.copy(nextDue = minOf(bill.nextDue, payment.dueDate), active = true))
            Undo("${entry.type.label} deleted") {
                change {
                    if (utangPayment != null) utang.checkRoom(utangPayment.utangId, entry.amount)
                    dao.insert(entry)
                    utangPayment?.let { dao.insert(it) }
                    val current = bill?.let { dao.bill(it.id) }
                    if (current != null && !dao.isPaid(current.id, payment.dueDate)) {
                        dao.insert(payment)
                        dao.upsert(current.copy(nextDue = bill.nextDue, active = bill.active))
                    }
                }
            }
        }
        onChanged()
        return undo
    }

    internal suspend fun check(entry: Entry, dateIsNew: Boolean = true) {
        checkMove(entry.type, entry.amount, entry.walletId, entry.toWalletId, entry.categoryId)
        if (dateIsNew && entry.date > time.today()) throw LedgerException("Pick today or an earlier date. Use Bills for something you still have to pay.")
    }

    private suspend fun checkMove(type: EntryType, amount: Long, walletId: Long, toWalletId: Long?, categoryId: Long?) {
        if (amount <= 0) throw LedgerException("Type an amount above zero.")
        dao.wallet(walletId) ?: throw LedgerException("Pick a wallet.")
        if (type.isDebt) {
            if (toWalletId != null || categoryId != null) throw LedgerException("Utang has no category.")
        } else if (type == EntryType.TRANSFER) {
            if (toWalletId == null || toWalletId == walletId) throw LedgerException("Pick two different wallets.")
        } else {
            val category = categoryId?.let { dao.category(it) } ?: throw LedgerException("Pick a category.")
            if (category.isIncome != (type == EntryType.INCOME)) throw LedgerException("Pick a category.")
        }
    }

    // Wallets

    suspend fun wallet(id: Long): Wallet? = dao.wallet(id)

    suspend fun saveWallet(wallet: Wallet): Long = change {
        if (wallet.name.isBlank()) throw LedgerException("Give the wallet a name.")
        if (!wallet.isSavings && dao.goal(wallet.id) != null) {
            throw LedgerException("This wallet has a savings goal, so it must stay a savings wallet.")
        }
        val id = dao.upsert(wallet.copy(name = wallet.name.trim()))
        if (wallet.id == 0L) id else wallet.id
    }

    /** Changes the starting balance, so no fake expense or income appears. */
    suspend fun fixBalance(walletId: Long, realBalance: Long) = change {
        val current = balances().firstOrNull { it.wallet.id == walletId } ?: return@change
        dao.upsert(current.wallet.copy(startingBalance = current.wallet.startingBalance + realBalance - current.balance))
    }

    suspend fun setWalletArchived(walletId: Long, archived: Boolean) = change {
        val all = balances()
        val current = all.firstOrNull { it.wallet.id == walletId } ?: return@change
        if (archived) {
            val reason = when {
                current.balance != 0L -> "Move the money out first. Only an empty wallet can be archived."
                all.count { !it.wallet.archived } <= 1 -> "Keep at least one wallet."
                dao.goal(walletId) != null -> "Delete this wallet's savings goal first."
                dao.plansUsingWallet(walletId) > 0 -> "A bill or repeating entry still uses this wallet. Change that first."
                else -> null
            }
            if (reason != null) throw LedgerException(reason)
        }
        dao.upsert(current.wallet.copy(archived = archived))
    }

    private suspend fun balances() = dao.observeWallets().first()

    // Categories, budgets and goals

    suspend fun saveCategory(category: Category) = change {
        val name = category.name.trim()
        if (name.isEmpty()) throw LedgerException("Give the category a name.")
        val taken = dao.allCategories().any { it.id != category.id && it.isIncome == category.isIncome && it.name.equals(name, true) }
        if (taken) throw LedgerException("There is already a category called $name.")
        if (category.archived) {
            val left = dao.allCategories().count { it.id != category.id && it.isIncome == category.isIncome && !it.archived }
            if (left == 0) throw LedgerException("Keep at least one category.")
            dao.deleteBudget(category.id)
        }
        dao.upsert(category.copy(name = name))
        Unit
    }

    /** A null or zero limit removes the budget. */
    suspend fun setBudget(categoryId: Long, limit: Long?) = change {
        if (limit == null || limit <= 0) dao.deleteBudget(categoryId) else dao.upsert(Budget(categoryId, limit))
    }

    /** [newWallet] is saved together with the goal, so there is never one without the other. */
    suspend fun saveGoal(goal: Goal, newWallet: Wallet? = null) = change {
        if (goal.target <= 0) throw LedgerException("Type a target above zero.")
        val walletId = newWallet?.let { dao.upsert(it.copy(name = it.name.trim())) } ?: goal.walletId
        if (dao.wallet(walletId)?.isSavings != true) throw LedgerException("Pick a savings wallet.")
        dao.upsert(goal.copy(walletId = walletId))
    }

    suspend fun deleteGoal(walletId: Long) = change { dao.deleteGoal(walletId) }

    /** Budgets that reached 80% or 100% and were not reported this month yet. Each is returned once. */
    suspend fun takeBudgetWarnings(): List<BudgetWarning> = database.withTransaction {
        val month = YearMonth.from(time.today())
        budgets(month).first().mapNotNull { use ->
            val level = warningLevel(use.spent, use.budget.monthlyLimit)
            val shown = if (use.budget.warnedMonth == month.toString()) use.budget.warnedLevel else 0
            if (level <= shown) return@mapNotNull null
            dao.upsert(use.budget.copy(warnedMonth = month.toString(), warnedLevel = level))
            BudgetWarning(use.budget.categoryId, use.categoryName, level, use.spent, use.budget.monthlyLimit)
        }
    }

    // Bills

    /** [due] is the date the user picked. [Bill.startDate] keeps the day of the month, such as the 31st. */
    suspend fun saveBill(bill: Bill, due: LocalDate = bill.startDate) = change {
        if (bill.name.isBlank()) throw LedgerException("Give the bill a name.")
        checkMove(EntryType.EXPENSE, bill.amount ?: 1, bill.walletId, null, bill.categoryId)
        val next = firstUnpaid(bill, due) ?: throw LedgerException("This due date is already paid. Pick another date.")
        dao.upsert(
            bill.copy(
                name = bill.name.trim(), nextDue = next, active = true, snoozedUntil = null,
                lastRemindedAt = time.now().toEpochMilli(),
            ),
        )
        Unit
    }

    /** Payments that were already logged stay in History. */
    suspend fun deleteBill(id: Long) = change { dao.deleteBill(id) }

    /**
     * Logs the expense and moves to the next due date. Returns null when [due] is no longer the open due date,
     * so a double tap pays only once.
     */
    suspend fun payBill(id: Long, due: LocalDate, amount: Long? = null, walletId: Long? = null): Undo? {
        val undo = transaction {
            val bill = dao.bill(id)
            if (bill == null || !bill.active || bill.nextDue != due) return@transaction null
            val entry = Entry(
                type = EntryType.EXPENSE,
                amount = amount ?: bill.amount ?: throw LedgerException("Type how much you paid."),
                walletId = walletId ?: bill.walletId,
                categoryId = bill.categoryId,
                date = time.today(),
                note = bill.name,
                createdAt = time.now().toEpochMilli(),
            )
            check(entry)
            val entryId = dao.insert(entry)
            dao.insert(BillPayment(billId = id, dueDate = due, entryId = entryId))
            val next = firstUnpaid(bill, due)
            dao.upsert(bill.copy(nextDue = next ?: due, active = next != null, snoozedUntil = null))
            Undo("${bill.name} paid") { delete(entryId) }
        }
        if (undo != null) onChanged()
        return undo
    }

    private suspend fun firstUnpaid(bill: Bill, from: LocalDate): LocalDate? {
        var due = bill.repeat.firstOnOrAfter(bill.startDate, from)
        while (due != null && dao.isPaid(bill.id, due)) due = bill.repeat.next(bill.startDate, due)
        return due
    }

    suspend fun activeBills(): List<Bill> = dao.activeBills()
    suspend fun bill(id: Long): Bill? = dao.bill(id)

    suspend fun snoozeBill(id: Long) = change {
        dao.bill(id)?.let { dao.upsert(it.copy(snoozedUntil = time.today().plusDays(1))) }
        Unit
    }

    /** Does not call [onChanged], because the reminders themselves use it. */
    suspend fun markReminded(id: Long) = database.withTransaction {
        dao.bill(id)?.let { dao.upsert(it.copy(lastRemindedAt = time.now().toEpochMilli())) }
        Unit
    }

    // Repeating entries

    suspend fun saveRule(rule: RepeatingRule) = change {
        checkMove(rule.type, rule.amount, rule.walletId, rule.toWalletId, rule.categoryId)
        if (rule.endDate != null && rule.endDate < rule.startDate) throw LedgerException("The end date is before the first date.")
        // Pausing is saved on its own, so an open form may not know about it.
        val paused = dao.rule(rule.id)?.paused ?: rule.paused
        dao.upsert(rule.copy(note = rule.note.trim(), nextDate = nextFor(rule), paused = paused))
        Unit
    }

    /** Dates that pass while paused are skipped, not added later. */
    suspend fun setRulePaused(id: Long, paused: Boolean) = change {
        val rule = dao.rule(id) ?: return@change
        dao.upsert(rule.copy(paused = paused, nextDate = if (paused) rule.nextDate else nextFor(rule)))
        Unit
    }

    suspend fun deleteRule(id: Long) = change { dao.deleteRule(id) }

    private fun nextFor(rule: RepeatingRule): LocalDate? =
        rule.repeat.firstOnOrAfter(rule.startDate, time.today())?.takeIf { rule.endDate == null || it <= rule.endDate }

    /** Adds everything planned up to today, including dates missed while the phone was off. */
    suspend fun addDueRepeats(): Int {
        val today = time.today()
        return transaction {
            dao.dueRules(today).sumOf { rule -> addDueRepeats(rule, today) }
        }
    }

    private suspend fun addDueRepeats(rule: RepeatingRule, today: LocalDate): Int {
        var next = rule.nextDate
        var added = 0
        while (next != null && next <= today && (rule.endDate == null || next <= rule.endDate)) {
            val entry = Entry(
                type = rule.type, amount = rule.amount, walletId = rule.walletId, toWalletId = rule.toWalletId,
                categoryId = rule.categoryId, date = next, note = rule.note, createdAt = time.now().toEpochMilli(),
                ruleId = rule.id, scheduledDate = next,
            )
            if (dao.insertIfNew(entry) > 0) added++
            next = rule.repeat.next(rule.startDate, next)
        }
        dao.upsert(rule.copy(nextDate = next?.takeIf { rule.endDate == null || it <= rule.endDate }))
        return added
    }

    // Everything at once

    suspend fun start(wallets: List<Wallet>) = change {
        clear()
        dao.insertWallets(wallets)
        dao.insertCategories(STARTER_CATEGORIES)
    }

    suspend fun read(): LedgerData = database.withTransaction {
        LedgerData(
            dao.allWallets(), dao.allCategories(), dao.allRules(), dao.allEntries(),
            dao.allBills(), dao.allPayments(), dao.allBudgets(), dao.allGoals(),
            dao.allPeople(), dao.allUtangs(), dao.allUtangPayments(),
        )
    }

    /** If anything in [data] does not fit, or [alsoDo] fails, the current data stays as it is. */
    suspend fun replaceAll(data: LedgerData, alsoDo: suspend () -> Unit = {}) = change {
        clear()
        dao.insertWallets(data.wallets)
        dao.insertCategories(data.categories)
        dao.insertRules(data.rules)
        dao.insertEntries(data.entries)
        dao.insertBills(data.bills)
        dao.insertPayments(data.payments)
        dao.insertBudgets(data.budgets)
        dao.insertGoals(data.goals)
        dao.insertPeople(data.people)
        dao.insertUtangs(data.utangs)
        dao.insertUtangPayments(data.utangPayments)
        alsoDo()
    }

    suspend fun deleteEverything() = change { clear() }

    suspend fun allDetails(): List<EntryDetails> = dao.allDetails()

    private suspend fun clear() = with(dao) {
        clearUtangPayments()
        clearUtangs()
        clearPeople()
        clearPayments()
        clearBills()
        clearEntries()
        clearRules()
        clearBudgets()
        clearGoals()
        clearCategories()
        clearWallets()
    }

    internal suspend fun <T> change(block: suspend () -> T): T {
        val result = transaction(block)
        onChanged()
        return result
    }

    private suspend fun <T> transaction(block: suspend () -> T): T = database.withTransaction { block().also { bringBackUsedWallets() } }

    /** Editing old entries or bills can put money back into an archived wallet, where nobody would see it. */
    private suspend fun bringBackUsedWallets() = balances()
        .filter { it.wallet.archived && (it.balance != 0L || dao.plansUsingWallet(it.wallet.id) > 0) }
        .forEach { dao.upsert(it.wallet.copy(archived = false)) }
}

private const val IN_UTANG = "This belongs to an utang. Open the utang to change or delete it."

private val STARTER_CATEGORIES = listOf(
    "Food" to "food", "Transport" to "transport", "Bills" to "bill", "Groceries" to "groceries", "Shopping" to "shopping",
    "Health" to "health", "Fun" to "fun", "Education" to "education", "Other" to "tag",
).map { (name, icon) -> Category(name = name, icon = icon) } + listOf(
    "Salary" to "salary", "Allowance" to "wallet", "Gift" to "gift", "Other income" to "tag",
).map { (name, icon) -> Category(name = name, icon = icon, isIncome = true) }
