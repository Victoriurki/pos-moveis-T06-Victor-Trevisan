package br.com.trevisansystems.billsplit.domain

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

/** SDD rate-label: RL-01, RL-02 */
class RateTextTest {

    @Test
    fun `RL-01 rate is shown in reais with four decimals`() {
        assertEquals("R$ 5,7361", RateText.brlPerUsd(ExchangeRate(5_736_100, "")))
        assertEquals("R$ 5,0000", RateText.brlPerUsd(ExchangeRate(5_000_000, "")))
        assertEquals("R$ 5,7362", RateText.brlPerUsd(ExchangeRate(5_736_150, "")))
    }

    @Test
    fun `RL-02 quote time follows the language pattern`() {
        assertEquals("17/12/2026 09:05", RateText.quotedAt("2026-12-17 09:05:00", "dd/MM/yyyy HH:mm", Locale.forLanguageTag("pt-BR")))
        assertEquals("Dec 17, 2026 9:05 AM", RateText.quotedAt("2026-12-17 09:05:00", "MMM d, yyyy h:mm a", Locale.ENGLISH))
        assertEquals("x", RateText.quotedAt("x", "dd/MM/yyyy HH:mm", Locale.ENGLISH))
        assertEquals("", RateText.quotedAt("", "dd/MM/yyyy HH:mm", Locale.ENGLISH))
    }
}
