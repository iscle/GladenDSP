package com.github.iscle.gladendsp.domain.model

import kotlinx.serialization.Serializable

/** A parametric equalizer band (`Gladen.Core.DataStructs.Base.DataSingleEQ`). */
@Serializable
data class EqBand(
    val enabled: Boolean = true,
    val frequencyHz: Int = 1_000,
    val q: Double = DEFAULT_Q,
    val gainDb: Float = 0f,
) {
    /** On the wire an equalizer band is an ordinary biquad of type EQ. */
    fun toBiQuad(): BiQuadFilter = BiQuadFilter(
        enabled = enabled,
        type = BiQuadFilter.FilterType.EQ,
        slewRate = BiQuadFilter.SlewRate.Undefined,
        frequencyHz = frequencyHz,
        q = q,
        gainDb = gainDb,
        qSelection = BiQuadFilter.QSelection.VariableQ,
    )

    fun coerced(): EqBand = copy(
        frequencyHz = frequencyHz.coerceIn(BiQuadFilter.FREQUENCY_RANGE),
        q = q.coerceIn(BiQuadFilter.Q_RANGE),
        gainDb = gainDb.coerceIn(BiQuadFilter.GAIN_RANGE),
    )

    companion object {
        const val DEFAULT_Q = 4.0
    }
}

/**
 * Centre-frequency layouts for the nine-band equalizers. [Fullrange] spreads the
 * bands an octave apart; the others put them a third of an octave apart in the
 * range the speaker covers.
 */
enum class EqRange(val label: String, private val firstThirdOctave: Int?) {
    Fullrange("Fullrange", null),
    Woofer("Woofer", 3),
    Midrange("Midrange", 12),
    Tweeter("Tweeter", 21);

    /** Default centre frequencies for the bands of [pair]. */
    fun frequencies(pair: Int): List<Int> = when {
        pair == 0 -> THIRD_OCTAVES
        pair == 1 -> THIRD_OCTAVES.subList(3, 28)
        firstThirdOctave == null -> OCTAVES
        else -> THIRD_OCTAVES.subList(firstThirdOctave, firstThirdOctave + OCTAVES.size)
    }

    private companion object {
        val THIRD_OCTAVES = listOf(
            25, 31, 40, 50, 63, 80, 100, 125, 160, 200,
            250, 315, 400, 500, 630, 800, 1000, 1250, 1600, 2000,
            2500, 3150, 4000, 5000, 6300, 8000, 10000, 12500, 16000, 20000,
        )
        val OCTAVES = listOf(50, 100, 200, 400, 800, 1600, 3200, 6400, 12800)
    }
}
