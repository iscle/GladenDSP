package com.github.iscle.gladendsp.data.repository

import com.github.iscle.gladendsp.di.ApplicationScope
import com.github.iscle.gladendsp.di.IoDispatcher
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.model.PhaseSettings
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.repository.PhaseRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PhaseRepositoryImpl @Inject constructor(
    private val connection: ConnectionRepositoryImpl,
    @ApplicationScope private val appScope: CoroutineScope,
    @IoDispatcher private val io: CoroutineDispatcher,
) : PhaseRepository {

    private val _phase = MutableStateFlow(PhaseSettings())
    override val phase: StateFlow<PhaseSettings> = _phase.asStateFlow()

    private var pendingJob: Job? = null

    override suspend fun refresh(preset: PresetSlot): Result<PhaseSettings> = withContext(io) {
        connection.exchanger().readPhase(preset)
            .also { it.onSuccess { v -> _phase.value = v } }
    }

    override fun setInverted(channel: Int, inverted: Boolean) {
        _phase.value = _phase.value.withChannel(channel, inverted)
        pendingJob?.cancel()
        pendingJob = appScope.launch(io) {
            delay(DEBOUNCE_MS)
            writeNow()
        }
    }

    override suspend fun flush(): Result<Unit> {
        pendingJob?.cancel()
        return writeNow()
    }

    private suspend fun writeNow(): Result<Unit> {
        val preset =
            if (connection.state.value is ConnectionState.Connected) connection.activePreset.value
            else run {
                Timber.tag(TAG).d("skip write — not connected")
                return Result.failure(IllegalStateException("not connected"))
            }
        return connection.exchanger().writePhase(preset, _phase.value)
    }

    private companion object {
        const val TAG = "PhaseRepo"
        const val DEBOUNCE_MS = 60L
    }
}
