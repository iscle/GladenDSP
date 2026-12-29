package com.github.iscle.gladendsp.data.protocol.codec

import com.github.iscle.gladendsp.domain.model.ChannelLayout

/**
 * The 0x62 filter opcode addresses each filter / EQ band by a flat "component
 * index" — a single byte that uniquely identifies a slot across all channel
 * pairs, as computed by `DataExchanger.GetComponentNumber4Filter/4EQ`.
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
 * Use [forFilter] for crossover slots and [forEq] for equalizer bands.
 */
object FilterComponentIndex {

    /** Component index for a crossover filter of one [side] of an output [pair]. */
    fun forFilter(pair: Int, side: Int, slot: Int): Int {
        require(pair in 0 until ChannelLayout.OUTPUT_PAIR_COUNT) { "No filter pair $pair" }
        require(side in 0..1) { "No side $side" }
        val per = ChannelLayout.filterSlots(pair)
        require(slot in 0 until per) { "Filter pair $pair has no slot $slot" }
        return FILTER_BASE[pair] + side * per + slot
    }

    /**
     * Component index for an equalizer band.
     *
     * @param pair output pair 0..3, or [ChannelLayout.INPUT_EQ_PAIR].
     */
    fun forEq(pair: Int, side: Int, band: Int): Int {
        require(pair in 0 until ChannelLayout.EQ_PAIR_COUNT) { "No EQ pair $pair" }
        require(side in ChannelLayout.sides(pair)) { "EQ pair $pair has no side $side" }
        val per = ChannelLayout.eqBands(pair)
        require(band in 0 until per) { "EQ pair $pair has no band $band" }
        return EQ_BASE[pair] + side * per + band
    }

    private val FILTER_BASE = intArrayOf(1, 11, 21, 29)
    private val EQ_BASE = intArrayOf(37, 97, 147, 165, 183)
}
