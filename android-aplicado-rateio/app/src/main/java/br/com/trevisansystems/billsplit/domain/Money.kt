package br.com.trevisansystems.billsplit.domain

/**
 * Parses and formats money as [Long] cents. Rules (SDD 3.2): the currency's decimal separator
 * (BRL `,` / USD `.`) takes 1-2 fraction digits; its grouping separator (BRL `.` / USD `,`)
 * only groups thousands, except when it appears once followed by 1-2 digits, which is read as a
 * decimal (the Android numeric keyboard types `.` even in pt-BR).
 */
object Money {

    /** Up to 999,999,999.99: keeps `cents * 1_000_000 * 2` in [CurrencyConverter] inside Long. */
    private const val MAX_INTEGER_DIGITS = 9

    fun parse(text: String, currency: Currency): Long? {
        val input = text.trim()
        if (input.isEmpty() || input.any { !it.isDigit() && it != '.' && it != ',' }) return null
        val decimal = decimalSeparator(currency)
        val grouping = groupingSeparator(currency)

        val (integerPart, fraction) = when {
            decimal in input -> {
                if (input.count { it == decimal } > 1) return null
                val index = input.lastIndexOf(decimal)
                val integer = ungroup(input.substring(0, index), grouping) ?: return null
                integer to input.substring(index + 1)
            }
            grouping in input -> {
                val index = input.indexOf(grouping)
                val after = input.substring(index + 1)
                val before = input.substring(0, index)
                if (input.count { it == grouping } == 1 && after.length in 1..2 && before.isNotEmpty() && before.all(Char::isDigit)) {
                    before to after
                } else {
                    (ungroup(input, grouping) ?: return null) to ""
                }
            }
            else -> input to ""
        }

        if (integerPart.length > MAX_INTEGER_DIGITS) return null
        if (decimal in input && fraction.isEmpty()) return null
        if (fraction.length > 2 || !fraction.all(Char::isDigit)) return null
        val cents = integerPart.toLong() * 100 + fraction.padEnd(2, '0').toLong()
        return cents.takeIf { it > 0 }
    }

    fun format(cents: Long, currency: Currency): String {
        val number = formatNumber(cents, currency)
        return when (currency) {
            Currency.BRL -> "R$ $number"
            Currency.USD -> "$$number"
        }
    }

    /** Amount without the symbol: "1.234,56" (BRL) / "1,234.56" (USD). */
    fun formatNumber(cents: Long, currency: Currency): String {
        val integer = cents / 100
        val fraction = (cents % 100).toString().padStart(2, '0')
        val grouped = integer.toString().reversed().chunked(3).joinToString(groupingSeparator(currency).toString()).reversed()
        return "$grouped${decimalSeparator(currency)}$fraction"
    }

    private fun decimalSeparator(currency: Currency) = if (currency == Currency.BRL) ',' else '.'

    private fun groupingSeparator(currency: Currency) = if (currency == Currency.BRL) '.' else ','

    /** "1.234" -> "1234"; plain digits pass through; malformed grouping -> null. */
    private fun ungroup(text: String, grouping: Char): String? {
        if (text.isEmpty()) return null
        if (grouping !in text) return text.takeIf { it.all(Char::isDigit) }
        val groups = text.split(grouping)
        val head = groups.first()
        val valid = head.length in 1..3 && head.all(Char::isDigit) &&
            groups.drop(1).all { it.length == 3 && it.all(Char::isDigit) }
        return if (valid) groups.joinToString("") else null
    }
}
