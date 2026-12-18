package br.com.trevisansystems.billsplit.ui.history

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.trevisansystems.billsplit.domain.AppError
import br.com.trevisansystems.billsplit.domain.AuditEntry
import br.com.trevisansystems.billsplit.domain.Outcome
import br.com.trevisansystems.billsplit.domain.SplitSummary
import br.com.trevisansystems.billsplit.domain.usecase.GetSplitAudit
import br.com.trevisansystems.billsplit.domain.usecase.ListSplitHistory
import br.com.trevisansystems.billsplit.domain.usecase.ResumeSplit
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class HistoryUi(val summaries: List<SplitSummary>, val expandedId: Long?, val audit: List<AuditEntry>?)

sealed interface HistoryEvent {
    data class Resumed(val splitId: Long) : HistoryEvent
    data class Error(val error: AppError) : HistoryEvent
}

/** Split history: summaries, the log of one expanded split (kept across rotation) and resume (SDD split-history). */
class HistoryViewModel(
    private val state: SavedStateHandle,
    private val listSplitHistory: ListSplitHistory,
    private val getSplitAudit: GetSplitAudit,
    private val resumeSplit: ResumeSplit,
) : ViewModel() {

    private val _summaries = MutableStateFlow<List<SplitSummary>>(emptyList())
    val summaries: StateFlow<List<SplitSummary>> = _summaries.asStateFlow()

    private val _expandedId = MutableStateFlow(state.get<Long>(KEY_EXPANDED)?.takeIf { it != NONE })
    val expandedId: StateFlow<Long?> = _expandedId.asStateFlow()

    /** The log is tied to the split it belongs to, so a late answer for another split is never shown. */
    private val _audit = MutableStateFlow<Pair<Long, List<AuditEntry>>?>(null)
    val expandedAudit: StateFlow<List<AuditEntry>> = combine(_expandedId, _audit) { id, audit ->
        if (id != null && audit?.first == id) audit.second else emptyList()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** One state for the screen: summaries, the open split and its log (null while it loads). */
    val ui: StateFlow<HistoryUi> = combine(_summaries, _expandedId, _audit) { summaries, id, audit ->
        HistoryUi(summaries, id, if (id != null && audit?.first == id) audit.second else null)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, HistoryUi(emptyList(), null, null))

    private var auditJob: Job? = null

    private val _events = MutableSharedFlow<HistoryEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<HistoryEvent> = _events.asSharedFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch { refresh() }
    }

    /** Opens the log of [splitId], or closes it if it is the open one. */
    fun toggle(splitId: Long) {
        val next = if (_expandedId.value == splitId) null else splitId
        _expandedId.value = next
        state[KEY_EXPANDED] = next ?: NONE
        loadAudit(next)
    }

    /** Cancels the previous read: only the open split's log can land. */
    private fun loadAudit(splitId: Long?) {
        auditJob?.cancel()
        if (splitId == null) {
            _audit.value = null
            return
        }
        auditJob = viewModelScope.launch { _audit.value = splitId to getSplitAudit(splitId) }
    }

    private var resuming = false

    fun resume(splitId: Long) {
        if (resuming) return
        resuming = true
        viewModelScope.launch {
            try {
                when (val outcome = resumeSplit(splitId)) {
                    is Outcome.Success -> {
                        refresh()
                        _events.emit(HistoryEvent.Resumed(splitId))
                    }
                    is Outcome.Failure -> _events.emit(HistoryEvent.Error(outcome.error))
                }
            } finally {
                resuming = false
            }
        }
    }

    private suspend fun refresh() {
        _summaries.value = listSplitHistory()
        loadAudit(_expandedId.value)
    }

    private companion object {
        const val KEY_EXPANDED = "expandedSplit"
        const val NONE = -1L
    }
}
