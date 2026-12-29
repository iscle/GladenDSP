package com.github.iscle.gladendsp.data.protocol.codec

import com.github.iscle.gladendsp.data.protocol.Frame
import com.github.iscle.gladendsp.data.protocol.Opcodes
import com.github.iscle.gladendsp.data.protocol.StatusByte
import com.github.iscle.gladendsp.domain.model.MixerSettings
import com.github.iscle.gladendsp.domain.model.PresetSlot

/**
 * Opcode 0x4F / 0xCF: when the mixer switches source.
 *
 * Byte 0 is the off delay; bytes 1 to 3 are the trigger thresholds of the three
 * auxiliary sources, 0xFF meaning the source is disabled. The main source has no
 * threshold because it always plays. Replies are padded with two unused bytes.
 */
object MixerThresholdCodec {

    fun encodeRead(preset: PresetSlot): Frame =
        Frame(Opcodes.MIXER_THRESHOLD_TX, port = 0, StatusByte(preset).asReadRequest())

    fun encodeWrite(preset: PresetSlot, mixer: MixerSettings): Frame {
        val payload = ByteArray(PAYLOAD_BYTES) { i ->
            val input = mixer.inputs[i]
            when {
                i == 0 -> mixer.offDelaySteps.toByte()
                input.enabled -> input.threshold.toByte()
                else -> DISABLED.toByte()
            }
        }
        return Frame(Opcodes.MIXER_THRESHOLD_TX, port = 0, StatusByte(preset), payload)
    }

    /** @property thresholds by mixer source; null when the source is disabled or is the main one. */
    data class Decoded(val offDelaySteps: Int, val thresholds: List<Int?>) {

        /** Disabled sources lose their threshold on the wire and restart from the default. */
        fun applyTo(mixer: MixerSettings): MixerSettings = mixer.copy(
            offDelaySteps = offDelaySteps,
            inputs = mixer.inputs.mapIndexed { i, input ->
                val threshold = thresholds[i]
                input.copy(
                    enabled = i == 0 || threshold != null,
                    threshold = threshold ?: MixerSettings.THRESHOLD_DEFAULT,
                )
            },
        )
    }

    fun decodeRead(reply: Frame): Decoded? {
        if (reply.payload.size < PAYLOAD_BYTES) return null
        val values = reply.payload.take(PAYLOAD_BYTES).map { it.toInt() and 0xFF }
        return Decoded(
            offDelaySteps = values[0].coerceIn(MixerSettings.OFF_DELAY_RANGE),
            thresholds = values.mapIndexed { i, value ->
                value.takeIf { i > 0 && it != DISABLED }?.coerceIn(MixerSettings.THRESHOLD_RANGE)
            },
        )
    }

    const val REPLY_LENGTH = 12
    private const val PAYLOAD_BYTES = 4
    private const val DISABLED = 0xFF
}
