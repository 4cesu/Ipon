package io.github.x4cesu.ipon.data

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.x4cesu.ipon.domain.Repeat
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

class FakeTime(var date: LocalDate = LocalDate.of(2026, 12, 23), var hour: Int = 12) : TimeSource {
    override fun zone(): ZoneId = ZoneId.of("Asia/Manila")
    override fun now(): Instant = date.atTime(hour, 0).atZone(zone()).toInstant()
}

fun testDatabase(): IponDatabase =
    Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), IponDatabase::class.java).allowMainThreadQueries().build()

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class LedgerTest {
    private val time = FakeTime()
    private val database = testDatabase()
    private val ledger = Ledger(database, time)
    private var cash = 0L
    private var savings = 0L
    private var food = 0L
    private var salary = 0L

    @Before
    fun setUp() = runTest {
        ledger.start(listOf(Wallet(name = "Cash", startingBalance = 1000_00), Wallet(name = "Savings", isSavings = true)))
        val wallets = ledger.wallets.first()
        cash = wallets.first { it.wallet.name == "Cash" }.wallet.id
        savings = wallets.first { it.wallet.name == "Savings" }.wallet.id
        food = category("Food")
        salary = category("Salary")
    }

    @After
    fun tearDown() = database.close()

    private suspend fun category(name: String) = ledger.categories.first().first { it.name == name }.id
    private suspend fun balance(wallet: Long) = ledger.wallets.first().first { it.wallet.id == wallet }.balance
    private fun expense(amount: Long, date: LocalDate = time.today(), note: String = "") =
        Entry(type = EntryType.EXPENSE, amount = amount, walletId = cash, categoryId = food, date = date, note = note, createdAt = 0)
    private fun transfer(amount: Long) =
        Entry(type = EntryType.TRANSFER, amount = amount, walletId = cash, toWalletId = savings, date = time.today(), createdAt = 0)
    private suspend fun entries(filter: EntryFilter = EntryFilter()) = ledger.entries(filter, 100).first()

    private suspend fun fails(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: LedgerException) {
            return
        }
        fail("This should have been refused")
    }

    @Test
    fun `an expense subtracts and income adds`() = runTest {
        ledger.save(expense(145_00))
        assertEquals(855_00L, balance(cash))
        ledger.save(Entry(type = EntryType.INCOME, amount = 500_00, walletId = cash, categoryId = salary, date = time.today(), createdAt = 0))
        assertEquals(1355_00L, balance(cash))
    }

    @Test
    fun `editing, deleting and undoing always correct the balance`() = runTest {
        val undoSave = ledger.save(expense(100_00))
        val saved = entries().single().entry
        val undoEdit = ledger.save(saved.copy(amount = 250_00))
        assertEquals(750_00L, balance(cash))
        undoEdit.run()
        assertEquals(900_00L, balance(cash))
        val undoDelete = ledger.delete(saved.id)
        assertEquals(1000_00L, balance(cash))
        checkNotNull(undoDelete).run()
        assertEquals(900_00L, balance(cash))
        undoSave.run()
        assertEquals(1000_00L, balance(cash))
        assertTrue(entries().isEmpty())
    }

    @Test
    fun `a transfer moves money but is not spending or income`() = runTest {
        ledger.save(transfer(400_00))
        assertEquals(600_00L, balance(cash))
        assertEquals(400_00L, balance(savings))
        assertEquals(Totals(count = 1, income = 0, expense = 0), ledger.totals(EntryFilter()).first())
        assertTrue(ledger.spending(YearMonth.from(time.today())).first().isEmpty())
    }

    @Test
    fun `a wallet may go below zero`() = runTest {
        ledger.save(expense(1500_00))
        assertEquals(-500_00L, balance(cash))
    }

    @Test
    fun `impossible entries are refused`() = runTest {
        fails { ledger.save(expense(0)) }
        fails { ledger.save(expense(100, time.today().plusDays(1))) }
        fails { ledger.save(expense(100).copy(categoryId = salary)) }
        fails { ledger.save(expense(100).copy(categoryId = null)) }
        fails { ledger.save(transfer(100).copy(toWalletId = cash)) }
        assertTrue(entries().isEmpty())
    }

    @Test
    fun `fixing a balance adds no entry`() = runTest {
        ledger.save(expense(100_00))
        ledger.fixBalance(cash, 777_00)
        assertEquals(777_00L, balance(cash))
        assertEquals(1, entries().size)
    }

    @Test
    fun `only an empty and unused wallet can be archived`() = runTest {
        fails { ledger.setWalletArchived(cash, true) }
        ledger.saveGoal(Goal(savings, 5000_00))
        fails { ledger.setWalletArchived(savings, true) }
        fails { ledger.saveWallet(ledger.wallets.first().first { it.wallet.id == savings }.wallet.copy(isSavings = false)) }
        ledger.deleteGoal(savings)
        ledger.setWalletArchived(savings, true)
        ledger.fixBalance(cash, 0)
        fails { ledger.setWalletArchived(cash, true) }
    }

    @Test
    fun `search and filters find the right entries and totals`() = runTest {
        ledger.save(expense(100_00, note = "Lunch 100% beef"))
        ledger.save(expense(50_00, date = time.today().minusDays(40)))
        ledger.save(transfer(10_00))
        assertEquals(1, entries(EntryFilter(text = "100%")).size)
        assertEquals(2, entries(EntryFilter(text = "fOOd")).size)
        assertEquals(1, entries(EntryFilter(walletId = savings)).size)
        assertEquals(1, entries(EntryFilter(from = time.today().minusDays(50), to = time.today().minusDays(30))).size)
        assertEquals(1, entries(EntryFilter(type = EntryType.EXPENSE, minAmount = 60_00, maxAmount = 100_00)).size)
        assertEquals(150_00L, ledger.totals(EntryFilter(categoryId = food)).first().expense)
    }

    @Test
    fun `reports group by month and category`() = runTest {
        ledger.save(expense(100_00, LocalDate.of(2026, 12, 1)))
        ledger.save(expense(30_00, LocalDate.of(2026, 11, 30)))
        val months = ledger.months(YearMonth.of(2026, 7), YearMonth.of(2026, 12)).first()
        assertEquals(listOf(MonthTotals("2026-11", 0, 30_00), MonthTotals("2026-12", 0, 100_00)), months)
        assertEquals(listOf(100_00L), ledger.spending(YearMonth.of(2026, 12)).first().map { it.spent })
    }

    @Test
    fun `budget warnings come once per level and month`() = runTest {
        ledger.setBudget(food, 100_00)
        ledger.save(expense(79_00))
        assertTrue(ledger.takeBudgetWarnings().isEmpty())
        ledger.save(expense(1_00))
        assertEquals(listOf(80), ledger.takeBudgetWarnings().map { it.level })
        assertTrue(ledger.takeBudgetWarnings().isEmpty())
        ledger.save(expense(50_00))
        assertEquals(listOf(100), ledger.takeBudgetWarnings().map { it.level })
        time.date = LocalDate.of(2027, 1, 5)
        ledger.save(expense(85_00))
        assertEquals(listOf(80), ledger.takeBudgetWarnings().map { it.level })
    }

    private suspend fun addBill(repeat: Repeat = Repeat.MONTHLY, due: LocalDate = LocalDate.of(2026, 12, 31), amount: Long? = 200_00): Bill {
        ledger.saveBill(Bill(name = "Internet", amount = amount, walletId = cash, categoryId = food, repeat = repeat, startDate = due, nextDue = due))
        return ledger.bills.first().single().bill
    }

    @Test
    fun `paying a bill logs the expense once and moves to the next date`() = runTest {
        val bill = addBill()
        assertNotNull(ledger.payBill(bill.id, bill.nextDue))
        assertNull(ledger.payBill(bill.id, bill.nextDue))
        assertEquals(800_00L, balance(cash))
        assertEquals(1, entries().size)
        assertEquals(LocalDate.of(2027, 1, 31), ledger.bills.first().single().bill.nextDue)
    }

    @Test
    fun `undoing or deleting a payment makes the bill unpaid again`() = runTest {
        val bill = addBill()
        checkNotNull(ledger.payBill(bill.id, bill.nextDue)).run()
        assertEquals(bill.nextDue, ledger.bills.first().single().bill.nextDue)
        assertEquals(1000_00L, balance(cash))

        ledger.payBill(bill.id, bill.nextDue)
        val undo = ledger.delete(entries().single().entry.id)
        assertEquals(bill.nextDue, ledger.bills.first().single().bill.nextDue)
        checkNotNull(undo).run()
        assertEquals(LocalDate.of(2027, 1, 31), ledger.bills.first().single().bill.nextDue)
        assertNull(ledger.payBill(bill.id, bill.nextDue))
    }

    @Test
    fun `paying an older bill again skips dates that are already paid`() = runTest {
        val bill = addBill()
        ledger.payBill(bill.id, bill.nextDue)
        val first = entries().single().entry.id
        ledger.payBill(bill.id, LocalDate.of(2027, 1, 31))
        ledger.delete(first)
        ledger.payBill(bill.id, bill.nextDue)
        assertEquals(LocalDate.of(2027, 2, 28), ledger.bills.first().single().bill.nextDue)
    }

    @Test
    fun `a paid one time bill disappears and undo brings it back`() = runTest {
        val bill = addBill(Repeat.ONCE)
        val undo = ledger.payBill(bill.id, bill.nextDue)
        assertTrue(ledger.bills.first().isEmpty())
        checkNotNull(undo).run()
        assertEquals(1, ledger.bills.first().size)
    }

    @Test
    fun `a bill with a changing amount needs the amount`() = runTest {
        val bill = addBill(amount = null)
        fails { ledger.payBill(bill.id, bill.nextDue) }
        ledger.payBill(bill.id, bill.nextDue, amount = 321_00)
        assertEquals(679_00L, balance(cash))
    }

    @Test
    fun `deleting a bill keeps its payments in history`() = runTest {
        val bill = addBill()
        ledger.payBill(bill.id, bill.nextDue)
        ledger.deleteBill(bill.id)
        assertEquals(1, entries().size)
        assertNotNull(ledger.delete(entries().single().entry.id))
    }

    private fun rule(start: LocalDate, repeat: Repeat = Repeat.MONTHLY, end: LocalDate? = null) = RepeatingRule(
        type = EntryType.INCOME, amount = 100_00, walletId = cash, categoryId = salary, repeat = repeat, startDate = start, endDate = end, nextDate = start,
    )

    @Test
    fun `missed repeating entries are added once with the right dates`() = runTest {
        ledger.saveRule(rule(LocalDate.of(2026, 12, 31)))
        time.date = LocalDate.of(2027, 3, 5)
        assertEquals(3, ledger.addDueRepeats())
        assertEquals(0, ledger.addDueRepeats())
        assertEquals(listOf("2027-02-28", "2027-01-31", "2026-12-31"), entries().map { it.entry.date.toString() })
        assertEquals(LocalDate.of(2027, 3, 31), ledger.rules.first().single().nextDate)
        ledger.delete(entries().first().entry.id)
        assertEquals(0, ledger.addDueRepeats())
    }

    @Test
    fun `pausing skips dates and the end date stops the rule`() = runTest {
        ledger.saveRule(rule(time.today(), Repeat.DAILY, end = time.today().plusDays(10)))
        ledger.setRulePaused(ledger.rules.first().single().id, true)
        time.date = time.date.plusDays(5)
        assertEquals(0, ledger.addDueRepeats())
        ledger.setRulePaused(ledger.rules.first().single().id, false)
        assertEquals(1, ledger.addDueRepeats())
        time.date = time.date.plusDays(30)
        assertEquals(5, ledger.addDueRepeats())
        assertNull(ledger.rules.first().single().nextDate)
    }

    @Test
    fun `deleting a rule keeps its entries`() = runTest {
        ledger.saveRule(rule(time.today()))
        ledger.addDueRepeats()
        ledger.deleteRule(ledger.rules.first().single().id)
        assertEquals(1, entries().size)
    }

    @Test
    fun `category names are unique and archiving removes the budget`() = runTest {
        fails { ledger.saveCategory(Category(name = " food ")) }
        ledger.setBudget(food, 100_00)
        ledger.saveCategory(ledger.categories.first().first { it.id == food }.copy(archived = true))
        assertTrue(ledger.budgets(YearMonth.of(2026, 12)).first().isEmpty())
    }

    @Test
    fun `everything can be read and put back unchanged`() = runTest {
        val bill = addBill()
        ledger.payBill(bill.id, bill.nextDue)
        ledger.saveRule(rule(time.today()))
        ledger.addDueRepeats()
        ledger.save(transfer(5_00))
        ledger.setBudget(food, 100_00)
        ledger.saveGoal(Goal(savings, 900_00, LocalDate.of(2027, 6, 1)))
        val before = ledger.read()
        ledger.deleteEverything()
        assertTrue(ledger.read().wallets.isEmpty())
        ledger.replaceAll(before)
        assertEquals(before, ledger.read())
    }

    @Test
    fun `money that returns to an archived wallet brings the wallet back`() = runTest {
        ledger.save(transfer(5_00))
        val moved = entries().single().entry
        val balance = ledger.wallets.first().first { it.wallet.id == savings }.balance
        ledger.fixBalance(savings, 0)
        ledger.setWalletArchived(savings, true)
        assertTrue(ledger.wallets.first().first { it.wallet.id == savings }.wallet.archived)

        ledger.delete(moved.id)

        val back = ledger.wallets.first().first { it.wallet.id == savings }
        assertEquals(-5_00L, back.balance)
        assertEquals(false, back.wallet.archived)
        assertTrue(balance != 0L)
    }

    @Test
    fun `saving a form that was opened before pausing keeps the pause`() = runTest {
        ledger.saveRule(rule(time.today()))
        val opened = ledger.rules.first().single()
        ledger.setRulePaused(opened.id, true)

        ledger.saveRule(opened.copy(amount = 7_00))

        assertTrue(ledger.rules.first().single().paused)
        assertEquals(0, ledger.addDueRepeats())
    }

    @Test
    fun `an entry stays editable after travelling west`() = runTest {
        ledger.save(expense(10_00))
        val entry = entries().single().entry
        time.date = time.date.minusDays(1)

        ledger.save(entry.copy(note = "Taxi"))

        assertEquals("Taxi", entries().single().entry.note)
        fails { ledger.save(entry.copy(date = entry.date.plusDays(1))) }
    }
}
