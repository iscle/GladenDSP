package com.github.iscle.gladendsp.domain.model

import kotlinx.serialization.Serializable

/**
 * The full preset state addressable on a Gladen / Mosconi DSP.
 *
 * Ports `Gladen.Six2Eight.DataStructs.DataSettingsOverview` plus the
 * embedded sections (TimeDelay, GainLevel, Filters, EQ, PhaseShift, Mixer).
 *
 * One [Preset] corresponds to one of the four [PresetSlot]s on the device.
 * The layout is identical across all [DspModel]s — feature masking
 * (which channels/sections are editable) happens in the UI based on the
 * connected model's [DspModel.Capabilities].
 */
@Serializable
data class Preset(
    val schemaVersion: Int = SCHEMA_VERSION,
    val timeDelay: TimeDelaySettings = TimeDelaySettings(),
    val levels: LevelSettings = LevelSettings(),
    val phase: PhaseSettings = PhaseSettings(),
    val filters: FilterBank = FilterBank(),
    val eqs: EqBank = EqBank(),
    val mixer: MixerSettings = MixerSettings(),
) {
    /**
     * 4 channel pairs × 5 BiQuad filter slots per pair = 20 filter sections.
     * Wire encoding numbers them by a packed "component index" derived from
     * (pair, pairSelection, filterIndex) — see FilterHelper in the PC source.
     */
    @Serializable
    data class FilterBank(
        val pairs: List<FilterPair> = List(PAIR_COUNT) { FilterPair() },
    ) {
        @Serializable
        data class FilterPair(
            val channelA: List<BiQuadFilter> = List(FILTERS_PER_PAIR) { BiQuadFilter() },
            val channelB: List<BiQuadFilter> = List(FILTERS_PER_PAIR) { BiQuadFilter() },
        )

        companion object {
            const val PAIR_COUNT = 4
            const val FILTERS_PER_PAIR = 5
        }
    }

    /**
     * 5 channel pairs × 30 EQ bands per pair = 150 parametric bands.
     */
    @Serializable
    data class EqBank(
        val pairs: List<EqPair> = List(PAIR_COUNT) { EqPair() },
    ) {
        @Serializable
        data class EqPair(
            val channelA: List<EqBand> = List(BANDS_PER_PAIR) { EqBand() },
            val channelB: List<EqBand> = List(BANDS_PER_PAIR) { EqBand() },
        )

        companion object {
            const val PAIR_COUNT = 5
            const val BANDS_PER_PAIR = 30
        }
    }

    companion object {
        const val SCHEMA_VERSION = 1
    }
}
