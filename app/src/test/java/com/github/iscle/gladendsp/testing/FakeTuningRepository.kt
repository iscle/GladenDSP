package com.github.iscle.gladendsp.testing

import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.repository.PhoneCopies
import com.github.iscle.gladendsp.domain.repository.TuningRepository
import com.github.iscle.gladendsp.domain.repository.TuningSession
import com.github.iscle.gladendsp.domain.repository.TuningSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** An open session in memory. */
class FakeTuningRepository(model: DspModel = DspModel.Mode6to8, preset: Preset = Preset()) : TuningRepository {

    override val session = MutableStateFlow<TuningSession?>(
        TuningSession(model, 48_000, isOnDevice = true, PresetSlot.Preset1, listOf(preset, Preset(), Preset(), Preset())),
    )
    val preset: Preset get() = session.value!!.preset

    var copies = PhoneCopies()
    var retries = 0
        private set
    val sent = mutableListOf<TuningSource>()

    /** Outcome of the next transfer or slot change; the call waits until it is completed. */
    var outcome = CompletableDeferred(Result.success(Unit))

    override fun edit(transform: (Preset) -> Preset) = session.update { session ->
        session!!.copy(presets = session.presets.with(session.activeSlot.ordinal, transform(session.preset)))
    }

    override suspend fun selectSlot(slot: PresetSlot): Result<Unit> = outcome.await().onSuccess {
        session.update { it!!.copy(activeSlot = slot) }
    }

    override suspend fun replaceSlot(slot: PresetSlot, preset: Preset): Result<Unit> = outcome.await().onSuccess {
        session.update { it!!.copy(presets = it.presets.with(slot.ordinal, preset)) }
    }

    override fun setVolumeAdaption(enabled: Boolean) = session.update { session ->
        session!!.copy(presets = session.presets.map { it.copy(mixer = it.mixer.copy(volumeAdaption = enabled)) })
    }

    override fun retry() {
        retries++
    }

    override suspend fun phoneCopies() = copies

    override suspend fun loadFromDevice(onProgress: (Float) -> Unit): Result<Unit> {
        onProgress(0.5f)
        return outcome.await()
    }

    override suspend fun sendToDevice(source: TuningSource, onProgress: (Float) -> Unit): Result<Unit> {
        sent += source
        onProgress(0.5f)
        return outcome.await()
    }
}
