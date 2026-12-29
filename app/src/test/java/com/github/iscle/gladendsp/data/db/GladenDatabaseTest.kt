package com.github.iscle.gladendsp.data.db

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import com.github.iscle.gladendsp.data.db.entity.DeviceEntity
import com.github.iscle.gladendsp.data.repository.DeviceRepositoryImpl
import com.github.iscle.gladendsp.data.repository.PresetRepositoryImpl
import com.github.iscle.gladendsp.domain.connection.offlineAddress
import com.github.iscle.gladendsp.domain.model.DeviceInfo
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.testing.desktopPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The repositories on top of a real database. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class GladenDatabaseTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    private val database by lazy {
        Room.databaseBuilder(context, GladenDatabase::class.java, GladenDatabase.NAME)
            .addMigrations(GladenDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()
    }
    private val devices by lazy { DeviceRepositoryImpl(database.deviceDao()) }
    private val presets by lazy { PresetRepositoryImpl(database.presetDao(), Dispatchers.Unconfined) }

    @After fun tearDown() = database.close()

    @Test fun `presets come back as they were saved`() = runTest {
        devices.remember(ADDRESS, "Car", INFO)
        presets.save(ADDRESS, PresetSlot.Preset2, Preset(), unsent = false)
        presets.save(ADDRESS, PresetSlot.Preset2, desktopPreset, unsent = true)
        val stored = presets.load(ADDRESS).single()
        assertEquals(PresetSlot.Preset2, stored.slot)
        assertEquals(desktopPreset, stored.preset)
        assertTrue(stored.unsent)
    }

    @Test fun `connecting again keeps the user's name and the presets`() = runTest {
        devices.remember(ADDRESS, "BT-Stick", INFO)
        devices.rename(ADDRESS, "My car")
        presets.save(ADDRESS, PresetSlot.Preset1, desktopPreset, unsent = false)
        devices.remember(ADDRESS, "BT-Stick", INFO)
        assertEquals("My car", devices.observeSavedDevices().first().single().alias)
        assertEquals(1, presets.load(ADDRESS).size)
    }

    @Test fun `the device used last comes first`() = runTest {
        for ((address, time) in listOf("A" to 1L, "B" to 3L, "C" to 2L)) {
            database.deviceDao().upsert(DeviceEntity(address, null, DspModel.Mode6to8.key, time, 2.0, 48_000))
        }
        assertEquals(listOf("B", "C", "A"), devices.observeSavedDevices().first().map { it.address })
    }

    @Test fun `forgetting a device drops its presets`() = runTest {
        devices.remember(ADDRESS, "Car", INFO)
        presets.save(ADDRESS, PresetSlot.Preset1, desktopPreset, unsent = false)
        devices.forget(ADDRESS)
        assertTrue(presets.load(ADDRESS).isEmpty())
        assertTrue(devices.observeSavedDevices().first().isEmpty())
    }

    @Test fun `offline setups are not listed as devices`() = runTest {
        devices.remember(DspModel.Mode6to8.offlineAddress, null, INFO)
        assertTrue(devices.observeSavedDevices().first().isEmpty())
    }

    @Test fun `version 1 keeps its devices and presets`() = runTest {
        createVersion1()
        assertEquals("Golf", devices.observeSavedDevices().first().single().alias)
        val stored = presets.load(ADDRESS).single()
        assertEquals(7L, stored.editedAt)
        assertEquals("missing parts are defaults", Preset().mixer, stored.preset.mixer)
        assertEquals(9, stored.preset.phase.invertMask)
    }

    private fun createVersion1() {
        val file = context.getDatabasePath(GladenDatabase.NAME).also { it.parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val owner = "FOREIGN KEY(`deviceBtAddress`) REFERENCES `device`(`btAddress`) ON UPDATE NO ACTION ON DELETE CASCADE"
            db.execSQL("CREATE TABLE `device` (`btAddress` TEXT NOT NULL, `alias` TEXT, `modelKey` TEXT NOT NULL, `lastConnectedAt` INTEGER NOT NULL, `firmwareVersion` REAL NOT NULL, `sampleRateHz` INTEGER NOT NULL, `is8VVersion` INTEGER NOT NULL, `guid` TEXT, PRIMARY KEY(`btAddress`))")
            db.execSQL("CREATE TABLE `preset_slot` (`deviceBtAddress` TEXT NOT NULL, `slotIndex` INTEGER NOT NULL, `presetJson` TEXT NOT NULL, `lastEditedAt` INTEGER NOT NULL, `lastSyncedAt` INTEGER NOT NULL, `dirty` INTEGER NOT NULL, PRIMARY KEY(`deviceBtAddress`, `slotIndex`), $owner)")
            db.execSQL("CREATE INDEX `index_preset_slot_deviceBtAddress` ON `preset_slot` (`deviceBtAddress`)")
            db.execSQL("CREATE TABLE `preset_library` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL)")
            db.execSQL("CREATE TABLE `event_log` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `deviceBtAddress` TEXT NOT NULL, $owner)")
            db.execSQL("INSERT INTO device VALUES ('$ADDRESS', 'Golf', '6to8', 1, 2.0, 48000, 0, NULL)")
            db.execSQL("INSERT INTO preset_slot VALUES ('$ADDRESS', 0, '{\"schemaVersion\":1,\"phase\":{\"invertMask\":9}}', 7, 0, 1)")
            db.version = 1
        }
    }

    private companion object {
        const val ADDRESS = "00:11:22:33:44:55"
        val INFO = DeviceInfo(DspModel.Mode6to8, firmwareVersion = 2.0, sampleRateHz = 48_000)
    }
}
