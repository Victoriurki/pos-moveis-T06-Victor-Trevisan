package br.com.trevisansystems.billsplit.domain

/**
 * Optional "what is this for" of an expense, like the description of a bank transfer (SDD expense-description).
 * Up to [MAX_LENGTH] UTF-16 units (the same unit as Android's LengthFilter), counted after normalizing.
 */
object ExpenseDescription {

    /** Same limit as the description of a Pix transfer. */
    const val MAX_LENGTH = 140

    private val SPACES = Regex("[\\s\\p{Z}]+")

    /** Trims and collapses any whitespace (tabs, line breaks, NBSP and other Unicode spaces); blank means none. */
    fun normalize(raw: String?): String? = raw?.replace(SPACES, " ")?.trim()?.takeIf { it.isNotEmpty() }
}
