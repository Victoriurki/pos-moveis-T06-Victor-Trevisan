package br.com.trevisansystems.billsplit.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** SDD input-safety: IS-01 */
class ClickGuardTest {

    @Test
    fun `IS-01 a click inside the window after an accepted one is ignored`() {
        var now = 0L
        val guard = ClickGuard(600) { now }

        val seen = listOf(0L, 300L, 700L).map { t -> now = t; guard.accept() }

        assertEquals(listOf(true, false, true), seen)
    }
}
