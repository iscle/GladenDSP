package com.github.iscle.gladendsp.data.protocol.codec

import com.github.iscle.gladendsp.data.protocol.Frame
import com.github.iscle.gladendsp.data.protocol.Opcodes
import com.github.iscle.gladendsp.data.protocol.SampleRate
import com.github.iscle.gladendsp.data.protocol.StatusByte
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.model.TimeDelaySettings

/**
 * Opcode 0x64 / 0xE4: time alignment, eight big-endian 16-bit values.
 *
 * The wire value is the stored unit times the ordinal of the [SampleRate] enum
 * (1 for 48 kHz to 4 for 192 kHz), which turns it into samples at the actual rate.
 */
object TimeDelayCodec {

    fun encodeWrite(
        preset: PresetSlot,
        delays: TimeDelaySettings,
        sampleRate: SampleRate,
    ): Frame {
        val payload = ByteArray(PAYLOAD_BYTES)
        for (ch in 0 until TimeDelaySettings.CHANNEL_COUNT) {
            val wire = (delays.unitsPerChannel[ch] * sampleRate.ordinal8Bit).coerceIn(0, 0xFFFF)
            payload[ch * 2] = (wire ushr 8 and 0xFF).toByte()
            payload[ch * 2 + 1] = (wire and 0xFF).toByte()
        }
        return Frame(
            cmd = Opcodes.TIME_DELAY_TX,
            port = 1,
            status = StatusByte(preset),
            payload = payload,
        )
    }

    fun encodeRead(preset: PresetSlot): Frame =
        Frame(
            cmd = Opcodes.TIME_DELAY_TX,
            port = 1,
            status = StatusByte(preset).asReadRequest(),
            payload = ByteArray(0),
        )

    fun decodeRead(reply: Frame, sampleRate: SampleRate): TimeDelaySettings? {
        if (reply.payload.size < PAYLOAD_BYTES) return null
        val units = IntArray(TimeDelaySettings.CHANNEL_COUNT)
        for (ch in 0 until TimeDelaySettings.CHANNEL_COUNT) {
            val hi = reply.payload[ch * 2].toInt() and 0xFF
            val lo = reply.payload[ch * 2 + 1].toInt() and 0xFF
            val wire = (hi shl 8) or lo
            units[ch] = (wire / sampleRate.ordinal8Bit).coerceIn(TimeDelaySettings.UNIT_RANGE)
        }
        return TimeDelaySettings(units)
    }

    const val REPLY_LENGTH = 22
    private const val PAYLOAD_BYTES = 16
}
