package br.com.trevisansystems.billsplit.domain

import java.text.Normalizer
import java.util.Locale

/**
 * Two spellings are the same person when they differ only in accents, cedilla, letter case or
 * spacing ("José  Pereira" == "jose pereira"). [display] is what the app stores and shows;
 * [key] is what it compares and searches.
 */
object PersonName {

    private val SPACES = Regex("[\\s\\u00A0]+")
    private val COMBINING_MARKS = Regex("\\p{Mn}+")

    fun display(raw: String): String = raw.replace(SPACES, " ").trim()

    fun key(raw: String): String =
        Normalizer.normalize(display(raw), Normalizer.Form.NFD)
            .replace(COMBINING_MARKS, "")
            .lowercase(Locale.ROOT)
}
