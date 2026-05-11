package com.github.iscle.gladendsp.domain.model

import kotlinx.serialization.Serializable

/**
 * A single biquad section in the DSP signal chain.
 *
 * Ports `Gladen.Core.DataStructs.Base.DataSingleBiQuad`. The fixed-point
 * coefficient math lives in the protocol layer's BiQuadCalculator —
 * this is just the user-facing description.
 */
@Serializable
data class BiQuadFilter(
    val enabled: Boolean = false,
    val type: FilterType = FilterType.HighPass,
    val slewRate: SlewRate = SlewRate.SR12dB,
    val frequencyHz: Int = 1_000,
    val q: Double = 0.707,
    val gainDb: Float = 0f,
    val qSelection: QSelection = QSelection.Undefined,
) {
    /**
     * The seven supported biquad shapes — there is no "None" because the
     * `enabled` flag already represents "off". Disabling a slot keeps the
     * existing type so re-enabling later restores the same filter.
     */
    @Serializable
    enum class FilterType { HighPass, LowPass, BandPass, Notch, HighShelf, LowShelf, EQ }

    @Serializable
    enum class SlewRate(val dbPerOctave: Int) {
        Undefined(0), SR6dB(6), SR12dB(12), SR18dB(18), SR24dB(24),
    }

    @Serializable
    enum class QSelection { Undefined, Linkwitz, Bessel, Butterworth, Tschebyscheff, VariableQ }
}
