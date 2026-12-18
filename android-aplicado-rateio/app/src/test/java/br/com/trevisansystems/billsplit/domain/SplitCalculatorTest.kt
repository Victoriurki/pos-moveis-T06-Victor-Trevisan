package br.com.trevisansystems.billsplit.domain

import br.com.trevisansystems.billsplit.domain.Currency.BRL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** CA-04, CA-05, CA-06 */
class SplitCalculatorTest {

    private val maria = Person(1, "Maria da Silva")
    private val jose = Person(2, "Jose Pereira")
    private val pedro = Person(3, "Pedro Lima")

    private fun shared(id: Long, cents: Long) = Expense(id, cents, BRL, shared = true, payerId = null)
    private fun individual(id: Long, cents: Long, payer: Person) = Expense(id, cents, BRL, shared = false, payerId = payer.id)

    @Test
    fun `CA-04 assignment example - Maria 20, Jose 30, Pedro 20`() {
        val shares = SplitCalculator.split(
            listOf(maria, jose, pedro),
            listOf(shared(1, 4500), shared(2, 1500), individual(3, 1000, jose)),
        )

        assertEquals(listOf(Share(maria, 2000), Share(jose, 3000), Share(pedro, 2000)), shares)
    }

    @Test
    fun `CA-05 leftover cents go to the first participants and the sum is exact`() {
        val shares = SplitCalculator.split(listOf(maria, jose, pedro), listOf(shared(1, 1000)))

        assertEquals(listOf(334L, 333L, 333L), shares.map { it.amountCents })
        assertEquals(1000L, shares.sumOf { it.amountCents })
    }

    @Test
    fun `CA-06 no expenses, no participants and unknown payer`() {
        assertEquals(listOf(Share(maria, 0), Share(jose, 0)), SplitCalculator.split(listOf(maria, jose), emptyList()))
        assertTrue(SplitCalculator.split(emptyList(), listOf(shared(1, 1000))).isEmpty())

        val stranger = Person(99, "Ninguem")
        try {
            SplitCalculator.split(listOf(maria), listOf(individual(1, 500, stranger)))
            throw AssertionError("expected IllegalArgumentException for a payer outside the participants")
        } catch (expected: IllegalArgumentException) {
            // precondition enforced
        }
    }
}
