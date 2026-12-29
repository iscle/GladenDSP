package com.github.iscle.gladendsp.domain.model

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * A complete crossover slope, built from as many biquad slots as it needs.
 *
 * The device only knows 6 and 12 dB/oct sections. The Windows app leaves the
 * cascading to the user ("to realize 24 dB you need to specify 2 filters"); here
 * the textbook section Qs come with the slope.
 */
enum class CrossoverSlope(val label: String, private val sections: List<Section>) {
    Butterworth6("6 dB Butterworth", listOf(Section(CrossoverAlignment.Butterworth6))),
    LinkwitzRiley12("12 dB Linkwitz-Riley", listOf(Section(CrossoverAlignment.LinkwitzRiley12))),
    Butterworth12("12 dB Butterworth", listOf(Section(CrossoverAlignment.Butterworth12))),
    Butterworth18(
        "18 dB Butterworth",
        listOf(Section(CrossoverAlignment.Butterworth6), Section(CrossoverAlignment.VariableQ, 1.0)),
    ),
    LinkwitzRiley24(
        "24 dB Linkwitz-Riley",
        listOf(Section(CrossoverAlignment.Butterworth12), Section(CrossoverAlignment.Butterworth12)),
    ),
    Butterworth24(
        "24 dB Butterworth",
        listOf(
            Section(CrossoverAlignment.VariableQ, sqrt(1 / (2 + sqrt(2.0)))),
            Section(CrossoverAlignment.VariableQ, sqrt(1 / (2 - sqrt(2.0)))),
        ),
    );

    fun filters(type: BiQuadFilter.FilterType, frequencyHz: Int): List<BiQuadFilter> = sections.map {
        BiQuadFilter(enabled = true, type = type, frequencyHz = frequencyHz, q = it.q)
            .withAlignment(it.alignment)
    }

    /** Whether [filters] make up this slope, in any order. */
    fun isBuiltBy(filters: List<BiQuadFilter>): Boolean {
        val wanted = sections.sortedBy { it.q }
        val actual = filters.sortedBy { it.q }
        return wanted.size == actual.size && wanted.zip(actual).all { (section, filter) ->
            section.alignment == filter.alignment && abs(section.q - filter.q) < Q_TOLERANCE
        }
    }

    private class Section(val alignment: CrossoverAlignment, val q: Double = alignment.q)
}

/** The device rounds a Q to three decimals. */
private const val Q_TOLERANCE = 0.002

/**
 * One end of the range a speaker plays.
 *
 * @property slope null when the filters do not add up to a [CrossoverSlope].
 */
data class CrossoverEdge(val frequencyHz: Int, val slope: CrossoverSlope?)

/** The high-pass (or low-pass) these filters form together, null without one. */
fun List<BiQuadFilter>.crossoverEdge(type: BiQuadFilter.FilterType): CrossoverEdge? {
    val sections = filter { it.enabled && it.type == type }
    if (sections.isEmpty()) return null
    val frequencies = sections.map { it.frequencyHz }
    return CrossoverEdge(
        // Where the pass band ends is up to the innermost filter.
        frequencyHz = if (type == BiQuadFilter.FilterType.HighPass) frequencies.max() else frequencies.min(),
        slope = CrossoverSlope.entries.firstOrNull { it.isBuiltBy(sections) }.takeIf { frequencies.distinct().size == 1 },
    )
}

/**
 * Replaces the high-pass (or low-pass) of a channel with [slope] at [frequencyHz],
 * leaving its other filters alone. Null when the channel has too few free slots.
 */
fun List<BiQuadFilter>.withCrossover(
    type: BiQuadFilter.FilterType,
    frequencyHz: Int,
    slope: CrossoverSlope,
): List<BiQuadFilter>? {
    val sections = ArrayDeque(slope.filters(type, frequencyHz))
    val result = map { slot ->
        when {
            slot.enabled && slot.type != type -> slot
            sections.isNotEmpty() -> sections.removeFirst()
            else -> BiQuadFilter()
        }
    }
    return result.takeIf { sections.isEmpty() }
}
