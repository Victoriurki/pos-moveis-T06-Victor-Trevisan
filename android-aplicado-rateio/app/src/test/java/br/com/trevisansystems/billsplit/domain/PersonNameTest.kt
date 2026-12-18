package br.com.trevisansystems.billsplit.domain

import org.junit.Assert.assertEquals
import org.junit.Test

/** accent-insensitive-names CA-01, CA-02 */
class PersonNameTest {

    @Test
    fun `AN CA-01 key ignores accents, cedilla, case and extra spaces`() {
        assertEquals("jose pereira", PersonName.key("  José   Pereira "))
        assertEquals("goncalves", PersonName.key("Gonçalves"))
        assertEquals("jose", PersonName.key("JOSÉ"))
        assertEquals("acao", PersonName.key("Ação"))
        assertEquals("", PersonName.key("   "))
        assertEquals("jose", PersonName.key("Jose\u0301"))
        assertEquals("ana maria", PersonName.key("Ana\tMaria"))
        assertEquals("ana maria", PersonName.key("Ana\u00A0Maria"))

        val original = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.forLanguageTag("tr-TR"))
            assertEquals("igor", PersonName.key("IGOR"))
        } finally {
            java.util.Locale.setDefault(original)
        }
    }

    @Test
    fun `AN CA-02 display trims and collapses inner spaces keeping the spelling`() {
        assertEquals("Maria da Silva", PersonName.display("  Maria   da  Silva "))
        assertEquals("José Pereira", PersonName.display("José Pereira"))
        assertEquals("Ana Maria", PersonName.display("\u00A0Ana Maria\t"))
    }
}
