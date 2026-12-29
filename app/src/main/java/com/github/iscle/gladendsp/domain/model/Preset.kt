package com.github.iscle.gladendsp.domain.model

import kotlinx.serialization.Serializable

/**
 * Everything one [PresetSlot] stores on the device
 * (`Gladen.Six2Eight.DataStructs.DataSettingsOverview`).
 *
 * The layout is the same for every [DspModel]; the UI hides the parts a model
 * cannot use.
 */
@Serializable
data class Preset(
    val timeDelay: TimeDelaySettings = TimeDelaySettings(),
    val levels: LevelSettings = LevelSettings(),
    val phase: PhaseSettings = PhaseSettings(),
    val filters: FilterBank = FilterBank(),
    val eqs: EqBank = EqBank(),
    val mixer: MixerSettings = MixerSettings(),
) {
    /** Crossover sections: [ChannelLayout.filterSlots] per channel, by output pair. */
    @Serializable
    data class FilterBank(val pairs: List<FilterPair> = List(ChannelLayout.OUTPUT_PAIR_COUNT, ::emptyPair)) {
        @Serializable
        data class FilterPair(val channelA: List<BiQuadFilter>, val channelB: List<BiQuadFilter>)

        private companion object {
            fun emptyPair(pair: Int): FilterPair {
                val slots = List(ChannelLayout.filterSlots(pair)) { BiQuadFilter() }
                return FilterPair(slots, slots)
            }
        }
    }

    /** Equalizer bands: [ChannelLayout.eqBands] per channel; the last pair is the input equalizer. */
    @Serializable
    data class EqBank(val pairs: List<EqPair> = List(ChannelLayout.EQ_PAIR_COUNT, ::flatPair)) {
        @Serializable
        data class EqPair(val channelA: List<EqBand>, val channelB: List<EqBand>)

        private companion object {
            fun flatPair(pair: Int): EqPair {
                val bands = EqRange.Fullrange.frequencies(pair).map { EqBand(frequencyHz = it) }
                return EqPair(bands, bands)
            }
        }
    }

    fun filters(pair: Int, side: Int): List<BiQuadFilter> =
        filters.pairs[pair].let { if (side == 0) it.channelA else it.channelB }

    fun eq(pair: Int, side: Int): List<EqBand> =
        eqs.pairs[pair].let { if (side == 0) it.channelA else it.channelB }

    /** Rewrites the filters of the given [sides] of [pair]. */
    fun editFilters(
        pair: Int,
        sides: Iterable<Int>,
        transform: (List<BiQuadFilter>) -> List<BiQuadFilter>,
    ): Preset {
        val edited = filters.pairs[pair].let {
            FilterBank.FilterPair(
                channelA = if (0 in sides) transform(it.channelA) else it.channelA,
                channelB = if (1 in sides) transform(it.channelB) else it.channelB,
            )
        }
        return copy(filters = FilterBank(filters.pairs.toMutableList().also { it[pair] = edited }))
    }

    /**
     * Rewrites the equalizer bands of the given [sides] of [pair]. The input
     * equalizer is mono, so an edit always lands on both of its sides.
     */
    fun editEq(
        pair: Int,
        sides: Iterable<Int>,
        transform: (List<EqBand>) -> List<EqBand>,
    ): Preset {
        val edited = eqs.pairs[pair].let {
            if (pair == ChannelLayout.INPUT_EQ_PAIR) {
                val bands = transform(it.channelA)
                EqBank.EqPair(bands, bands)
            } else {
                EqBank.EqPair(
                    channelA = if (0 in sides) transform(it.channelA) else it.channelA,
                    channelB = if (1 in sides) transform(it.channelB) else it.channelB,
                )
            }
        }
        return copy(eqs = EqBank(eqs.pairs.toMutableList().also { it[pair] = edited }))
    }

    /**
     * Brings data from older app versions or hand-edited files into the shape and
     * ranges the device accepts. Older versions stored 5 filters and 30 bands for
     * every channel, whether or not the device had them.
     */
    fun normalized(): Preset {
        val blank = Preset()
        return copy(
            timeDelay = TimeDelaySettings(
                IntArray(ChannelLayout.OUTPUT_COUNT) {
                    timeDelay.unitsPerChannel[it].coerceIn(TimeDelaySettings.UNIT_RANGE)
                },
            ),
            levels = LevelSettings(
                IntArray(ChannelLayout.OUTPUT_COUNT) { levels.rawLevels[it].coerceIn(LevelSettings.RAW_RANGE) },
                levels.mutes,
            ),
            filters = FilterBank(
                blank.filters.pairs.mapIndexed { pair, fallback ->
                    val stored = filters.pairs.getOrNull(pair)
                    FilterBank.FilterPair(
                        fallback.channelA.withStored(stored?.channelA).map { it.coerced() },
                        fallback.channelB.withStored(stored?.channelB).map { it.coerced() },
                    )
                },
            ),
            eqs = EqBank(
                blank.eqs.pairs.mapIndexed { pair, fallback ->
                    val stored = eqs.pairs.getOrNull(pair)
                    EqBank.EqPair(
                        fallback.channelA.withStored(stored?.channelA).map { it.coerced() },
                        fallback.channelB.withStored(stored?.channelB).map { it.coerced() },
                    )
                },
            ),
            mixer = mixer.copy(
                offDelaySteps = mixer.offDelaySteps.coerceIn(MixerSettings.OFF_DELAY_RANGE),
                inputs = mixer.inputs.mapIndexed { i, input ->
                    input.copy(
                        matrix = IntArray(MixerSettings.MATRIX_CELLS) {
                            input.matrix[it].coerceIn(MixerSettings.PERCENT_RANGE)
                        },
                        threshold = input.threshold.coerceIn(MixerSettings.THRESHOLD_RANGE),
                        enabled = input.enabled || i == MixerSource.Main.ordinal,
                    )
                },
            ),
        )
    }

    companion object {
        fun defaultsFor(model: DspModel): Preset = Preset(
            levels = LevelSettings(IntArray(ChannelLayout.OUTPUT_COUNT, model::defaultLevelRaw)),
        )

        private fun <T> List<T>.withStored(stored: List<T>?): List<T> =
            mapIndexed { i, fallback -> stored?.getOrNull(i) ?: fallback }
    }
}
