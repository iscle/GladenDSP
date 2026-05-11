package com.github.iscle.gladendsp.data.protocol.codec

import com.github.iscle.gladendsp.data.protocol.Frame
import com.github.iscle.gladendsp.data.protocol.Opcodes
import com.github.iscle.gladendsp.data.protocol.StatusByte
import com.github.iscle.gladendsp.domain.model.PresetSlot

/**
 * Opcode 0x44 / 0xC4 — restore factory defaults for the given preset.
 *
 * Wire format from the PC source: `[07][44][01][status][FF][0D][csum]`. The
 * device responds 0xC4 after committing the EEPROM write — which can take
 * a couple of seconds, so callers should use a longer timeout (2.5 s in the
 * Windows source).
 */
object FactoryDefaultsCodec {

    fun encodeWrite(preset: PresetSlot): Frame =
        Frame(
            cmd = Opcodes.FACTORY_DEFAULTS_TX,
            port = 1,
            status = StatusByte(preset),
            payload = byteArrayOf(0xFF.toByte()),
        )

    fun decodeAck(reply: Frame): Result<Unit> {
        if (reply.cmd != Opcodes.FACTORY_DEFAULTS_RX) {
            return Result.failure(
                IllegalArgumentException(
                    "expected 0xC4, got 0x${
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
