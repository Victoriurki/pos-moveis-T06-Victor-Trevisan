package br.com.trevisansystems.billsplit.domain

import br.com.trevisansystems.billsplit.domain.Currency.BRL
import br.com.trevisansystems.billsplit.domain.Currency.USD
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** CA-01, CA-02, CA-03 */
class MoneyTest {

    @Test
    fun `CA-01 parses valid amounts in each currency`() {
        assertEquals(4500L, Money.parse("45,00", BRL))
        assertEquals(4500L, Money.parse("45", BRL))
        assertEquals(50L, Money.parse("0,5", BRL))
        assertEquals(123456L, Money.parse("1.234,56", BRL))
        assertEquals(1250L, Money.parse("12.50", BRL))
        assertEquals(123400L, Money.parse("1.234", BRL))
        assertEquals(710L, Money.parse(" 7,10 ", BRL))

        assertEquals(4500L, Money.parse("45.00", USD))
        assertEquals(50L, Money.parse("0.5", USD))
        assertEquals(123456L, Money.parse("1,234.56", USD))
        assertEquals(1250L, Money.parse("12,50", USD))
        assertEquals(123400L, Money.parse("1,234", USD))
    }

    @Test
    fun `CA-02 rejects invalid, zero and negative amounts`() {
        listOf("", "abc", "0", "0,00", "-1", "1,234", "1.2.3", "1,2,3").forEach {
            assertNull("BRL '$it'", Money.parse(it, BRL))
        }
        assertNull(Money.parse("1.234", USD))
    }

    @Test
    fun `CA-03 formats cents per currency with a regular space`() {
        assertEquals("R$ 20,00", Money.format(2000, BRL))
        assertEquals("R$ 1.234,56", Money.format(123456, BRL))
        assertEquals("R$ 0,00", Money.format(0, BRL))
        assertEquals("$1,234.56", Money.format(123456, USD))
    }
}
