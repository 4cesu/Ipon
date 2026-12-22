package io.github.x4cesu.ipon.backup

import io.github.x4cesu.ipon.data.EntryType
import io.github.x4cesu.ipon.data.LedgerData
import io.github.x4cesu.ipon.data.Settings
import io.github.x4cesu.ipon.data.ThemeChoice
import io.github.x4cesu.ipon.domain.MoneyFormat
import java.time.DateTimeException
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** [message] is shown to the user. */
open class BackupException(message: String, cause: Throwable? = null) : Exception(message, cause)

class PasswordNeededException(message: String) : BackupException(message)

const val MAX_BACKUP_BYTES = 50 * 1024 * 1024
private const val VERSION = 1
private const val MAX_TEXT = 500
private const val MAX_BALANCE = 1_000_000_000_000_000L
private const val DAMAGED = "This file is damaged or is not an Ipon backup. Your current data was not changed."
private val DATES = LocalDate.of(1900, 1, 1)..LocalDate.of(2200, 1, 1)
private val json = Json { encodeDefaults = true }

/** App lock and the automatic backup folder belong to one device, so they are left out. */
@Serializable
data class SavedSettings(val currency: String, val theme: ThemeChoice, val hideAmounts: Boolean, val reminderMinute: Int) {
    constructor(settings: Settings) : this(settings.currency, settings.theme, settings.hideAmounts, settings.reminderMinute)

    fun applyTo(settings: Settings) = settings.copy(
        started = true, currency = currency, theme = theme, hideAmounts = hideAmounts, reminderMinute = reminderMinute, lastWalletId = 0,
    )
}

@Serializable
data class Backup(val version: Int = VERSION, val createdAt: Long, val settings: SavedSettings, val data: LedgerData)

fun encodeBackup(backup: Backup, password: String?): ByteArray {
    val plain = json.encodeToString(Backup.serializer(), backup).encodeToByteArray()
    return if (password.isNullOrEmpty()) plain else encrypt(plain, password)
}

/** Reads and checks the whole file, or throws a [BackupException]. */
fun decodeBackup(bytes: ByteArray, password: String?): Backup {
    if (bytes.size > MAX_BACKUP_BYTES) throw BackupException("This file is too large to be an Ipon backup.")
    if (!isEncrypted(bytes)) return parse(bytes)
    if (password.isNullOrEmpty()) throw PasswordNeededException("This backup has a password.")
    return parse(decrypt(bytes, password))
}

private fun parse(plain: ByteArray): Backup {
    try {
        val text = plain.decodeToString(throwOnInvalidSequence = true)
        val version = json.parseToJsonElement(text).jsonObject["version"]?.jsonPrimitive?.int ?: throw BackupException(DAMAGED)
        if (version > VERSION) throw BackupException("This backup was made by a newer version of Ipon. Update Ipon first, then try again.")
        return json.decodeFromString(Backup.serializer(), text).also { check(it) }
    } catch (e: IllegalArgumentException) {
        // Also covers broken JSON and wrong types.
        throw BackupException(DAMAGED, e)
    } catch (e: CharacterCodingException) {
        throw BackupException(DAMAGED, e)
    } catch (e: DateTimeException) {
        throw BackupException(DAMAGED, e)
    }
}

/** A file can be edited by anyone, so nothing in it is trusted. */
private fun check(backup: Backup) {
    require(backup.version == VERSION)
    require(backup.settings.reminderMinute in 0 until 24 * 60)
    val amounts = 1..MoneyFormat(backup.settings.currency).maxAmount
    checkWalletsAndCategories(backup.data)
    checkMoves(backup.data, amounts)
    checkPlans(backup.data, amounts)
}

private fun checkWalletsAndCategories(data: LedgerData) {
    require(data.wallets.any { !it.archived })
    data.wallets.forEach {
        require(it.id > 0 && goodName(it.name) && it.color >= 0 && it.startingBalance in -MAX_BALANCE..MAX_BALANCE)
    }
    data.categories.forEach { require(it.id > 0 && goodName(it.name)) }
}

private fun checkMoves(data: LedgerData, amounts: LongRange) {
    val wallets = data.wallets.map { it.id }.toSet()
    val incomeCategories = data.categories.associate { it.id to it.isIncome }
    val rules = data.rules.map { it.id }.toSet()
    fun checkMove(type: EntryType, amount: Long, wallet: Long, to: Long?, category: Long?, note: String) {
        require(amount in amounts && wallet in wallets && note.length <= MAX_TEXT)
        if (type == EntryType.TRANSFER) {
            require(to in wallets && to != wallet && category == null)
        } else {
            require(to == null && incomeCategories[category] == (type == EntryType.INCOME))
        }
    }
    data.entries.forEach {
        checkMove(it.type, it.amount, it.walletId, it.toWalletId, it.categoryId, it.note)
        require(it.id > 0 && it.date in DATES && (it.ruleId == null || it.ruleId in rules))
    }
    data.rules.forEach {
        checkMove(it.type, it.amount, it.walletId, it.toWalletId, it.categoryId, it.note)
        require(it.id > 0 && it.startDate in DATES && (it.nextDate == null || it.nextDate in it.startDate..DATES.endInclusive))
    }
    data.bills.forEach {
        checkMove(EntryType.EXPENSE, it.amount ?: 1, it.walletId, null, it.categoryId, it.name)
        require(it.id > 0 && goodName(it.name) && it.startDate in DATES && it.nextDue in DATES)
        require(it.reminderDays.length <= 20 && it.daysBefore.all { day -> day in 0..365 })
    }
}

private fun checkPlans(data: LedgerData, amounts: LongRange) {
    val bills = data.bills.map { it.id }.toSet()
    val entries = data.entries.map { it.id }.toSet()
    val savings = data.wallets.filter { it.isSavings }.map { it.id }.toSet()
    val spending = data.categories.filter { !it.isIncome }.map { it.id }.toSet()
    data.payments.forEach { require(it.billId in bills && it.entryId in entries && it.dueDate in DATES) }
    data.budgets.forEach { require(it.monthlyLimit in amounts && it.categoryId in spending) }
    data.goals.forEach { require(it.target in amounts && it.walletId in savings && (it.targetDate == null || it.targetDate in DATES)) }
}

private fun goodName(name: String) = name.isNotBlank() && name.length <= MAX_TEXT
