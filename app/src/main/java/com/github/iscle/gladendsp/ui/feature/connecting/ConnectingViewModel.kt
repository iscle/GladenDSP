package com.github.iscle.gladendsp.ui.feature.connecting

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.model.Problem
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import com.github.iscle.gladendsp.ui.designsystem.PIN_LENGTH
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ConnectingUiState(
    val phase: Phase = Phase.Opening,
    val pin: String = "",
    val isPinWrong: Boolean = false,
) {
    sealed interface Phase {
        data object Opening : Phase
        data object Identifying : Phase
        data object PinNeeded : Phase
        data class Failed(val problem: Problem) : Phase
    }
}

@HiltViewModel
class ConnectingViewModel @Inject constructor(private val connection: ConnectionRepository) : ViewModel() {

    private val pin = MutableStateFlow("")
    private val isPinWrong = MutableStateFlow(false)
    private var target: Pair<String, String?>? = null

    val uiState: StateFlow<ConnectingUiState> =
        combine(connection.state, pin, isPinWrong) { state, pin, wrong ->
            val phase = when (state) {
                is ConnectionState.Handshaking -> ConnectingUiState.Phase.Identifying
                is ConnectionState.Locked -> ConnectingUiState.Phase.PinNeeded
                is ConnectionState.Error -> ConnectingUiState.Phase.Failed(state.problem)
                else -> ConnectingUiState.Phase.Opening
            }
            ConnectingUiState(phase, pin, wrong)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ConnectingUiState())

    /** Connects once, however often the screen is shown. */
    fun start(address: String, name: String?) {
        if (target != null) return
        target = address to name
        retry()
    }

    fun retry() {
        val (address, name) = target ?: return
        viewModelScope.launch { connection.connect(address, name) }
    }

    /** Checks the PIN as soon as it is complete. */
    fun enterPin(digits: String) {
        pin.value = digits
        isPinWrong.value = false
        if (digits.length < PIN_LENGTH) return
        viewModelScope.launch {
            if (!connection.unlock(digits)) {
                isPinWrong.value = true
                pin.value = ""
            }
        }
    }

    fun cancel() {
        viewModelScope.launch { connection.disconnect() }
    }
}
