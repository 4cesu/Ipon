package io.github.x4cesu.ipon.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.ForeignKey.Companion.CASCADE
import androidx.room.ForeignKey.Companion.RESTRICT
import androidx.room.ForeignKey.Companion.SET_NULL
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import io.github.x4cesu.ipon.domain.Repeat
import java.time.LocalDate
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

// The tables. Backup files store the same classes, so a renamed or removed field needs a new backup version.

enum class EntryType(val label: String) {
    EXPENSE("Expense"), INCOME("Income"), TRANSFER("Transfer"),

    /** Lending, borrowing and paying back. They change a wallet, but are not spending or income. */
    DEBT_OUT("Utang out"), DEBT_IN("Utang in");

    val isDebt get() = this == DEBT_OUT || this == DEBT_IN

    companion object {
        /** What the user can type in directly. Utang has its own forms. */
        val basic = listOf(EXPENSE, INCOME, TRANSFER)
    }
}

@Serializable
@Entity(tableName = "wallet")
data class Wallet(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val isSavings: Boolean = false,
    val icon: String = "wallet",
    /** Position in the list of note colours. */
    val color: Int = 0,
    val startingBalance: Long = 0,
    val archived: Boolean = false,
)

@Serializable
@Entity(tableName = "category")
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val isIncome: Boolean = false,
    val icon: String = "tag",
    val archived: Boolean = false,
)

@Serializable
@Entity(
    tableName = "repeating_rule",
    foreignKeys = [
        ForeignKey(Wallet::class, ["id"], ["walletId"], onDelete = RESTRICT),
        ForeignKey(Wallet::class, ["id"], ["toWalletId"], onDelete = RESTRICT),
        ForeignKey(Category::class, ["id"], ["categoryId"], onDelete = RESTRICT),
    ],
    indices = [Index("walletId"), Index("toWalletId"), Index("categoryId")],
)
data class RepeatingRule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: EntryType,
    val amount: Long,
    val walletId: Long,
    val toWalletId: Long? = null,
    val categoryId: Long? = null,
    val note: String = "",
    val repeat: Repeat,
    @Serializable(DateSerializer::class) val startDate: LocalDate,
    @Serializable(DateSerializer::class) val endDate: LocalDate? = null,
    /** Null when there are no more dates. */
    @Serializable(DateSerializer::class) val nextDate: LocalDate?,
    val paused: Boolean = false,
)

@Serializable
@Entity(
    tableName = "entry",
    foreignKeys = [
        ForeignKey(Wallet::class, ["id"], ["walletId"], onDelete = RESTRICT),
        ForeignKey(Wallet::class, ["id"], ["toWalletId"], onDelete = RESTRICT),
        ForeignKey(Category::class, ["id"], ["categoryId"], onDelete = RESTRICT),
        ForeignKey(RepeatingRule::class, ["id"], ["ruleId"], onDelete = SET_NULL),
    ],
    indices = [
        Index("date"), Index("walletId"), Index("toWalletId"), Index("categoryId"),
        // One repeating entry can be added only once for each planned date.
        Index("ruleId", "scheduledDate", unique = true),
    ],
)
data class Entry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: EntryType,
    /** Always above zero. The type says which way the money moves. */
    val amount: Long,
    val walletId: Long,
    /** Only for transfers. */
    val toWalletId: Long? = null,
    /** Null only for transfers. */
    val categoryId: Long? = null,
    @Serializable(DateSerializer::class) val date: LocalDate,
    val note: String = "",
    val createdAt: Long,
    val ruleId: Long? = null,
    @Serializable(DateSerializer::class) val scheduledDate: LocalDate? = null,
)

@Serializable
@Entity(
    tableName = "bill",
    foreignKeys = [
        ForeignKey(Wallet::class, ["id"], ["walletId"], onDelete = RESTRICT),
        ForeignKey(Category::class, ["id"], ["categoryId"], onDelete = RESTRICT),
    ],
    indices = [Index("walletId"), Index("categoryId")],
)
data class Bill(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Null when the amount changes each time. */
    val amount: Long?,
    val walletId: Long,
    val categoryId: Long,
    val repeat: Repeat,
    @Serializable(DateSerializer::class) val startDate: LocalDate,
    @Serializable(DateSerializer::class) val nextDue: LocalDate,
    /** Days before the due date, such as "3,1,0". */
    val reminderDays: String = "3,1,0",
    @Serializable(DateSerializer::class) val snoozedUntil: LocalDate? = null,
    val lastRemindedAt: Long = 0,
    /** False when a one-time bill is paid. */
    val active: Boolean = true,
) {
    val daysBefore: Set<Int> get() = reminderDays.split(',').mapNotNull { it.trim().toIntOrNull() }.toSet()
}

@Serializable
@Entity(
    tableName = "bill_payment",
    foreignKeys = [
        ForeignKey(Bill::class, ["id"], ["billId"], onDelete = CASCADE),
        ForeignKey(Entry::class, ["id"], ["entryId"], onDelete = CASCADE),
    ],
    // One due date can be paid only once.
    indices = [Index("billId", "dueDate", unique = true), Index("entryId", unique = true)],
)
data class BillPayment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val billId: Long,
    @Serializable(DateSerializer::class) val dueDate: LocalDate,
    val entryId: Long,
)

@Serializable
@Entity(
    tableName = "budget",
    foreignKeys = [ForeignKey(Category::class, ["id"], ["categoryId"], onDelete = CASCADE)],
)
data class Budget(
    @PrimaryKey val categoryId: Long,
    val monthlyLimit: Long,
    /** The month and level of the last warning, so each one is shown once. */
    val warnedMonth: String? = null,
    val warnedLevel: Int = 0,
)

@Serializable
@Entity(
    tableName = "goal",
    foreignKeys = [ForeignKey(Wallet::class, ["id"], ["walletId"], onDelete = CASCADE)],
)
data class Goal(
    @PrimaryKey val walletId: Long,
    val target: Long,
    @Serializable(DateSerializer::class) val targetDate: LocalDate? = null,
)

@Serializable
@Entity(tableName = "person")
data class Person(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String)

/** What is left is always calculated from the payments. */
@Serializable
@Entity(
    tableName = "utang",
    foreignKeys = [
        ForeignKey(Person::class, ["id"], ["personId"], onDelete = CASCADE),
        ForeignKey(Category::class, ["id"], ["categoryId"], onDelete = RESTRICT),
        ForeignKey(Entry::class, ["id"], ["entryId"], onDelete = RESTRICT),
    ],
    indices = [Index("personId"), Index("categoryId"), Index("entryId", unique = true)],
)
data class Utang(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val personId: Long = 0,
    /** False when the user owes the money. */
    val owedToMe: Boolean,
    val amount: Long,
    @Serializable(DateSerializer::class) val date: LocalDate,
    val note: String = "",
    @Serializable(DateSerializer::class) val dueDate: LocalDate? = null,
    /** Set when someone else paid for the user. Paying them back is then spending in this category. */
    val categoryId: Long? = null,
    /** The money that changed hands at the start. Null when no wallet changed then. */
    val entryId: Long? = null,
    /** Closed without being paid. */
    val forgiven: Boolean = false,
    val lastRemindedAt: Long = 0,
)

@Serializable
@Entity(
    tableName = "utang_payment",
    foreignKeys = [
        ForeignKey(Utang::class, ["id"], ["utangId"], onDelete = CASCADE),
        ForeignKey(Entry::class, ["id"], ["entryId"], onDelete = CASCADE),
    ],
    indices = [Index("utangId"), Index("entryId", unique = true)],
)
data class UtangPayment(@PrimaryKey(autoGenerate = true) val id: Long = 0, val utangId: Long, val entryId: Long)

/** Every row of every table. Tables added later have a default, so older backups still open. */
@Serializable
data class LedgerData(
    val wallets: List<Wallet>,
    val categories: List<Category>,
    val rules: List<RepeatingRule>,
    val entries: List<Entry>,
    val bills: List<Bill>,
    val payments: List<BillPayment>,
    val budgets: List<Budget>,
    val goals: List<Goal>,
    val people: List<Person> = emptyList(),
    val utangs: List<Utang> = emptyList(),
    val utangPayments: List<UtangPayment> = emptyList(),
)

// Query results.

data class WalletBalance(@Embedded val wallet: Wallet, val balance: Long)

data class EntryDetails(
    @Embedded val entry: Entry,
    val walletName: String,
    val toWalletName: String?,
    val categoryName: String?,
    val categoryIcon: String?,
) {
    val title: String
        get() = entry.note.ifBlank { categoryName ?: "$walletName to $toWalletName" }
}

data class UtangDetails(val utang: Utang, val person: Person, val start: Entry?, val payments: List<Entry>) {
    val paid = payments.sumOf { it.amount }
    val left = if (utang.forgiven) 0 else utang.amount - paid
}

data class BillDetails(@Embedded val bill: Bill, val walletName: String, val categoryName: String, val lastPaid: LocalDate?)

data class BudgetUse(@Embedded val budget: Budget, val categoryName: String, val categoryIcon: String, val spent: Long)

data class CategorySpending(val name: String, val icon: String, val spent: Long)

data class Totals(val count: Int = 0, val income: Long = 0, val expense: Long = 0)

/** [month] looks like 2026-12. */
data class MonthTotals(val month: String, val income: Long, val expense: Long)

class Converters {
    @TypeConverter fun fromDate(date: LocalDate?): Long? = date?.toEpochDay()
    @TypeConverter fun toDate(day: Long?): LocalDate? = day?.let(LocalDate::ofEpochDay)
}

object DateSerializer : KSerializer<LocalDate> {
    override val descriptor = PrimitiveSerialDescriptor("LocalDate", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}
