package br.com.trevisansystems.billsplit.domain

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** SDD share-breakdown: SB-01..SB-03 */
class ShareBreakdownTest {

    private val maria = Person(1, "Maria")
    private val jose = Person(2, "José")
    private val pedro = Person(3, "Pedro")

    private fun shared(id: Long, cents: Long, description: String? = null) = Expense(id, cents, Currency.BRL, true, null, description)
    private fun own(id: Long, cents: Long, payer: Person, description: String? = null) = Expense(id, cents, Currency.BRL, false, payer.id, description)

    @Test
    fun `SB-01 the example of the assignment explains every share`() {
        val people = listOf(maria, jose, pedro)
        val expenses = listOf(shared(10, 4500, "Jantar"), shared(11, 1500), own(12, 1000, jose, "Bebida"))

        val items = ShareBreakdown.of(people, expenses, emptyMap())

        val sharedItems = listOf(
            ShareItem.SharedPart(10, "Jantar", null, 4500, 3, 1500),
            ShareItem.SharedPart(11, null, null, 1500, 3, 500),
        )
        assertEquals(sharedItems, items[maria.id])
        assertEquals(sharedItems + ShareItem.OwnExpense(12, "Bebida", null, 1000), items[jose.id])
        assertEquals(sharedItems, items[pedro.id])
    }

    @Test
    fun `SB-02 leftover cents show up as an adjustment for the first people`() {
        val people = listOf(maria, jose, pedro)
        val expenses = listOf(shared(1, 1000), shared(2, 1000))

        val items = ShareBreakdown.of(people, expenses, emptyMap())

        assertEquals(ShareItem.RoundingAdjustment(1), items.getValue(maria.id).last())
        assertEquals(ShareItem.RoundingAdjustment(1), items.getValue(jose.id).last())
        assertTrue(items.getValue(pedro.id).none { it is ShareItem.RoundingAdjustment })
        assertEquals(listOf(667L, 667L, 666L), people.map { p -> items.getValue(p.id).sumOf { it.amountCents } })
        people.forEach { p ->
            assertEquals(listOf(333L, 333L), items.getValue(p.id).filterIsInstance<ShareItem.SharedPart>().map { it.amountCents })
        }
    }

    @Test
    fun `SB-03 for any split the items add up to each share`() {
        val random = Random(20261218)
        repeat(300) { round ->
            val people = (1..random.nextInt(1, 7)).map { Person(it.toLong(), "P$it") }
            val count = random.nextInt(0, 9)
            // Ids out of list order on purpose: the breakdown follows the order the expenses were added (by id).
            val ids = (1..count).map { it.toLong() * 7 }.shuffled(random)
            val expenses = ids.map { id ->
                val cents = if (random.nextInt(5) == 0) random.nextLong(1, 6) else random.nextLong(1, 100_000)
                if (random.nextBoolean()) shared(id, cents) else own(id, cents, people.random(random))
            }

            val shares = SplitCalculator.split(people, expenses)
            val items = ShareBreakdown.of(people, expenses, emptyMap())

            shares.forEach { share ->
                val list = items.getValue(share.person.id)
                assertEquals("round $round person ${share.person.id}", share.amountCents, list.sumOf { it.amountCents })
                assertTrue(list.filterIsInstance<ShareItem.RoundingAdjustment>().all { it.amountCents > 0 })
                val adjustments = list.indexOfFirst { it is ShareItem.RoundingAdjustment }
                assertTrue("adjustment is last", adjustments == -1 || adjustments == list.lastIndex)
                val order = list.mapNotNull { (it as? ShareItem.SharedPart)?.expenseId ?: (it as? ShareItem.OwnExpense)?.expenseId }
                assertEquals("expense order", order.sorted(), order)
                val parts = list.filterIsInstance<ShareItem.SharedPart>()
                assertEquals("one part per shared expense", expenses.count { it.shared }, parts.size)
                parts.forEach { part ->
                    val expense = expenses.single { it.id == part.expenseId }
                    assertEquals(expense.amountCents, part.totalCents)
                    assertEquals(people.size, part.people)
                    assertEquals(expense.amountCents / people.size, part.amountCents)
                }
            }
        }
    }
}
