package com.github.iscle.gladendsp.di

import android.content.Context
import androidx.room.Room
import com.github.iscle.gladendsp.data.db.GladenDatabase
import com.github.iscle.gladendsp.data.db.dao.DeviceDao
import com.github.iscle.gladendsp.data.db.dao.EventLogDao
import com.github.iscle.gladendsp.data.db.dao.PresetDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): GladenDatabase =
        Room.databaseBuilder(context, GladenDatabase::class.java, GladenDatabase.NAME).build()

    @Provides
    fun deviceDao(db: GladenDatabase): DeviceDao = db.deviceDao()
    @Provides
    fun presetDao(db: GladenDatabase): PresetDao = db.presetDao()
    @Provides
    fun eventLogDao(db: GladenDatabase): EventLogDao = db.eventLogDao()
}
