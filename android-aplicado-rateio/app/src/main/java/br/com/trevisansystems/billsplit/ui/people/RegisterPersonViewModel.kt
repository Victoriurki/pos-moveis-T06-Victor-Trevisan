package br.com.trevisansystems.billsplit.ui.people

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.trevisansystems.billsplit.domain.AppError
import br.com.trevisansystems.billsplit.domain.Outcome
import br.com.trevisansystems.billsplit.domain.usecase.DeletePerson
import br.com.trevisansystems.billsplit.domain.usecase.ListRegisteredNames
import br.com.trevisansystems.billsplit.domain.usecase.RegisterPerson
import br.com.trevisansystems.billsplit.domain.usecase.SuggestNames
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface RegisterEvent {
    data class Registered(val name: String) : RegisterEvent
    data class Deleted(val name: String) : RegisterEvent
    data class Error(val error: AppError) : RegisterEvent
}

class RegisterPersonViewModel(
    private val state: SavedStateHandle,
    private val registerPerson: RegisterPerson,
    private val suggestNames: SuggestNames,
    private val listRegisteredNames: ListRegisteredNames,
    private val deletePerson: DeletePerson,
) : ViewModel() {

    private val _registered = MutableStateFlow<List<String>>(emptyList())
    val registered: StateFlow<List<String>> = _registered.asStateFlow()

    val listOpen: StateFlow<Boolean> = state.getStateFlow(KEY_LIST_OPEN, false)

    init {
        viewModelScope.launch { refreshRegistered() }
    }

    fun toggleList() {
        state[KEY_LIST_OPEN] = !listOpen.value
    }

    /** A delete already in flight ignores a second request (double confirmation): no duplicate event. */
    private var deleting = false

    fun delete(name: String) {
        if (deleting) return
        deleting = true
        viewModelScope.launch {
            try {
                when (val outcome = deletePerson(name)) {
                    is Outcome.Success -> {
                        refreshRegistered()
                        _events.emit(RegisterEvent.Deleted(name))
                    }
                    is Outcome.Failure -> _events.emit(RegisterEvent.Error(outcome.error))
                }
            } finally {
                deleting = false
            }
        }
    }

    private suspend fun refreshRegistered() {
        _registered.value = listRegisteredNames()
    }

    val name: StateFlow<String> = state.getStateFlow(KEY_NAME, "")

    private val _suggestions = MutableStateFlow<List<String>>(emptyList())
    val suggestions: StateFlow<List<String>> = _suggestions.asStateFlow()

    private val _events = MutableSharedFlow<RegisterEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<RegisterEvent> = _events.asSharedFlow()

    private var suggestJob: Job? = null

    fun onNameChanged(text: String) {
        state[KEY_NAME] = text
        suggestJob?.cancel()
        suggestJob = viewModelScope.launch { _suggestions.value = suggestNames(text) }
    }

    /** One registration at a time: a second tap while the first is in flight is ignored (SDD input-safety). */
    private var submitting = false

    fun register() {
        if (submitting) return
        submitting = true
        viewModelScope.launch {
            try {
                registerNow()
            } finally {
                submitting = false
            }
        }
    }

    private suspend fun registerNow() {
        when (val outcome = registerPerson(name.value)) {
            is Outcome.Success -> {
                state[KEY_NAME] = ""
                _suggestions.value = emptyList()
                refreshRegistered()
                _events.emit(RegisterEvent.Registered(outcome.value.name))
            }
            is Outcome.Failure -> _events.emit(RegisterEvent.Error(outcome.error))
        }
    }

    private companion object {
        const val KEY_NAME = "name"
        const val KEY_LIST_OPEN = "listOpen"
    }
}
