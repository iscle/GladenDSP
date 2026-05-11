package com.github.iscle.gladendsp.data.repository

import com.github.iscle.gladendsp.di.ApplicationScope
import com.github.iscle.gladendsp.di.IoDispatcher
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.model.TimeDelaySettings
import com.github.iscle.gladendsp.domain.repository.DelayRepository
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
class DelayRepositoryImpl @Inject constructor(
    private val connection: ConnectionRepositoryImpl,
    @ApplicationScope private val appScope: CoroutineScope,
    @IoDispatcher private val io: CoroutineDispatcher,
) : DelayRepository {

    private val _delays = MutableStateFlow(TimeDelaySettings())
    override val delays: StateFlow<TimeDelaySettings> = _delays.asStateFlow()

    private var pendingJob: Job? = null

    override suspend fun refresh(preset: PresetSlot): Result<TimeDelaySettings> = withContext(io) {
        connection.exchanger().readTimeDelay(preset)
            .also { it.onSuccess { v -> _delays.value = v } }
    }

    override fun setChannelUnits(channel: Int, units: Int) {
        _delays.value = _delays.value.withChannel(channel, units.coerceAtLeast(0))
        scheduleWrite()
    }

    override fun setAll(delays: TimeDelaySettings) {
        _delays.value = delays
        scheduleWrite()
    }

    override suspend fun flush(): Result<Unit> {
        pendingJob?.cancel()
        return writeNow()
    }

    private fun scheduleWrite() {
        pendingJob?.cancel()
        pendingJob = appScope.launch(io) {
            delay(DEBOUNCE_MS)
            writeNow()
        }
    }

    private suspend fun writeNow(): Result<Unit> {
        val preset =
            if (connection.state.value is ConnectionState.Connected) connection.activePreset.value
            else run {
                Timber.tag(TAG).d("skip write — not connected")
                return Result.failure(IllegalStateException("not connected"))
            }
        return connection.exchanger().writeTimeDelay(preset, _delays.value)
    }

    private companion object {
        const val TAG = "DelayRepo"
        const val DEBOUNCE_MS = 60L
    }
}
