package br.com.trevisansystems.billsplit.ui.people

import android.app.Dialog
import android.os.Bundle
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.fragment.app.DialogFragment
import br.com.trevisansystems.billsplit.R
import br.com.trevisansystems.billsplit.ui.ClickGuard
import br.com.trevisansystems.billsplit.databinding.DialogDeletePersonBinding

/**
 * Brutalist confirmation (square panel, 4dp ink border) for deleting a person. A DialogFragment so it
 * survives rotation; the answer goes back as a fragment result (SDD registered-people-list).
 */
class DeletePersonDialog : DialogFragment() {

    /** Both buttons share one guard: a double tap on confirm answers once (SDD input-safety). */
    private val guard by lazy { ClickGuard(resources.getInteger(R.integer.click_guard_ms).toLong()) }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val name = requireArguments().getString(ARG_NAME).orEmpty()
        val binding = DialogDeletePersonBinding.inflate(layoutInflater)
        binding.tvDeleteMessage.text = getString(R.string.register_delete_message, name)
        binding.btnDeleteCancel.setOnClickListener { if (guard.accept()) dismiss() }
        binding.btnDeleteConfirm.setOnClickListener {
            if (guard.accept() && isAdded && !isRemoving) {
                parentFragmentManager.setFragmentResult(REQUEST, bundleOf(ARG_NAME to name))
                dismiss()
            }
        }
        return Dialog(requireContext()).apply {
            setContentView(binding.root)
            window?.setBackgroundDrawableResource(R.color.transparente)
        }
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    companion object {
        const val TAG = "deletePerson"
        const val REQUEST = "deletePersonRequest"
        const val ARG_NAME = "name"

        fun newInstance(name: String) = DeletePersonDialog().apply { arguments = bundleOf(ARG_NAME to name) }
    }
}
