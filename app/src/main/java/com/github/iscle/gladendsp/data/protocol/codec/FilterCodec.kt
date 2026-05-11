package com.github.iscle.gladendsp.data.protocol.codec

import com.github.iscle.gladendsp.data.protocol.Frame
import com.github.iscle.gladendsp.data.protocol.Opcodes
import com.github.iscle.gladendsp.data.protocol.StatusByte
import com.github.iscle.gladendsp.data.protocol.biquad.BiQuadCalculator
import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.PresetSlot

/**
 * Opcode 0x62 / 0xE2 — per-section biquad filter (used for both crossovers and EQ bands).
 *
 * The PC source (`SerialCom.SendFilter` + `DataExchanger.SendSingleFilter`) always sends
 * a write as a 29-byte payload: **20 bytes of fixed-point coefficients** (B0, B1, B2,
 * A1, A2 packed as 5.23 big-endian) followed by **9 bytes of the "real values" form**
 * (`type|enabled, slew, qSel, freq_hi, freq_lo, q_hi, q_lo, gain_hi, gain_lo`).
 *
 * Reads request a 12-byte payload reply; only the first 9 bytes (the real-values form)
 * carry data — the trailing 3 are firmware bookkeeping the PC source ignores.
 *
 * `port` is the *component index* — see `DataExchanger.GetComponentNumber4Filter` and
 * `GetComponentNumber4EQ` for the mapping from `(preset, channelPair, pairSelection,
 * filterIndex)` to wire index.
 */
object FilterCodec {

    /**
     * Encode a filter write: 20-byte coefficient block + 9-byte real-values block.
     * Sample rate is needed because the coefficient computation depends on it.
     */
    fun encodeWrite(
        preset: PresetSlot,
        componentIndex: Int,
        filter: BiQuadFilter,
        sampleRateHz: Double,
    ): Frame {
        val calc = BiQuadCalculator(sampleRateHz)
        val coefficients = calc.encodeBiQuad(
            type = BiQuadCalculator.resolveCalculatorType(filter.type, filter.slewRate),
            gainDb = filter.gainDb,
            frequencyHz = filter.frequencyHz.toDouble(),
            q = filter.q,
            enabled = filter.enabled,
        )
        val realValues = calc.encodeRealValues(
            filterTypeOrdinal = filter.type.wireOrdinal(),
            enabled = filter.enabled,
            slewRateOrdinal = filter.slewRate.wireOrdinal(),
            qSelectionOrdinal = filter.qSelection.wireOrdinal(),
            frequencyHz = filter.frequencyHz,
            q = filter.q,
            gainDb = filter.gainDb,
        )
        val payload = ByteArray(WRITE_PAYLOAD_BYTES)
        System.arraycopy(coefficients, 0, payload, 0, COEFFICIENT_BYTES)
        System.arraycopy(realValues, 0, payload, COEFFICIENT_BYTES, REAL_VALUES_BYTES)
        return Frame(
            cmd = Opcodes.FILTER_TX,
            port = componentIndex.toByte(),
            status = StatusByte(preset),
            payload = payload,
        )
    }

    fun encodeRead(preset: PresetSlot, componentIndex: Int): Frame =
        Frame(
            cmd = Opcodes.FILTER_TX,
            port = componentIndex.toByte(),
            status = StatusByte(preset).withReadRequest(true),
            payload = ByteArray(0),
        )

    /**
     * Decode the read-reply payload — only the first 9 bytes (real-values form) are
     * meaningful; the remaining 3 bytes are firmware-internal padding.
     */
    fun decodeReply(reply: Frame): BiQuadFilter? {
        if (reply.cmd != Opcodes.FILTER_RX) return null
        if (reply.payload.size < REAL_VALUES_BYTES) return null
        val data = reply.payload
        val typeByte = data[0].toInt() and 0xFF
        val enabled = (typeByte and 0x80) != 0
        val type = when (typeByte and 0x7F) {
            0 -> BiQuadFilter.FilterType.HighPass
            1 -> BiQuadFilter.FilterType.LowPass
            2 -> BiQuadFilter.FilterType.BandPass
            3 -> BiQuadFilter.FilterType.Notch
            4 -> BiQuadFilter.FilterType.HighShelf
            5 -> BiQuadFilter.FilterType.LowShelf
            6 -> BiQuadFilter.FilterType.EQ
            // The device sometimes sends an "unset" type byte (e.g. 0x7F from
            // the PC app's disabled state). Fall back to a sensible default so
            // the slot can be enabled and edited without showing an empty type.
            else -> BiQuadFilter.FilterType.HighPass
        }
        val slew = when (data[1].toInt() and 0xFF) {
            0 -> BiQuadFilter.SlewRate.SR6dB
            1 -> BiQuadFilter.SlewRate.SR12dB
            2 -> BiQuadFilter.SlewRate.SR18dB
            3 -> BiQuadFilter.SlewRate.SR24dB
            else -> BiQuadFilter.SlewRate.Undefined
        }
        val qSel = when (data[2].toInt() and 0xFF) {
            0 -> BiQuadFilter.QSelection.Linkwitz
            1 -> BiQuadFilter.QSelection.Bessel
            2 -> BiQuadFilter.QSelection.Butterworth
            3 -> BiQuadFilter.QSelection.Tschebyscheff
            4 -> BiQuadFilter.QSelection.VariableQ
            else -> BiQuadFilter.QSelection.Undefined
        }
        val freq = ((data[3].toInt() and 0xFF) shl 8) or (data[4].toInt() and 0xFF)
        // q and gain use 1.10 fixed-point; the sample rate doesn't affect decoding.
        val helper = BiQuadCalculator(48_000.0)
        val q = helper.decodeFixed1p10(byteArrayOf(data[5], data[6]), supportsNegative = false)
            .toDouble()
        val gain = helper.decodeFixed1p10(byteArrayOf(data[7], data[8]), supportsNegative = true)
        return BiQuadFilter(
            enabled = enabled,
            type = type,
            slewRate = slew,
            frequencyHz = freq,
            q = q,
            gainDb = gain,
            qSelection = qSel,
        )
    }

    private fun BiQuadFilter.FilterType.wireOrdinal(): Int = when (this) {
        BiQuadFilter.FilterType.HighPass -> 0
        BiQuadFilter.FilterType.LowPass -> 1
        BiQuadFilter.FilterType.BandPass -> 2
        BiQuadFilter.FilterType.Notch -> 3
        BiQuadFilter.FilterType.HighShelf -> 4
        BiQuadFilter.FilterType.LowShelf -> 5
        BiQuadFilter.FilterType.EQ -> 6
    }

    private fun BiQuadFilter.SlewRate.wireOrdinal(): Int = when (this) {
        BiQuadFilter.SlewRate.SR6dB -> 0
        BiQuadFilter.SlewRate.SR12dB -> 1
        BiQuadFilter.SlewRate.SR18dB -> 2
        BiQuadFilter.SlewRate.SR24dB -> 3
        BiQuadFilter.SlewRate.Undefined -> -1
    }

    private fun BiQuadFilter.QSelection.wireOrdinal(): Int = when (this) {
        BiQuadFilter.QSelection.Linkwitz -> 0
        BiQuadFilter.QSelection.Bessel -> 1
        BiQuadFilter.QSelection.Butterworth -> 2
        BiQuadFilter.QSelection.Tschebyscheff -> 3
        BiQuadFilter.QSelection.VariableQ -> 4
        BiQuadFilter.QSelection.Undefined -> -1
    }

    const val COEFFICIENT_BYTES = 20
    const val REAL_VALUES_BYTES = 9
    const val WRITE_PAYLOAD_BYTES = COEFFICIENT_BYTES + REAL_VALUES_BYTES // 29

    /** Total bytes in a read reply — payload is 12 bytes, only first 9 used. */
    const val READ_REPLY_BYTES = 12
}
