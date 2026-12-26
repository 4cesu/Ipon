package io.github.x4cesu.ipon.domain

import java.math.BigDecimal
import java.util.Currency
import java.util.Locale

/** The largest amount that can be typed or restored, in whole currency units. Keeps sums far from overflow. */
private const val MAX_WHOLE_DIGITS = 9

private val SYMBOLS = mapOf(
    "PHP" to "₱", "USD" to "$", "EUR" to "€", "GBP" to "£", "JPY" to "¥", "CNY" to "CN¥", "KRW" to "₩", "INR" to "₹",
    "VND" to "₫", "THB" to "฿", "AUD" to "A$", "CAD" to "C$", "SGD" to "S$", "HKD" to "HK$", "NZD" to "NZ$", "MYR" to "RM",
    "IDR" to "Rp", "TWD" to "NT$", "BRL" to "R$", "TRY" to "₺", "NGN" to "₦", "ILS" to "₪", "UAH" to "₴",
)

/**
 * Amounts are whole numbers in the currency's smallest unit, such as centavos. They never become a Double,
 * because decimals cause rounding errors.
 */
class MoneyFormat(val code: String) {
    val decimals: Int = Currency.getInstance(code).defaultFractionDigits.coerceAtLeast(0)
    val symbol: String = SYMBOLS[code] ?: "$code "

    val maxAmount: Long = BigDecimal.TEN.pow(MAX_WHOLE_DIGITS + decimals).toLong() - 1

    fun format(amount: Long): String {
        val text = String.format(Locale.US, "%,.${decimals}f", decimal(amount).abs())
        return (if (amount < 0) "−" else "") + symbol + text
    }

    /** For spreadsheets and for editing: no symbol and no thousands separators. */
    fun plain(amount: Long): String = decimal(amount).toPlainString()

    /** Shows what is being typed, such as "1234." as "₱1,234.". */
    fun formatTyped(text: String): String {
        val whole = text.substringBefore('.').ifEmpty { "0" }.toLong()
        val rest = if ('.' in text) "." + text.substringAfter('.') else ""
        return symbol + String.format(Locale.US, "%,d", whole) + rest
    }

    /** Null when the text is not an amount in this currency. Zero and negative amounts are allowed here. */
    fun parse(text: String): Long? {
        val clean = text.trim().replace(",", "").replace('−', '-')
        if (!AMOUNT.matches(clean)) return null
        val value = clean.toBigDecimal()
        if (value.stripTrailingZeros().scale() > decimals) return null
        return value.movePointRight(decimals).toLong().takeIf { it in -maxAmount..maxAmount }
    }

    /** Adds one key of the number pad. Keys that would make an impossible amount are ignored. */
    fun type(text: String, key: Char): String {
        val next = when {
            key == '.' && decimals == 0 -> return text
            key == '.' && text.isEmpty() -> "0."
            text == "0" && key != '.' -> key.toString()
            else -> text + key
        }
        val fits = next.count { it == '.' } <= 1 && next.substringBefore('.').length <= MAX_WHOLE_DIGITS &&
            next.substringAfter('.', "").length <= decimals
        return if (fits) next else text
    }

    private fun decimal(amount: Long) = BigDecimal.valueOf(amount, decimals)

    private companion object {
        val AMOUNT = Regex("""-?\d{1,15}(\.\d{0,6})?""")
    }
}

/** The payer's part comes first and takes the centavos that cannot be shared evenly. */
fun splitEqually(total: Long, people: Int): List<Long> {
    require(people > 0)
    val each = total / people
    return listOf(total - each * (people - 1)) + List(people - 1) { each }
}

/** Common currencies first, then every other current one. */
fun currencyCodes(): List<String> {
    val others = Currency.getAvailableCurrencies()
        .filter { it.defaultFractionDigits >= 0 }.map { it.currencyCode }.filter { it !in SYMBOLS }.sorted()
    return SYMBOLS.keys.toList() + others
}

fun suggestedCurrency(locale: Locale): String =
    runCatching { Currency.getInstance(locale)?.currencyCode }.getOrNull() ?: "USD"
