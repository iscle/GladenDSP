package com.github.iscle.gladendsp.domain.usecase

import com.github.iscle.gladendsp.data.protocol.DataExchanger
import com.github.iscle.gladendsp.data.protocol.codec.FilterComponentIndex
import com.github.iscle.gladendsp.data.repository.ConnectionRepositoryImpl
import com.github.iscle.gladendsp.di.IoDispatcher
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.EqBand
import com.github.iscle.gladendsp.domain.model.MixerSettings
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.repository.PresetRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

/**
 * Reads every section of every preset slot from the connected device and
 * overwrites the local Room copy — the "Download from device" path of the
 * on-connect sync prompt.
 *
 * A single per-frame failure aborts the slot (the rest of its sections are
 * skipped) but other slots continue. `volumeAdaption` cannot be read over the
 * wire — it stays at the default until the user edits and re-uploads.
 */
class DownloadDeviceConfigUseCase @Inject constructor(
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
            val switchResult = exchanger.changePreset(slot)
            if (switchResult.isFailure) {
                Timber.w(switchResult.exceptionOrNull(), "couldn't switch to slot %s", slot)
                failed += slot
                continue
            }
            val preset = readPreset(exchanger, slot)
            if (preset == null) {
                failed += slot
                continue
            }
            presetRepo.saveSlot(deviceAddress, slot, preset, markDirty = false)
            presetRepo.markSynced(deviceAddress, slot)
            synced += slot
        }

        if (connection.state.value is ConnectionState.Connected &&
            originalActive != connection.activePreset.value
        ) {
            exchanger.changePreset(originalActive)
        }

        Report(synced, failed)
    }

    private suspend fun readPreset(exchanger: DataExchanger, slot: PresetSlot): Preset? {
        val timeDelay = exchanger.readTimeDelay(slot).getOrElse {
            Timber.w(it, "read delay failed for %s", slot); return null
        }
        val levels = exchanger.readLevels(slot).getOrElse {
            Timber.w(it, "read levels failed for %s", slot); return null
        }
        val phase = exchanger.readPhase(slot).getOrElse {
            Timber.w(it, "read phase failed for %s", slot); return null
        }

        val filterPairs = mutableListOf<Preset.FilterBank.FilterPair>()
        for (pair in 0 until Preset.FilterBank.PAIR_COUNT) {
            val per = FilterComponentIndex.filtersPerChannel(pair)
            val a = mutableListOf<BiQuadFilter>()
            val b = mutableListOf<BiQuadFilter>()
            for (channelIndex in 0..1) {
                val target = if (channelIndex == 0) a else b
                for (slotIndex in 0 until per) {
                    val componentIndex =
                        FilterComponentIndex.forFilter(pair, channelIndex, slotIndex)
                    val filter = exchanger.readFilter(slot, componentIndex).getOrElse {
                        Timber.w(it, "read filter %d failed for %s", componentIndex, slot)
                        return null
                    }
                    target += filter
                }
                // Pad to the schema-declared FILTERS_PER_PAIR.
                while (target.size < Preset.FilterBank.FILTERS_PER_PAIR) target += BiQuadFilter()
            }
            filterPairs += Preset.FilterBank.FilterPair(channelA = a, channelB = b)
        }

        val eqPairs = mutableListOf<Preset.EqBank.EqPair>()
        for (pair in 0 until 4) {
            val per = FilterComponentIndex.eqBandsPerChannel(pair)
            val a = mutableListOf<EqBand>()
            val b = mutableListOf<EqBand>()
            for (channelIndex in 0..1) {
                val target = if (channelIndex == 0) a else b
                for (bandIndex in 0 until per) {
                    val componentIndex =
                        FilterComponentIndex.forEqBand(pair, channelIndex, bandIndex)
                    val filter = exchanger.readFilter(slot, componentIndex).getOrElse {
                        Timber.w(it, "read eq %d failed for %s", componentIndex, slot)
                        return null
                    }
                    target += EqBand(
                        enabled = filter.enabled,
                        frequencyHz = filter.frequencyHz,
                        q = filter.q,
                        gainDb = filter.gainDb,
                    )
                }
                while (target.size < Preset.EqBank.BANDS_PER_PAIR) target += EqBand()
            }
            eqPairs += Preset.EqBank.EqPair(channelA = a, channelB = b)
        }
        // EqBank.PAIR_COUNT is 5 — slot 4 is the input EQ, which we leave at defaults
        // since the download codec uses a different addressing scheme.
        while (eqPairs.size < Preset.EqBank.PAIR_COUNT) eqPairs += Preset.EqBank.EqPair()

        val mixerInputs = mutableListOf<MixerSettings.MixerInput>()
        for (input in 1..MixerSettings.INPUT_COUNT) {
            val matrix = exchanger.readMixerMatrix(slot, input).getOrElse {
                Timber.w(it, "read mixer matrix %d failed for %s", input, slot)
                return null
            }
            mixerInputs += MixerSettings.MixerInput(matrix = matrix)
        }
        val thresholds = exchanger.readMixerThreshold(slot).getOrElse {
            Timber.w(it, "read mixer threshold failed for %s", slot); return null
        }
        val mixerInputsWithThresholds = mixerInputs.mapIndexed { idx, input ->
            input.copy(
                threshold = thresholds.channelThresholds.getOrElse(idx) { 0 },
                enabled = thresholds.channelEnabled.getOrElse(idx) { false },
            )
        }

        return Preset(
            timeDelay = timeDelay,
            levels = levels,
            phase = phase,
            filters = Preset.FilterBank(pairs = filterPairs),
            eqs = Preset.EqBank(pairs = eqPairs),
            mixer = MixerSettings(
                inputs = mixerInputsWithThresholds,
                delay = thresholds.delay,
            ),
        )
    }
}
