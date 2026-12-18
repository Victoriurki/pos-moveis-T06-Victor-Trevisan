package br.com.trevisansystems.billsplit.ui.menu

import android.os.Bundle
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import br.com.trevisansystems.billsplit.databinding.ActivityMainBinding
import br.com.trevisansystems.billsplit.ui.expense.AddExpenseActivity
import br.com.trevisansystems.billsplit.ui.history.HistoryActivity
import br.com.trevisansystems.billsplit.ui.motion.MotionActivity
import br.com.trevisansystems.billsplit.ui.people.RegisterPersonActivity
import br.com.trevisansystems.billsplit.ui.settings.SettingsActivity
import br.com.trevisansystems.billsplit.ui.split.SplitActivity

class MainActivity : MotionActivity() {

    override val isRoot = true

    private val viewModel: MainViewModel by viewModels {
        viewModelFactory { initializer { MainViewModel(container.settings()) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        usePortugueseOnFirstRun()
    }

    override fun renderScreen() {
        val binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.btnRegisterPeople.onSafeClick { navigateForward(RegisterPersonActivity::class.java) }
        binding.btnAddExpense.onSafeClick { navigateForward(AddExpenseActivity::class.java) }
        binding.btnSplit.onSafeClick { navigateForward(SplitActivity::class.java) }
        binding.btnHistory.onSafeClick { navigateForward(HistoryActivity::class.java) }
        binding.btnSettings.onSafeClick { navigateForward(SettingsActivity::class.java) }
    }

    /** User-facing text is Portuguese by default, even on a device set to English, until the user picks a language. */
    private fun usePortugueseOnFirstRun() {
        if (viewModel.shouldApplyDefaultLanguage() && AppCompatDelegate.getApplicationLocales().isEmpty) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(DEFAULT_LANGUAGE))
        }
    }

    private companion object {
        const val DEFAULT_LANGUAGE = "pt-BR"
    }
}
