package com.github.iscle.gladendsp.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.github.iscle.gladendsp.data.db.dao.DeviceDao
import com.github.iscle.gladendsp.data.db.dao.PresetDao
import com.github.iscle.gladendsp.data.db.entity.DeviceEntity
import com.github.iscle.gladendsp.data.db.entity.PresetSlotEntity

/** Known devices and the phone's copy of their presets. */
@Database(
    version = 2,
    exportSchema = false,
    entities = [DeviceEntity::class, PresetSlotEntity::class],
)
abstract class GladenDatabase : RoomDatabase() {
    abstract fun deviceDao(): DeviceDao
    abstract fun presetDao(): PresetDao

    companion object {
        const val NAME = "gladen.db"

        /** Drops the tables and columns nothing ever read. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE event_log")
                db.execSQL("DROP TABLE preset_library")

                db.execSQL(
                    "CREATE TABLE device_new (btAddress TEXT NOT NULL, alias TEXT, modelKey TEXT NOT NULL, " +
                        "lastConnectedAt INTEGER NOT NULL, firmwareVersion REAL NOT NULL, " +
                        "sampleRateHz INTEGER NOT NULL, PRIMARY KEY(btAddress))",
                )
                db.execSQL(
                    "INSERT INTO device_new SELECT btAddress, alias, modelKey, lastConnectedAt, " +
                        "firmwareVersion, sampleRateHz FROM device",
                )
                db.execSQL(
                    "CREATE TABLE preset_slot_new (deviceBtAddress TEXT NOT NULL, slotIndex INTEGER NOT NULL, " +
                        "presetJson TEXT NOT NULL, lastEditedAt INTEGER NOT NULL, dirty INTEGER NOT NULL, " +
                        "PRIMARY KEY(deviceBtAddress, slotIndex), " +
                        "FOREIGN KEY(deviceBtAddress) REFERENCES device(btAddress) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                db.execSQL(
                    "INSERT INTO preset_slot_new SELECT deviceBtAddress, slotIndex, presetJson, " +
                        "lastEditedAt, dirty FROM preset_slot",
                )
                // Children first: dropping a parent table would cascade into them.
                db.execSQL("DROP TABLE preset_slot")
                db.execSQL("DROP TABLE device")
                db.execSQL("ALTER TABLE device_new RENAME TO device")
                db.execSQL("ALTER TABLE preset_slot_new RENAME TO preset_slot")
            }
        }
    }
}
