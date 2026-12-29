package com.github.iscle.gladendsp.domain.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The four routing setups. [Main] always plays; the others take over when triggered. */
enum class MixerSource { Main, AuxA, AuxB, Optical }

/**
 * Input mixer (`Gladen.Six2Eight.DataStructs.DataMixer`).
 *
 * Each [MixerSource] has a 4×4 matrix of percentages that decides how much of
 * each input pair reaches each output pair.
 *
 * @property volumeAdaption lets the optical level follow the signal on inputs
 *   1+2. The device keeps a single flag, so all four presets share it.
 * @property offDelaySteps how long a triggered source holds after its signal
 *   stops, in 0.5 s steps.
 */
@Serializable
data class MixerSettings(
    val inputs: List<MixerInput> = List(INPUT_COUNT) { index ->
        if (index == MixerSource.Main.ordinal) MixerInput(FRONT_INPUTS_TO_ALL, enabled = true) else MixerInput()
    },
    val volumeAdaption: Boolean = false,
    @SerialName("delay")
    val offDelaySteps: Int = OFF_DELAY_DEFAULT,
) {
    init {
        require(inputs.size == INPUT_COUNT) { "Expected $INPUT_COUNT mixer inputs" }
    }

    fun withInput(source: MixerSource, transform: (MixerInput) -> MixerInput): MixerSettings =
        copy(inputs = inputs.mapIndexed { i, input -> if (i == source.ordinal) transform(input) else input })

    @Serializable
    data class MixerInput(
        /** 16 routing percentages, indexed by [cell]. */
        val matrix: IntArray = IntArray(MATRIX_CELLS),
        /** Signal level that activates the source; unused by [MixerSource.Main]. */
        val threshold: Int = THRESHOLD_DEFAULT,
        val enabled: Boolean = false,
    ) {
        init {
            require(matrix.size == MATRIX_CELLS) { "Matrix must have $MATRIX_CELLS cells" }
        }

        fun withCell(output: Int, input: Int, percent: Int): MixerInput =
            copy(matrix = matrix.copyOf().also { it[cell(output, input)] = percent.coerceIn(PERCENT_RANGE) })

        override fun equals(other: Any?): Boolean =
            other is MixerInput &&
                    matrix.contentEquals(other.matrix) &&
                    threshold == other.threshold &&
                    enabled == other.enabled

        override fun hashCode(): Int =
            31 * (31 * matrix.contentHashCode() + threshold) + enabled.hashCode()
    }

    companion object {
        const val INPUT_COUNT = 4
        const val MATRIX_DIM = 4
        const val MATRIX_CELLS = MATRIX_DIM * MATRIX_DIM

        const val INPUT_56 = 2
        const val INPUT_OPTICAL = 3

        val PERCENT_RANGE = 0..100
        val THRESHOLD_RANGE = 45..194
        const val THRESHOLD_DEFAULT = 119
        val OFF_DELAY_RANGE = 0..60
        const val OFF_DELAY_DEFAULT = 6

        /** Matrix index for a pair of output channels fed by a pair of inputs. */
        fun cell(output: Int, input: Int): Int = output * MATRIX_DIM + input

        private val FRONT_INPUTS_TO_ALL
            get() = IntArray(MATRIX_CELLS) { if (it % MATRIX_DIM == 0) 100 else 0 }
    }
}
