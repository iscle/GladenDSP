package com.github.iscle.gladendsp.ui.feature.mixer

import com.github.iscle.gladendsp.domain.model.MixerSettings

/**
 * UI helpers for the mixer routing grid. The wire layout (see
 * `MixerCodec.encodeWriteMatrix`) packs cells as `byte[output * 4 + input]`,
 * so the cell-index function here has to stay aligned with that ordering —
 * the test `MixerRoutingTest` pins this.
 */
internal object MixerRouting {

    val outputLabels = listOf(
        "Outputs 1 & 2",
        "Outputs 3 & 4",
        "Outputs 5 & 6",
        "Outputs 7 & 8",
    )

    val inputLabels = listOf(
        "Inputs 1 & 2",
        "Inputs 3 & 4",
        "Inputs 5 & 6",
        "Optical",
    )

    fun cellIndex(output: Int, input: Int): Int {
        require(output in 0 until MixerSettings.MATRIX_DIM) { "output out of range: $output" }
        require(input in 0 until MixerSettings.MATRIX_DIM) { "input out of range: $input" }
        return output * MixerSettings.MATRIX_DIM + input
    }
}
