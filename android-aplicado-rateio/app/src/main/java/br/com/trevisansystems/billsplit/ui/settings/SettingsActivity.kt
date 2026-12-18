package br.com.trevisansystems.billsplit.ui.settings

import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import br.com.trevisansystems.billsplit.R
import br.com.trevisansystems.billsplit.databinding.ActivitySettingsBinding
import br.com.trevisansystems.billsplit.domain.Currency
import br.com.trevisansystems.billsplit.ui.motion.MotionActivity

class SettingsActivity : MotionActivity() {

    private val viewModel: SettingsViewModel by viewModels {
        viewModelFactory { initializer { SettingsViewModel(container.getCurrency(), container.setCurrency()) } }
    }

    override fun renderScreen() {
        val binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val languages = listOf(LANGUAGE_PT to R.string.settings_language_pt, LANGUAGE_EN to R.string.settings_language_en)
        binding.spLanguage.adapter = ArrayAdapter(this, R.layout.item_choice, languages.map { getString(it.second) })
            .apply { setDropDownViewResource(R.layout.item_choice) }
        val current = if (AppCompatDelegate.getApplicationLocales().toLanguageTags().startsWith("en")) 1 else 0
        binding.spLanguage.setSelection(current, false)
        binding.spLanguage.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (position != current) {
                    // Screens switch language in place (configChanges); persisted by AppCompat (autoStoreLocales).
                    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(languages[position].first))
                }
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }

        binding.rgCurrency.check(if (viewModel.currency.value == Currency.USD) R.id.rbUsd else R.id.rbBrl)
        binding.rgCurrency.setOnCheckedChangeListener { _, checked ->
            viewModel.onCurrencySelected(if (checked == R.id.rbUsd) Currency.USD else Currency.BRL)
        }
    }

    private companion object {
        const val LANGUAGE_PT = "pt-BR"
        const val LANGUAGE_EN = "en"
    }
}
