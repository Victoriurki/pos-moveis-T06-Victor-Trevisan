package br.com.trevisansystems.billsplit.domain

/** What happened in a split, in order (SDD split-history). */
enum class AuditAction { SPLIT_STARTED, SPLIT_ARCHIVED, SPLIT_RESUMED, PERSON_ADDED, PERSON_REMOVED, EXPENSE_ADDED, EXPENSE_UNDONE }

/** One line of a split's audit log. [at] is the local "yyyy-MM-dd HH:mm:ss" of the action. */
data class AuditEntry(
    val at: String,
    val action: AuditAction,
    val personName: String?,
    val amountCents: Long?,
    val currency: Currency?,
    val shared: Boolean?,
    val description: String? = null,
)

/**
 * A split as listed in the history: totals per currency, never converted. [number] is its position among
 * the listed splits (oldest = 1), so discarded empty splits leave no gap.
 */
data class SplitSummary(val id: Long, val number: Int, val startedAt: String, val active: Boolean, val people: Int, val totals: Map<Currency, Long>)

/** An expense of the active split as listed for undo. */
data class ExpenseLine(
    val id: Long,
    val amountCents: Long,
    val currency: Currency,
    val shared: Boolean,
    val payerName: String?,
    val description: String? = null,
)

interface SplitHistoryRepository {
    suspend fun summaries(): List<SplitSummary>
    suspend fun audit(splitId: Long): List<AuditEntry>
    suspend fun startNew(): Outcome<Unit>
    suspend fun resume(splitId: Long): Outcome<Unit>
}
