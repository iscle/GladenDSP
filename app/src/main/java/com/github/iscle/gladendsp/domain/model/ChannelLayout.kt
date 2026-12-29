package com.github.iscle.gladendsp.domain.model

/**
 * How the processor groups its channels. Outputs are tuned in stereo pairs
 * (1+2, 3+4, 5+6, 7+8); a fifth "pair" holds the mono input equalizer.
 *
 * Slot counts are fixed in the firmware and identical on every [DspModel].
 */
object ChannelLayout {
    const val OUTPUT_COUNT = 8
    const val OUTPUT_PAIR_COUNT = 4
    const val INPUT_EQ_PAIR = 4
    const val EQ_PAIR_COUNT = 5

    fun pairOf(channel: Int): Int = channel / 2
    fun sideOf(channel: Int): Int = channel % 2

    /** Crossover sections available to each channel of [pair]. */
    fun filterSlots(pair: Int): Int = if (pair < 2) 5 else 4

    /** Equalizer bands available to each channel of [pair]. */
    fun eqBands(pair: Int): Int = when (pair) {
        0 -> 30
        1 -> 25
        else -> 9
    }

    /** The input equalizer is mono; every output pair has two channels. */
    fun sides(pair: Int): IntRange = if (pair == INPUT_EQ_PAIR) 0..0 else 0..1
}
