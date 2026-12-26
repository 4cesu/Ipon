package io.github.x4cesu.ipon.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/** What History shows. Null means no limit. */
data class EntryFilter(
    val text: String = "",
    val type: EntryType? = null,
    val walletId: Long? = null,
    val categoryId: Long? = null,
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    val minAmount: Long? = null,
    val maxAmount: Long? = null,
) {
    val hasDetails get() = listOfNotNull(walletId, categoryId, from, to, minAmount, maxAmount).isNotEmpty()
}

private const val FILTER = """
    (:type IS NULL OR e.type = :type)
    AND (:walletId IS NULL OR e.walletId = :walletId OR e.toWalletId = :walletId)
    AND (:categoryId IS NULL OR e.categoryId = :categoryId)
    AND (:from IS NULL OR e.date >= :from) AND (:to IS NULL OR e.date <= :to)
    AND (:minAmount IS NULL OR e.amount >= :minAmount) AND (:maxAmount IS NULL OR e.amount <= :maxAmount)
    AND (:text = '' OR instr(lower(e.note), lower(:text)) > 0 OR instr(lower(COALESCE(c.name, '')), lower(:text)) > 0)"""

private const val DETAILS = """
    SELECT e.*, w.name AS walletName, t.name AS toWalletName, c.name AS categoryName, c.icon AS categoryIcon
    FROM entry e JOIN wallet w ON w.id = e.walletId
    LEFT JOIN wallet t ON t.id = e.toWalletId LEFT JOIN category c ON c.id = e.categoryId"""

private const val BILLS = """
    SELECT b.*, w.name AS walletName, c.name AS categoryName,
        (SELECT MAX(e.date) FROM bill_payment p JOIN entry e ON e.id = p.entryId WHERE p.billId = b.id) AS lastPaid
    FROM bill b JOIN wallet w ON w.id = b.walletId JOIN category c ON c.id = b.categoryId"""

private const val BUDGET_USE = """
    SELECT b.*, c.name AS categoryName, c.icon AS categoryIcon, COALESCE((SELECT SUM(e.amount) FROM entry e
        WHERE e.categoryId = b.categoryId AND e.type = 'EXPENSE' AND e.date BETWEEN :from AND :to), 0) AS spent
    FROM budget b JOIN category c ON c.id = b.categoryId ORDER BY spent * 1.0 / b.monthlyLimit DESC, c.name"""

private const val TOTALS = """
    SELECT COUNT(*) AS count, COALESCE(SUM(CASE e.type WHEN 'INCOME' THEN e.amount END), 0) AS income,
        COALESCE(SUM(CASE e.type WHEN 'EXPENSE' THEN e.amount END), 0) AS expense
    FROM entry e LEFT JOIN category c ON c.id = e.categoryId"""

@Dao
interface LedgerDao {
    // Wallets. The balance is always calculated from the entries.
    @Query(
        """SELECT w.*, w.startingBalance
            + COALESCE((SELECT SUM(CASE WHEN type IN ('INCOME', 'DEBT_IN') THEN amount ELSE -amount END) FROM entry WHERE walletId = w.id), 0)
            + COALESCE((SELECT SUM(amount) FROM entry WHERE toWalletId = w.id), 0) AS balance
        FROM wallet w ORDER BY w.archived, w.isSavings, w.id""",
    )
    fun observeWallets(): Flow<List<WalletBalance>>

    @Query("SELECT * FROM wallet WHERE id = :id") suspend fun wallet(id: Long): Wallet?
    @Upsert suspend fun upsert(wallet: Wallet): Long

    // Categories, with the most recently used first.
    @Query(
        """SELECT c.* FROM category c LEFT JOIN entry e ON e.categoryId = c.id
        GROUP BY c.id ORDER BY c.archived, MAX(e.createdAt) DESC, c.id""",
    )
    fun observeCategories(): Flow<List<Category>>

    @Query("SELECT * FROM category WHERE id = :id") suspend fun category(id: Long): Category?
    @Upsert suspend fun upsert(category: Category): Long

    // Entries.
    @Query("$DETAILS WHERE $FILTER ORDER BY e.date DESC, e.createdAt DESC, e.id DESC LIMIT :limit")
    fun observeEntries(
        text: String, type: EntryType?, walletId: Long?, categoryId: Long?, from: LocalDate?, to: LocalDate?,
        minAmount: Long?, maxAmount: Long?, limit: Int,
    ): Flow<List<EntryDetails>>

    @Query("$TOTALS WHERE $FILTER")
    fun observeTotals(
        text: String, type: EntryType?, walletId: Long?, categoryId: Long?, from: LocalDate?, to: LocalDate?,
        minAmount: Long?, maxAmount: Long?,
    ): Flow<Totals>

    @Query("$DETAILS WHERE e.id = :id") fun observeEntry(id: Long): Flow<EntryDetails?>
    @Query("SELECT * FROM entry WHERE id = :id") suspend fun entry(id: Long): Entry?
    @Insert suspend fun insert(entry: Entry): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertIfNew(entry: Entry): Long
    @Update suspend fun update(entry: Entry)
    @Query("DELETE FROM entry WHERE id = :id") suspend fun deleteEntry(id: Long)
    @Query("SELECT (SELECT COUNT(*) FROM entry) + (SELECT COUNT(*) FROM utang)") suspend fun entryCount(): Int

    // Reports.
    @Query(
        """SELECT c.name, c.icon, SUM(e.amount) AS spent FROM entry e JOIN category c ON c.id = e.categoryId
        WHERE e.type = 'EXPENSE' AND e.date BETWEEN :from AND :to GROUP BY c.id ORDER BY spent DESC, c.name""",
    )
    fun observeSpending(from: LocalDate, to: LocalDate): Flow<List<CategorySpending>>

    @Query(
        """SELECT strftime('%Y-%m', date * 86400, 'unixepoch') AS month,
            COALESCE(SUM(CASE type WHEN 'INCOME' THEN amount END), 0) AS income,
            COALESCE(SUM(CASE type WHEN 'EXPENSE' THEN amount END), 0) AS expense
        FROM entry WHERE date BETWEEN :from AND :to GROUP BY month ORDER BY month""",
    )
    fun observeMonths(from: LocalDate, to: LocalDate): Flow<List<MonthTotals>>

    // Repeating entries.
    @Query("SELECT * FROM repeating_rule ORDER BY paused, nextDate IS NULL, nextDate, id")
    fun observeRules(): Flow<List<RepeatingRule>>

    @Query("SELECT * FROM repeating_rule WHERE NOT paused AND nextDate <= :today")
    suspend fun dueRules(today: LocalDate): List<RepeatingRule>

    @Query("SELECT * FROM repeating_rule WHERE id = :id") suspend fun rule(id: Long): RepeatingRule?
    @Upsert suspend fun upsert(rule: RepeatingRule): Long
    @Query("DELETE FROM repeating_rule WHERE id = :id") suspend fun deleteRule(id: Long)

    // Bills.
    @Query("$BILLS WHERE b.active ORDER BY b.nextDue, b.name") fun observeBills(): Flow<List<BillDetails>>
    @Query("SELECT * FROM bill WHERE active") suspend fun activeBills(): List<Bill>
    @Query("SELECT * FROM bill WHERE id = :id") suspend fun bill(id: Long): Bill?
    @Upsert suspend fun upsert(bill: Bill): Long
    @Query("DELETE FROM bill WHERE id = :id") suspend fun deleteBill(id: Long)
    @Insert suspend fun insert(payment: BillPayment): Long
    @Query("SELECT * FROM bill_payment WHERE entryId = :entryId") suspend fun paymentFor(entryId: Long): BillPayment?
    @Query("SELECT EXISTS(SELECT 1 FROM bill_payment WHERE billId = :billId AND dueDate = :due)")
    suspend fun isPaid(billId: Long, due: LocalDate): Boolean

    // Budgets and goals.
    @Query(BUDGET_USE) fun observeBudgets(from: LocalDate, to: LocalDate): Flow<List<BudgetUse>>
    @Upsert suspend fun upsert(budget: Budget)
    @Query("DELETE FROM budget WHERE categoryId = :categoryId") suspend fun deleteBudget(categoryId: Long)
    @Query("SELECT * FROM goal") fun observeGoals(): Flow<List<Goal>>
    @Query("SELECT * FROM goal WHERE walletId = :walletId") suspend fun goal(walletId: Long): Goal?
    @Upsert suspend fun upsert(goal: Goal)
    @Query("DELETE FROM goal WHERE walletId = :walletId") suspend fun deleteGoal(walletId: Long)

    // Utang.
    @Query("SELECT * FROM person ORDER BY name COLLATE NOCASE") fun observePeople(): Flow<List<Person>>
    @Query("SELECT * FROM utang ORDER BY date DESC, id DESC") fun observeUtangs(): Flow<List<Utang>>
    @Query("SELECT * FROM utang_payment") fun observeUtangPayments(): Flow<List<UtangPayment>>
    @Query("SELECT * FROM entry WHERE id IN (SELECT entryId FROM utang UNION SELECT entryId FROM utang_payment) ORDER BY date, id")
    fun observeUtangEntries(): Flow<List<Entry>>
    @Upsert suspend fun upsert(person: Person): Long
    @Insert suspend fun insert(utang: Utang): Long
    @Update suspend fun update(utang: Utang)
    @Insert suspend fun insert(payment: UtangPayment): Long
    @Query("SELECT * FROM utang_payment WHERE entryId = :entryId") suspend fun utangPaymentFor(entryId: Long): UtangPayment?
    @Query("SELECT EXISTS(SELECT 1 FROM utang WHERE entryId = :entryId)") suspend fun startsUtang(entryId: Long): Boolean
    @Query("UPDATE utang SET lastRemindedAt = :at WHERE id = :id") suspend fun markUtangReminded(id: Long, at: Long)
    @Query("DELETE FROM utang WHERE id = :id") suspend fun deleteUtang(id: Long)
    @Query("DELETE FROM person WHERE id NOT IN (SELECT personId FROM utang)") suspend fun deletePeopleWithoutUtang()

    /** Plans that would break if the wallet were archived. */
    @Query(
        """SELECT (SELECT COUNT(*) FROM bill WHERE active AND walletId = :id)
            + (SELECT COUNT(*) FROM repeating_rule WHERE nextDate IS NOT NULL AND (walletId = :id OR toWalletId = :id))""",
    )
    suspend fun plansUsingWallet(id: Long): Int

    // Whole tables, for backup and restore.
    @Query("SELECT * FROM wallet") suspend fun allWallets(): List<Wallet>
    @Query("SELECT * FROM category") suspend fun allCategories(): List<Category>
    @Query("SELECT * FROM repeating_rule") suspend fun allRules(): List<RepeatingRule>
    @Query("SELECT * FROM entry") suspend fun allEntries(): List<Entry>
    @Query("SELECT * FROM bill") suspend fun allBills(): List<Bill>
    @Query("SELECT * FROM bill_payment") suspend fun allPayments(): List<BillPayment>
    @Query("SELECT * FROM budget") suspend fun allBudgets(): List<Budget>
    @Query("SELECT * FROM goal") suspend fun allGoals(): List<Goal>
    @Query("SELECT * FROM person") suspend fun allPeople(): List<Person>
    @Query("SELECT * FROM utang") suspend fun allUtangs(): List<Utang>
    @Query("SELECT * FROM utang_payment") suspend fun allUtangPayments(): List<UtangPayment>
    @Query("$DETAILS ORDER BY e.date, e.createdAt, e.id") suspend fun allDetails(): List<EntryDetails>

    @Insert suspend fun insertWallets(rows: List<Wallet>)
    @Insert suspend fun insertCategories(rows: List<Category>)
    @Insert suspend fun insertRules(rows: List<RepeatingRule>)
    @Insert suspend fun insertEntries(rows: List<Entry>)
    @Insert suspend fun insertBills(rows: List<Bill>)
    @Insert suspend fun insertPayments(rows: List<BillPayment>)
    @Insert suspend fun insertBudgets(rows: List<Budget>)
    @Insert suspend fun insertGoals(rows: List<Goal>)

    @Insert suspend fun insertPeople(rows: List<Person>)
    @Insert suspend fun insertUtangs(rows: List<Utang>)
    @Insert suspend fun insertUtangPayments(rows: List<UtangPayment>)

    @Query("DELETE FROM utang_payment") suspend fun clearUtangPayments()
    @Query("DELETE FROM utang") suspend fun clearUtangs()
    @Query("DELETE FROM person") suspend fun clearPeople()
    @Query("DELETE FROM bill_payment") suspend fun clearPayments()
    @Query("DELETE FROM bill") suspend fun clearBills()
    @Query("DELETE FROM entry") suspend fun clearEntries()
    @Query("DELETE FROM repeating_rule") suspend fun clearRules()
    @Query("DELETE FROM budget") suspend fun clearBudgets()
    @Query("DELETE FROM goal") suspend fun clearGoals()
    @Query("DELETE FROM category") suspend fun clearCategories()
    @Query("DELETE FROM wallet") suspend fun clearWallets()
}
