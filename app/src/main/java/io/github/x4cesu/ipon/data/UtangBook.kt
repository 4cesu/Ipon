package io.github.x4cesu.ipon.data

import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

/** What one person owes after a bill was split. */
data class Share(val name: String, val amount: Long)

val Utang.paymentType: EntryType
    get() = if (owedToMe) EntryType.DEBT_IN else if (categoryId != null) EntryType.EXPENSE else EntryType.DEBT_OUT

/** Who owes whom. Every change also saves the matching wallet entries, or nothing at all. */
class UtangBook(private val ledger: Ledger, private val dao: LedgerDao, private val time: TimeSource) {
    val all: Flow<List<UtangDetails>> =
        combine(dao.observePeople(), dao.observeUtangs(), dao.observeUtangPayments(), dao.observeUtangEntries()) { people, utangs, payments, entries ->
            val names = people.associateBy { it.id }
            val byId = entries.associateBy { it.id }
            val paid = payments.groupBy({ it.utangId }, { byId[it.entryId] })
            utangs.mapNotNull { utang -> names[utang.personId]?.let { UtangDetails(utang, it, byId[utang.entryId], paid[utang.id].orEmpty().filterNotNull()) } }
        }

    /** Unpaid utang that needs a reminder at some point. */
    suspend fun withDueDate(): List<UtangDetails> = all.first().filter { it.left > 0 && it.utang.dueDate != null }

    /** With a [walletId] the money changes hands now. Without one, no wallet changes until it is paid back. */
    suspend fun save(name: String, utang: Utang, walletId: Long?): Undo = ledger.change {
        checkUtang(utang, walletId)
        if (utang.id == 0L) {
            val id = add(name, utang, walletId)
            Undo("Utang saved") { delete(id) }
        } else {
            val old = find(utang.id)
            if (utang.amount < old.paid) throw LedgerException("More than this is already paid. Type a larger amount.")
            val start = old.start?.let { startEntry(old.person.name, utang, walletId ?: it.walletId, it) }
            if (start != null) dao.update(start)
            dao.update(
                old.utang.copy(amount = utang.amount, date = utang.date, note = utang.note.trim(), dueDate = utang.dueDate, lastRemindedAt = time.now().toEpochMilli()),
            )
            Undo("Changes saved") {
                ledger.change {
                    if (find(utang.id).paid > old.utang.amount) throw LedgerException("This utang was paid after the change, so it stays.")
                    old.start?.let { dao.update(it) }
                    dao.update(old.utang)
                }
            }
        }
    }

    private suspend fun checkUtang(utang: Utang, walletId: Long?) {
        if (utang.amount <= 0) throw LedgerException("Type an amount above zero.")
        if (utang.date > time.today() && (utang.id == 0L || find(utang.id).utang.date != utang.date)) throw LedgerException("Pick today or an earlier date.")
        if (utang.dueDate != null && utang.dueDate < utang.date) throw LedgerException("The due date is before the utang itself.")
        if (utang.categoryId != null && (utang.owedToMe || walletId != null || dao.category(utang.categoryId)?.isIncome != false)) {
            throw LedgerException("Pick a category.")
        }
    }

    private suspend fun add(name: String, utang: Utang, walletId: Long?): Long {
        val person = personFor(name)
        val entryId = walletId?.let { insertEntry(startEntry(person.name, utang, it)) }
        return dao.insert(utang.copy(personId = person.id, note = utang.note.trim(), entryId = entryId, lastRemindedAt = time.now().toEpochMilli()))
    }

    private suspend fun insertEntry(entry: Entry): Long {
        ledger.check(entry)
        return dao.insert(entry)
    }

    private fun startEntry(name: String, utang: Utang, walletId: Long, old: Entry? = null) = Entry(
        id = old?.id ?: 0, type = if (utang.owedToMe) EntryType.DEBT_OUT else EntryType.DEBT_IN, amount = utang.amount, walletId = walletId,
        date = utang.date, note = entryNote(name, utang.note), createdAt = old?.createdAt ?: time.now().toEpochMilli(),
    )

    /** Shown in History, so search finds the person too. */
    private fun entryNote(name: String, note: String) = listOf(name, note.trim()).filter { it.isNotEmpty() }.joinToString(": ")

    private suspend fun personFor(name: String): Person {
        val clean = name.trim()
        if (clean.isEmpty()) throw LedgerException("Type a name.")
        return named(clean) ?: Person(name = clean).let { it.copy(id = dao.upsert(it)) }
    }

    private suspend fun named(name: String) = dao.allPeople().firstOrNull { it.name.equals(name, ignoreCase = true) }

    private suspend fun find(id: Long) = all.first().firstOrNull { it.utang.id == id } ?: throw LedgerException("This utang was already deleted.")

    /** Refuses a payment that is larger than what is left. */
    internal suspend fun checkRoom(id: Long, amount: Long) {
        val details = find(id)
        if (details.left == 0L) throw LedgerException("This utang is already settled.")
        if (amount > details.left) throw LedgerException("That is more than what is left to pay.")
    }

    suspend fun pay(id: Long, amount: Long, walletId: Long, date: LocalDate = time.today()): Undo = ledger.change {
        checkRoom(id, amount)
        val (utang, person) = find(id)
        val entry = Entry(
            type = utang.paymentType, amount = amount, walletId = walletId, categoryId = utang.categoryId, date = date,
            note = entryNote(person.name, utang.note), createdAt = time.now().toEpochMilli(),
        )
        val entryId = insertEntry(entry)
        dao.insert(UtangPayment(utangId = id, entryId = entryId))
        Undo("Payment saved") { ledger.delete(entryId) }
    }

    /** Closes the utang without a payment, or opens it again. No wallet changes. */
    suspend fun setForgiven(id: Long, forgiven: Boolean): Undo = ledger.change {
        dao.update(find(id).utang.copy(forgiven = forgiven))
        Undo(if (forgiven) "Utang forgiven" else "Utang opened again") { setForgiven(id, !forgiven) }
    }

    /** As if it never happened: its entries go too, so the wallets change back. */
    suspend fun delete(id: Long): Undo = ledger.change {
        val old = remove(id)
        Undo("Utang deleted") {
            ledger.change {
                val person = named(old.person.name) ?: old.person.also { dao.upsert(it) }
                (old.payments + listOfNotNull(old.start)).forEach { dao.insert(it) }
                dao.insert(old.utang.copy(personId = person.id))
                old.payments.forEach { dao.insert(UtangPayment(utangId = id, entryId = it.id)) }
            }
        }
    }

    /** Must run inside a change. A change inside another one would wait for itself forever. */
    private suspend fun remove(id: Long): UtangDetails {
        val old = find(id)
        dao.deleteUtang(id)
        (old.payments + listOfNotNull(old.start)).forEach { dao.deleteEntry(it.id) }
        dao.deletePeopleWithoutUtang()
        return old
    }

    suspend fun rename(personId: Long, name: String): Undo = ledger.change {
        val person = dao.allPeople().firstOrNull { it.id == personId } ?: throw LedgerException("This person was already deleted.")
        val clean = name.trim()
        if (clean.isEmpty()) throw LedgerException("Type a name.")
        if (named(clean).let { it != null && it.id != personId }) throw LedgerException("There is already someone called $clean.")
        dao.upsert(person.copy(name = clean))
        all.first().filter { it.person.id == personId }.forEach { details ->
            (details.payments + listOfNotNull(details.start)).forEach { dao.update(it.copy(note = entryNote(clean, details.utang.note))) }
        }
        Undo("Name saved") { rename(personId, person.name) }
    }

    /**
     * The user paid a shared bill. Their own part is spending, and the rest is lent, so together it is exactly [total].
     */
    suspend fun split(total: Long, note: String, walletId: Long, categoryId: Long, date: LocalDate, due: LocalDate?, others: List<Share>): Undo = ledger.change {
        val mine = total - others.sumOf { it.amount }
        if (total <= 0) throw LedgerException("Type the total of the bill.")
        if (mine < 0) throw LedgerException("The shares are more than the bill.")
        if (others.isEmpty()) throw LedgerException("Pick who joined.")
        if (others.map { it.name.trim().lowercase() }.toSet().size != others.size) throw LedgerException("Someone is on the list twice.")
        val spent = if (mine == 0L) null else insertEntry(
            Entry(type = EntryType.EXPENSE, amount = mine, walletId = walletId, categoryId = categoryId, date = date, note = note.trim(), createdAt = time.now().toEpochMilli()),
        )
        val ids = others.map { share ->
            val utang = Utang(owedToMe = true, amount = share.amount, date = date, note = note, dueDate = due)
            checkUtang(utang, walletId)
            add(share.name, utang, walletId)
        }
        Undo("Split saved") {
            ledger.change {
                ids.forEach { remove(it) }
                if (spent != null) dao.deleteEntry(spent)
            }
        }
    }

    /** Does not count as a change, because the reminders themselves use it. */
    suspend fun markReminded(id: Long) = dao.markUtangReminded(id, time.now().toEpochMilli())
}
