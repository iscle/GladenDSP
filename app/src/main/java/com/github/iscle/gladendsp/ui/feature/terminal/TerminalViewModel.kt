package com.github.iscle.gladendsp.ui.feature.terminal

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.data.protocol.Frame
import com.github.iscle.gladendsp.data.protocol.Opcodes
import com.github.iscle.gladendsp.data.protocol.StatusByte
import com.github.iscle.gladendsp.data.transport.BluetoothSppTransport
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Developer-only screen that shows every frame moving over the Bluetooth link
 * and lets you compose raw frames by hex.
 *
 * Gated behind the Advanced toggle in Settings — the underlying capability is
 * always wired so this VM works regardless.
 */
@HiltViewModel
class TerminalViewModel @Inject constructor(
    private val transport: BluetoothSppTransport,
    private val connectionRepo: ConnectionRepository,
) : ViewModel() {

    data class LogEntry(val direction: Direction, val frame: Frame, val timestamp: Long)
    enum class Direction { Tx, Rx }

    data class UiState(
        val entries: List<LogEntry> = emptyList(),
        val composeInput: String = "",
        val statusLabel: String = "Disconnected",
        val errorMessage: String? = null,
    )

    private val log = MutableStateFlow<List<LogEntry>>(emptyList())
    private val composeInput = MutableStateFlow("")
    private val errorMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<UiState> = combine(
        log,
        composeInput,
        connectionRepo.state,
        errorMessage,
    ) { entries, input, conn, err ->
        UiState(
            entries = entries,
            composeInput = input,
            statusLabel = describe(conn),
            errorMessage = err,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    init {
        viewModelScope.launch {
            transport.incoming.collect { frame ->
                log.update { (it + LogEntry(Direction.Rx, frame, now())).takeLast(MAX_ENTRIES) }
            }
        }
    }

    fun setComposeInput(input: String) {
        composeInput.value = input
        errorMessage.value = null
    }

    fun sendComposedFrame() = viewModelScope.launch {
        val frame = parseHexInputToFrame(composeInput.value) ?: run {
            errorMessage.value = "Bytes must be 2-digit hex separated by spaces"
            return@launch
        }
        log.update { (it + LogEntry(Direction.Tx, frame, now())).takeLast(MAX_ENTRIES) }
        transport.send(frame).onFailure { errorMessage.value = "Send failed: ${it.message}" }
    }

    fun clear() {
        log.value = emptyList()
    }

    fun dismissError() {
        errorMessage.value = null
    }

    private fun describe(state: ConnectionState): String = when (state) {
        is ConnectionState.Connected -> "Connected: ${state.address}"
        is ConnectionState.Connecting -> "Opening Bluetooth to ${state.address}"
        is ConnectionState.Handshaking -> "Handshaking with ${state.address}"
        is ConnectionState.OfflineEditing -> "Offline (${state.model.displayName}) — terminal disabled"
        is ConnectionState.Error -> "Error: ${state.message}"
        ConnectionState.Disconnected -> "Disconnected"
    }

    /**
     * Parse a "07 80 00 00 36 74 6F 38 0D 1F"-style hex string into a [Frame].
     * The input must already be a complete frame including the length byte and
     * trailing checksum — we don't fix up either, by design.
     */
    private fun parseHexInputToFrame(text: String): Frame? {
        val tokens = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.size < Opcodes.MIN_FRAME_LENGTH) return null
        val bytes = ByteArray(tokens.size)
        for ((i, tok) in tokens.withIndex()) {
            if (tok.length != 2) return null
            bytes[i] = tok.toIntOrNull(16)?.toByte() ?: return null
        }
        return Frame(
            cmd = bytes[1],
            port = bytes[2],
            status = StatusByte(bytes[3]),
            payload = if (bytes.size > Opcodes.MIN_FRAME_LENGTH) {
                bytes.copyOfRange(4, bytes.size - 2)
            } else ByteArray(0),
        )
    }

    private fun now(): Long = System.currentTimeMillis()

    private companion object {
        const val MAX_ENTRIES = 500
    }
}
