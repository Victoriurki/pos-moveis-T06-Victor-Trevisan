package br.com.trevisansystems.billsplit.ui.split

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.trevisansystems.billsplit.domain.AppError
import br.com.trevisansystems.billsplit.domain.ExchangeRate
import br.com.trevisansystems.billsplit.domain.Money
import br.com.trevisansystems.billsplit.domain.Outcome
import br.com.trevisansystems.billsplit.domain.usecase.CalculateSplit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ShareRow(val name: String, val formattedAmount: String)

sealed interface SplitState {
    data object Loading : SplitState
    data object Empty : SplitState
    data class Error(val error: AppError) : SplitState
    data class Ready(val rows: List<ShareRow>, val formattedTotal: String, val rate: ExchangeRate?) : SplitState
}

class SplitViewModel(private val calculateSplit: CalculateSplit) : ViewModel() {

    private val _state = MutableStateFlow<SplitState>(SplitState.Loading)
    val state: StateFlow<SplitState> = _state.asStateFlow()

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
                            rows = result.shares.map { ShareRow(it.person.name, Money.format(it.amountCents, result.currency)) },
                            formattedTotal = Money.format(result.shares.sumOf { it.amountCents }, result.currency),
                            rate = result.rateUsed,
                        )
                    }
                }
            }
        }
    }
}
