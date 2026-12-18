package br.com.trevisansystems.billsplit.ui.menu

import androidx.lifecycle.ViewModel
import br.com.trevisansystems.billsplit.domain.SettingsRepository

class MainViewModel(private val settings: SettingsRepository) : ViewModel() {

    /** True only on the app's first run: the screen then applies the default language once. */
    fun shouldApplyDefaultLanguage(): Boolean = settings.markLanguageDefaulted()
}
