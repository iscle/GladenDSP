package com.github.iscle.gladendsp.data.protocol.codec

import com.github.iscle.gladendsp.data.protocol.Frame
import com.github.iscle.gladendsp.data.protocol.Opcodes
import com.github.iscle.gladendsp.data.protocol.StatusByte
import com.github.iscle.gladendsp.domain.model.PresetSlot

/**
 * Opcode 0x41 / 0xC1 — mixer volume-adaption on/off.
 *
 * Payload: 1 byte (0 = off, 1 = on). The PC source sends this with `port = 1`.
 */
object VolumeAdaptionCodec {

    fun encodeWrite(preset: PresetSlot, enabled: Boolean): Frame =
        Frame(
            cmd = Opcodes.VOLUME_ADAPTION_TX,
            port = 1,
            status = StatusByte(preset),
            payload = byteArrayOf(if (enabled) 1.toByte() else 0.toByte()),
        )

    fun decodeAck(reply: Frame): Result<Unit> {
        if (reply.cmd != Opcodes.VOLUME_ADAPTION_RX) {
            return Result.failure(
                IllegalArgumentException(
                    "expected 0xC1, got 0x${
                        reply.cmd.toUByte().toString(16)
                    }"
                )
            )
        }
        if (reply.payload.isNotEmpty() && (reply.payload[0].toInt() and 0xFF) != 0) {
            return Result.failure(
                IllegalStateException(
                    "device error 0x${
                        reply.payload[0].toUByte().toString(16)
                    }"
                )
            )
        }
        return Result.success(Unit)
    }
}
