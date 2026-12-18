package br.com.trevisansystems.billsplit.ui.motion

import br.com.trevisansystems.billsplit.R

/** Navigation direction is explicit: the same screen can be a forward destination and a back origin. */
enum class NavDirection { FORWARD, BACK }

object TransitionSpec {
    /** (enterAnim, exitAnim): BACK is the exact mirror of FORWARD. */
    fun of(direction: NavDirection): Pair<Int, Int> = when (direction) {
        NavDirection.FORWARD -> R.anim.slide_in_from_right_forward to R.anim.slide_out_to_left_forward
        NavDirection.BACK -> R.anim.slide_in_from_left_back to R.anim.slide_out_to_right_back
    }
}
