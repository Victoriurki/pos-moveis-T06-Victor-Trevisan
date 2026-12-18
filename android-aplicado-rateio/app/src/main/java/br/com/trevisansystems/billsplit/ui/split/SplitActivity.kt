package br.com.trevisansystems.billsplit.ui.split

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AnimationUtils
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import br.com.trevisansystems.billsplit.R
import br.com.trevisansystems.billsplit.domain.ShareItem
import br.com.trevisansystems.billsplit.domain.OriginalAmount
import br.com.trevisansystems.billsplit.domain.Money
import br.com.trevisansystems.billsplit.domain.Currency
import br.com.trevisansystems.billsplit.databinding.ItemAuditLineBinding
import androidx.lifecycle.createSavedStateHandle
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.ViewCompat
import br.com.trevisansystems.billsplit.databinding.ActivitySplitBinding
import br.com.trevisansystems.billsplit.databinding.ItemShareRowBinding
import br.com.trevisansystems.billsplit.domain.RateText
import br.com.trevisansystems.billsplit.ui.ConfirmDialog
import br.com.trevisansystems.billsplit.ui.messageRes
import br.com.trevisansystems.billsplit.ui.motion.Motion
import br.com.trevisansystems.billsplit.ui.motion.MotionActivity

class SplitActivity : MotionActivity() {

    private val viewModel: SplitViewModel by viewModels {
        viewModelFactory { initializer { SplitViewModel(createSavedStateHandle(), container.calculateSplit(), container.startNewSplit()) } }
    }

    /** The Ready already animated: a re-render shows it again without replaying the cascade. */
    private var animatedState: SplitState? = null

    override fun renderScreen() {
        val binding = ActivitySplitBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnNewSplit.onSafeClick {
            ConfirmDialog.show(supportFragmentManager, getString(R.string.split_new_message), getString(R.string.split_new_confirm), REQUEST_NEW_SPLIT)
        }
        supportFragmentManager.setFragmentResultListener(REQUEST_NEW_SPLIT, this) { _, _ -> viewModel.startNew() }

        val adapter = ShareAdapter()
        binding.rvShares.layoutManager = LinearLayoutManager(this)
        binding.rvShares.adapter = adapter

        observeWhileStarted {
            viewModel.expandedId.collect { adapter.setExpanded(it) }
        }
        observeWhileStarted {
            viewModel.events.collect { if (it == SplitEvent.NewSplitStarted) navigateBack() }
        }
        observeWhileStarted {
            viewModel.state.collect { state ->
                binding.panelTotal.visibility = if (state is SplitState.Ready) View.VISIBLE else View.GONE
                binding.rvShares.visibility = if (state is SplitState.Ready) View.VISIBLE else View.GONE
                binding.tvState.visibility = if (state is SplitState.Ready) View.GONE else View.VISIBLE
                when (state) {
                    SplitState.Loading -> binding.tvState.setText(R.string.split_loading)
                    SplitState.Empty -> binding.tvState.setText(R.string.split_empty)
                    is SplitState.Error -> binding.tvState.setText(state.error.messageRes())
                    is SplitState.Ready -> {
                        binding.tvTotal.text = state.formattedTotal
                        binding.tvRateInfo.visibility = if (state.rate != null) View.VISIBLE else View.GONE
                        state.rate?.let { rate ->
                            val locale = resources.configuration.locales[0]
                            val quotedAt = RateText.quotedAt(rate.quotedAt, getString(R.string.rate_date_pattern), locale)
                            binding.tvRateInfo.text = getString(R.string.split_rate_info, RateText.brlPerUsd(rate), quotedAt)
                        }
                        adapter.setRows(state.rows)
                        if (state !== animatedState && Motion.enabled(this@SplitActivity)) {
                            binding.rvShares.layoutAnimation = AnimationUtils.loadLayoutAnimation(this@SplitActivity, R.anim.layout_cascade)
                            binding.rvShares.scheduleLayoutAnimation()
                            animatedState = state
                        }
                    }
                }
            }
        }
    }

    private companion object {
        const val REQUEST_NEW_SPLIT = "newSplit"
    }

    override fun onStart() {
        super.onStart()
        viewModel.load()
    }

    /** Text of one line of a person's breakdown, in the screen's language (SDD share-breakdown). */
    private fun line(item: ShareItem, currency: Currency): String {
        fun money(cents: Long) = Money.format(cents, currency)
        fun amount(original: OriginalAmount?, cents: Long) =
            original?.let { getString(R.string.split_amount_converted, Money.format(it.cents, it.currency), money(cents)) } ?: money(cents)
        fun described(description: String?, text: String) =
            description?.let { getString(R.string.split_item_described, it, text) } ?: text
        return when (item) {
            is ShareItem.SharedPart -> described(
                item.description,
                getString(R.string.split_item_shared, amount(item.original, item.totalCents), item.people, money(item.amountCents)),
            )
            is ShareItem.OwnExpense -> described(item.description, getString(R.string.split_item_own, amount(item.original, item.amountCents)))
            is ShareItem.RoundingAdjustment -> getString(R.string.split_item_rounding, money(item.amountCents))
        }
    }

    /** Plain adapter (no async diffing) so a recalculated split is shown in the same frame. */
    private inner class ShareAdapter : RecyclerView.Adapter<ShareAdapter.Holder>() {

        private var rows: List<ShareRow> = emptyList()
        private var expanded: Long? = null
        private val stripes = listOf(R.color.ochre_action, R.color.slate, R.color.terracotta)

        fun setRows(newRows: List<ShareRow>) {
            rows = newRows
            @Suppress("NotifyDataSetChanged")
            notifyDataSetChanged()
        }

        /** Rebinds only the rows that open or close, so TalkBack keeps its focus on the tapped header. */
        fun setExpanded(personId: Long?) {
            if (expanded == personId) return
            val previous = expanded
            expanded = personId
            listOf(previous, personId).forEach { id ->
                val position = rows.indexOfFirst { it.personId == id }
                if (id != null && position >= 0) notifyItemChanged(position)
            }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(ItemShareRowBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun getItemCount() = rows.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val row = rows[position]
            val open = row.personId == expanded
            val binding = holder.binding
            binding.tvName.text = row.name
            binding.tvAmount.text = row.formattedAmount
            binding.strip.setBackgroundColor(ContextCompat.getColor(this@SplitActivity, stripes[position % stripes.size]))
            binding.shareHeader.contentDescription = getString(R.string.split_row_description, row.name, row.formattedAmount)
            binding.shareHeader.onSafeClick { viewModel.toggle(row.personId) }
            ViewCompat.setStateDescription(
                binding.shareHeader, getString(if (open) R.string.history_expanded else R.string.history_collapsed),
            )
            ViewCompat.replaceAccessibilityAction(
                binding.shareHeader, AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_CLICK,
                getString(if (open) R.string.split_toggle_close else R.string.split_toggle_open), null,
            )
            binding.llBreakdown.removeAllViews()
            binding.llBreakdown.visibility = if (open) View.VISIBLE else View.GONE
            if (open) {
                val texts = row.items.map { line(it, row.currency) }.ifEmpty { listOf(getString(R.string.split_item_nothing)) }
                texts.forEach { text -> ItemAuditLineBinding.inflate(layoutInflater, binding.llBreakdown, true).root.text = text }
            }
        }

        inner class Holder(val binding: ItemShareRowBinding) : RecyclerView.ViewHolder(binding.root)
    }
}
