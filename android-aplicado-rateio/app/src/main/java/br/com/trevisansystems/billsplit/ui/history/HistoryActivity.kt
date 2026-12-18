package br.com.trevisansystems.billsplit.ui.history

import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import br.com.trevisansystems.billsplit.R
import br.com.trevisansystems.billsplit.databinding.ActivityHistoryBinding
import br.com.trevisansystems.billsplit.databinding.ItemAuditLineBinding
import br.com.trevisansystems.billsplit.databinding.ItemSplitSummaryBinding
import br.com.trevisansystems.billsplit.domain.AuditAction
import br.com.trevisansystems.billsplit.domain.AuditEntry
import br.com.trevisansystems.billsplit.domain.Money
import br.com.trevisansystems.billsplit.domain.RateText
import br.com.trevisansystems.billsplit.domain.SplitSummary
import br.com.trevisansystems.billsplit.ui.ConfirmDialog
import br.com.trevisansystems.billsplit.ui.messageRes
import br.com.trevisansystems.billsplit.ui.motion.MotionActivity
import br.com.trevisansystems.billsplit.ui.showFeedback
import kotlinx.coroutines.launch

/** Every split, newest first; tap one to read its log, resume an archived one (SDD split-history). */
class HistoryActivity : MotionActivity() {

    private val viewModel: HistoryViewModel by viewModels {
        viewModelFactory {
            initializer {
                HistoryViewModel(createSavedStateHandle(), container.listSplitHistory(), container.getSplitAudit(), container.resumeSplit())
            }
        }
    }

    private lateinit var binding: ActivityHistoryBinding

    override fun renderScreen() {
        binding = ActivityHistoryBinding.inflate(layoutInflater)
        setContentView(binding.root)
        supportFragmentManager.setFragmentResultListener(REQUEST_RESUME, this) { _, result ->
            viewModel.resume(result.getLong(ConfirmDialog.PAYLOAD))
        }

        observeWhileStarted {
            launch { viewModel.ui.collect { showHistory(it) } }
            launch {
                viewModel.events.collect { event ->
                    when (event) {
                        is HistoryEvent.Resumed -> {
                            val number = viewModel.ui.value.summaries.firstOrNull { it.id == event.splitId }?.number ?: 0
                            binding.tvFeedback.showFeedback(getString(R.string.history_resumed, number))
                        }
                        is HistoryEvent.Error -> binding.tvFeedback.showFeedback(getString(event.error.messageRes()))
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.load()
    }

    /** Header the user last toggled: it gets the accessibility focus back after the list is rebuilt. */
    private var focusedSplit: Long? = null

    private fun showHistory(ui: HistoryUi) {
        binding.llHistory.removeAllViews()
        binding.tvHistoryEmpty.visibility = if (ui.summaries.isEmpty()) View.VISIBLE else View.GONE
        ui.summaries.forEachIndexed { index, split ->
            val row = ItemSplitSummaryBinding.inflate(layoutInflater, binding.llHistory, false)
            val expanded = split.id == ui.expandedId
            row.strip.setBackgroundColor(ContextCompat.getColor(this, STRIPES[index % STRIPES.size]))
            row.tvSplitTitle.text = getString(R.string.history_split_title, split.number)
            row.tvSplitDetails.text = details(split)
            row.tvActiveBadge.visibility = if (split.active) View.VISIBLE else View.GONE
            row.splitHeader.onSafeClick {
                focusedSplit = split.id
                viewModel.toggle(split.id)
            }
            ViewCompat.setStateDescription(
                row.splitHeader, getString(if (expanded) R.string.history_expanded else R.string.history_collapsed),
            )
            ViewCompat.replaceAccessibilityAction(
                row.splitHeader, AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_CLICK,
                getString(if (expanded) R.string.history_toggle_close else R.string.history_toggle_open), null,
            )
            if (expanded) {
                row.llAudit.visibility = View.VISIBLE
                ui.audit?.let { entries ->
                    val texts = if (entries.isEmpty()) listOf(getString(R.string.history_empty_log)) else entries.map { line(it) }
                    texts.forEach { text -> ItemAuditLineBinding.inflate(layoutInflater, row.llAudit, true).root.text = text }
                }
                if (!split.active) {
                    row.btnResume.visibility = View.VISIBLE
                    row.btnResume.onSafeClick {
                        ConfirmDialog.show(
                            supportFragmentManager, getString(R.string.history_resume_message, split.number),
                            getString(R.string.history_resume_confirm), REQUEST_RESUME, split.id,
                        )
                    }
                }
            }
            binding.llHistory.addView(row.root)
            if (split.id == focusedSplit) {
                row.splitHeader.post { row.splitHeader.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null) }
            }
        }
    }

    private fun details(split: SplitSummary): String {
        val people = resources.getQuantityString(R.plurals.history_people, split.people, split.people)
        val totals = if (split.totals.isEmpty()) {
            getString(R.string.history_no_expenses)
        } else {
            split.totals.entries.sortedBy { it.key.ordinal }.joinToString(" + ") { Money.format(it.value, it.key) }
        }
        return getString(R.string.history_details, time(split.startedAt), people, totals)
    }

    private fun line(entry: AuditEntry): String {
        val amount = entry.amountCents?.let { cents -> entry.currency?.let { Money.format(cents, it) } }.orEmpty()
        val name = entry.personName.orEmpty()
        val text = when (entry.action) {
            AuditAction.SPLIT_STARTED -> getString(R.string.audit_split_started)
            AuditAction.SPLIT_ARCHIVED -> getString(R.string.audit_split_archived)
            AuditAction.SPLIT_RESUMED -> getString(R.string.audit_split_resumed)
            AuditAction.PERSON_ADDED -> getString(R.string.audit_person_added, name)
            AuditAction.PERSON_REMOVED -> getString(R.string.audit_person_removed, name)
            AuditAction.EXPENSE_ADDED ->
                if (entry.shared == true) getString(R.string.audit_expense_shared, amount) else getString(R.string.audit_expense_paid, amount, name)
            AuditAction.EXPENSE_UNDONE ->
                if (entry.shared == true) getString(R.string.audit_undone_shared, amount) else getString(R.string.audit_undone_paid, amount, name)
        }
        val described = entry.description?.let { getString(R.string.audit_described, text, it) } ?: text
        return getString(R.string.audit_line, time(entry.at), described)
    }

    private fun time(raw: String) =
        RateText.quotedAt(raw, getString(R.string.history_date_pattern), resources.configuration.locales[0])

    private companion object {
        const val REQUEST_RESUME = "resumeSplit"
        val STRIPES = listOf(R.color.ochre_action, R.color.slate, R.color.terracotta)
    }
}
