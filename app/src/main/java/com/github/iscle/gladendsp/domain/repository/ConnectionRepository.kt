package com.github.iscle.gladendsp.domain.repository

import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.PresetSlot
import kotlinx.coroutines.flow.StateFlow

/**
 * The single source of truth for connection lifecycle and the active preset.
 *
 * Connection flow: [connect] opens the Bluetooth socket then walks every
 * supported [com.github.iscle.gladendsp.domain.model.DspModel] until one
 * responds to the identification handshake. The matching reply populates
 * [ConnectionState.Connected.device].
 *
 * [enterOfflineMode] is an alternative "no device" path — the user picks a
 * DSP variant from a list (mirroring the Windows app's startup picker) and
 * gets a synthetic editing session keyed by `"offline:<model.key>"`.
 */
interface ConnectionRepository {
    val state: StateFlow<ConnectionState>
    val activePreset: StateFlow<PresetSlot>

    suspend fun connect(address: String)
    suspend fun disconnect()
    suspend fun enterOfflineMode(model: DspModel)
    suspend fun setActivePreset(preset: PresetSlot): Result<PresetSlot>
}
