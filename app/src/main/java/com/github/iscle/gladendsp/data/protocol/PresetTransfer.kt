package com.github.iscle.gladendsp.data.protocol

import com.github.iscle.gladendsp.data.protocol.codec.FilterComponentIndex
import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.ChannelLayout
import com.github.iscle.gladendsp.domain.model.EqBand
import com.github.iscle.gladendsp.domain.model.EqRange
import com.github.iscle.gladendsp.domain.model.MixerSettings
import com.github.iscle.gladendsp.domain.model.MixerSource
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.PresetSlot

/**
 * Moves whole presets. Like the Windows app, it silences the outputs while a
 * preset is half-way through: a tweeter must not play without its crossover.
 *
 * Both directions leave the device muted on [PresetSlot] `slot`; the caller ends
 * with an unmuted [DataExchanger.changePreset].
 */
class PresetTransfer(private val exchanger: DataExchanger) {

    /**
     * @param volumeAdaption known from the identification; it cannot be read back.
     * @param onStep called after each of the [READ_STEPS] requests.
     */
    suspend fun read(slot: PresetSlot, volumeAdaption: Boolean, onStep: () -> Unit): Preset {
        suspend fun <T> step(request: suspend () -> Result<T>): T = request().getOrThrow().also { onStep() }

        step { exchanger.changePreset(slot, mute = true) }
        val matrices = MixerSource.entries.map { step { exchanger.readMixerMatrix(slot, it.ordinal + 1) } }
        val triggers = step { exchanger.readMixerThreshold(slot) }
        var preset = Preset(
            mixer = triggers.applyTo(
                MixerSettings(
                    inputs = matrices.map { MixerSettings.MixerInput(it) },
                    volumeAdaption = volumeAdaption,
                ),
            ),
        )
        for (pair in 0 until ChannelLayout.EQ_PAIR_COUNT) for (side in ChannelLayout.sides(pair)) {
            val bands = EqRange.Fullrange.frequencies(pair).mapIndexed { i, defaultFrequency ->
                step { exchanger.readFilter(slot, FilterComponentIndex.forEq(pair, side, i)) }
                    .toEqBand(defaultFrequency)
            }
            preset = preset.editEq(pair, sides = listOf(side)) { bands }
        }
        for (pair in 0 until ChannelLayout.OUTPUT_PAIR_COUNT) for (side in ChannelLayout.sides(pair)) {
            val filters = List(ChannelLayout.filterSlots(pair)) { i ->
                step { exchanger.readFilter(slot, FilterComponentIndex.forFilter(pair, side, i)) }
                    // The Windows app marks an unused slot as a disabled equalizer band.
                    .let { if (it.type == BiQuadFilter.FilterType.EQ) BiQuadFilter() else it }
            }
            preset = preset.editFilters(pair, sides = listOf(side)) { filters }
        }
        return preset.copy(
            timeDelay = step { exchanger.readTimeDelay(slot) },
            phase = step { exchanger.readPhase(slot) },
            levels = step { exchanger.readLevels(slot) },
        )
    }

    /** @param onWritten called with every confirmed part of [to]. */
    suspend fun write(slot: PresetSlot, from: Preset?, to: Preset, onWritten: (PresetWrite) -> Unit) {
        suspend fun put(write: PresetWrite) {
            write.send(exchanger, slot).getOrThrow()
            onWritten(write)
        }
        exchanger.changePreset(slot, mute = true).getOrThrow()
        // The mute above ends with the next preset change, even an accidental one
        // from the remote. Muted channels stay silent until the tuning is complete.
        put(PresetWrite.Levels(to.levels.allMuted()))
        planWrites(from, to).filter { it !is PresetWrite.Levels }.forEach { put(it) }
        put(PresetWrite.Levels(to.levels))
    }

    private fun BiQuadFilter.toEqBand(defaultFrequency: Int): EqBand =
        if (type == BiQuadFilter.FilterType.EQ) EqBand(enabled, frequencyHz, q, gainDb)
        else EqBand(enabled = false, frequencyHz = defaultFrequency)

    companion object {
        private val SECTIONS =
            (0 until ChannelLayout.EQ_PAIR_COUNT).sumOf { ChannelLayout.eqBands(it) * ChannelLayout.sides(it).count() } +
                (0 until ChannelLayout.OUTPUT_PAIR_COUNT).sumOf { ChannelLayout.filterSlots(it) * 2 }

        /** Preset change, matrices, triggers, delay, phase, levels and all sections. */
        val READ_STEPS = MixerSource.entries.size + 5 + SECTIONS

        /** As above plus volume adaption, with levels written twice and no preset change. */
        val WRITE_STEPS = READ_STEPS + 1
    }
}
