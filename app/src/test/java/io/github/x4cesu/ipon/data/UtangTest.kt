package io.github.x4cesu.ipon.data

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import io.github.x4cesu.ipon.backup.Backup
import io.github.x4cesu.ipon.backup.BackupException
import io.github.x4cesu.ipon.backup.SavedSettings
import io.github.x4cesu.ipon.backup.decodeBackup
import io.github.x4cesu.ipon.backup.encodeBackup
import io.github.x4cesu.ipon.backup.entriesToCsv
import io.github.x4cesu.ipon.domain.MoneyFormat
import io.github.x4cesu.ipon.domain.splitEqually
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class UtangTest {
    private val time = FakeTime()
    private val database = testDatabase()
    private val ledger = Ledger(database, time)
    private val book = ledger.utang
    private var cash = 0L
    private var food = 0L

    @Before
    fun setUp() = runTest {
        ledger.start(listOf(Wallet(name = "Cash", startingBalance = 1000_00)))
        cash = ledger.wallets.first().single().wallet.id
        food = ledger.categories.first().first { it.name == "Food" }.id
    }

    @After
    fun tearDown() = database.close()

    private suspend fun balance() = ledger.wallets.first().single().balance
    private suspend fun totals() = ledger.totals(EntryFilter()).first()
    private suspend fun all() = book.all.first()
    private fun utang(amount: Long, owedToMe: Boolean = true, note: String = "Lunch") = Utang(owedToMe = owedToMe, amount = amount, date = time.today(), note = note)

    private suspend fun fails(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: LedgerException) {
            return
        }
        fail("This should have been refused")
    }

    @Test
    fun `lending and being paid back change the wallet, but are not spending or income`() = runTest {
        book.save("Ana", utang(300_00), cash)
        assertEquals(700_00L, balance())
        val id = all().single().utang.id
        val undo = book.pay(id, 100_00, cash)
        assertEquals(200_00L, all().single().left)
        assertEquals(800_00L, balance())
        assertEquals(0L to 0L, totals().let { it.income to it.expense })
        undo.run()
        assertEquals(300_00L, all().single().left)
        assertEquals(700_00L, balance())
        fails { book.pay(id, 300_01, cash) }
        book.pay(id, 300_00, cash)
        fails { book.pay(id, 1, cash) }
        assertEquals(1000_00L, balance())
        assertEquals("History can be searched by name", 2, ledger.entries(EntryFilter(text = "ana"), 10).first().size)
    }

    @Test
    fun `borrowing adds money, and an old utang changes the wallet only when it is paid`() = runTest {
        book.save("Mia", utang(200_00, owedToMe = false), cash)
        assertEquals(1200_00L, balance())
        book.save("mia ", utang(50_00, owedToMe = false, note = "Old"), null)
        assertEquals("One person", 1, all().map { it.person }.toSet().size)
        assertEquals(1200_00L, balance())
        all().forEach { book.pay(it.utang.id, it.left, cash) }
        assertEquals(950_00L, balance())
        assertEquals(0L, totals().expense)
    }

    @Test
    fun `paying back someone who paid for me is spending`() = runTest {
        book.save("Mia", utang(80_00, owedToMe = false).copy(categoryId = food), null)
        assertEquals(1000_00L to 0L, balance() to totals().expense)
        book.pay(all().single().utang.id, 80_00, cash)
        assertEquals(920_00L to 80_00L, balance() to totals().expense)
        fails { book.save("Mia", utang(80_00).copy(categoryId = food), null) }
    }

    @Test
    fun `a split bill adds up exactly, and Undo takes all of it back`() = runTest {
        assertEquals(listOf(33_34L, 33_33L, 33_33L), splitEqually(100_00, 3))
        assertEquals(listOf(1L, 0L), splitEqually(1, 2))
        val (_, each) = splitEqually(100_00, 3)
        val undo = book.split(100_00, "Pizza", cash, food, time.today(), null, listOf(Share("Ana", each), Share("Ben", each)))
        assertEquals(900_00L, balance())
        assertEquals(33_34L, totals().expense)
        assertEquals(66_66L, all().sumOf { it.left })
        undo.run()
        assertEquals(1000_00L, balance())
        assertTrue(ledger.read().let { it.entries.isEmpty() && it.utangs.isEmpty() && it.people.isEmpty() })
        fails { book.split(100_00, "", cash, food, time.today(), null, listOf(Share("Ana", 100_01))) }
        fails { book.split(100_00, "", cash, food, time.today(), null, listOf(Share("Ana", 1), Share("ana", 1))) }
        fails { book.split(100_00, "", cash, food, time.today(), null, listOf(Share("Ana", 0))) }
        assertTrue("A refused split saves nothing", ledger.read().entries.isEmpty())
    }

    @Test
    fun `nothing waits for itself while reminders and budgets are updated after a change`() = runBlocking {
        // Like the app: after every change another task reads and writes the same database.
        val scope = CoroutineScope(Dispatchers.Default)
        ledger.onChanged = { scope.launch { ledger.takeBudgetWarnings() }.join() }
        withTimeout(10_000) {
            book.split(100_00, "Pizza", cash, food, time.today(), null, listOf(Share("Ana", 50_00))).run()
            book.save("Ana", utang(300_00), cash)
            val id = all().single().utang.id
            book.pay(id, 100_00, cash).run()
            book.setForgiven(id, true).run()
            book.rename(all().single().person.id, "Anna").run()
            book.delete(id).run()
            book.save("Ana", all().single().utang.copy(amount = 200_00), cash).run()
        }
        assertEquals(300_00L to 700_00L, all().single().left to balance())
        scope.cancel()
    }

    @Test
    fun `editing, forgiving, renaming and deleting keep the wallet right`() = runTest {
        book.save("Ana", utang(300_00), cash)
        val saved = all().single().utang
        book.pay(saved.id, 100_00, cash)
        fails { book.save("Ana", saved.copy(amount = 99_99), cash) }
        val undoEdit = book.save("Ana", saved.copy(amount = 200_00), cash)
        assertEquals(900_00L to 100_00L, balance() to all().single().left)
        undoEdit.run()
        assertEquals(800_00L, balance())
        book.setForgiven(saved.id, true)
        assertEquals(800_00L to 0L, balance() to all().single().left)
        fails { book.pay(saved.id, 1, cash) }
        book.rename(all().single().person.id, "Anna")
        assertTrue(ledger.read().entries.all { it.note == "Anna: Lunch" })
        val before = ledger.read()
        val undo = book.delete(saved.id)
        assertEquals(1000_00L, balance())
        undo.run()
        assertEquals(800_00L, balance())
        assertEquals(before.utangPayments.map { it.entryId }, ledger.read().utangPayments.map { it.entryId })
    }

    @Test
    fun `utang entries can only be changed through the utang`() = runTest {
        book.save("Ana", utang(300_00), cash)
        val start = ledger.read().entries.single()
        fails { ledger.delete(start.id) }
        fails { ledger.save(start.copy(amount = 1)) }
        fails { ledger.save(start.copy(id = 0)) }
        val id = all().single().utang.id
        book.pay(id, 200_00, cash)
        val payment = all().single().payments.single()
        fails { ledger.save(payment.copy(amount = 1)) }
        val undo = requireNotNull(ledger.delete(payment.id))
        assertEquals(300_00L, all().single().left)
        book.pay(id, 200_00, cash)
        fails { undo.run() }
        assertEquals("Nothing was paid twice", 100_00L to 900_00L, all().single().left to balance())
    }

    @Test
    fun `a backup keeps utang, and refuses one that does not add up`() = runTest {
        book.save("Ana", utang(300_00).copy(dueDate = time.today().plusDays(2)), cash)
        book.pay(all().single().utang.id, 100_00, cash)
        val data = ledger.read()
        fun file(data: LedgerData, version: Int = 2) = encodeBackup(Backup(version, 0, SavedSettings("PHP", ThemeChoice.SYSTEM, false, 540), data), null)
        assertEquals(data, decodeBackup(file(data), null).data)
        ledger.replaceAll(data)
        assertEquals(data, ledger.read())
        listOf(
            data.copy(utangs = emptyList()),
            data.copy(utangPayments = emptyList()),
            data.copy(people = emptyList()),
            data.copy(utangs = data.utangs.map { it.copy(amount = 50_00) }),
            data.copy(utangs = data.utangs.map { it.copy(owedToMe = false) }),
            data.copy(utangPayments = data.utangPayments + data.utangPayments.map { it.copy(id = 9) }),
        ).forEach { bad -> assertThrows(BackupException::class.java) { decodeBackup(file(bad), null) } }
        val csv = entriesToCsv(ledger.allDetails(), MoneyFormat("PHP"))
        assertTrue(csv, "Utang out,-300.00,Cash" in csv && "Utang in,100.00,Cash" in csv)
    }

    @Test
    fun `a backup from version 1 still opens`() = runTest {
        val data = ledger.read()
        val text = encodeBackup(Backup(1, 0, SavedSettings("PHP", ThemeChoice.SYSTEM, false, 540), data), null).decodeToString()
        val old = text.replace(""","people":[],"utangs":[],"utangPayments":[]""", "")
        assertTrue("utang" !in old)
        assertEquals(data, decodeBackup(old.encodeToByteArray(), null).data)
    }

    @Test
    fun `updating from version 1 of the database keeps everything`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = context.getDatabasePath("ipon.db").apply { parentFile?.mkdirs() }
        val schema = Json.parseToJsonElement(File("schemas/io.github.x4cesu.ipon.data.IponDatabase/1.json").readText()).jsonObject.getValue("database").jsonObject
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            schema.getValue("entities").jsonArray.map { it.jsonObject }.forEach { table ->
                fun run(sql: String) = old.execSQL(sql.replace("\${TABLE_NAME}", table.getValue("tableName").jsonPrimitive.content))
                run(table.getValue("createSql").jsonPrimitive.content)
                table["indices"]?.jsonArray?.forEach { run(it.jsonObject.getValue("createSql").jsonPrimitive.content) }
            }
            schema.getValue("setupQueries").jsonArray.forEach { old.execSQL(it.jsonPrimitive.content) }
            old.execSQL("INSERT INTO wallet (id, name, isSavings, icon, color, startingBalance, archived) VALUES (1, 'Cash', 0, 'wallet', 0, 5000, 0)")
            old.execSQL("INSERT INTO category (id, name, isIncome, icon, archived) VALUES (1, 'Food', 0, 'food', 0)")
            old.execSQL("INSERT INTO entry (type, amount, walletId, categoryId, date, note, createdAt) VALUES ('EXPENSE', 1200, 1, 1, ${LocalDate.of(2026, 12, 1).toEpochDay()}, 'x', 0)")
            old.version = 1
        }
        val updated = IponDatabase.create(context)
        val moved = Ledger(updated, time)
        assertEquals(3800L, moved.wallets.first().single().balance)
        moved.utang.save("Ana", utang(100), 1)
        assertEquals(3700L, moved.wallets.first().single().balance)
        updated.close()
    }
}
