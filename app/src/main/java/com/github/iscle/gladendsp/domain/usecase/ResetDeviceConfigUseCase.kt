package com.github.iscle.gladendsp.domain.usecase

import com.github.iscle.gladendsp.data.repository.ConnectionRepositoryImpl
import com.github.iscle.gladendsp.di.IoDispatcher
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.repository.PresetRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

/**
 * Issues a factory-defaults command for every slot on the device and clears
 * the phone's cached copies — the "Reset" path of the on-connect sync prompt.
 *
 * After this completes, both sides are guaranteed to be at defaults: the device
 * via EEPROM reset, the phone via row deletion (a missing row is treated as a
 * default [com.github.iscle.gladendsp.domain.model.Preset] by [PresetRepository]).
 */
class ResetDeviceConfigUseCase @Inject constructor(
    private val presetRepo: PresetRepository,
    private val connection: ConnectionRepositoryImpl,
    @IoDispatcher private val io: CoroutineDispatcher,
) {

    data class Report(
        val slotsReset: List<PresetSlot>,
        val slotsFailed: List<PresetSlot>,
    )

    suspend operator fun invoke(deviceAddress: String): Report = withContext(io) {
        val originalActive = connection.activePreset.value
        val exchanger = connection.exchanger()

        val reset = mutableListOf<PresetSlot>()
        val failed = mutableListOf<PresetSlot>()

        for (slot in PresetSlot.entries) {
            val switchResult = exchanger.changePreset(slot)
            if (switchResult.isFailure) {
                Timber.w(switchResult.exceptionOrNull(), "couldn't switch to slot %s", slot)
                failed += slot
                continue
            }
            val result = exchanger.writeFactoryDefaults(slot)
            if (result.isSuccess) {
                presetRepo.deleteSlot(deviceAddress, slot)
                reset += slot
            } else {
                Timber.w(result.exceptionOrNull(), "factory defaults failed for %s", slot)
                failed += slot
            }
        }

        if (connection.state.value is ConnectionState.Connected &&
            originalActive != connection.activePreset.value
        ) {
            exchanger.changePreset(originalActive)
        }

        Report(reset, failed)
    }
}
