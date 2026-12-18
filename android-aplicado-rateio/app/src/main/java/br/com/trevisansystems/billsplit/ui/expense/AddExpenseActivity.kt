package br.com.trevisansystems.billsplit.ui.expense

import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import br.com.trevisansystems.billsplit.R
import br.com.trevisansystems.billsplit.databinding.ActivityAddExpenseBinding
import br.com.trevisansystems.billsplit.databinding.ItemExpenseLineBinding
import br.com.trevisansystems.billsplit.domain.AppError
import br.com.trevisansystems.billsplit.domain.Currency
import br.com.trevisansystems.billsplit.domain.ExpenseDescription
import br.com.trevisansystems.billsplit.domain.ExpenseLine
import br.com.trevisansystems.billsplit.domain.Money
import br.com.trevisansystems.billsplit.domain.Person
import br.com.trevisansystems.billsplit.ui.ConfirmDialog
import br.com.trevisansystems.billsplit.ui.messageRes
import br.com.trevisansystems.billsplit.ui.motion.Motion
import br.com.trevisansystems.billsplit.ui.motion.MotionActivity
import br.com.trevisansystems.billsplit.ui.blockPaste
import br.com.trevisansystems.billsplit.ui.showFeedback
import kotlinx.coroutines.launch

class AddExpenseActivity : MotionActivity() {

    private val viewModel: AddExpenseViewModel by viewModels {
        viewModelFactory {
            initializer {
                AddExpenseViewModel(
                    createSavedStateHandle(), container.addExpense(), container.listParticipants(), container.getCurrency(),
                    container.listExpenseLines(), container.undoExpense(),
                )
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
        binding.etAmount.blockPaste()
        binding.etDescription.blockPaste()
        binding.etDescription.doAfterTextChanged { viewModel.onDescriptionChanged(it?.toString().orEmpty()) }
        binding.etAmount.doAfterTextChanged { editable ->
            val masked = viewModel.onAmountChanged(editable?.toString().orEmpty())
            if (editable?.toString() != masked) showAmount(masked)
        }
        binding.cbShared.setOnCheckedChangeListener { _, checked -> viewModel.onSharedChanged(checked) }
        binding.btnAdd.onSafeClick { viewModel.add() }
        supportFragmentManager.setFragmentResultListener(REQUEST_UNDO, this) { _, result ->
            viewModel.undo(result.getLong(ConfirmDialog.PAYLOAD))
        }

        observeWhileStarted {
            launch {
                viewModel.amount.collect { if (binding.etAmount.text.toString() != it) showAmount(it) }
            }
            launch {
                viewModel.description.collect {
                    if (binding.etDescription.text.toString() != it) {
                        binding.etDescription.setText(it)
                        binding.etDescription.setSelection(it.length)
                    }
                }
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
            launch { viewModel.expenses.collect { showExpenses(it) } }
            launch {
                viewModel.events.collect { event ->
                    when (event) {
                        ExpenseEvent.Added -> binding.tvFeedback.showFeedback(getString(R.string.expense_done))
                        ExpenseEvent.Undone -> binding.tvFeedback.showFeedback(getString(R.string.expense_undone))
                        is ExpenseEvent.Error -> {
                            val message = if (event.error == AppError.DESCRIPTION_TOO_LONG) {
                                getString(event.error.messageRes(), ExpenseDescription.MAX_LENGTH)
                            } else {
                                getString(event.error.messageRes())
                            }
                            binding.tvFeedback.showFeedback(message)
                            Motion.shake(
                                when (event.error) {
                                    AppError.PAYER_REQUIRED -> binding.spPayer
                                    AppError.DESCRIPTION_TOO_LONG -> binding.etDescription
                                    else -> binding.etAmount
                                },
                            )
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

    /** Expenses of the active split, each with an undo control (SDD split-history). */
    private fun showExpenses(lines: List<ExpenseLine>) {
        binding.tvExpensesLabel.visibility = if (lines.isEmpty()) View.GONE else View.VISIBLE
        binding.llExpenses.removeAllViews()
        lines.forEachIndexed { index, line ->
            val row = ItemExpenseLineBinding.inflate(layoutInflater, binding.llExpenses, false)
            val amount = Money.format(line.amountCents, line.currency)
            val text = if (line.shared) {
                getString(R.string.expense_line_shared, amount)
            } else {
                getString(R.string.expense_line_paid, amount, line.payerName.orEmpty())
            }.let { base -> line.description?.let { getString(R.string.expense_line_described, base, it) } ?: base }
            row.tvExpense.text = text
            row.strip.setBackgroundColor(ContextCompat.getColor(this, STRIPES[index % STRIPES.size]))
            row.btnUndo.contentDescription = getString(R.string.expense_undo_action, text)
            row.btnUndo.onSafeClick {
                ConfirmDialog.show(
                    supportFragmentManager, getString(R.string.expense_undo_message, text),
                    getString(R.string.expense_undo_confirm), REQUEST_UNDO, line.id,
                )
            }
            binding.llExpenses.addView(row.root)
        }
    }

    private companion object {
        const val REQUEST_UNDO = "undoExpense"
        val STRIPES = listOf(R.color.ochre_action, R.color.slate, R.color.terracotta)
    }

    override fun onStart() {
        super.onStart()
        viewModel.load()
    }
}
