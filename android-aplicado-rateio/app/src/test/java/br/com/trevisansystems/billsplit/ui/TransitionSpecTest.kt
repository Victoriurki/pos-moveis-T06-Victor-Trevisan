package br.com.trevisansystems.billsplit.ui

import br.com.trevisansystems.billsplit.R
import br.com.trevisansystems.billsplit.ui.motion.NavDirection
import br.com.trevisansystems.billsplit.ui.motion.TransitionSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** CA-37 */
class TransitionSpecTest {

    @Test
    fun `CA-37 forward and back use mirrored animation pairs`() {
        val forward = TransitionSpec.of(NavDirection.FORWARD)
        val back = TransitionSpec.of(NavDirection.BACK)

        assertNotEquals(forward, back)
        assertEquals(R.anim.slide_in_from_right_forward to R.anim.slide_out_to_left_forward, forward)
        assertEquals(R.anim.slide_in_from_left_back to R.anim.slide_out_to_right_back, back)
    }
}
