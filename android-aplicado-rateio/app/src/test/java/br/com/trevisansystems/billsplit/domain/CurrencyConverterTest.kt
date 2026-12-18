package br.com.trevisansystems.billsplit.domain

import br.com.trevisansystems.billsplit.domain.Currency.BRL
import br.com.trevisansystems.billsplit.domain.Currency.USD
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** CA-07 */
class CurrencyConverterTest {

    private val five = ExchangeRate(5_000_000, "2026-12-17 09:00:00")
    private val three = ExchangeRate(3_000_000, "2026-12-17 09:00:00")

    @Test
    fun `CA-07 converts with half-up rounding and needs a rate only across currencies`() {
        assertEquals(5000L, CurrencyConverter.convert(1000, USD, BRL, five))
        assertEquals(1000L, CurrencyConverter.convert(5000, BRL, USD, five))
        assertEquals(0L, CurrencyConverter.convert(1, BRL, USD, three))
        assertEquals(1L, CurrencyConverter.convert(2, BRL, USD, three))
        assertEquals(1L, CurrencyConverter.convert(1, BRL, USD, ExchangeRate(2_000_000, "tie")))
        assertEquals(1000L, CurrencyConverter.convert(1000, BRL, BRL, null))
        assertNull(CurrencyConverter.convert(1000, USD, BRL, null))
    }
}
