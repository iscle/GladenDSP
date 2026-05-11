package com.github.iscle.gladendsp.domain.connection

import com.github.iscle.gladendsp.domain.model.DeviceInfo
import com.github.iscle.gladendsp.domain.model.DspModel

/**
 * The end-to-end connection state. We model "BT socket open but handshake
 * not yet complete" distinctly from "fully connected and identified" so the
 * UI can show useful intermediate progress.
 *
 * [Connecting] / [Handshaking] / [Connected] all carry the target Bluetooth
 * MAC address that the user picked from the Devices screen.
 *
 * [OfflineEditing] is a synthetic "no device" state: the user picks a DSP
 * variant and edits presets locally — the editors stay functional, but writes
 * to the device are skipped. Preset persistence keys off [editorAddress].
 */
sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data class Connecting(val address: String) : ConnectionState
    data class Handshaking(val address: String) : ConnectionState
    data class Connected(val address: String, val device: DeviceInfo) : ConnectionState
    data class OfflineEditing(val model: DspModel) : ConnectionState
    data class Error(val message: String) : ConnectionState
}

/** Address used as the Room key for the active editing session. */
val ConnectionState.editorAddress: String?
    get() = when (this) {
        is ConnectionState.Connected -> address
        is ConnectionState.OfflineEditing -> "offline:${model.key}"
        else -> null
    }

/** The DspModel driving channel-count / capability logic for the active session. */
val ConnectionState.activeModel: DspModel?
    get() = when (this) {
        is ConnectionState.Connected -> device.model
        is ConnectionState.OfflineEditing -> model
        else -> null
    }

/** True when the user can edit presets — either online or in an offline session. */
val ConnectionState.isEditable: Boolean
    get() = this is ConnectionState.Connected || this is ConnectionState.OfflineEditing

/** True only when a real BT device is connected — required for Terminal / Firmware. */
val ConnectionState.isOnDevice: Boolean
    get() = this is ConnectionState.Connected
