package br.com.trevisansystems.billsplit.ui

import android.os.SystemClock

/**
 * Accepts one tap and ignores every other tap for [windowMs] (SDD input-safety). One guard per screen or
 * dialog, shared by all its buttons, so a double tap or two buttons hit together act only once.
 */
class ClickGuard(private val windowMs: Long, private val now: () -> Long = SystemClock::uptimeMillis) {

    private var lastAccepted: Long? = null

    fun accept(): Boolean {
        val time = now()
        val last = lastAccepted
        if (last != null && time - last < windowMs) return false
        lastAccepted = time
        return true
    }
}
