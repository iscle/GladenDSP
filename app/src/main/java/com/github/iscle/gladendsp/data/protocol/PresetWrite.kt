package com.github.iscle.gladendsp.data.protocol

import com.github.iscle.gladendsp.data.protocol.codec.FilterComponentIndex
import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.ChannelLayout
import com.github.iscle.gladendsp.domain.model.EqBand
import com.github.iscle.gladendsp.domain.model.LevelSettings
import com.github.iscle.gladendsp.domain.model.MixerSettings
import com.github.iscle.gladendsp.domain.model.MixerSource
import com.github.iscle.gladendsp.domain.model.PhaseSettings
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.model.TimeDelaySettings

/** The part of a [Preset] that a single request can change on the device. */
sealed interface PresetWrite {

    suspend fun send(exchanger: DataExchanger, slot: PresetSlot): Result<Unit>

    /** [preset] as the device holds it once this write has been confirmed. */
    fun applyTo(preset: Preset): Preset

    data class Matrix(val source: MixerSource, val input: MixerSettings.MixerInput) : PresetWrite {
        override suspend fun send(exchanger: DataExchanger, slot: PresetSlot) =
            exchanger.writeMixerMatrix(slot, source.ordinal + 1, input.matrix)

        override fun applyTo(preset: Preset) =
            preset.copy(mixer = preset.mixer.withInput(source) { it.copy(matrix = input.matrix) })
    }

    data class Triggers(val mixer: MixerSettings) : PresetWrite {
        override suspend fun send(exchanger: DataExchanger, slot: PresetSlot) =
            exchanger.writeMixerThreshold(slot, mixer)

        override fun applyTo(preset: Preset) = preset.copy(
            mixer = preset.mixer.copy(
                offDelaySteps = mixer.offDelaySteps,
                inputs = preset.mixer.inputs.zip(mixer.inputs) { old, new ->
                    old.copy(threshold = new.threshold, enabled = new.enabled)
                },
            ),
        )
    }

    data class VolumeAdaption(val enabled: Boolean) : PresetWrite {
        override suspend fun send(exchanger: DataExchanger, slot: PresetSlot) =
            exchanger.writeVolumeAdaption(slot, enabled)

        override fun applyTo(preset: Preset) = preset.copy(mixer = preset.mixer.copy(volumeAdaption = enabled))
    }

    data class Eq(val pair: Int, val side: Int, val index: Int, val band: EqBand) : PresetWrite {
        override suspend fun send(exchanger: DataExchanger, slot: PresetSlot) =
            exchanger.writeFilter(slot, FilterComponentIndex.forEq(pair, side, index), band.toBiQuad())

        override fun applyTo(preset: Preset) =
            preset.editEq(pair, sides = listOf(side)) { it.replaced(index, band) }
    }

    data class Filter(val pair: Int, val side: Int, val index: Int, val filter: BiQuadFilter) : PresetWrite {
        override suspend fun send(exchanger: DataExchanger, slot: PresetSlot) =
            exchanger.writeFilter(slot, FilterComponentIndex.forFilter(pair, side, index), filter)

        override fun applyTo(preset: Preset) =
            preset.editFilters(pair, sides = listOf(side)) { it.replaced(index, filter) }
    }

    data class Delay(val delays: TimeDelaySettings) : PresetWrite {
        override suspend fun send(exchanger: DataExchanger, slot: PresetSlot) = exchanger.writeTimeDelay(slot, delays)
        override fun applyTo(preset: Preset) = preset.copy(timeDelay = delays)
    }

    data class Phase(val phase: PhaseSettings) : PresetWrite {
        override suspend fun send(exchanger: DataExchanger, slot: PresetSlot) = exchanger.writePhase(slot, phase)
        override fun applyTo(preset: Preset) = preset.copy(phase = phase)
    }

    data class Levels(val levels: LevelSettings) : PresetWrite {
        override suspend fun send(exchanger: DataExchanger, slot: PresetSlot) = exchanger.writeLevels(slot, levels)
        override fun applyTo(preset: Preset) = preset.copy(levels = levels)
    }
}

/**
 * The writes that turn [from] into [to], in the order the Windows app uploads a
 * preset. Null stands for "nobody knows what the device holds" and yields all.
 */
fun planWrites(from: Preset?, to: Preset): List<PresetWrite> = buildList {
    MixerSource.entries.forEach { source ->
        val input = to.mixer.inputs[source.ordinal]
        val old = from?.mixer?.inputs?.get(source.ordinal)
        if (old == null || !old.matrix.contentEquals(input.matrix)) add(PresetWrite.Matrix(source, input))
    }
    if (from == null || from.mixer.triggers() != to.mixer.triggers()) add(PresetWrite.Triggers(to.mixer))
    if (from?.mixer?.volumeAdaption != to.mixer.volumeAdaption) {
        add(PresetWrite.VolumeAdaption(to.mixer.volumeAdaption))
    }
    for (pair in 0 until ChannelLayout.EQ_PAIR_COUNT) for (side in ChannelLayout.sides(pair)) {
        to.eq(pair, side).forEachIndexed { i, band ->
            if (from == null || from.eq(pair, side)[i] != band) add(PresetWrite.Eq(pair, side, i, band))
        }
    }
    for (pair in 0 until ChannelLayout.OUTPUT_PAIR_COUNT) for (side in ChannelLayout.sides(pair)) {
        to.filters(pair, side).forEachIndexed { i, filter ->
            if (from == null || from.filters(pair, side)[i] != filter) add(PresetWrite.Filter(pair, side, i, filter))
        }
    }
    if (from?.timeDelay != to.timeDelay) add(PresetWrite.Delay(to.timeDelay))
    if (from?.phase != to.phase) add(PresetWrite.Phase(to.phase))
    if (from?.levels != to.levels) add(PresetWrite.Levels(to.levels))
}

private fun MixerSettings.triggers() = offDelaySteps to inputs.map { it.enabled to it.threshold }

private fun <T> List<T>.replaced(index: Int, value: T): List<T> = mapIndexed { i, old -> if (i == index) value else old }
