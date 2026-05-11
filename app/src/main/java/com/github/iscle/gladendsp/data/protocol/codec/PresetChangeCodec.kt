package com.github.iscle.gladendsp.data.protocol.codec

import com.github.iscle.gladendsp.data.protocol.Frame
import com.github.iscle.gladendsp.data.protocol.Opcodes
import com.github.iscle.gladendsp.data.protocol.StatusByte
import com.github.iscle.gladendsp.domain.model.PresetSlot

/**
 * Opcode 0x50 / 0xD0 — preset switch.
 *
 * The target preset is encoded in the status byte's low two bits AND duplicated
 * into the payload. Payload byte 0 = `presetNumber | (muteDuringTransition ? 0x80 : 0)`
 * — PC's `ByteCalculationHelper.SetFlag(presetNumber, 7, enableMute)`.
 */
object PresetChangeCodec {

    fun encodeWrite(target: PresetSlot, muteDuringTransition: Boolean): Frame {
        val presetBits = target.ordinal and 0x03
        val muteBit = if (muteDuringTransition) 0x80 else 0x00
        return Frame(
            cmd = Opcodes.PRESET_CHANGE_TX,
            port = 0,
            status = StatusByte(target),
            payload = byteArrayOf((presetBits or muteBit).toByte()),
        )
    }

    fun decodeAck(reply: Frame): Result<PresetSlot> {
        if (reply.cmd != Opcodes.PRESET_CHANGE_RX) {
            return Result.failure(
                IllegalArgumentException(
                    "expected 0xD0, got 0x${
                        reply.cmd.toUByte().toString(16)
                    }"
                )
            )
        }
        if (reply.payload.isEmpty()) {
            return Result.failure(IllegalStateException("empty payload"))
        }
        val errCode = reply.payload[0].toInt() and 0xFF
        if (errCode != 0) {
            return Result.failure(IllegalStateException("device error 0x${errCode.toString(16)}"))
        }
        return Result.success(reply.status.preset())
    }
}
