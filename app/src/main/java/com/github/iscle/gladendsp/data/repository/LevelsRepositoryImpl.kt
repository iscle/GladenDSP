package com.github.iscle.gladendsp.data.repository

import com.github.iscle.gladendsp.di.ApplicationScope
import com.github.iscle.gladendsp.di.IoDispatcher
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.model.LevelSettings
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import com.github.iscle.gladendsp.domain.repository.LevelsRepository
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
class LevelsRepositoryImpl @Inject constructor(
    private val connection: ConnectionRepositoryImpl,
    @ApplicationScope private val appScope: CoroutineScope,
    @IoDispatcher private val io: CoroutineDispatcher,
) : LevelsRepository {

    private val _levels = MutableStateFlow(LevelSettings())
    override val levels: StateFlow<LevelSettings> = _levels.asStateFlow()

    private var pendingJob: Job? = null

    override suspend fun refresh(preset: PresetSlot): Result<LevelSettings> = withContext(io) {
        val result = connection.exchanger().readLevels(preset)
        result.onSuccess { _levels.value = it }
        result
    }

    override fun setLevel(channel: Int, raw: Int) {
        _levels.value = _levels.value.withLevel(channel, raw)
        scheduleWrite()
    }

    override fun setMuted(channel: Int, muted: Boolean) {
        _levels.value = _levels.value.withMute(channel, muted)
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
        val preset = (connection.state.value as? ConnectionState.Connected)?.let {
            connection.activePreset.value
        } ?: run {
            Timber.tag(TAG).d("skip write — not connected")
            return Result.failure(IllegalStateException("not connected"))
        }
        return connection.exchanger().writeLevels(preset, _levels.value)
    }

    private companion object {
        const val TAG = "LevelsRepo"
        const val DEBOUNCE_MS = 60L // tight enough for slider drag, slow enough to coalesce
    }
}
