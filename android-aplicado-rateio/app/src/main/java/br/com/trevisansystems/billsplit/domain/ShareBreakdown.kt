package br.com.trevisansystems.billsplit.domain

/** Amount of an expense before conversion; present only when the expense was converted. */
data class OriginalAmount(val cents: Long, val currency: Currency)

/** One line of what makes up a person's share (SDD share-breakdown). */
sealed interface ShareItem {
    val amountCents: Long

    /** Whole-cent part of a shared expense: [totalCents] ÷ [people], without the leftover cent. */
    data class SharedPart(
        val expenseId: Long,
        val description: String?,
        val original: OriginalAmount?,
        val totalCents: Long,
        val people: Int,
        override val amountCents: Long,
    ) : ShareItem

    /** An expense only this person pays, in full. */
    data class OwnExpense(
        val expenseId: Long,
        val description: String?,
        val original: OriginalAmount?,
        override val amountCents: Long,
    ) : ShareItem

    /** Leftover cents of the shared total that [SplitCalculator] gives to the first people. */
    data class RoundingAdjustment(override val amountCents: Long) : ShareItem
}

/**
 * Explains [SplitCalculator.split]: per person, the whole-cent part of every shared expense, every expense
 * of their own and, last, the leftover cents. The leftover is taken from the shared TOTAL (base + one cent
 * for the first people), exactly like the calculator, so the items always add up to the share.
 */
object ShareBreakdown {

    fun of(participants: List<Person>, expenses: List<Expense>, originals: Map<Long, OriginalAmount>): Map<Long, List<ShareItem>> {
        if (participants.isEmpty()) return emptyMap()
        val people = participants.size
        val ordered = expenses.sortedBy { it.id }
        val sharedTotal = ordered.filter { it.shared }.sumOf { it.amountCents }
        val base = sharedTotal / people
        val leftover = sharedTotal % people

        return participants.mapIndexed { index, person ->
            val items = ordered.mapNotNull { expense ->
                when {
                    expense.shared -> ShareItem.SharedPart(
                        expense.id, expense.description, originals[expense.id], expense.amountCents, people, expense.amountCents / people,
                    )
                    expense.payerId == person.id -> ShareItem.OwnExpense(expense.id, expense.description, originals[expense.id], expense.amountCents)
                    else -> null
                }
            }
            val sharedOfPerson = base + if (index < leftover) 1 else 0
            val adjustment = sharedOfPerson - items.filterIsInstance<ShareItem.SharedPart>().sumOf { it.amountCents }
            // base = floor(total / n) >= sum of floor(part / n): a negative value would mean the invariant broke.
            check(adjustment >= 0) { "Negative rounding adjustment $adjustment for ${person.id}" }
            person.id to if (adjustment > 0) items + ShareItem.RoundingAdjustment(adjustment) else items
        }.toMap()
    }
}
