package br.com.trevisansystems.billsplit.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale

/** Text for the exchange rate used in a split (SDD rate-label). */
object RateText {

    private const val SOURCE_PATTERN = "yyyy-MM-dd HH:mm:ss"

    /** Reais per 1 US dollar, four decimals, real separators: "R$ 5,7361". */
    fun brlPerUsd(rate: ExchangeRate): String {
        val value = BigDecimal(rate.brlPerUsdMicros).movePointLeft(6).setScale(4, RoundingMode.HALF_UP)
        return "R$ " + value.toPlainString().replace('.', ',')
    }

    /** The source's "yyyy-MM-dd HH:mm:ss" in the language [pattern]; anything unparseable is shown as received. */
    fun quotedAt(raw: String, pattern: String, locale: Locale): String {
        val source = SimpleDateFormat(SOURCE_PATTERN, Locale.US).apply { isLenient = false }
        val date = try {
            source.parse(raw)
        } catch (e: ParseException) {
            null
        } ?: return raw
        return SimpleDateFormat(pattern, locale).format(date)
    }
}
