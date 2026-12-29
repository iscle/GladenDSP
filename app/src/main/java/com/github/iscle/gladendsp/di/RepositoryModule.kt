package com.github.iscle.gladendsp.di

import com.github.iscle.gladendsp.data.repository.ConnectionRepositoryImpl
import com.github.iscle.gladendsp.data.repository.DeviceRepositoryImpl
import com.github.iscle.gladendsp.data.repository.PresetFileRepositoryImpl
import com.github.iscle.gladendsp.data.repository.PresetRepositoryImpl
import com.github.iscle.gladendsp.data.repository.SettingsRepositoryImpl
import com.github.iscle.gladendsp.data.repository.TuningRepositoryImpl
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import com.github.iscle.gladendsp.domain.repository.DeviceRepository
import com.github.iscle.gladendsp.domain.repository.PresetFileRepository
import com.github.iscle.gladendsp.domain.repository.PresetRepository
import com.github.iscle.gladendsp.domain.repository.SettingsRepository
import com.github.iscle.gladendsp.domain.repository.TuningRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Binds each interface to its implementation. */
@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    abstract fun connectionRepository(impl: ConnectionRepositoryImpl): ConnectionRepository

    @Binds
    abstract fun deviceRepository(impl: DeviceRepositoryImpl): DeviceRepository

    @Binds
    abstract fun presetRepository(impl: PresetRepositoryImpl): PresetRepository

    @Binds
    abstract fun presetFileRepository(impl: PresetFileRepositoryImpl): PresetFileRepository

    @Binds
    abstract fun settingsRepository(impl: SettingsRepositoryImpl): SettingsRepository

    @Binds
    abstract fun tuningRepository(impl: TuningRepositoryImpl): TuningRepository
}
