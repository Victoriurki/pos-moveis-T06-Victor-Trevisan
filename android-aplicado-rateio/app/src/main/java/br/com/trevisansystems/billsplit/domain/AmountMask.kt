package br.com.trevisansystems.billsplit.domain

/**
 * Cents-shift mask for the amount field (SDD amount-mask): only digits count, leading zeros are
 * dropped and the result is shown with the currency's separators ("450" -> "4,50" / "4.50").
 * The output always parses back with [Money.parse] to the same cents.
 */
object AmountMask {

    /** 9 integer digits + 2 cents: the ceiling accepted by [Money.parse]. */
    const val MAX_DIGITS = 11

    fun apply(raw: String, currency: Currency): String {
        val digits = raw.filter { it in '0'..'9' }.trimStart('0').take(MAX_DIGITS)
        return if (digits.isEmpty()) "" else Money.formatNumber(digits.toLong(), currency)
    }
}
