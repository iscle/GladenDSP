package com.github.iscle.gladendsp.domain.usecase

import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.BiQuadFilter.FilterType.HighPass
import com.github.iscle.gladendsp.domain.model.BiQuadFilter.FilterType.LowPass
import com.github.iscle.gladendsp.domain.model.CrossoverSlope
import com.github.iscle.gladendsp.domain.model.CrossoverSlope.Butterworth12
import com.github.iscle.gladendsp.domain.model.CrossoverSlope.LinkwitzRiley24
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.withCrossover

/**
 * A starting point for a common speaker setup. Applying one replaces every
 * crossover slot of the preset and leaves levels, delays, EQ and routing alone.
 *
 * @property minPairs output pairs the setup needs.
 */
enum class CrossoverTemplate(
    val displayName: String,
    val description: String,
    val minPairs: Int,
    private val bands: List<Band>,
) {
    TwoWaySub(
        "2-way front + subwoofer",
        "1+2 tweeters above 2.5 kHz · 3+4 midbass 80 Hz to 2.5 kHz · 5+6 subwoofer below 80 Hz",
        minPairs = 3,
        listOf(
            Band(highPass = 2_500),
            Band(highPass = 80, lowPass = 2_500),
            Band(lowPass = 80),
        ),
    ),
    ThreeWaySub(
        "3-way front + subwoofer",
        "1+2 tweeters above 3.5 kHz · 3+4 mids 350 Hz to 3.5 kHz · 5+6 midbass 80 to 350 Hz · " +
            "7+8 subwoofer below 80 Hz",
        minPairs = 4,
        listOf(
            Band(highPass = 3_500),
            Band(highPass = 350, lowPass = 3_500),
            Band(highPass = 80, lowPass = 350),
            Band(lowPass = 80),
        ),
    ),
    FrontRearSub(
        "Front + rear + subwoofer",
        "1+2 front and 3+4 rear fullrange above 80 Hz · 5+6 subwoofer below 80 Hz",
        minPairs = 3,
        listOf(
            Band(highPass = 80),
            Band(highPass = 80),
            Band(lowPass = 80),
        ),
    ),
    Clear(
        "No crossover",
        "Removes every crossover filter, so all outputs play the full range",
        minPairs = 0,
        emptyList(),
    );

    fun applyTo(preset: Preset): Preset {
        val blank = Preset()
        return bands.foldIndexed(preset.copy(filters = blank.filters)) { pair, acc, band ->
            acc.editFilters(pair, sides = 0..1, band::applyTo)
        }
    }

    /** Where a speaker's band starts and ends, in Hz. */
    private data class Band(val highPass: Int? = null, val lowPass: Int? = null) {
        fun applyTo(slots: List<BiQuadFilter>): List<BiQuadFilter> = slots
            .with(HighPass, highPass)
            .with(LowPass, lowPass)

        private fun List<BiQuadFilter>.with(type: BiQuadFilter.FilterType, frequencyHz: Int?) =
            if (frequencyHz == null) this
            else withCrossover(type, frequencyHz, LinkwitzRiley24) ?: withCrossover(type, frequencyHz, Butterworth12)!!
    }

    companion object {
        fun availableOn(model: DspModel): List<CrossoverTemplate> =
            entries.filter { it.minPairs <= model.outputPairs.count() }
    }
}
