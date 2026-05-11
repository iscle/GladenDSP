package com.github.iscle.gladendsp.di

import com.github.iscle.gladendsp.data.repository.ConnectionRepositoryImpl
import com.github.iscle.gladendsp.data.repository.DelayRepositoryImpl
import com.github.iscle.gladendsp.data.repository.DeviceRepositoryImpl
import com.github.iscle.gladendsp.data.repository.LevelsRepositoryImpl
import com.github.iscle.gladendsp.data.repository.PhaseRepositoryImpl
import com.github.iscle.gladendsp.data.repository.PresetRepositoryImpl
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import com.github.iscle.gladendsp.domain.repository.DelayRepository
import com.github.iscle.gladendsp.domain.repository.DeviceRepository
import com.github.iscle.gladendsp.domain.repository.LevelsRepository
import com.github.iscle.gladendsp.domain.repository.PhaseRepository
import com.github.iscle.gladendsp.domain.repository.PresetRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Binds each repository interface to its implementation. The transport
 * itself ([com.github.iscle.gladendsp.data.transport.BluetoothSppTransport])
 * is a regular `@Singleton @Inject` class — no interface, no routing.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryBindsModule {

    @Binds
    @Singleton
    abstract fun bindConnectionRepository(impl: ConnectionRepositoryImpl): ConnectionRepository

    @Binds
    @Singleton
    abstract fun bindLevelsRepository(impl: LevelsRepositoryImpl): LevelsRepository

    @Binds
    @Singleton
    abstract fun bindPhaseRepository(impl: PhaseRepositoryImpl): PhaseRepository

    @Binds
    @Singleton
    abstract fun bindDelayRepository(impl: DelayRepositoryImpl): DelayRepository

    @Binds
    @Singleton
    abstract fun bindDeviceRepository(impl: DeviceRepositoryImpl): DeviceRepository

    @Binds
    @Singleton
    abstract fun bindPresetRepository(impl: PresetRepositoryImpl): PresetRepository
}
