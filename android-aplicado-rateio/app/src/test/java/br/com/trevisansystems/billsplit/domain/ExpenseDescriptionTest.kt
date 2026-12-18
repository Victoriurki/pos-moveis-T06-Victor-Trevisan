package br.com.trevisansystems.billsplit.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** SDD expense-description: DS-01 */
class ExpenseDescriptionTest {

    @Test
    fun `DS-01 description is trimmed, spaces collapse and blank means none`() {
        assertEquals("Jantar do dia", ExpenseDescription.normalize("  Jantar   do  dia "))
        assertNull(ExpenseDescription.normalize("   "))
        assertNull(ExpenseDescription.normalize(null))
        assertEquals("Pix José", ExpenseDescription.normalize("Pix\tJosé"))
        assertEquals("Bebida do José", ExpenseDescription.normalize("Bebida\ndo\u00A0José"))
        assertEquals(140, ExpenseDescription.MAX_LENGTH)
    }
}
