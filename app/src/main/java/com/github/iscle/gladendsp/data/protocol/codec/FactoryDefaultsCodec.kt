package com.github.iscle.gladendsp.data.protocol.codec

import com.github.iscle.gladendsp.data.protocol.Frame
import com.github.iscle.gladendsp.data.protocol.Opcodes
import com.github.iscle.gladendsp.data.protocol.StatusByte
import com.github.iscle.gladendsp.domain.model.PresetSlot

/**
 * Opcode 0x44 / 0xC4: resets what the wired remote control has adjusted (level,
 * balance, fader, sub level) and the headroom of the addressed preset.
 *
 * Despite its name in the Windows source this does **not** restore the tuning:
 * filters, EQ, delays and routing stay as they are. The device answers only after
 * committing to EEPROM, which takes up to 2.5 s.
 */
object FactoryDefaultsCodec {

    fun encodeWrite(preset: PresetSlot): Frame =
        Frame(
            cmd = Opcodes.FACTORY_DEFAULTS_TX,
            port = 1,
            status = StatusByte(preset),
            payload = byteArrayOf(0xFF.toByte()),
        )
}
