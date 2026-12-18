package br.com.trevisansystems.billsplit.ui.settings

import androidx.lifecycle.ViewModel
import br.com.trevisansystems.billsplit.domain.Currency
import br.com.trevisansystems.billsplit.domain.usecase.GetCurrency
import br.com.trevisansystems.billsplit.domain.usecase.SetCurrency
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsViewModel(getCurrency: GetCurrency, private val setCurrency: SetCurrency) : ViewModel() {

    private val _currency = MutableStateFlow(getCurrency())
    val currency: StateFlow<Currency> = _currency.asStateFlow()

    fun onCurrencySelected(currency: Currency) {
        setCurrency(currency)
        _currency.value = currency
    }
}
