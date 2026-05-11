package com.github.iscle.gladendsp.data.protocol.codec

import com.github.iscle.gladendsp.data.protocol.Frame
import com.github.iscle.gladendsp.data.protocol.Opcodes
import com.github.iscle.gladendsp.data.protocol.StatusByte
import com.github.iscle.gladendsp.domain.model.PresetSlot

/**
 * Opcode 0x4F / 0xCF — mixer master delay + per-aux-input thresholds.
 *
 * Wire layout (4-byte payload, matches `DataExchanger.SendMixerThresholdSettings`):
 *   byte 0: master delay (also mirrored into `MixerMatrix[0].Threshold` by the PC source,
 *           since input 0 has no separate threshold field on the wire)
 *   byte 1: input 1 threshold (or `0xFF` if disabled)
 *   byte 2: input 2 threshold (or `0xFF` if disabled)
 *   byte 3: input 3 threshold (or `0xFF` if disabled)
 *
 * The read reply is a 12-byte frame (6-byte payload, but only the first 4 are
 * meaningful — the trailing 2 bytes are firmware padding the PC source ignores).
 * Input 0 is always enabled.
 */
object MixerThresholdCodec {

    fun encodeRead(preset: PresetSlot): Frame =
        Frame(
            cmd = Opcodes.MIXER_THRESHOLD_TX,
            port = 0,
            status = StatusByte(preset).withReadRequest(true),
            payload = ByteArray(0),
        )

    /**
     * Encode a write. [channelThresholds] / [channelEnabled] are indexed 0..3
     * mirroring the four mixer inputs; index 0 is ignored on the wire (input 0
     * is always enabled and its slot carries the master delay).
     */
    fun encodeWrite(
        preset: PresetSlot,
        delay: Int,
        channelThresholds: IntArray,
        channelEnabled: BooleanArray
    ): Frame {
        require(channelThresholds.size == 4 && channelEnabled.size == 4)
        val payload = ByteArray(PAYLOAD_BYTES)
        payload[0] = (delay and 0xFF).toByte()
        for (i in 1 until 4) {
            payload[i] =
                if (channelEnabled[i]) (channelThresholds[i] and 0xFF).toByte() else 0xFF.toByte()
        }
        return Frame(
            cmd = Opcodes.MIXER_THRESHOLD_TX,
            port = 0,
            status = StatusByte(preset),
            payload = payload,
        )
    }

    data class Decoded(
        val delay: Int,
        val channelThresholds: IntArray,
        val channelEnabled: BooleanArray,
    ) {
        override fun equals(other: Any?): Boolean = other is Decoded &&
                delay == other.delay &&
                channelThresholds.contentEquals(other.channelThresholds) &&
                channelEnabled.contentEquals(other.channelEnabled)

        override fun hashCode(): Int = (delay * 31 + channelThresholds.contentHashCode()) * 31 +
                channelEnabled.contentHashCode()
    }

    fun decodeRead(reply: Frame): Decoded? {
        if (reply.cmd != Opcodes.MIXER_THRESHOLD_RX) return null
        if (reply.payload.size < PAYLOAD_BYTES) return null
        val delay = reply.payload[0].toInt() and 0xFF
        val thresholds = IntArray(4)
        val enabled = BooleanArray(4)
        // Input 0 is always enabled; its threshold mirrors the master delay.
        enabled[0] = true
        thresholds[0] = delay
        for (i in 1 until 4) {
            val v = reply.payload[i].toInt() and 0xFF
            enabled[i] = v != 0xFF
            thresholds[i] = if (enabled[i]) v else 0
        }
        return Decoded(delay, thresholds, enabled)
    }

    const val PAYLOAD_BYTES = 4
}
