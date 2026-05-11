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
        require(ident.size == IDENT_LEN) { "${model.identTx} must be exactly $IDENT_LEN ASCII chars" }
        return Frame(
            cmd = Opcodes.IDENTIFICATION_TX,
            port = 0,
            status = StatusByte.ZERO,
            payload = ident,
        )
    }

    sealed interface DecodedReply {
        data class Ok(val deviceInfo: DeviceInfo) : DecodedReply
        data class MismatchedIdent(val received: String) : DecodedReply
        data class Malformed(val reason: String) : DecodedReply
    }

    /**
     * Decode the 9-byte payload of a 0x81 reply against the expected model.
     * Returns a typed result rather than throwing — the connection layer
     * iterates over [DspModel.ALL] looking for a matching response.
     */
    fun decodeReply(reply: Frame, expected: DspModel): DecodedReply {
        if (reply.cmd != Opcodes.IDENTIFICATION_RX) {
            return DecodedReply.Malformed("unexpected opcode 0x${reply.cmd.toUByte().toString(16)}")
        }
        if (reply.payload.size < IDENT_LEN + 2) {
            return DecodedReply.Malformed("payload too short: ${reply.payload.size}")
        }
        val ident = reply.payload.copyOfRange(0, IDENT_LEN).toString(Charsets.US_ASCII)
        if (ident != expected.identRx) {
            return DecodedReply.MismatchedIdent(ident)
        }

        val fwByte = reply.payload[IDENT_LEN].toInt() and 0xFF
        val firmwareVersion = (fwByte ushr 4) + ((fwByte and 0x0F) / 10.0)

        val sfByte = reply.payload[IDENT_LEN + 1].toInt() and 0xFF
        val sampleRateHz = SampleRate.fromWireByte(sfByte).hz
        val is8V = (sfByte and 0x80) != 0
        val effectiveModel =
            if (is8V && expected is DspModel.Mode6to8) DspModel.Mode6to8V8 else expected

        return DecodedReply.Ok(
            DeviceInfo(
                model = effectiveModel,
                firmwareVersion = firmwareVersion,
                sampleRateHz = sampleRateHz,
                is8VVersion = is8V,
            ),
        )
    }

    const val IDENT_LEN = 4
}
