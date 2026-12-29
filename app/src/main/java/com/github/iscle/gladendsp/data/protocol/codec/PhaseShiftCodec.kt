package com.github.iscle.gladendsp.data.protocol.codec

import com.github.iscle.gladendsp.data.protocol.Frame
import com.github.iscle.gladendsp.data.protocol.Opcodes
import com.github.iscle.gladendsp.data.protocol.StatusByte
import com.github.iscle.gladendsp.domain.model.PhaseSettings
import com.github.iscle.gladendsp.domain.model.PresetSlot

/**
 * Opcode 0x70 / 0xF0 — per-channel phase inversion.
 *
 * Payload: 1 byte bitmask (bit N = channel N inverted).
 */
object PhaseShiftCodec {

    fun encodeWrite(preset: PresetSlot, phase: PhaseSettings): Frame =
        Frame(
            cmd = Opcodes.PHASE_SHIFT_TX,
            port = 1,
            status = StatusByte(preset),
            payload = byteArrayOf((phase.invertMask and 0xFF).toByte()),
        )

    fun encodeRead(preset: PresetSlot): Frame =
        Frame(
            cmd = Opcodes.PHASE_SHIFT_TX,
            port = 1,
            status = StatusByte(preset).asReadRequest(),
            // Unlike every other read, the Windows app keeps the value byte here.
            payload = byteArrayOf(0),
        )

    fun decodeRead(reply: Frame): PhaseSettings? {
        if (reply.payload.isEmpty()) return null
        return PhaseSettings(invertMask = reply.payload[0].toInt() and 0xFF)
    }

    const val REPLY_LENGTH = 7
}
