package com.github.iscle.gladendsp.domain.usecase

import com.github.iscle.gladendsp.data.protocol.DataExchanger
import com.github.iscle.gladendsp.data.protocol.codec.FilterComponentIndex
import com.github.iscle.gladendsp.data.repository.ConnectionRepositoryImpl
import com.github.iscle.gladendsp.di.IoDispatcher
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.repository.PresetRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

/**
 * Pushes every locally-stored preset slot up to the device, regardless of the
 * `dirty` flag — the "Keep my phone config" path of the on-connect sync prompt.
 *
 * Slots without a local row fall back to a default [Preset] so the device ends
 * up with a deterministic state across all four slots.
 */
class UploadDeviceConfigUseCase @Inject constructor(
    private val presetRepo: PresetRepository,
    private val connection: ConnectionRepositoryImpl,
    @IoDispatcher private val io: CoroutineDispatcher,
) {

    data class Report(
        val slotsSynced: List<PresetSlot>,
        val slotsFailed: List<PresetSlot>,
    )

    suspend operator fun invoke(deviceAddress: String): Report = withContext(io) {
        val originalActive = connection.activePreset.value
        val exchanger = connection.exchanger()

        val synced = mutableListOf<PresetSlot>()
        val failed = mutableListOf<PresetSlot>()

        for (slot in PresetSlot.entries) {
            val snapshot = presetRepo.readSlot(deviceAddress, slot)
            val preset = snapshot?.preset ?: Preset()

            val switchResult = exchanger.changePreset(slot)
            if (switchResult.isFailure) {
                Timber.w(switchResult.exceptionOrNull(), "couldn't switch to slot %s", slot)
                failed += slot
                continue
            }
            if (pushPreset(exchanger, slot, preset)) {
                presetRepo.saveSlot(deviceAddress, slot, preset, markDirty = false)
                presetRepo.markSynced(deviceAddress, slot)
                synced += slot
            } else {
                failed += slot
            }
        }

        if (connection.state.value is ConnectionState.Connected &&
            originalActive != connection.activePreset.value
        ) {
            exchanger.changePreset(originalActive)
        }

        Report(synced, failed)
    }

    private suspend fun pushPreset(
        exchanger: DataExchanger,
        slot: PresetSlot,
        preset: Preset,
    ): Boolean {
        var ok = true
        ok = ok && exchanger.writeTimeDelay(slot, preset.timeDelay).isSuccess
        ok = ok && exchanger.writeLevels(slot, preset.levels).isSuccess
        ok = ok && exchanger.writePhase(slot, preset.phase).isSuccess

        for (pair in 0 until Preset.FilterBank.PAIR_COUNT) {
            for ((channelIndex, list) in listOf(
                0 to preset.filters.pairs[pair].channelA,
                1 to preset.filters.pairs[pair].channelB,
            )) {
                val perChannel = FilterComponentIndex.filtersPerChannel(pair)
                for (slotIndex in 0 until perChannel) {
                    val filter = list.getOrNull(slotIndex) ?: BiQuadFilter()
                    val componentIndex =
                        FilterComponentIndex.forFilter(pair, channelIndex, slotIndex)
                    if (!exchanger.writeFilter(slot, componentIndex, filter).isSuccess) ok = false
                }
            }
        }

        for (pair in 0 until 4) {
            val bandsForPair = FilterComponentIndex.eqBandsPerChannel(pair)
            for ((channelIndex, list) in listOf(
                0 to preset.eqs.pairs[pair].channelA,
                1 to preset.eqs.pairs[pair].channelB,
            )) {
                for (bandIndex in 0 until bandsForPair) {
                    val band = list.getOrNull(bandIndex)
                    val filter = if (band == null) BiQuadFilter() else BiQuadFilter(
                        enabled = band.enabled,
                        type = BiQuadFilter.FilterType.EQ,
                        frequencyHz = band.frequencyHz,
                        q = band.q,
                        gainDb = band.gainDb,
                    )
                    val componentIndex =
                        FilterComponentIndex.forEqBand(pair, channelIndex, bandIndex)
                    if (!exchanger.writeFilter(slot, componentIndex, filter).isSuccess) ok = false
                }
            }
        }

        for (input in 1..4) {
            val matrix = preset.mixer.inputs[input - 1].matrix
            if (!exchanger.writeMixerMatrix(slot, input, matrix).isSuccess) ok = false
        }
        val thresholds = IntArray(4) { preset.mixer.inputs[it].threshold }
        val enabled = BooleanArray(4) { preset.mixer.inputs[it].enabled }
        if (!exchanger.writeMixerThreshold(
                slot,
                preset.mixer.delay,
                thresholds,
                enabled,
            ).isSuccess
        ) ok = false
        if (!exchanger.writeVolumeAdaption(slot, preset.mixer.volumeAdaption).isSuccess) ok = false

        return ok
    }
}
