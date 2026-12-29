package com.github.iscle.gladendsp.domain.connection

import com.github.iscle.gladendsp.domain.model.DeviceInfo
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.Problem

/**
 * Where the app stands with the processor.
 *
 * [Locked] is a device that answered but is protected by a PIN: nothing may be
 * read or changed until the user enters it.
 *
 * [OfflineEditing] is a session without hardware. The user picks a model, edits
 * presets stored on the phone and can send them to a real device later.
 */
sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data class Connecting(val address: String) : ConnectionState
    data class Handshaking(val address: String) : ConnectionState
    data class Locked(val address: String, val device: DeviceInfo) : ConnectionState
    data class Connected(
        val address: String,
        val device: DeviceInfo,
        val hasPin: Boolean = false,
    ) : ConnectionState

    data class OfflineEditing(val model: DspModel) : ConnectionState
    data class Error(val problem: Problem) : ConnectionState
}

/** Key under which the presets of an offline session for this model are stored. */
val DspModel.offlineAddress: String get() = "offline:$key"
