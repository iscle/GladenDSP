package com.github.iscle.gladendsp.domain.model

import kotlinx.serialization.Serializable

/**
 * Input mixer / routing matrix. Ports `Gladen.Six2Eight.DataStructs.DataMixer`.
 *
 * Wire layout (opcode 0x6D):
 *   - Port 1..4 → a 16-byte routing matrix per input channel.
 *   - Port 5    → 4-character password + CRC8 (poly 0xD5).
 *   Plus opcode 0x4F for thresholds and 0x41 for volume adaption.
 *
 * Each matrix is 16 cells (4 outputs × 4 inputs) of **percentages 0..100**,
 * matching the Windows tuner's `DataMixerMatrixData`. The byte-level scaling
 * (multiplied by 1.28 so 100% maps to 128 ≈ wire max) is done by the codec.
 *
 * Threshold range: 45..194 for inputs 1..3 (the Main input has no threshold —
 * its wire slot carries [delay]). [DELAY_DEFAULT] mirrors the PC source's
 * `DataMixer.Delay = 6` default.
 */
@Serializable
data class MixerSettings(
    val inputs: List<MixerInput> = List(INPUT_COUNT) { idx ->
        MixerInput(enabled = idx == MAIN_INDEX)
    },
    val volumeAdaption: Boolean = false,
    val delay: Int = DELAY_DEFAULT,
    /** Password (4 chars) read from the device; null if no password set. */
    val password: String? = null,
) {
    init {
        require(inputs.size == INPUT_COUNT) { "Expected $INPUT_COUNT mixer inputs" }
    }

    @Serializable
    data class MixerInput(
        /** 16 routing percentages, indexed `output * 4 + input`, each in 0..100. */
        val matrix: IntArray = IntArray(MATRIX_CELLS),
        /** Threshold in [THRESHOLD_MIN]..[THRESHOLD_MAX]; ignored for the Main input. */
        val threshold: Int = THRESHOLD_DEFAULT,
        val enabled: Boolean = false,
    ) {
        init {
            require(matrix.size == MATRIX_CELLS) { "Matrix must have $MATRIX_CELLS cells" }
        }

        override fun equals(other: Any?): Boolean =
            other is MixerInput &&
                    matrix.contentEquals(other.matrix) &&
                    threshold == other.threshold &&
                    enabled == other.enabled

        override fun hashCode(): Int {
            var h = matrix.contentHashCode()
            h = 31 * h + threshold
            h = 31 * h + enabled.hashCode()
            return h
        }
    }

    companion object {
        const val INPUT_COUNT = 4
        const val MATRIX_CELLS = 16
        const val MATRIX_DIM = 4
        const val MAIN_INDEX = 0
        const val OPTICAL_INDEX = 3

        const val MATRIX_PERCENT_MIN = 0
        const val MATRIX_PERCENT_MAX = 100

        const val THRESHOLD_MIN = 45
        const val THRESHOLD_MAX = 194
        const val THRESHOLD_DEFAULT = 119

        const val DELAY_DEFAULT = 6
    }
}
