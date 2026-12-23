package io.github.x4cesu.ipon.backup

import android.app.Application
import android.net.Uri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import io.github.x4cesu.ipon.data.BackupEvery
import io.github.x4cesu.ipon.data.Bill
import io.github.x4cesu.ipon.data.Budget
import io.github.x4cesu.ipon.data.Entry
import io.github.x4cesu.ipon.data.EntryDetails
import io.github.x4cesu.ipon.data.EntryType
import io.github.x4cesu.ipon.data.FakeTime
import io.github.x4cesu.ipon.data.Goal
import io.github.x4cesu.ipon.data.Ledger
import io.github.x4cesu.ipon.data.LedgerData
import io.github.x4cesu.ipon.data.SettingsRepository
import io.github.x4cesu.ipon.data.Wallet
import io.github.x4cesu.ipon.data.testDatabase
import io.github.x4cesu.ipon.domain.MoneyFormat
import io.github.x4cesu.ipon.domain.Repeat
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private object PlainBox : SecretBox {
    override fun lock(text: String) = text.reversed()
    override fun open(locked: String) = locked.reversed()
}

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class BackupTest {
    @get:Rule val temp = TemporaryFolder()
    private val time = FakeTime()
    private val database = testDatabase()
    private val ledger = Ledger(database, time)
    private lateinit var settings: SettingsRepository
    private lateinit var backups: Backups

    @Before
    fun setUp() = runBlocking {
        settings = SettingsRepository(PreferenceDataStoreFactory.create { File(temp.root, "settings.preferences_pb") })
        backups = Backups(ApplicationProvider.getApplicationContext(), ledger, settings, time, PlainBox)
        ledger.start(listOf(Wallet(name = "Cash", startingBalance = 1000_00), Wallet(name = "Savings", isSavings = true)))
        val wallets = ledger.read().wallets
        val food = ledger.read().categories.first { it.name == "Food" }.id
        ledger.save(Entry(type = EntryType.EXPENSE, amount = 145_50, walletId = wallets[0].id, categoryId = food, date = time.today(), note = "Lunch ₱", createdAt = 0))
        ledger.saveBill(Bill(name = "Net", amount = null, walletId = wallets[0].id, categoryId = food, repeat = Repeat.MONTHLY, startDate = time.today(), nextDue = time.today()))
        ledger.payBill(1, time.today(), amount = 100)
        ledger.setBudget(food, 900_00)
        ledger.saveGoal(Goal(wallets[1].id, 5000_00, LocalDate.of(2027, 6, 1)))
        settings.update { it.copy(started = true, currency = "PHP") }
    }

    @After
    fun tearDown() = database.close()

    private fun refuses(block: suspend () -> Unit): BackupException = assertThrows(BackupException::class.java) { runBlocking { block() } }

    @Test
    fun `a backup restores everything, with and without a password`() = runBlocking {
        val before = ledger.read()
        listOf(null, "pässword").forEach { password ->
            val bytes = backups.create(password)
            assertEquals(password != null, isEncrypted(bytes))
            assertEquals(password == null, "Lunch" in bytes.decodeToString())
            ledger.deleteEverything()
            settings.update { it.copy(started = false, currency = "USD") }
            backups.restore(backups.open(bytes, password))
            assertEquals(before, ledger.read())
            assertEquals("PHP", settings.current().currency)
            assertTrue(settings.current().started)
        }
    }

    @Test
    fun `wrong passwords and changed files are refused`() = runBlocking {
        val before = ledger.read()
        val bytes = backups.create("secret")
        assertTrue(refuses { backups.open(bytes, null) } is PasswordNeededException)
        assertTrue(refuses { backups.open(bytes, "Secret") } is PasswordNeededException)
        // One byte in the header, in the text and in the closing check, plus a cut file.
        listOf(9, 40, bytes.size - 1).forEach { index ->
            refuses { backups.open(bytes.copyOf().also { it[index] = (it[index] + 1).toByte() }, "secret") }
        }
        refuses { backups.open(bytes.copyOf(bytes.size / 2), "secret") }
        val plain = backups.create(null)
        refuses { backups.open(plain.copyOf(plain.size - 10), null) }
        refuses { backups.open(ByteArray(0), null) }
        refuses { backups.open("{}".encodeToByteArray(), null) }
        refuses { backups.open("[1]".encodeToByteArray(), null) }
        assertEquals(before, ledger.read())
    }

    private suspend fun refusesChanged(change: (LedgerData) -> LedgerData) {
        val good = backups.open(backups.create(null), null)
        refuses { backups.open(encodeBackup(good.copy(data = change(good.data)), null), null) }
    }

    @Test
    fun `impossible contents are refused`() = runBlocking {
        fun LedgerData.entry(change: (Entry) -> Entry) = copy(entries = entries.map(change))
        refusesChanged { data -> data.entry { it.copy(amount = -5) } }
        refusesChanged { data -> data.entry { it.copy(amount = Long.MAX_VALUE) } }
        refusesChanged { data -> data.entry { it.copy(walletId = 99) } }
        refusesChanged { data -> data.entry { it.copy(categoryId = null) } }
        refusesChanged { data -> data.entry { it.copy(type = EntryType.TRANSFER) } }
        refusesChanged { data -> data.entry { it.copy(date = LocalDate.of(9999, 1, 1)) } }
        refusesChanged { data -> data.copy(wallets = emptyList()) }
        refusesChanged { data -> data.copy(budgets = listOf(Budget(99, 5))) }
        refusesChanged { data -> data.copy(payments = data.payments.map { it.copy(billId = 7) }) }
    }

    @Test
    fun `a backup from a newer app asks for an update`() = runBlocking {
        val newer = backups.create(null).decodeToString().replaceFirst("\"version\":1", "\"version\":2").encodeToByteArray()
        assertTrue(refuses { backups.open(newer, null) }.message.orEmpty().contains("Update Ipon"))
    }

    @Test
    fun `a restore that fails halfway changes nothing`() = runBlocking {
        val before = ledger.read()
        val good = backups.open(backups.create(null), null)
        // The database refuses two rows with the same id, after the old rows were already cleared.
        val broken = good.copy(settings = good.settings.copy(currency = "JPY"), data = good.data.copy(entries = good.data.entries + good.data.entries))
        refuses { backups.restore(broken) }
        assertEquals(before, ledger.read())
        assertEquals("PHP", settings.current().currency)
    }

    @Test
    fun `the data from before a restore can come back`() = runBlocking {
        val old = backups.open(backups.create(null), null)
        ledger.setBudget(old.data.budgets.single().categoryId, 1_00)
        val before = ledger.read()
        backups.restore(old)
        assertTrue(backups.hasSafetyCopy())
        backups.restoreSafetyCopy()
        assertEquals(before, ledger.read())
    }

    @Test
    fun `a saved file and a shared file can both be opened again`() = runBlocking {
        val file = temp.newFile("mine.ipon")
        backups.save(Uri.fromFile(file), "pw")
        assertEquals(ledger.read(), backups.open(backups.readFile(Uri.fromFile(file)), "pw").data)

        val shared = backups.fileToShare("pw")
        assertEquals(ledger.read(), backups.open(shared.readBytes(), "pw").data)
        backups.deletePrivateCopies()
        assertTrue(!shared.exists() && !backups.hasSafetyCopy())
    }

    @Test
    fun `spreadsheet export writes every entry`() = runBlocking {
        val file = temp.newFile("mine.csv")
        backups.saveCsv(Uri.fromFile(file))
        assertEquals(ledger.read().entries.size + 1, file.readText().trim().lines().size)
    }

    @Test
    fun `a missing file or folder gives a clear message`() = runBlocking {
        val missing = Uri.fromFile(File(temp.root, "gone/mine.ipon"))
        assertTrue(runCatching { backups.readFile(missing) }.exceptionOrNull() is BackupException)
        assertTrue(runCatching { backups.save(missing, null) }.exceptionOrNull() is BackupException)
    }

    @Test
    fun `automatic backup saves when due, keeps 5 and never touches other files`() = runBlocking {
        val folder = temp.newFolder("backups")
        val mine = File(folder, "Ipon-2020-01-01.ipon").apply { writeText("mine") }
        backups.setAutoBackup(Uri.fromFile(folder).toString(), BackupEvery.WEEK, "pw")
        repeat(7) {
            assertNull(backups.autoBackupIfDue())
            assertNull(backups.autoBackupIfDue())
            time.date = time.date.plusDays(7)
        }
        val saved = folder.listFiles().orEmpty().filter { "auto" in it.name }.sortedBy { it.name }
        assertEquals(5, saved.size)
        assertEquals("mine", mine.readText())
        assertEquals(ledger.read(), backups.open(saved.last().readBytes(), "pw").data)
    }

    @Test
    fun `automatic backup waits for its day and reports a missing folder`() = runBlocking {
        val folder = temp.newFolder("gone")
        backups.setAutoBackup(Uri.fromFile(folder).toString(), BackupEvery.WEEK, null)
        assertNull(backups.autoBackupIfDue())
        time.date = time.date.plusDays(3)
        assertNull(backups.autoBackupIfDue())
        assertEquals(1, folder.listFiles().orEmpty().size)
        folder.deleteRecursively()
        time.date = time.date.plusDays(4)
        assertNotNull(backups.autoBackupIfDue())
        assertNotNull(settings.autoBackup.first().problem)
    }

    @Test
    fun `spreadsheet file is quoted and cannot run formulas`() {
        fun row(note: String, type: EntryType = EntryType.EXPENSE) = EntryDetails(
            Entry(type = type, amount = 1234_50, walletId = 1, date = time.today(), note = note, createdAt = 0), "Cash", null, "Food", null,
        )
        val lines = entriesToCsv(listOf(row("=1+1"), row("a \"b\", c"), row(" @x", EntryType.INCOME)), MoneyFormat("PHP")).split("\r\n")
        assertEquals("\uFEFFDate,Type,Amount (PHP),Wallet,To wallet,Category,Note", lines[0])
        assertEquals("2026-12-23,Expense,-1234.50,Cash,,Food,'=1+1", lines[1])
        assertEquals("2026-12-23,Expense,-1234.50,Cash,,Food,\"a \"\"b\"\", c\"", lines[2])
        assertEquals("2026-12-23,Income,1234.50,Cash,,Food,' @x", lines[3])
        assertFalse(lines[4].isNotEmpty())
    }

    @Test
    fun `changing automatic backup can keep the saved password`() = runBlocking {
        val folder = temp.newFolder("kept")
        val uri = Uri.fromFile(folder).toString()
        backups.setAutoBackup(uri, BackupEvery.WEEK, "pw")
        backups.setAutoBackup(uri, BackupEvery.DAY, "", keepPassword = true)
        assertNull(backups.autoBackupIfDue())
        assertTrue(isEncrypted(folder.listFiles().orEmpty().single().readBytes()))
    }
}
