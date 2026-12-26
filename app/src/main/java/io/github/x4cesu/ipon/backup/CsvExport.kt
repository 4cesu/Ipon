package io.github.x4cesu.ipon.backup

import io.github.x4cesu.ipon.data.EntryDetails
import io.github.x4cesu.ipon.data.EntryType
import io.github.x4cesu.ipon.domain.MoneyFormat

/** Expenses and utang out are negative, so a spreadsheet can add up the column. Transfers show the moved amount. */
fun entriesToCsv(entries: List<EntryDetails>, money: MoneyFormat): String {
    val header = listOf("Date", "Type", "Amount (${money.code})", "Wallet", "To wallet", "Category", "Note")
    val rows = entries.map {
        val amount = if (it.entry.type == EntryType.EXPENSE || it.entry.type == EntryType.DEBT_OUT) -it.entry.amount else it.entry.amount
        listOf(it.entry.date.toString(), it.entry.type.label, money.plain(amount)) +
            listOf(it.walletName, it.toWalletName.orEmpty(), it.categoryName.orEmpty(), it.entry.note).map(::safeText)
    }
    // The first character tells Excel that the file is UTF-8.
    return "\uFEFF" + (listOf(header) + rows).joinToString("") { row -> row.joinToString(",", postfix = "\r\n", transform = ::quoted) }
}

/** Spreadsheets run text that starts like this as a formula. */
private fun safeText(text: String) = if (text.trimStart().firstOrNull() in "=+-@" || text.firstOrNull() in "\t\r\n") "'$text" else text

private operator fun String.contains(char: Char?) = char != null && indexOf(char) >= 0

/** Some countries separate columns with a semicolon. */
private fun quoted(text: String) = if (text.any { it in ",;\t\"\r\n" }) "\"" + text.replace("\"", "\"\"") + "\"" else text
