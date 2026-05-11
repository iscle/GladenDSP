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
 * We keep the matrix flat (16 entries per input) — semantics of the
 * entries (signed gain coefficients, -128..+127) live in the wire codec.
 */
@Serializable
data class MixerSettings(
    val inputs: List<MixerInput> = List(INPUT_COUNT) { MixerInput() },
    val volumeAdaption: Boolean = false,
    val delay: Int = 0,
    /** Password (4 chars) read from the device; null if no password set. */
    val password: String? = null,
) {
    init {
        require(inputs.size == INPUT_COUNT) { "Expected $INPUT_COUNT mixer inputs" }
    }

    @Serializable
    data class MixerInput(
        val matrix: IntArray = IntArray(MATRIX_BYTES),
        val threshold: Int = 0,
        val enabled: Boolean = false,
    ) {
        init {
            require(matrix.size == MATRIX_BYTES) { "Matrix must be $MATRIX_BYTES bytes" }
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
        const val MATRIX_BYTES = 16
    }
}
