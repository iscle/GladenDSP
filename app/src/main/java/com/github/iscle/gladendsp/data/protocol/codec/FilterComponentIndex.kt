package com.github.iscle.gladendsp.data.protocol.codec

import com.github.iscle.gladendsp.data.protocol.codec.FilterComponentIndex.forEqBand
import com.github.iscle.gladendsp.data.protocol.codec.FilterComponentIndex.forFilter
import com.github.iscle.gladendsp.data.protocol.codec.FilterComponentIndex.forInputEqBand


/**
 * The 0x62 filter opcode addresses each filter / EQ band by a flat "component
 * index" — a single byte that uniquely identifies a slot across all channel
 * pairs and presets. This is a port of `FilterHelper.cs` from the Windows app
 * and is the inverse of the index-arithmetic the PC source does in
 * `InitStructIndexes`.
 *
 * Index map (1-based, matching the wire byte the device expects):
 *
 *   1..10    → channel pair 0 crossover filters (5 per channel, 2 channels)
 *   11..20   → channel pair 1 crossover filters
 *   21..28   → channel pair 2 crossover filters (4 per channel)
 *   29..36   → channel pair 3 crossover filters
 *   37..96   → channel pair 0 EQ bands (30 per channel)
 *   97..146  → channel pair 1 EQ bands (25 per channel)
 *   147..164 → channel pair 2 EQ bands (9 per channel)
 *   165..182 → channel pair 3 EQ bands (9 per channel)
 *   183..191 → input EQ bands (channel-pair "4")
 *
 * Use [forFilter] for crossover slots and [forEqBand] for parametric EQ.
 */
object FilterComponentIndex {

    /** Number of crossover filter slots per channel within each channel pair. */
    fun filtersPerChannel(pair: Int): Int = if (pair >= 2) 4 else 5

    /** Number of EQ bands per channel within each channel pair (pair 0..3). */
    fun eqBandsPerChannel(pair: Int): Int = when (pair) {
        0 -> 30
        1 -> 25
        2 -> 9
        3 -> 9
        else -> 0
    }

    /**
     * Component index for a crossover filter.
     *
     * @param pair channel-pair index 0..3
     * @param pairSelection which channel of the pair (0 = first, 1 = second)
     * @param filterIndex which filter within the channel (0..filtersPerChannel-1)
     */
    fun forFilter(pair: Int, pairSelection: Int, filterIndex: Int): Int {
        require(pair in 0..3) { "filter pair must be 0..3, got $pair" }
        require(pairSelection in 0..1) { "pairSelection must be 0 or 1" }
        val per = filtersPerChannel(pair)
        require(filterIndex in 0 until per) { "filterIndex must be 0..${per - 1} for pair $pair" }
        val base = when (pair) {
            0 -> 1
            1 -> 11
            2 -> 21
            3 -> 29
            else -> 1
        }
        return base + pairSelection * per + filterIndex
    }

    /**
     * Component index for a parametric EQ band.
     *
     * @param pair channel-pair index 0..3 (use [forInputEqBand] for the input EQ).
     */
    fun forEqBand(pair: Int, pairSelection: Int, bandIndex: Int): Int {
        require(pair in 0..3) { "EQ pair must be 0..3, got $pair" }
        require(pairSelection in 0..1) { "pairSelection must be 0 or 1" }
        val per = eqBandsPerChannel(pair)
        require(bandIndex in 0 until per) { "bandIndex must be 0..${per - 1} for pair $pair" }
        val base = when (pair) {
            0 -> 37
            1 -> 97
            2 -> 147
            3 -> 165
            else -> 37
        }
        return base + pairSelection * per + bandIndex
    }

    /** Component index for an input-EQ band (channel-pair "4"). */
    fun forInputEqBand(bandIndex: Int): Int {
        require(bandIndex in 0..8)
        return 183 + bandIndex
    }

    /**
     * Reverse mapping — given a component index, return its (kind, pair, pairSel, slot).
     * Mirrors `FilterHelper.InitStructIndexes`. Returns null for invalid indices.
     */
    fun describe(componentIndex: Int): Description? = when (componentIndex) {
        in 1..10 -> describeFilter(componentIndex, pair = 0, base = 1)
        in 11..20 -> describeFilter(componentIndex, pair = 1, base = 11)
        in 21..28 -> describeFilter(componentIndex, pair = 2, base = 21)
        in 29..36 -> describeFilter(componentIndex, pair = 3, base = 29)
        in 37..96 -> describeEq(componentIndex, pair = 0, base = 37)
        in 97..146 -> describeEq(componentIndex, pair = 1, base = 97)
        in 147..164 -> describeEq(componentIndex, pair = 2, base = 147)
        in 165..182 -> describeEq(componentIndex, pair = 3, base = 165)
        in 183..191 -> Description(
            Kind.InputEqBand,
            pair = 4,
            pairSelection = 0,
            slot = componentIndex - 183
        )

        else -> null
    }

    private fun describeFilter(index: Int, pair: Int, base: Int): Description {
        val per = filtersPerChannel(pair)
        val offset = index - base
        return Description(
            kind = Kind.CrossoverFilter,
            pair = pair,
            pairSelection = if (offset >= per) 1 else 0,
            slot = if (offset >= per) offset - per else offset,
        )
    }

    private fun describeEq(index: Int, pair: Int, base: Int): Description {
        val per = eqBandsPerChannel(pair)
        val offset = index - base
        return Description(
            kind = Kind.EqBand,
            pair = pair,
            pairSelection = if (offset >= per) 1 else 0,
            slot = if (offset >= per) offset - per else offset,
        )
    }

    enum class Kind { CrossoverFilter, EqBand, InputEqBand }

    data class Description(
        val kind: Kind,
        val pair: Int,
        val pairSelection: Int,
        val slot: Int,
    )
}
