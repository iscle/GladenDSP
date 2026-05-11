package com.github.iscle.gladendsp.data.protocol.codec

import com.github.iscle.gladendsp.data.protocol.Frame
import com.github.iscle.gladendsp.data.protocol.Opcodes
import com.github.iscle.gladendsp.data.protocol.SampleRate
import com.github.iscle.gladendsp.data.protocol.StatusByte
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.model.TimeDelaySettings

/**
 * Opcode 0x64 / 0xE4 — time alignment.
 *
 * Wire layout: 16 bytes — 8 channels × big-endian unsigned 16-bit values.
 * Each per-channel value is **`storedUnits × sampleRateOrdinal`**, where:
 *
 *  - `storedUnits` is the integer kept in [TimeDelaySettings.unitsPerChannel]
 *    — approximately *samples at 48 kHz* (1 unit ≈ 20.83 µs).
 *  - `sampleRateOrdinal` is the [SampleRate]'s enum ordinal: 1 for SF48, 2
 *    for SF96, 3 for SF144, 4 for SF192. So the units are "samples at the
 *    actual rate" by the time they reach the device.
 *
 * Important: the PC source casts `_myCom.GetSampleFrequence()` (the enum) to
 * `int` and multiplies — so it really does use the ordinal, not the rate in
 * Hz. Multiplying by 48000 would overflow the 16-bit wire field for any
 * realistic delay.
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
            status = StatusByte(preset).withReadRequest(true),
            payload = ByteArray(0),
        )

    fun decodeRead(reply: Frame, sampleRate: SampleRate): TimeDelaySettings? {
        if (reply.cmd != Opcodes.TIME_DELAY_RX) return null
        if (reply.payload.size < PAYLOAD_BYTES) return null
        val ordinal = sampleRate.ordinal8Bit.coerceAtLeast(1)
        val units = IntArray(TimeDelaySettings.CHANNEL_COUNT)
        for (ch in 0 until TimeDelaySettings.CHANNEL_COUNT) {
            val hi = reply.payload[ch * 2].toInt() and 0xFF
            val lo = reply.payload[ch * 2 + 1].toInt() and 0xFF
            val wire = (hi shl 8) or lo
            units[ch] = wire / ordinal
        }
        return TimeDelaySettings(units)
    }

    const val PAYLOAD_BYTES = 16
}
