package com.github.iscle.gladendsp.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.github.iscle.gladendsp.data.db.GladenDatabase
import com.github.iscle.gladendsp.data.db.dao.DeviceDao
import com.github.iscle.gladendsp.data.db.dao.PresetDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object StorageModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): GladenDatabase =
        Room.databaseBuilder(context, GladenDatabase::class.java, GladenDatabase.NAME)
            .addMigrations(GladenDatabase.MIGRATION_1_2)
            .build()

    @Provides
    fun deviceDao(db: GladenDatabase): DeviceDao = db.deviceDao()

    @Provides
    fun presetDao(db: GladenDatabase): PresetDao = db.presetDao()

    @Provides
    @Singleton
    fun settingsStore(
        @ApplicationContext context: Context,
        @IoDispatcher dispatcher: CoroutineDispatcher,
    ): DataStore<Preferences> = PreferenceDataStoreFactory.create(scope = CoroutineScope(dispatcher + SupervisorJob())) {
        context.preferencesDataStoreFile("gladen_settings")
    }
}
