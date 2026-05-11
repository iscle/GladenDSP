package com.github.iscle.gladendsp.domain.model

import kotlinx.serialization.Serializable

/**
 * Per-channel phase inversion. Ports `Gladen.Six2Eight.DataStructs.DataPhaseShift`.
 *
 * The wire format is a single byte where bit N is set when channel N is
 * inverted (0..7). We keep the same flat layout here.
 */
@Serializable
data class PhaseSettings(val invertMask: Int = 0) {
    fun isInverted(channel: Int): Boolean = (invertMask shr channel) and 1 == 1

    fun withChannel(channel: Int, inverted: Boolean): PhaseSettings {
        val bit = 1 shl channel
        val newMask = if (inverted) invertMask or bit else invertMask and bit.inv()
        return copy(invertMask = newMask and 0xFF)
    }

    companion object {
        const val CHANNEL_COUNT = 8
    }
}
