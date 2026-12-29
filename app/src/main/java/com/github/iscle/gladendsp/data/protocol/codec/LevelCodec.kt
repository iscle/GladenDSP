package com.github.iscle.gladendsp.data.protocol.codec

import com.github.iscle.gladendsp.data.protocol.Frame
import com.github.iscle.gladendsp.data.protocol.Opcodes
import com.github.iscle.gladendsp.data.protocol.StatusByte
import com.github.iscle.gladendsp.domain.model.LevelSettings
import com.github.iscle.gladendsp.domain.model.PresetSlot

/**
 * Opcode 0x67 / 0xE7: channel gain and mute.
 *
 * The 16-byte payload holds eight levels followed by eight companions. A muted
 * channel sends 0xFF as its level; on firmware newer than 1.1 the companion then
 * carries the real level so the device can restore it. In every other case the
 * companion is the constant 0x28.
 */
object LevelCodec {

    fun encodeWrite(preset: PresetSlot, levels: LevelSettings, firmwareVersion: Double): Frame {
        val payload = ByteArray(PAYLOAD_BYTES)
        for (ch in 0 until LevelSettings.CHANNEL_COUNT) {
            val level = levels.rawLevels[ch].coerceIn(LevelSettings.RAW_RANGE).toByte()
            val muted = levels.mutes[ch]
            payload[ch] = if (muted) MUTED else level
            payload[ch + LevelSettings.CHANNEL_COUNT] =
                if (muted && firmwareVersion > LAST_FIRMWARE_WITHOUT_MUTE_LEVEL) level else NO_LEVEL
        }
        return Frame(Opcodes.GAIN_LEVEL_TX, port = 1, StatusByte(preset), payload)
    }

    fun encodeRead(preset: PresetSlot): Frame =
        Frame(Opcodes.GAIN_LEVEL_TX, port = 1, StatusByte(preset).asReadRequest())

    fun decodeRead(reply: Frame): LevelSettings? {
        if (reply.payload.size < PAYLOAD_BYTES) return null
        val raw = IntArray(LevelSettings.CHANNEL_COUNT)
        val mutes = BooleanArray(LevelSettings.CHANNEL_COUNT)
        for (ch in 0 until LevelSettings.CHANNEL_COUNT) {
            val level = reply.payload[ch]
            val companion = reply.payload[ch + LevelSettings.CHANNEL_COUNT]
            mutes[ch] = level == MUTED
            // Old firmware forgets the level of a muted channel and answers 0x28.
            val known = if (mutes[ch]) companion else level
            raw[ch] = (known.toInt() and 0xFF).coerceIn(LevelSettings.RAW_RANGE)
        }
        return LevelSettings(rawLevels = raw, mutes = mutes)
    }

    const val REPLY_LENGTH = 22
    private const val PAYLOAD_BYTES = 16
    private const val MUTED: Byte = 0xFF.toByte()
    private const val NO_LEVEL: Byte = 0x28
    private const val LAST_FIRMWARE_WITHOUT_MUTE_LEVEL = 1.1
}
