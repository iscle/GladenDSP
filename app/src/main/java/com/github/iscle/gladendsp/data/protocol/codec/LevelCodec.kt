package com.github.iscle.gladendsp.data.protocol.codec

import com.github.iscle.gladendsp.data.protocol.Frame
import com.github.iscle.gladendsp.data.protocol.Opcodes
import com.github.iscle.gladendsp.data.protocol.StatusByte
import com.github.iscle.gladendsp.domain.model.LevelSettings
import com.github.iscle.gladendsp.domain.model.PresetSlot

/**
 * Opcode 0x67 / 0xE7 — channel gain and mute.
 *
 * Payload is 16 bytes: 8 levels + 8 raw values.
 *
 *   - When a channel is muted, byte[ch] = 0xFF. Byte[ch+8] is 0x28 (40 = 0 dB
 *     reference) on firmware ≤ 1.1, or the channel's level on newer firmware
 *     (so the device remembers the pre-mute level).
 *   - When unmuted, byte[ch] = level (0..255 raw scalar), byte[ch+8] = 0x28.
 */
object LevelCodec {

    fun encodeWrite(
        preset: PresetSlot,
        levels: LevelSettings,
        firmwareVersion: Double,
    ): Frame {
        val payload = ByteArray(PAYLOAD_BYTES)
        for (ch in 0 until LevelSettings.CHANNEL_COUNT) {
            if (levels.mutes[ch]) {
                payload[ch] = 0xFF.toByte()
                payload[ch + 8] =
                    if (firmwareVersion <= 1.1) ZERO_DB_REFERENCE
                    else levels.rawLevels[ch].toByte()
            } else {
                payload[ch] = levels.rawLevels[ch].toByte()
                payload[ch + 8] = ZERO_DB_REFERENCE
            }
        }
        return Frame(
            cmd = Opcodes.GAIN_LEVEL_TX,
            port = 1,
            status = StatusByte(preset),
            payload = payload,
        )
    }

    fun encodeRead(preset: PresetSlot): Frame =
        Frame(
            cmd = Opcodes.GAIN_LEVEL_TX,
            port = 1,
            status = StatusByte(preset).withReadRequest(true),
            payload = ByteArray(0),
        )

    fun decodeRead(reply: Frame): LevelSettings? {
        if (reply.cmd != Opcodes.GAIN_LEVEL_RX) return null
        if (reply.payload.size < PAYLOAD_BYTES) return null
        val raw = IntArray(LevelSettings.CHANNEL_COUNT)
        val mutes = BooleanArray(LevelSettings.CHANNEL_COUNT)
        for (ch in 0 until LevelSettings.CHANNEL_COUNT) {
            val main = reply.payload[ch].toInt() and 0xFF
            val secondary = reply.payload[ch + 8].toInt() and 0xFF
            if (main == 0xFF) {
                mutes[ch] = true
                // Pre-mute level lives in byte[ch+8] on FW > 1.1 (anything that isn't
                // 0x28 = "0 dB reference" or 0xFF = "no info"); older firmware always
                // sends 0x28 here, so we have no pre-mute value to recover.
                raw[ch] = if (secondary != 0x28 && secondary != 0xFF) secondary
                else LevelSettings.DEFAULT_RAW
            } else {
                mutes[ch] = false
                raw[ch] = main
            }
        }
        return LevelSettings(rawLevels = raw, mutes = mutes)
    }

    const val PAYLOAD_BYTES = 16
    private const val ZERO_DB_REFERENCE: Byte = 0x28 // 40
}
