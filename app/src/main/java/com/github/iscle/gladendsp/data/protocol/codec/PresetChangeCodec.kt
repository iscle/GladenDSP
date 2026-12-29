package com.github.iscle.gladendsp.data.protocol.codec

import com.github.iscle.gladendsp.data.protocol.Frame
import com.github.iscle.gladendsp.data.protocol.Opcodes
import com.github.iscle.gladendsp.data.protocol.StatusByte
import com.github.iscle.gladendsp.domain.model.PresetSlot

/**
 * Opcode 0x50 / 0xD0 — preset switch.
 *
 * The target preset is encoded in the status byte's low two bits AND duplicated
 * into the payload. Payload byte 0 = `presetNumber | (mute ? 0x80 : 0)`
 * — PC's `ByteCalculationHelper.SetFlag(presetNumber, 7, enableMute)`.
 */
object PresetChangeCodec {

    fun encodeWrite(target: PresetSlot, mute: Boolean): Frame {
        val presetBits = target.ordinal and 0x03
        val muteBit = if (mute) 0x80 else 0x00
        return Frame(
            cmd = Opcodes.PRESET_CHANGE_TX,
            port = 0,
            status = StatusByte(target),
            payload = byteArrayOf((presetBits or muteBit).toByte()),
        )
    }
}
