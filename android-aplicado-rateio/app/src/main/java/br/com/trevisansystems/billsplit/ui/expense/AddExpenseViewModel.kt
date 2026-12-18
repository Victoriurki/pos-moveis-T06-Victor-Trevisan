package br.com.trevisansystems.billsplit.ui.expense

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.trevisansystems.billsplit.domain.AmountMask
import br.com.trevisansystems.billsplit.domain.AppError
import br.com.trevisansystems.billsplit.domain.Currency
import br.com.trevisansystems.billsplit.domain.ExpenseLine
import br.com.trevisansystems.billsplit.domain.Outcome
import br.com.trevisansystems.billsplit.domain.Person
import br.com.trevisansystems.billsplit.domain.usecase.AddExpense
import br.com.trevisansystems.billsplit.domain.usecase.GetCurrency
import br.com.trevisansystems.billsplit.domain.usecase.ListExpenseLines
import br.com.trevisansystems.billsplit.domain.usecase.UndoExpense
import br.com.trevisansystems.billsplit.domain.usecase.ListParticipants
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface ExpenseEvent {
    data object Added : ExpenseEvent
    data object Undone : ExpenseEvent
    data class Error(val error: AppError) : ExpenseEvent
}

class AddExpenseViewModel(
    private val state: SavedStateHandle,
    private val addExpense: AddExpense,
    private val listParticipants: ListParticipants,
    private val getCurrency: GetCurrency,
    private val listExpenseLines: ListExpenseLines,
    private val undoExpense: UndoExpense,
) : ViewModel() {

    private val _expenses = MutableStateFlow<List<ExpenseLine>>(emptyList())

    /** Expenses of the active split, each one can be undone (SDD split-history). */
    val expenses: StateFlow<List<ExpenseLine>> = _expenses.asStateFlow()

    /**
     * Idempotency key of the current submission (SDD input-safety): kept across recreation and failures so a
     * retry reuses it; replaced after a success, when the form starts a new expense.
     */
    val requestId: String
        get() = state.get<String>(KEY_REQUEST) ?: UUID.randomUUID().toString().also { state[KEY_REQUEST] = it }

    val amount: StateFlow<String> = state.getStateFlow(KEY_AMOUNT, "")
    val shared: StateFlow<Boolean> = state.getStateFlow(KEY_SHARED, false)

    /** Optional "what is this for", like a bank transfer (SDD expense-description). */
    val description: StateFlow<String> = state.getStateFlow(KEY_DESCRIPTION, "")
    val payerId: StateFlow<Long> = state.getStateFlow(KEY_PAYER, NO_PAYER)

    /** "Quem Paga" is ignored for shared expenses, so the Spinner is disabled. Hot (Eagerly) by contract. */
    val payerEnabled: StateFlow<Boolean> =
        shared.map { !it }.stateIn(viewModelScope, SharingStarted.Eagerly, !shared.value)

    private val _participants = MutableStateFlow<List<Person>>(emptyList())
    val participants: StateFlow<List<Person>> = _participants.asStateFlow()

    private val _currency = MutableStateFlow(getCurrency())
    val currency: StateFlow<Currency> = _currency.asStateFlow()

    private val _events = MutableSharedFlow<ExpenseEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<ExpenseEvent> = _events.asSharedFlow()

    init {
        load()
    }

    /** Stores and returns the masked amount (digits only, currency separators): the field shows exactly this. */
    fun onAmountChanged(text: String): String =
        AmountMask.apply(text, currency.value).also { masked -> changeForm(KEY_AMOUNT, amount.value, masked) }

    fun onSharedChanged(value: Boolean) = changeForm(KEY_SHARED, shared.value, value)

    fun onPayerSelected(id: Long?) = changeForm(KEY_PAYER, payerId.value, id ?: NO_PAYER)

    fun onDescriptionChanged(text: String) = changeForm(KEY_DESCRIPTION, description.value, text)

    /**
     * New content is a new submission: the idempotency key changes with it, so an old key (kept after a
     * success the process did not live to see) can never be replayed with different data (SDD input-safety C1).
     */
    private fun <T> changeForm(key: String, current: T, next: T) {
        if (current == next) return
        state[key] = next
        state[KEY_REQUEST] = UUID.randomUUID().toString()
    }

    fun load() {
        viewModelScope.launch {
            _currency.value = getCurrency()
            changeForm(KEY_AMOUNT, amount.value, AmountMask.apply(amount.value, _currency.value))
            _participants.value = listParticipants()
            _expenses.value = listExpenseLines()
        }
    }

    /** A second tap while the first insert is in flight is ignored: no duplicate expense. */
    private var submitting = false

    fun add() {
        if (submitting) return
        submitting = true
        viewModelScope.launch {
            try {
                val payer = payerId.value.takeIf { it != NO_PAYER }
                when (val outcome = addExpense(amount.value, shared.value, payer, requestId, description.value)) {
                    is Outcome.Success -> {
                        state[KEY_AMOUNT] = ""
                        state[KEY_DESCRIPTION] = ""
                        state[KEY_REQUEST] = UUID.randomUUID().toString()
                        _expenses.value = listExpenseLines()
                        _events.emit(ExpenseEvent.Added)
                    }
                    is Outcome.Failure -> _events.emit(ExpenseEvent.Error(outcome.error))
                }
            } finally {
                submitting = false
            }
        }
    }

    /** A second undo while one is in flight is ignored. */
    private var undoing = false

    fun undo(id: Long) {
        if (undoing) return
        undoing = true
        viewModelScope.launch {
            try {
                when (val outcome = undoExpense(id)) {
                    is Outcome.Success -> {
                        _expenses.value = listExpenseLines()
                        _events.emit(ExpenseEvent.Undone)
                    }
                    is Outcome.Failure -> _events.emit(ExpenseEvent.Error(outcome.error))
                }
            } finally {
                undoing = false
            }
        }
    }

    private companion object {
        const val KEY_AMOUNT = "amount"
        const val KEY_REQUEST = "requestId"
        const val KEY_SHARED = "shared"
        const val KEY_DESCRIPTION = "description"
        const val KEY_PAYER = "payerId"
        const val NO_PAYER = -1L
    }
}
