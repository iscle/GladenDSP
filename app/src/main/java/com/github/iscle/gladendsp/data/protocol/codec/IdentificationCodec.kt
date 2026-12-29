package com.github.iscle.gladendsp.data.protocol.codec

import com.github.iscle.gladendsp.data.protocol.Frame
import com.github.iscle.gladendsp.data.protocol.Opcodes
import com.github.iscle.gladendsp.data.protocol.SampleRate
import com.github.iscle.gladendsp.data.protocol.StatusByte
import com.github.iscle.gladendsp.domain.model.DeviceInfo
import com.github.iscle.gladendsp.domain.model.DspModel

/**
 * Opcode 0x80 / 0x81 — device handshake.
 *
 * Encodes the 4-byte model identification as the payload and decodes the
 * reply into a [DeviceInfo] (firmware version + sample rate + 8V flag).
 *
 * Decoded sample-rate byte layout (from `SerialCom.HandleReceivedData4Identification`):
 *   bits [6:0]   sample-frequency enum — see [SampleRate.fromWireByte]
 *   bit 7 (0x80) "8V version" flag (orthogonal to the model — Mode6to8 may
 *                 also report this flag, in which case it's really 6to8V8)
 *
 * The firmware byte is split into nibbles: `major = high; minor = low / 10`.
 */
object IdentificationCodec {

    fun encodeRequest(model: DspModel): Frame {
        val ident = model.identTx.toByteArray(Charsets.US_ASCII)
        // Most models use a 4-byte tag, but D26 deliberately ships a 3-byte
        // request "D2T" and waits for a 4-byte "D2-6" reply (see
        // `GetIdentificationBytes` in the PC `SerialCom.cs`, lines 1523-1530).
        // We accept either length so the handshake loop can probe both layouts.
        require(ident.size in IDENT_TX_MIN..IDENT_TX_MAX) {
            "${model.identTx} must be $IDENT_TX_MIN..$IDENT_TX_MAX ASCII chars (got ${ident.size})"
        }
        return Frame(
            cmd = Opcodes.IDENTIFICATION_TX,
            port = 0,
            status = StatusByte.ZERO,
            payload = ident,
        )
    }

    /** Describes the device that answered, or null for a tag no supported model uses. */
    fun decodeReply(reply: Frame): DeviceInfo? {
        if (reply.payload.size < IDENT_LEN + 2) return null
        val ident = reply.payload.copyOfRange(0, IDENT_LEN).toString(Charsets.US_ASCII)
        val firmware = reply.payload[IDENT_LEN].toInt() and 0xFF
        val output = reply.payload[IDENT_LEN + 1].toInt() and 0xFF
        val model = DspModel.fromIdent(ident, is8V = (output and FLAG_8V) != 0) ?: return null
        return DeviceInfo(
            model = model,
            firmwareVersion = (firmware ushr 4) + (firmware and 0x0F) / 10.0,
            sampleRateHz = SampleRate.fromWireByte(output).hz,
            activePreset = reply.status.preset(),
            volumeAdaption = reply.status.isMixerVolume(),
        )
    }

    const val REPLY_LENGTH = 12
    private const val FLAG_8V = 0x80

    /** Length of the 4-byte reply identifier (decoder always expects 4 bytes). */
    const val IDENT_LEN = 4

    /** Allowed length range for the request identifier; D26 ships a 3-byte tag. */
    const val IDENT_TX_MIN = 3
    const val IDENT_TX_MAX = 4
}
