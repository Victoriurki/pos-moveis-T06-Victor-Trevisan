package br.com.trevisansystems.billsplit.ui.expense

import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import androidx.activity.viewModels
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import br.com.trevisansystems.billsplit.R
import br.com.trevisansystems.billsplit.databinding.ActivityAddExpenseBinding
import br.com.trevisansystems.billsplit.domain.AppError
import br.com.trevisansystems.billsplit.domain.Currency
import br.com.trevisansystems.billsplit.domain.Person
import br.com.trevisansystems.billsplit.ui.messageRes
import br.com.trevisansystems.billsplit.ui.motion.Motion
import br.com.trevisansystems.billsplit.ui.motion.MotionActivity
import br.com.trevisansystems.billsplit.ui.showFeedback
import kotlinx.coroutines.launch

class AddExpenseActivity : MotionActivity() {

    private val viewModel: AddExpenseViewModel by viewModels {
        viewModelFactory {
            initializer {
                AddExpenseViewModel(createSavedStateHandle(), container.addExpense(), container.listParticipants(), container.getCurrency())
            }
        }
    }

    private lateinit var binding: ActivityAddExpenseBinding
    private var people: List<Person> = emptyList()

    override fun renderScreen() {
        binding = ActivityAddExpenseBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val payers = ArrayAdapter<String>(this, R.layout.item_choice).apply { setDropDownViewResource(R.layout.item_choice) }
        binding.spPayer.adapter = payers
        binding.spPayer.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                viewModel.onPayerSelected(people.getOrNull(position)?.id)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = viewModel.onPayerSelected(null)
        }
        binding.etAmount.doAfterTextChanged { editable ->
            val masked = viewModel.onAmountChanged(editable?.toString().orEmpty())
            if (editable?.toString() != masked) showAmount(masked)
        }
        binding.cbShared.setOnCheckedChangeListener { _, checked -> viewModel.onSharedChanged(checked) }
        binding.btnAdd.setOnClickListener { viewModel.add() }

        observeWhileStarted {
            launch {
                viewModel.amount.collect { if (binding.etAmount.text.toString() != it) showAmount(it) }
            }
            launch {
                viewModel.shared.collect { if (binding.cbShared.isChecked != it) binding.cbShared.isChecked = it }
            }
            launch {
                viewModel.payerEnabled.collect { enabled ->
                    binding.spPayer.isEnabled = enabled
                    binding.tvPayerLabel.setText(if (enabled) R.string.expense_payer_label else R.string.expense_payer_ignored)
                }
            }
            launch {
                viewModel.currency.collect { currency ->
                    binding.tvCurrency.setText(if (currency == Currency.BRL) R.string.currency_symbol_brl else R.string.currency_symbol_usd)
                    binding.etAmount.setHint(if (currency == Currency.BRL) R.string.expense_amount_hint_brl else R.string.expense_amount_hint_usd)
                }
            }
            launch {
                viewModel.participants.collect { list ->
                    people = list
                    payers.clear()
                    payers.addAll(list.map { it.name })
                    binding.tvNoPeople.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
                    val selected = list.indexOfFirst { it.id == viewModel.payerId.value }
                    if (selected >= 0) binding.spPayer.setSelection(selected)
                }
            }
            launch {
                viewModel.events.collect { event ->
                    when (event) {
                        ExpenseEvent.Added -> binding.tvFeedback.showFeedback(getString(R.string.expense_done))
                        is ExpenseEvent.Error -> {
                            binding.tvFeedback.showFeedback(getString(event.error.messageRes()))
                            Motion.shake(if (event.error == AppError.PAYER_REQUIRED) binding.spPayer else binding.etAmount)
                        }
                    }
                }
            }
        }
    }

    /** Rewrites the field with the masked amount; the cursor stays at the end, where digits enter. */
    private fun showAmount(masked: String) {
        binding.etAmount.setText(masked)
        binding.etAmount.setSelection(masked.length)
    }

    override fun onStart() {
        super.onStart()
        viewModel.load()
    }
}
