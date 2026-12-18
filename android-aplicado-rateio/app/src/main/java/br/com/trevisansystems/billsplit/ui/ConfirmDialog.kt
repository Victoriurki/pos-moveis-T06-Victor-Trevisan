package br.com.trevisansystems.billsplit.ui

import android.app.Dialog
import android.os.Bundle
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentManager
import br.com.trevisansystems.billsplit.R
import br.com.trevisansystems.billsplit.databinding.DialogConfirmBinding

/**
 * Brutalist confirmation (square panel, 4dp ink border) shared by new split, resume and undo
 * (SDD split-history). Survives rotation; the answer goes back as a fragment result carrying [PAYLOAD].
 */
class ConfirmDialog : DialogFragment() {

    /** Both buttons share one guard: a double tap on confirm answers once (SDD input-safety). */
    private val guard by lazy { ClickGuard(resources.getInteger(R.integer.click_guard_ms).toLong()) }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val args = requireArguments()
        val binding = DialogConfirmBinding.inflate(layoutInflater)
        binding.tvConfirmMessage.text = args.getString(ARG_MESSAGE)
        binding.btnConfirm.text = args.getString(ARG_CONFIRM)
        binding.btnCancel.setOnClickListener { if (guard.accept()) dismiss() }
        binding.btnConfirm.setOnClickListener {
            if (guard.accept() && isAdded && !isRemoving) {
                parentFragmentManager.setFragmentResult(args.getString(ARG_REQUEST).orEmpty(), bundleOf(PAYLOAD to args.getLong(PAYLOAD)))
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
        const val TAG = "confirm"
        const val PAYLOAD = "payload"
        private const val ARG_MESSAGE = "message"
        private const val ARG_CONFIRM = "confirm"
        private const val ARG_REQUEST = "request"

        /** One confirmation at a time: a second tap while one is open does nothing. */
        fun show(manager: FragmentManager, message: String, confirmLabel: String, request: String, payload: Long = 0L) {
            if (manager.findFragmentByTag(TAG) != null) return
            ConfirmDialog().apply {
                arguments = bundleOf(ARG_MESSAGE to message, ARG_CONFIRM to confirmLabel, ARG_REQUEST to request, PAYLOAD to payload)
            }.showNow(manager, TAG)
        }
    }
}
