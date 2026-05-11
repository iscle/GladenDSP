package com.github.iscle.gladendsp.domain.usecase

import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.Preset

/**
 * A canned crossover configuration the user can apply with one tap.
 *
 * Each template knows how to mutate a [Preset]'s filter bank without
 * touching levels, delays, EQ, or mixer state — the user's existing tuning
 * is preserved in those areas.
 *
 * The set here intentionally mirrors typical car-audio setups: 2-way active,
 * 3-way active, sub + main, and a "wipe" that disables every crossover.
 */
sealed class CrossoverTemplate(
    val id: String,
    val displayName: String,
    val description: String,
) {

    abstract fun applyTo(preset: Preset): Preset

    /** All filters disabled — a clean slate. */
    data object Flat : CrossoverTemplate(
        id = "flat",
        displayName = "Flat — no crossovers",
        description = "Disable every crossover slot. Use this as a starting point for hand-tuned setups.",
    ) {
        override fun applyTo(preset: Preset): Preset =
            preset.copy(filters = Preset.FilterBank())
    }

    /**
     * Channels 0–1 get a HP at 2.5 kHz (tweeters), 2–3 get an LP at 2.5 kHz
     * (mid-bass). Everything else is disabled.
     */
    data object TwoWayActiveFront : CrossoverTemplate(
        id = "2way-active-front",
        displayName = "Active 2-way (front)",
        description = "HP @ 2.5 kHz on Pair 1 (tweeters), LP @ 2.5 kHz on Pair 2 (mid-bass). Other pairs cleared.",
    ) {
        override fun applyTo(preset: Preset): Preset {
            val tweeterHP = filter(
                BiQuadFilter.FilterType.HighPass,
                frequency = 2_500,
                slew = BiQuadFilter.SlewRate.SR12dB
            )
            val midbassLP = filter(
                BiQuadFilter.FilterType.LowPass,
                frequency = 2_500,
                slew = BiQuadFilter.SlewRate.SR12dB
            )
            return preset.withFilters(
                pair0First = tweeterHP, pair0Rest = disabledRest(),
                pair1First = midbassLP, pair1Rest = disabledRest(),
            )
        }
    }

    /**
     * Pair 1 = tweeters (HP 3 kHz), Pair 2 = mids (BP 250 Hz–3 kHz),
     * Pair 3 = woofers (LP 250 Hz). Pair 4 = disabled.
     *
     * 3-way uses an HP+LP cascade for the band-pass since the device exposes
     * the slots individually rather than a single BP type per channel.
     */
    data object ThreeWayActiveFront : CrossoverTemplate(
        id = "3way-active-front",
        displayName = "Active 3-way (front)",
        description = "Tweeters HP @ 3 kHz, mids BP 250 Hz–3 kHz, woofers LP @ 250 Hz.",
    ) {
        override fun applyTo(preset: Preset): Preset {
            val tweeterHP = filter(
                BiQuadFilter.FilterType.HighPass,
                frequency = 3_000,
                slew = BiQuadFilter.SlewRate.SR18dB
            )
            val midHP = filter(
                BiQuadFilter.FilterType.HighPass,
                frequency = 250,
                slew = BiQuadFilter.SlewRate.SR12dB
            )
            val midLP = filter(
                BiQuadFilter.FilterType.LowPass,
                frequency = 3_000,
                slew = BiQuadFilter.SlewRate.SR12dB
            )
            val woofLP = filter(
                BiQuadFilter.FilterType.LowPass,
                frequency = 250,
                slew = BiQuadFilter.SlewRate.SR18dB
            )
            return preset.withFilters(
                pair0First = tweeterHP, pair0Rest = disabledRest(),
                pair1First = midHP, pair1Second = midLP, pair1Rest = disabledRest(extra = 1),
                pair2First = woofLP, pair2Rest = disabledRest(),
            )
        }
    }

    /**
     * Pair 1 (mains) gets a gentle HP at 60 Hz to protect them; Pair 4 (sub)
     * gets an LP at 80 Hz with a steep slope. Pairs 2 and 3 are cleared.
     */
    data object SubAndMain : CrossoverTemplate(
        id = "sub-main",
        displayName = "Sub + full-range",
        description = "Mains HP @ 60 Hz (12 dB/oct), sub LP @ 80 Hz (24 dB/oct). Mid pairs cleared.",
    ) {
        override fun applyTo(preset: Preset): Preset {
            val mainsHP = filter(
                BiQuadFilter.FilterType.HighPass,
                frequency = 60,
                slew = BiQuadFilter.SlewRate.SR12dB
            )
            val subLP = filter(
                BiQuadFilter.FilterType.LowPass,
                frequency = 80,
                slew = BiQuadFilter.SlewRate.SR24dB
            )
            return preset.withFilters(
                pair0First = mainsHP, pair0Rest = disabledRest(),
                pair3First = subLP, pair3Rest = disabledRest(),
            )
        }
    }

    companion object {
        /** Lazy because `data object` subclasses aren't initialized at the
         *  companion's static-init time — see [DspModel] for the same trick. */
        val ALL: List<CrossoverTemplate> by lazy {
            listOf(Flat, TwoWayActiveFront, ThreeWayActiveFront, SubAndMain)
        }

        fun byId(id: String): CrossoverTemplate? = ALL.firstOrNull { it.id == id }

        private fun filter(
            type: BiQuadFilter.FilterType,
            frequency: Int,
            slew: BiQuadFilter.SlewRate,
            q: Double = 0.707,
        ): BiQuadFilter = BiQuadFilter(
            enabled = true,
            type = type,
            slewRate = slew,
            frequencyHz = frequency,
            q = q,
            gainDb = 0f,
            qSelection = BiQuadFilter.QSelection.Butterworth,
        )

        /** Builds `count` disabled filters — the default-disabled shape. */
        private fun disabledRest(
            count: Int = Preset.FilterBank.FILTERS_PER_PAIR - 1,
            extra: Int = 0
        ): List<BiQuadFilter> =
            List(count - extra) { BiQuadFilter() }
    }
}

/**
 * Apply a template by rewriting *only* the filter slots we name explicitly;
 * any pair the template doesn't mention is wiped clean. Parameters default
 * to "all-disabled" so a template that only touches one pair leaves the
 * others empty (rather than copying through the previous state, which would
 * cause confusion).
 */
private fun Preset.withFilters(
    pair0First: BiQuadFilter? = null,
    pair0Second: BiQuadFilter? = null,
    pair0Rest: List<BiQuadFilter> = List(Preset.FilterBank.FILTERS_PER_PAIR) { BiQuadFilter() },
    pair1First: BiQuadFilter? = null,
    pair1Second: BiQuadFilter? = null,
    pair1Rest: List<BiQuadFilter> = List(Preset.FilterBank.FILTERS_PER_PAIR) { BiQuadFilter() },
    pair2First: BiQuadFilter? = null,
    pair2Second: BiQuadFilter? = null,
    pair2Rest: List<BiQuadFilter> = List(Preset.FilterBank.FILTERS_PER_PAIR) { BiQuadFilter() },
    pair3First: BiQuadFilter? = null,
    pair3Second: BiQuadFilter? = null,
    pair3Rest: List<BiQuadFilter> = List(Preset.FilterBank.FILTERS_PER_PAIR) { BiQuadFilter() },
): Preset {
    val pair0 = listOfNotNull(pair0First, pair0Second) + pair0Rest
    val pair1 = listOfNotNull(pair1First, pair1Second) + pair1Rest
    val pair2 = listOfNotNull(pair2First, pair2Second) + pair2Rest
    val pair3 = listOfNotNull(pair3First, pair3Second) + pair3Rest
    return copy(
        filters = Preset.FilterBank(
            pairs = listOf(
                Preset.FilterBank.FilterPair(
                    channelA = pair0.take(Preset.FilterBank.FILTERS_PER_PAIR),
                    channelB = pair0.take(Preset.FilterBank.FILTERS_PER_PAIR)
                ),
                Preset.FilterBank.FilterPair(
                    channelA = pair1.take(Preset.FilterBank.FILTERS_PER_PAIR),
                    channelB = pair1.take(Preset.FilterBank.FILTERS_PER_PAIR)
                ),
                Preset.FilterBank.FilterPair(
                    channelA = pair2.take(Preset.FilterBank.FILTERS_PER_PAIR),
                    channelB = pair2.take(Preset.FilterBank.FILTERS_PER_PAIR)
                ),
                Preset.FilterBank.FilterPair(
                    channelA = pair3.take(Preset.FilterBank.FILTERS_PER_PAIR),
                    channelB = pair3.take(Preset.FilterBank.FILTERS_PER_PAIR)
                ),
            ),
        ),
    )
}
