package br.com.trevisansystems.billsplit.domain

import org.junit.Assert.assertEquals
import org.junit.Test

/** SDD amount-mask: AM-01..AM-05 */
class AmountMaskTest {

    private fun brl(raw: String) = AmountMask.apply(raw, Currency.BRL)
    private fun usd(raw: String) = AmountMask.apply(raw, Currency.USD)

    @Test
    fun `AM-01 BRL keeps only digits, drops leading zeros and shifts cents`() {
        val cases = mapOf(
            "" to "", "0" to "", "000" to "", "abc" to "",
            "5" to "0,05", "45" to "0,45", "450" to "4,50", "0450" to "4,50", "123456" to "1.234,56",
        )
        cases.forEach { (raw, expected) -> assertEquals("input '$raw'", expected, brl(raw)) }
    }

    @Test
    fun `AM-02 USD uses its own separators`() {
        assertEquals("0.05", usd("5"))
        assertEquals("1,234.56", usd("123456"))
        assertEquals("4.50", usd("0450"))
    }

    @Test
    fun `AM-03 free separators and symbols are discarded`() {
        assertEquals("123,45", brl("1,2.3.4,5"))
        assertEquals("12,50", brl("R$ 12,50"))
        assertEquals("123,45", brl("1.234,5"))
    }

    @Test
    fun `AM-04 digits beyond the maximum are discarded`() {
        assertEquals("999.999.999,99", brl("999999999999"))
        assertEquals(11, AmountMask.MAX_DIGITS)
    }

    @Test
    fun `AM-05 output is idempotent and parses back to the same cents`() {
        val inputs = listOf("5", "45", "100", "123456", "99999999999", "0007", "1000000")
        for (currency in Currency.values()) {
            for (raw in inputs) {
                val masked = AmountMask.apply(raw, currency)
                assertEquals("idempotent $raw $currency", masked, AmountMask.apply(masked, currency))
                assertEquals("parse $raw $currency", raw.toLong(), Money.parse(masked, currency))
            }
        }
    }
}
