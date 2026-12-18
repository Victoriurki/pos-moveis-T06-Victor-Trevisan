package br.com.trevisansystems.billsplit.domain

/**
 * Shared expenses are divided equally among all participants; leftover cents go one each to the
 * first participants in registration order, so the shares always add up to the exact total.
 * Individual expenses are charged entirely to their payer. All expenses must be in one currency.
 */
object SplitCalculator {

    fun split(participants: List<Person>, expenses: List<Expense>): List<Share> {
        if (participants.isEmpty()) return emptyList()
        val ids = participants.map { it.id }.toSet()
        expenses.filterNot { it.shared }.forEach {
            require(it.payerId in ids) { "Payer ${it.payerId} is not a participant" }
        }

        val sharedTotal = expenses.filter { it.shared }.sumOf { it.amountCents }
        val base = sharedTotal / participants.size
        val leftover = sharedTotal % participants.size
        val individual = expenses.filterNot { it.shared }.groupBy { it.payerId }
            .mapValues { (_, list) -> list.sumOf { it.amountCents } }

        return participants.mapIndexed { index, person ->
            val extraCent = if (index < leftover) 1 else 0
            Share(person, base + extraCent + (individual[person.id] ?: 0))
        }
    }
}
