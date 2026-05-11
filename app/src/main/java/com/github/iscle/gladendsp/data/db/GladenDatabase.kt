package com.github.iscle.gladendsp.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import com.github.iscle.gladendsp.data.db.dao.DeviceDao
import com.github.iscle.gladendsp.data.db.dao.EventLogDao
import com.github.iscle.gladendsp.data.db.dao.PresetDao
import com.github.iscle.gladendsp.data.db.entity.DeviceEntity
import com.github.iscle.gladendsp.data.db.entity.EventLogEntity
import com.github.iscle.gladendsp.data.db.entity.PresetLibraryEntity
import com.github.iscle.gladendsp.data.db.entity.PresetSlotEntity

/**
 * Room database for everything Gladen DSP persists locally:
 *
 * - Known Bluetooth targets we've seen
 * - One row per `(device, slot 0..3)` preset slot (with dirty / sync flags)
 * - Device-independent preset library entries
 * - An append-only event log used by the offline-sync replay
 */
@Database(
    version = 1,
    // exportSchema=false until we add migrations; flip back on once we do, with
    // `ksp { arg("room.schemaLocation", "$projectDir/schemas") }` in build.gradle.kts.
    exportSchema = false,
    entities = [
        DeviceEntity::class,
        PresetSlotEntity::class,
        PresetLibraryEntity::class,
        EventLogEntity::class,
    ],
)
abstract class GladenDatabase : RoomDatabase() {
    abstract fun deviceDao(): DeviceDao
    abstract fun presetDao(): PresetDao
    abstract fun eventLogDao(): EventLogDao

    companion object {
        const val NAME = "gladen.db"
    }
}
