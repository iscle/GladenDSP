package com.github.iscle.gladendsp.data.protocol.codec

import com.github.iscle.gladendsp.data.protocol.Checksum
import com.github.iscle.gladendsp.data.protocol.Frame
import com.github.iscle.gladendsp.data.protocol.Opcodes
import com.github.iscle.gladendsp.data.protocol.StatusByte
import com.github.iscle.gladendsp.domain.model.PresetSlot

/**
 * Opcode 0x6D / 0xED, port 5: the PIN that protects the device.
 *
 * The payload is four digit **values** (0 to 9, not ASCII) and their CRC-8,
 * padded to 16 bytes. A wrong CRC means "no PIN", so clearing it writes 0xFF
 * digits with a zero CRC. Enforcing the PIN is left to the software: the device
 * itself answers every request.
 */
object PinCodec {

    fun encodeRead(preset: PresetSlot): Frame =
        Frame(Opcodes.MIXER_TX, PORT, StatusByte(preset).asReadRequest())

    fun encodeWrite(preset: PresetSlot, pin: String?): Frame {
        val payload = ByteArray(PAYLOAD_BYTES)
        if (pin == null) {
            payload.fill(0xFF.toByte(), toIndex = DIGITS)
        } else {
            require(isValid(pin)) { "A PIN has $DIGITS digits" }
            for (i in 0 until DIGITS) payload[i] = pin[i].digitToInt().toByte()
            payload[DIGITS] = Checksum.crc8(payload.copyOf(DIGITS))
        }
        return Frame(Opcodes.MIXER_TX, PORT, StatusByte(preset), payload)
    }

    fun decode(reply: Frame): String? {
        val digits = reply.payload.copyOf(DIGITS)
        if (reply.payload.size <= DIGITS || reply.payload[DIGITS] != Checksum.crc8(digits)) return null
        return digits.joinToString("") { it.toString() }.takeIf(::isValid)
    }

    fun isValid(pin: String): Boolean = pin.length == DIGITS && pin.all { it in '0'..'9' }

    const val PORT: Byte = 5
    const val DIGITS = 4
    private const val PAYLOAD_BYTES = 16
}
