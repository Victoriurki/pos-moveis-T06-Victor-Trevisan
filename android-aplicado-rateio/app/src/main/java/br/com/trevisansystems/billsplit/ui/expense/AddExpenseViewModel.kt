package br.com.trevisansystems.billsplit.ui.expense

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.trevisansystems.billsplit.domain.AmountMask
import br.com.trevisansystems.billsplit.domain.AppError
import br.com.trevisansystems.billsplit.domain.Currency
import br.com.trevisansystems.billsplit.domain.Outcome
import br.com.trevisansystems.billsplit.domain.Person
import br.com.trevisansystems.billsplit.domain.usecase.AddExpense
import br.com.trevisansystems.billsplit.domain.usecase.GetCurrency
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

sealed interface ExpenseEvent {
    data object Added : ExpenseEvent
    data class Error(val error: AppError) : ExpenseEvent
}

class AddExpenseViewModel(
    private val state: SavedStateHandle,
    private val addExpense: AddExpense,
    private val listParticipants: ListParticipants,
    private val getCurrency: GetCurrency,
) : ViewModel() {

    val amount: StateFlow<String> = state.getStateFlow(KEY_AMOUNT, "")
    val shared: StateFlow<Boolean> = state.getStateFlow(KEY_SHARED, false)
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
        AmountMask.apply(text, currency.value).also { state[KEY_AMOUNT] = it }

    fun onSharedChanged(value: Boolean) { state[KEY_SHARED] = value }

    fun onPayerSelected(id: Long?) { state[KEY_PAYER] = id ?: NO_PAYER }

    fun load() {
        viewModelScope.launch {
            _currency.value = getCurrency()
            state[KEY_AMOUNT] = AmountMask.apply(amount.value, _currency.value)
            _participants.value = listParticipants()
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
                when (val outcome = addExpense(amount.value, shared.value, payer)) {
                    is Outcome.Success -> {
                        state[KEY_AMOUNT] = ""
                        _events.emit(ExpenseEvent.Added)
                    }
                    is Outcome.Failure -> _events.emit(ExpenseEvent.Error(outcome.error))
                }
            } finally {
                submitting = false
            }
        }
    }

    private companion object {
        const val KEY_AMOUNT = "amount"
        const val KEY_SHARED = "shared"
        const val KEY_PAYER = "payerId"
        const val NO_PAYER = -1L
    }
}
