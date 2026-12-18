package br.com.trevisansystems.billsplit.ui.split

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.trevisansystems.billsplit.domain.AppError
import br.com.trevisansystems.billsplit.domain.Currency
import br.com.trevisansystems.billsplit.domain.ShareItem
import br.com.trevisansystems.billsplit.domain.ExchangeRate
import br.com.trevisansystems.billsplit.domain.Money
import br.com.trevisansystems.billsplit.domain.Outcome
import br.com.trevisansystems.billsplit.domain.usecase.CalculateSplit
import br.com.trevisansystems.billsplit.domain.usecase.StartNewSplit
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** A person's line in the split, with what makes up the amount (SDD share-breakdown). */
data class ShareRow(
    val name: String,
    val formattedAmount: String,
    val personId: Long,
    val items: List<ShareItem>,
    val currency: Currency,
)

sealed interface SplitState {
    data object Loading : SplitState
    data object Empty : SplitState
    data class Error(val error: AppError) : SplitState
    data class Ready(val rows: List<ShareRow>, val formattedTotal: String, val rate: ExchangeRate?) : SplitState
}

sealed interface SplitEvent {
    /** The previous split went to the history: the screen goes back to the menu. */
    data object NewSplitStarted : SplitEvent
}

class SplitViewModel(
    private val savedState: SavedStateHandle,
    private val calculateSplit: CalculateSplit,
    private val startNewSplit: StartNewSplit,
) : ViewModel() {

    private val _state = MutableStateFlow<SplitState>(SplitState.Loading)
    val state: StateFlow<SplitState> = _state.asStateFlow()

    private val _expandedId = MutableStateFlow(savedState.get<Long>(KEY_EXPANDED)?.takeIf { it != NONE })

    /** The person whose breakdown is open; one at a time, kept across rotation and process death. */
    val expandedId: StateFlow<Long?> = _expandedId.asStateFlow()

    fun toggle(personId: Long) {
        val next = if (_expandedId.value == personId) null else personId
        _expandedId.value = next
        savedState[KEY_EXPANDED] = next ?: NONE
    }

    private val _events = MutableSharedFlow<SplitEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<SplitEvent> = _events.asSharedFlow()

    fun load() {
        viewModelScope.launch {
            _state.value = SplitState.Loading
            _state.value = when (val outcome = calculateSplit()) {
                is Outcome.Failure -> SplitState.Error(outcome.error)
                is Outcome.Success -> {
                    val result = outcome.value
                    if (result.shares.isEmpty()) {
                        SplitState.Empty
                    } else {
                        SplitState.Ready(
                            rows = result.shares.map {
                                ShareRow(
                                    it.person.name, Money.format(it.amountCents, result.currency), it.person.id,
                                    result.breakdown[it.person.id].orEmpty(), result.currency,
                                )
                            },
                            formattedTotal = Money.format(result.shares.sumOf { it.amountCents }, result.currency),
                            rate = result.rateUsed,
                        )
                    }
                }
            }
        }
    }

    /** Archives the current split (history keeps it) and shows the new, empty one. */
    fun startNew() {
        viewModelScope.launch {
            when (val outcome = startNewSplit()) {
                is Outcome.Success -> _events.emit(SplitEvent.NewSplitStarted)
                is Outcome.Failure -> _state.value = SplitState.Error(outcome.error)
            }
        }
    }

    private companion object {
        const val KEY_EXPANDED = "expandedPerson"
        const val NONE = -1L
    }
}
