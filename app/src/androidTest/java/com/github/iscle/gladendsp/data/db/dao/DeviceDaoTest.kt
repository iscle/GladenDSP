package com.github.iscle.gladendsp.data.db.dao

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.github.iscle.gladendsp.data.db.GladenDatabase
import com.github.iscle.gladendsp.data.db.entity.DeviceEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceDaoTest {

    private lateinit var db: GladenDatabase
    private lateinit var dao: DeviceDao

    @Before fun setUp() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(ctx, GladenDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.deviceDao()
    }

    @After fun tearDown() {
        db.close()
    }

    @Test fun upsert_then_find_round_trips_all_fields() = runTest {
        val device = sampleDevice(address = "AA:BB:CC:DD:EE:01", alias = "Trunk DSP")
        dao.upsert(device)

        val found = dao.findByAddress("AA:BB:CC:DD:EE:01")
        assertEquals(device, found)
    }

    @Test fun findByAddress_returns_null_for_unknown_device() = runTest {
        assertNull(dao.findByAddress("00:00:00:00:00:00"))
    }

    @Test fun upsert_updates_existing_row_keyed_by_btAddress() = runTest {
        val original = sampleDevice(address = "AA:BB:CC:DD:EE:01", alias = "Trunk DSP")
        dao.upsert(original)
        dao.upsert(original.copy(alias = "Front DSP", firmwareVersion = 1.4))

        val found = dao.findByAddress("AA:BB:CC:DD:EE:01")
        assertEquals("Front DSP", found?.alias)
        assertEquals(1.4, found?.firmwareVersion ?: 0.0, 1e-9)
        // Still a single row — upsert collapsed onto the primary key.
        assertEquals(1, dao.observeAll().first().size)
    }

    @Test fun observeAll_orders_by_lastConnectedAt_descending() = runTest {
        dao.upsert(sampleDevice(address = "AA:00", lastConnectedAt = 100L))
        dao.upsert(sampleDevice(address = "AA:01", lastConnectedAt = 300L))
        dao.upsert(sampleDevice(address = "AA:02", lastConnectedAt = 200L))

        val list = dao.observeAll().first()
        assertEquals(listOf("AA:01", "AA:02", "AA:00"), list.map { it.btAddress })
    }

    @Test fun rename_updates_alias_only_for_targeted_device() = runTest {
        dao.upsert(sampleDevice(address = "AA:00", alias = "Old"))
        dao.upsert(sampleDevice(address = "AA:01", alias = "Untouched"))

        dao.rename("AA:00", "New")

        assertEquals("New", dao.findByAddress("AA:00")?.alias)
        assertEquals("Untouched", dao.findByAddress("AA:01")?.alias)
    }

    @Test fun rename_accepts_null_to_clear_alias() = runTest {
        dao.upsert(sampleDevice(address = "AA:00", alias = "Old"))
        dao.rename("AA:00", null)
        assertNull(dao.findByAddress("AA:00")?.alias)
    }

    @Test fun touchLastConnected_advances_only_the_target_row() = runTest {
        dao.upsert(sampleDevice(address = "AA:00", lastConnectedAt = 100L))
        dao.upsert(sampleDevice(address = "AA:01", lastConnectedAt = 200L))

        dao.touchLastConnected("AA:00", 999L)

        assertEquals(999L, dao.findByAddress("AA:00")?.lastConnectedAt)
        assertEquals(200L, dao.findByAddress("AA:01")?.lastConnectedAt)
    }

    @Test fun delete_removes_row() = runTest {
        val device = sampleDevice(address = "AA:00")
        dao.upsert(device)
        assertNotNull(dao.findByAddress("AA:00"))

        dao.delete(device)
        assertNull(dao.findByAddress("AA:00"))
    }

    private fun sampleDevice(
        address: String,
        alias: String? = null,
        lastConnectedAt: Long = 0L,
        firmwareVersion: Double = 1.2,
    ) = DeviceEntity(
        btAddress = address,
        alias = alias,
        modelKey = "6to8",
        lastConnectedAt = lastConnectedAt,
        firmwareVersion = firmwareVersion,
        sampleRateHz = 48_000,
        is8VVersion = false,
        guid = null,
    )
}
