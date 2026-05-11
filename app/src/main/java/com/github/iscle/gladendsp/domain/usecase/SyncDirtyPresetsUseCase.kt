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
 * Drains dirty preset slots from the local store back onto the connected
 * device — the heart of the offline-edit guarantee.
 *
 * Strategy: **whole-preset replay**. For every slot flagged `dirty = true`
 * we rewrite *all* of that slot's sections (delays, levels, phase, filters,
 * EQ bands, mixer matrix). The PC source replays the same way after a
 * preset import, and it side-steps the bookkeeping a per-event log would
 * need at the cost of a few extra wire frames per dirty slot.
 *
 * On success each slot's `dirty` flag flips to false and `lastSyncedAt`
 * advances. A single per-frame failure aborts the slot but other slots
 * continue.
 */
class SyncDirtyPresetsUseCase @Inject constructor(
    private val presetRepo: PresetRepository,
    private val connection: ConnectionRepositoryImpl,
    @IoDispatcher private val io: CoroutineDispatcher,
) {

    data class Report(
        val slotsConsidered: Int,
        val slotsSynced: List<PresetSlot>,
        val slotsFailed: List<PresetSlot>,
    )

    suspend operator fun invoke(deviceAddress: String): Report = withContext(io) {
        val originalActive = connection.activePreset.value

        val snapshots = PresetSlot.entries.mapNotNull {
            presetRepo.readSlot(deviceAddress, it)
        }
        val dirty = snapshots.filter { it.dirty }
        if (dirty.isEmpty()) {
            return@withContext Report(snapshots.size, emptyList(), emptyList())
        }

        val synced = mutableListOf<PresetSlot>()
        val failed = mutableListOf<PresetSlot>()
        val exchanger = connection.exchanger()

        for (snapshot in dirty) {
            // We have to be on the correct slot to push to it.
            val switchResult = exchanger.changePreset(snapshot.slot)
            if (switchResult.isFailure) {
                Timber.tag(TAG)
                    .w(switchResult.exceptionOrNull(), "couldn't switch to slot %s", snapshot.slot)
                failed += snapshot.slot
                continue
            }
            val ok = pushPreset(exchanger, snapshot.slot, snapshot.preset)
            if (ok) {
                presetRepo.markSynced(deviceAddress, snapshot.slot)
                synced += snapshot.slot
            } else {
                failed += snapshot.slot
            }
        }

        // Restore the user's original active preset.
        if (connection.state.value is ConnectionState.Connected && originalActive != connection.activePreset.value) {
            exchanger.changePreset(originalActive)
        }

        Report(snapshots.size, synced, failed)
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

        // Filters: index 1..36 per FilterComponentIndex
        for (pair in 0 until Preset.FilterBank.PAIR_COUNT) {
            for ((channelIndex, list) in listOf(
                0 to preset.filters.pairs[pair].channelA,
                1 to preset.filters.pairs[pair].channelB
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

        // EQ bands: index 37..182 per FilterComponentIndex (variable bands-per-pair)
        for (pair in 0 until 4) {
            val bandsForPair = FilterComponentIndex.eqBandsPerChannel(pair)
            for ((channelIndex, list) in listOf(
                0 to preset.eqs.pairs[pair].channelA,
                1 to preset.eqs.pairs[pair].channelB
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

        // Mixer per input
        for (input in 1..4) {
            val matrix = preset.mixer.inputs[input - 1].matrix
            val bytes = ByteArray(matrix.size) { matrix[it].toByte() }
            if (!exchanger.writeMixerMatrix(slot, input, bytes).isSuccess) ok = false
        }
        // Thresholds
        val thresholds = IntArray(4) { preset.mixer.inputs[it].threshold }
        val enabled = BooleanArray(4) { preset.mixer.inputs[it].enabled }
        if (!exchanger.writeMixerThreshold(
                slot,
                preset.mixer.delay,
                thresholds,
                enabled
            ).isSuccess
        ) ok = false
        // Volume adaption
        if (!exchanger.writeVolumeAdaption(slot, preset.mixer.volumeAdaption).isSuccess) ok = false

        return ok
    }

    private companion object {
        const val TAG = "SyncPresets"
    }
}
