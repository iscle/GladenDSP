package com.github.iscle.gladendsp.domain.repository

import com.github.iscle.gladendsp.domain.connection.ConnectionEvent
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.model.DspModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Owns the link to the processor: opening it, identifying the model, checking
 * the PIN, noticing when it goes away.
 */
interface ConnectionRepository {
    val state: StateFlow<ConnectionState>

    /** One-shot notices that complement [state], such as the reason a link dropped. */
    val events: Flow<ConnectionEvent>

    /** Opens [address] and identifies the device; the outcome is reported through [state]. */
    suspend fun connect(address: String, alias: String?)
    suspend fun disconnect()
    suspend fun enterOfflineMode(model: DspModel)

    /** Unlocks a [ConnectionState.Locked] device. False when [pin] is wrong. */
    suspend fun unlock(pin: String): Boolean

    /** Protects the device with a four-digit [pin], or removes the protection when null. */
    suspend fun setPin(pin: String?): Result<Unit>

    /** Returns the level, balance, fader and sub adjustments of the wired remote to maximum. */
    suspend fun resetRemoteLevels(): Result<Unit>
}
