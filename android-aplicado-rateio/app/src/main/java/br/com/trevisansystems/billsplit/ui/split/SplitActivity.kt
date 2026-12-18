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
import br.com.trevisansystems.billsplit.databinding.ActivitySplitBinding
import br.com.trevisansystems.billsplit.databinding.ItemShareRowBinding
import br.com.trevisansystems.billsplit.domain.RateText
import br.com.trevisansystems.billsplit.ui.ConfirmDialog
import br.com.trevisansystems.billsplit.ui.messageRes
import br.com.trevisansystems.billsplit.ui.motion.Motion
import br.com.trevisansystems.billsplit.ui.motion.MotionActivity

class SplitActivity : MotionActivity() {

    private val viewModel: SplitViewModel by viewModels {
        viewModelFactory { initializer { SplitViewModel(container.calculateSplit(), container.startNewSplit()) } }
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
}

/** Plain adapter (no async diffing) so a recalculated split is shown in the same frame. */
private class ShareAdapter : RecyclerView.Adapter<ShareAdapter.Holder>() {

    private var rows: List<ShareRow> = emptyList()
    private val stripes = listOf(R.color.ocre_acao, R.color.ardosia, R.color.terracota)

    fun setRows(newRows: List<ShareRow>) {
        rows = newRows
        @Suppress("NotifyDataSetChanged")
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemShareRowBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun getItemCount() = rows.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val row = rows[position]
        holder.binding.tvName.text = row.name
        holder.binding.tvAmount.text = row.formattedAmount
        holder.binding.strip.setBackgroundColor(ContextCompat.getColor(holder.itemView.context, stripes[position % stripes.size]))
        holder.itemView.contentDescription = "${row.name}, ${row.formattedAmount}"
    }

    class Holder(val binding: ItemShareRowBinding) : RecyclerView.ViewHolder(binding.root)
}
