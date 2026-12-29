package com.github.iscle.gladendsp.data.protocol.codec

import com.github.iscle.gladendsp.data.protocol.Frame
import com.github.iscle.gladendsp.data.protocol.Opcodes
import com.github.iscle.gladendsp.data.protocol.StatusByte
import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.CrossoverAlignment
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.repository.UninitializedDeviceException

/**
 * Opcode 0x62 / 0xE2: one filter section, used for crossovers and equalizer bands.
 * `port` is the section's [FilterComponentIndex].
 *
 * A write carries the coefficients the signal path runs on, followed by nine bytes
 * with the parameters behind them (type and on flag, slew rate, Q selection,
 * frequency, Q, gain). A read returns only the parameters, plus three bytes of
 * padding the Windows app ignores.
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
        return Frame(
            cmd = Opcodes.FILTER_TX,
            port = componentIndex.toByte(),
            status = StatusByte(preset),
            payload = BiQuadEncoder.encodeCoefficients(filter, sampleRateHz) + encodeRealValues(filter),
        )
    }

    private fun encodeRealValues(filter: BiQuadFilter): ByteArray {
        // A notch may have a Q the 6.10 format cannot hold; the device stores Q/1000.
        val q = if (filter.type == BiQuadFilter.FilterType.Notch) filter.q / NOTCH_Q_SCALE else filter.q
        return byteArrayOf(
            (filter.type.wireOrdinal() or (if (filter.enabled) 0x80 else 0)).toByte(),
            filter.slewRate.wireOrdinal().toByte(),
            filter.qSelection.wireOrdinal().toByte(),
            (filter.frequencyHz shr 8).toByte(),
            filter.frequencyHz.toByte(),
        ) + BiQuadEncoder.encode6p10(q) + BiQuadEncoder.encode6p10(filter.gainDb.toDouble())
    }

    fun encodeRead(preset: PresetSlot, componentIndex: Int): Frame =
        Frame(
            cmd = Opcodes.FILTER_TX,
            port = componentIndex.toByte(),
            status = StatusByte(preset).asReadRequest(),
            payload = ByteArray(0),
        )

    /**
     * Decodes the parameters of a section. The Windows app turns a filter off by
     * wiping its slot, so an off slot without a usable type reads as a blank one.
     */
    fun decodeReply(reply: Frame): BiQuadFilter? {
        val data = reply.payload
        if (data.size < REAL_VALUES_BYTES) return null
        if (data.take(REAL_VALUES_BYTES).all { it == ERASED }) throw UninitializedDeviceException()

        val typeByte = data[0].toInt() and 0xFF
        val enabled = (typeByte and 0x80) != 0
        val type = BiQuadFilter.FilterType.entries.getOrNull(TYPES.indexOf(typeByte and 0x7F))
        val frequency = ((data[3].toInt() and 0xFF) shl 8) or (data[4].toInt() and 0xFF)
        if (!enabled && (type == null || frequency == 0)) return BiQuadFilter()
        if (type == null) return null

        val storedQ = BiQuadEncoder.decode6p10(data[5], data[6], signed = false)
        return BiQuadFilter(
            enabled = enabled,
            type = type,
            slewRate = when (data[1].toInt()) {
                0 -> BiQuadFilter.SlewRate.SR6dB
                // The Windows app also defines 18 and 24 dB but calculates them as 12.
                1, 2, 3 -> BiQuadFilter.SlewRate.SR12dB
                else -> BiQuadFilter.SlewRate.Undefined
            },
            frequencyHz = frequency,
            q = if (type == BiQuadFilter.FilterType.Notch) storedQ * NOTCH_Q_SCALE else storedQ,
            gainDb = BiQuadEncoder.decode6p10(data[7], data[8], signed = true).toFloat(),
            qSelection = when (data[2].toInt()) {
                0 -> BiQuadFilter.QSelection.Linkwitz
                1 -> BiQuadFilter.QSelection.Bessel
                2 -> BiQuadFilter.QSelection.Butterworth
                3 -> BiQuadFilter.QSelection.Tschebyscheff
                4 -> BiQuadFilter.QSelection.VariableQ
                else -> BiQuadFilter.QSelection.Undefined
            },
        ).withExactQ().coerced()
    }

    /** Named alignments have an irrational Q that 1/1024 steps only approximate. */
    private fun BiQuadFilter.withExactQ(): BiQuadFilter {
        val named = alignment?.takeIf { it != CrossoverAlignment.VariableQ } ?: return this
        return withAlignment(named)
    }

    /** Wire code of each filter type, by enum ordinal. */
    private val TYPES = BiQuadFilter.FilterType.entries.map { it.wireOrdinal() }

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
        BiQuadFilter.SlewRate.Undefined -> 0xFE
    }

    private fun BiQuadFilter.QSelection.wireOrdinal(): Int = when (this) {
        BiQuadFilter.QSelection.Linkwitz -> 0
        BiQuadFilter.QSelection.Bessel -> 1
        BiQuadFilter.QSelection.Butterworth -> 2
        BiQuadFilter.QSelection.Tschebyscheff -> 3
        BiQuadFilter.QSelection.VariableQ -> 4
        BiQuadFilter.QSelection.Undefined -> 0xFF
    }

    private const val REAL_VALUES_BYTES = 9

    /** Nine bytes of parameters plus three of padding the Windows app ignores. */
    const val REPLY_LENGTH = 18
    private const val NOTCH_Q_SCALE = 1000.0
    private const val ERASED: Byte = 0xFF.toByte()
}
