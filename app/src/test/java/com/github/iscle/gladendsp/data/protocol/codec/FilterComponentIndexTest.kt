package com.github.iscle.gladendsp.data.protocol.codec

import com.github.iscle.gladendsp.domain.model.ChannelLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class FilterComponentIndexTest {

    @Test fun `filters and bands fill 1 to 191 without gaps, in the desktop's order`() {
        val filters = (0 until ChannelLayout.OUTPUT_PAIR_COUNT).flatMap { pair ->
            (0..1).flatMap { side ->
                (0 until ChannelLayout.filterSlots(pair)).map { FilterComponentIndex.forFilter(pair, side, it) }
            }
        }
        val bands = (0 until ChannelLayout.EQ_PAIR_COUNT).flatMap { pair ->
            ChannelLayout.sides(pair).flatMap { side ->
                (0 until ChannelLayout.eqBands(pair)).map { FilterComponentIndex.forEq(pair, side, it) }
            }
        }
        assertEquals((1..36).toList(), filters)
        assertEquals((37..191).toList(), bands)
    }

    @Test fun `rejects sections the device does not have`() {
        assertThrows(IllegalArgumentException::class.java) { FilterComponentIndex.forFilter(2, 0, 4) }
        assertThrows(IllegalArgumentException::class.java) { FilterComponentIndex.forEq(2, 0, 9) }
        assertThrows(IllegalArgumentException::class.java) { FilterComponentIndex.forEq(ChannelLayout.INPUT_EQ_PAIR, 1, 0) }
    }
}
