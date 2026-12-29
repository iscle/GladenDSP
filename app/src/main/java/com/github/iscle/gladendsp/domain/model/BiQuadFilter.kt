package com.github.iscle.gladendsp.domain.model

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * A single biquad section in the DSP signal chain
 * (`Gladen.Core.DataStructs.Base.DataSingleBiQuad`).
 *
 * A slot with [enabled] = false is what the Windows app calls "Flat".
 */
@Serializable
data class BiQuadFilter(
    val enabled: Boolean = false,
    val type: FilterType = FilterType.HighPass,
    val slewRate: SlewRate = SlewRate.SR12dB,
    val frequencyHz: Int = 1_000,
    val q: Double = CrossoverAlignment.Butterworth12.q,
    val gainDb: Float = 0f,
    val qSelection: QSelection = QSelection.Butterworth,
) {
    @Serializable
    enum class FilterType { HighPass, LowPass, BandPass, Notch, HighShelf, LowShelf, EQ }

    /** Steeper slopes are built by cascading slots; one biquad never exceeds 12 dB/oct. */
    @Serializable
    enum class SlewRate { Undefined, SR6dB, SR12dB }

    @Serializable
    enum class QSelection { Undefined, Linkwitz, Bessel, Butterworth, Tschebyscheff, VariableQ }

    val isCrossover: Boolean get() = type == FilterType.HighPass || type == FilterType.LowPass
    val isShelf: Boolean get() = type == FilterType.HighShelf || type == FilterType.LowShelf

    /** The named response of a high/low-pass, or null for every other type. */
    val alignment: CrossoverAlignment?
        get() = when {
            !isCrossover -> null
            slewRate == SlewRate.SR6dB -> CrossoverAlignment.Butterworth6
            else -> CrossoverAlignment.entries.firstOrNull {
                it.qSelection == qSelection && it.slewRate == SlewRate.SR12dB
            } ?: CrossoverAlignment.VariableQ
        }

    fun withAlignment(alignment: CrossoverAlignment): BiQuadFilter = copy(
        slewRate = alignment.slewRate,
        qSelection = alignment.qSelection,
        q = if (alignment == CrossoverAlignment.VariableQ) q.coerceIn(Q_RANGE) else alignment.q,
    )

    /** Notches are described by bandwidth; the device stores the equivalent Q. */
    val bandwidthHz: Int get() = if (q <= 0.0) 0 else (frequencyHz / q).roundToInt()

    fun withBandwidth(bandwidthHz: Int): BiQuadFilter = copy(
        q = (Math.round(frequencyHz.toDouble() / bandwidthHz.coerceAtLeast(1) * 1000.0) / 1000.0)
            .coerceIn(NOTCH_Q_RANGE),
    )

    /** This filter with every parameter inside the range the device accepts. */
    fun coerced(): BiQuadFilter = copy(
        frequencyHz = frequencyHz.coerceIn(FREQUENCY_RANGE),
        q = q.coerceIn(if (type == FilterType.Notch) NOTCH_Q_RANGE else Q_RANGE),
        gainDb = gainDb.coerceIn(GAIN_RANGE),
    )

    companion object {
        val FREQUENCY_RANGE = 10..20_000
        val Q_RANGE = 0.5..40.0
        val GAIN_RANGE = -12f..12f
        val NOTCH_BANDWIDTH_RANGE = 1..500

        /** Q range the fixed-point coefficients can still represent for a notch. */
        val NOTCH_Q_RANGE = 0.5..120.0
        private const val DEFAULT_NOTCH_BANDWIDTH_HZ = 50

        /** A freshly added filter, with the starting point the Windows app offers for [type]. */
        fun of(type: FilterType): BiQuadFilter = when (type) {
            FilterType.HighPass -> BiQuadFilter(true, type, frequencyHz = 6_300)
            FilterType.LowPass -> BiQuadFilter(true, type, frequencyHz = 120)
            FilterType.Notch -> BiQuadFilter(
                enabled = true,
                type = type,
                slewRate = SlewRate.Undefined,
                qSelection = QSelection.Undefined,
            ).withBandwidth(DEFAULT_NOTCH_BANDWIDTH_HZ)
            else -> BiQuadFilter(
                enabled = true,
                type = type,
                slewRate = SlewRate.Undefined,
                q = sqrt(0.5),
                qSelection = QSelection.Undefined,
            )
        }
    }
}

/** The high/low-pass responses of the Windows app, with the exact Q it sends. */
enum class CrossoverAlignment(
    val label: String,
    val slewRate: BiQuadFilter.SlewRate,
    val qSelection: BiQuadFilter.QSelection,
    val q: Double,
) {
    LinkwitzRiley12("Linkwitz-Riley 12 dB", BiQuadFilter.SlewRate.SR12dB, BiQuadFilter.QSelection.Linkwitz, 0.5),
    Bessel12("Bessel 12 dB", BiQuadFilter.SlewRate.SR12dB, BiQuadFilter.QSelection.Bessel, sqrt(1.0 / 3.0)),
    Butterworth6("Butterworth 6 dB", BiQuadFilter.SlewRate.SR6dB, BiQuadFilter.QSelection.Butterworth, sqrt(0.5)),
    Butterworth12("Butterworth 12 dB", BiQuadFilter.SlewRate.SR12dB, BiQuadFilter.QSelection.Butterworth, sqrt(0.5)),
    Chebyshev12("Chebyshev 12 dB", BiQuadFilter.SlewRate.SR12dB, BiQuadFilter.QSelection.Tschebyscheff, 1.0),
    VariableQ("Variable Q 12 dB", BiQuadFilter.SlewRate.SR12dB, BiQuadFilter.QSelection.VariableQ, 1.0),
}
