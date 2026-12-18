package br.com.trevisansystems.billsplit.ui.people

import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.core.content.ContextCompat
import androidx.activity.viewModels
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import br.com.trevisansystems.billsplit.R
import br.com.trevisansystems.billsplit.databinding.ActivityRegisterPersonBinding
import br.com.trevisansystems.billsplit.databinding.ItemRegisteredPersonBinding
import br.com.trevisansystems.billsplit.ui.PassThroughAdapter
import br.com.trevisansystems.billsplit.ui.messageRes
import br.com.trevisansystems.billsplit.ui.motion.Motion
import br.com.trevisansystems.billsplit.ui.motion.MotionActivity
import br.com.trevisansystems.billsplit.ui.blockPaste
import br.com.trevisansystems.billsplit.ui.showFeedback
import kotlinx.coroutines.launch

class RegisterPersonActivity : MotionActivity() {

    /** Last suggestions handed to the dropdown; survives re-renders so a replay does not reopen it. */
    private var shownSuggestions: List<String>? = null

    private val viewModel: RegisterPersonViewModel by viewModels {
        viewModelFactory {
            initializer { RegisterPersonViewModel(createSavedStateHandle(), container.registerPerson(), container.suggestNames(), container.listRegisteredNames(), container.deletePerson()) }
        }
    }

    override fun renderScreen() {
        val binding = ActivityRegisterPersonBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val suggestions = PassThroughAdapter(this)
        binding.etName.setAdapter(suggestions)
        binding.etName.blockPaste()
        binding.etName.doAfterTextChanged { viewModel.onNameChanged(it?.toString().orEmpty()) }
        binding.etName.setOnEditorActionListener { _, action, _ ->
            (action == EditorInfo.IME_ACTION_DONE).also { if (it) guarded { viewModel.register() } }
        }
        binding.btnRegister.onSafeClick { viewModel.register() }
        binding.btnShowRegistered.onSafeClick { viewModel.toggleList() }
        supportFragmentManager.setFragmentResultListener(DeletePersonDialog.REQUEST, this) { _, result ->
            viewModel.delete(result.getString(DeletePersonDialog.ARG_NAME).orEmpty())
        }

        observeWhileStarted {
            launch {
                viewModel.name.collect { name ->
                    if (binding.etName.text.toString() != name) binding.etName.setText(name)
                }
            }
            launch {
                viewModel.suggestions.collect { names ->
                    suggestions.replaceAll(names)
                    val fresh = names != shownSuggestions
                    shownSuggestions = names
                    if (fresh && names.isNotEmpty() && binding.etName.hasFocus() && binding.etName.windowToken != null) {
                        binding.etName.showDropDown()
                    }
                }
            }
            launch { viewModel.registered.collect { showRegistered(binding) } }
            launch { viewModel.listOpen.collect { showRegistered(binding) } }
            launch {
                viewModel.events.collect { event ->
                    when (event) {
                        is RegisterEvent.Registered -> {
                            binding.etName.dismissDropDown()
                            binding.tvFeedback.showFeedback(getString(R.string.register_done, event.name))
                        }
                        is RegisterEvent.Deleted -> binding.tvFeedback.showFeedback(getString(R.string.register_deleted, event.name))
                        is RegisterEvent.Error -> {
                            binding.tvFeedback.showFeedback(getString(event.error.messageRes()))
                            Motion.shake(binding.etName)
                        }
                    }
                }
            }
        }
    }

    /** Registered people, read-only, each with a delete control (SDD registered-people-list). */
    private fun showRegistered(binding: ActivityRegisterPersonBinding) {
        val names = viewModel.registered.value
        val open = viewModel.listOpen.value
        binding.btnShowRegistered.text =
            if (open) getString(R.string.register_list_hide) else getString(R.string.register_list_show, names.size)
        binding.tvRegisteredEmpty.visibility = if (open && names.isEmpty()) View.VISIBLE else View.GONE
        binding.llRegistered.visibility = if (open && names.isNotEmpty()) View.VISIBLE else View.GONE
        binding.llRegistered.removeAllViews()
        if (!open) return
        names.forEachIndexed { index, name ->
            val row = ItemRegisteredPersonBinding.inflate(layoutInflater, binding.llRegistered, false)
            row.tvName.text = name
            row.strip.setBackgroundColor(ContextCompat.getColor(this, STRIPES[index % STRIPES.size]))
            row.btnDelete.contentDescription = getString(R.string.register_delete_action, name)
            row.btnDelete.onSafeClick { confirmDelete(name) }
            binding.llRegistered.addView(row.root)
        }
    }

    /** One confirmation at a time; it outlives rotation and language re-renders. */
    private fun confirmDelete(name: String) {
        if (supportFragmentManager.findFragmentByTag(DeletePersonDialog.TAG) == null) {
            DeletePersonDialog.newInstance(name).showNow(supportFragmentManager, DeletePersonDialog.TAG)
        }
    }

    private companion object {
        val STRIPES = listOf(R.color.ochre_action, R.color.slate, R.color.terracotta)
    }
}
