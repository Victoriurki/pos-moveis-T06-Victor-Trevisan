package br.com.trevisansystems.billsplit.domain

/** Converts cents between BRL and USD with half-up rounding, in integer arithmetic only. */
object CurrencyConverter {

    private const val MICROS = 1_000_000L

    fun convert(cents: Long, from: Currency, to: Currency, rate: ExchangeRate?): Long? {
        if (from == to) return cents
        val micros = rate?.brlPerUsdMicros ?: return null
        return when (to) {
            Currency.USD -> (cents * MICROS * 2 + micros) / (micros * 2)
            Currency.BRL -> (cents * micros + MICROS / 2) / MICROS
        }
    }
}
