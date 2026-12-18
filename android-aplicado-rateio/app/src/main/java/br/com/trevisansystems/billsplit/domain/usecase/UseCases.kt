package br.com.trevisansystems.billsplit.domain.usecase

import br.com.trevisansystems.billsplit.domain.AppError
import br.com.trevisansystems.billsplit.domain.SplitSummary
import br.com.trevisansystems.billsplit.domain.SplitHistoryRepository
import br.com.trevisansystems.billsplit.domain.ExpenseDescription
import br.com.trevisansystems.billsplit.domain.ExpenseLine
import br.com.trevisansystems.billsplit.domain.OriginalAmount
import br.com.trevisansystems.billsplit.domain.ShareBreakdown
import br.com.trevisansystems.billsplit.domain.AuditEntry
import br.com.trevisansystems.billsplit.domain.Currency
import br.com.trevisansystems.billsplit.domain.CurrencyConverter
import br.com.trevisansystems.billsplit.domain.Expense
import br.com.trevisansystems.billsplit.domain.ExpenseRepository
import br.com.trevisansystems.billsplit.domain.ExchangeRate
import br.com.trevisansystems.billsplit.domain.ExchangeRateRepository
import br.com.trevisansystems.billsplit.domain.Money
import br.com.trevisansystems.billsplit.domain.Outcome
import br.com.trevisansystems.billsplit.domain.Person
import br.com.trevisansystems.billsplit.domain.PersonName
import br.com.trevisansystems.billsplit.domain.PersonRepository
import br.com.trevisansystems.billsplit.domain.SettingsRepository
import br.com.trevisansystems.billsplit.domain.SplitCalculator
import br.com.trevisansystems.billsplit.domain.SplitResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

class RegisterPerson(private val repo: PersonRepository, private val dispatcher: CoroutineDispatcher) {
    suspend operator fun invoke(name: String): Outcome<Person> = withContext(dispatcher) {
        val display = PersonName.display(name)
        if (display.isEmpty()) Outcome.Failure(AppError.EMPTY_NAME) else repo.registerForSplit(display)
    }
}

class SuggestNames(private val repo: PersonRepository, private val dispatcher: CoroutineDispatcher) {
    suspend operator fun invoke(query: String): List<String> = withContext(dispatcher) {
        if (PersonName.key(query).isEmpty()) emptyList() else repo.suggestNames(PersonName.display(query))
    }
}

/** People of the active split, ordered by the normalized key (SDD split-history). */
class ListRegisteredNames(private val repo: PersonRepository, private val dispatcher: CoroutineDispatcher) {
    suspend operator fun invoke(): List<String> = withContext(dispatcher) { repo.registeredNames() }
}

/** Removes a person from the split and from the history; their own expenses become shared (the total is kept). */
class DeletePerson(private val repo: PersonRepository, private val dispatcher: CoroutineDispatcher) {
    suspend operator fun invoke(name: String): Outcome<Unit> = withContext(dispatcher) { repo.delete(PersonName.display(name)) }
}

class ListExpenseLines(private val repo: ExpenseRepository, private val dispatcher: CoroutineDispatcher) {
    suspend operator fun invoke(): List<ExpenseLine> = withContext(dispatcher) { repo.lines() }
}

/** Takes an expense out of the active split; the audit log keeps it. */
class UndoExpense(private val repo: ExpenseRepository, private val dispatcher: CoroutineDispatcher) {
    suspend operator fun invoke(id: Long): Outcome<Unit> = withContext(dispatcher) { repo.undo(id) }
}

class ListSplitHistory(private val repo: SplitHistoryRepository, private val dispatcher: CoroutineDispatcher) {
    suspend operator fun invoke(): List<SplitSummary> = withContext(dispatcher) { repo.summaries() }
}

class GetSplitAudit(private val repo: SplitHistoryRepository, private val dispatcher: CoroutineDispatcher) {
    suspend operator fun invoke(splitId: Long): List<AuditEntry> = withContext(dispatcher) { repo.audit(splitId) }
}

/** Archives the active split (people, expenses and log) and starts an empty one; name suggestions stay. */
class StartNewSplit(private val repo: SplitHistoryRepository, private val dispatcher: CoroutineDispatcher) {
    suspend operator fun invoke(): Outcome<Unit> = withContext(dispatcher) { repo.startNew() }
}

/** Archives the active split and makes [splitId] active again with its people and expenses. */
class ResumeSplit(private val repo: SplitHistoryRepository, private val dispatcher: CoroutineDispatcher) {
    suspend operator fun invoke(splitId: Long): Outcome<Unit> = withContext(dispatcher) { repo.resume(splitId) }
}

class ListParticipants(private val repo: PersonRepository, private val dispatcher: CoroutineDispatcher) {
    suspend operator fun invoke(): List<Person> = withContext(dispatcher) { repo.participants() }
}

class AddExpense(
    private val repo: ExpenseRepository,
    private val settings: SettingsRepository,
    private val dispatcher: CoroutineDispatcher,
) {
    /** Validates before touching storage, in this order: amount (current currency), description, payer. */
    suspend operator fun invoke(
        amountText: String,
        shared: Boolean,
        payerId: Long?,
        requestId: String? = null,
        description: String? = null,
    ): Outcome<Expense> =
        withContext(dispatcher) {
            val currency = settings.currency()
            val cents = Money.parse(amountText, currency)
            val text = ExpenseDescription.normalize(description)
            when {
                cents == null -> Outcome.Failure(AppError.INVALID_AMOUNT)
                text != null && text.length > ExpenseDescription.MAX_LENGTH -> Outcome.Failure(AppError.DESCRIPTION_TOO_LONG)
                !shared && payerId == null -> Outcome.Failure(AppError.PAYER_REQUIRED)
                else -> repo.add(cents, currency, shared, if (shared) null else payerId, requestId, text)
            }
        }
}

class CalculateSplit(
    private val people: PersonRepository,
    private val expenses: ExpenseRepository,
    private val settings: SettingsRepository,
    private val rates: ExchangeRateRepository,
    private val dispatcher: CoroutineDispatcher,
) {
    /** Converts each expense to the display currency before splitting, so the shares add up exactly there. */
    suspend operator fun invoke(): Outcome<SplitResult> = withContext(dispatcher) {
        val target = settings.currency()
        val participants = people.participants()
        if (participants.isEmpty()) return@withContext Outcome.Success(SplitResult(target, emptyList(), null))

        val all = expenses.all()
        var rate: ExchangeRate? = null
        if (all.any { it.currency != target }) {
            when (val outcome = rates.todayRate()) {
                is Outcome.Failure -> return@withContext outcome
                is Outcome.Success -> rate = outcome.value
            }
        }
        val originals = mutableMapOf<Long, OriginalAmount>()
        val converted = all.map { expense ->
            val cents = CurrencyConverter.convert(expense.amountCents, expense.currency, target, rate)
                ?: return@withContext Outcome.Failure(AppError.RATE_UNAVAILABLE)
            if (expense.currency != target) originals[expense.id] = OriginalAmount(expense.amountCents, expense.currency)
            expense.copy(amountCents = cents, currency = target)
        }
        val shares = SplitCalculator.split(participants, converted)
        Outcome.Success(SplitResult(target, shares, rate, ShareBreakdown.of(participants, converted, originals)))
    }
}

class GetCurrency(private val settings: SettingsRepository) {
    operator fun invoke(): Currency = settings.currency()
}

class SetCurrency(private val settings: SettingsRepository) {
    operator fun invoke(currency: Currency) = settings.setCurrency(currency)
}
