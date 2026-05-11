package com.github.iscle.gladendsp.data.db.dao

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.github.iscle.gladendsp.data.db.GladenDatabase
import com.github.iscle.gladendsp.data.db.entity.DeviceEntity
import com.github.iscle.gladendsp.data.db.entity.EventLogEntity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EventLogDaoTest {

    private lateinit var db: GladenDatabase
    private lateinit var dao: EventLogDao
    private lateinit var deviceDao: DeviceDao

    private val deviceA = "AA:BB:CC:DD:EE:01"
    private val deviceB = "AA:BB:CC:DD:EE:02"

    @Before fun setUp() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(ctx, GladenDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.eventLogDao()
        deviceDao = db.deviceDao()
    }

    @After fun tearDown() {
        db.close()
    }

    @Test fun insert_assigns_autoincrement_id() = runTest {
        deviceDao.upsert(sampleDevice(deviceA))
        val first = dao.insert(sampleEvent(deviceA, at = 100L))
        val second = dao.insert(sampleEvent(deviceA, at = 200L))
        assertTrue("first id should be positive", first > 0)
        assertTrue("ids should be unique", second != first)
    }

    @Test fun pendingFor_returns_events_ordered_by_at_ascending() = runTest {
        deviceDao.upsert(sampleDevice(deviceA))
        dao.insert(sampleEvent(deviceA, kind = "third", at = 300L))
        dao.insert(sampleEvent(deviceA, kind = "first", at = 100L))
        dao.insert(sampleEvent(deviceA, kind = "second", at = 200L))

        val rows = dao.pendingFor(deviceA)
        assertEquals(listOf("first", "second", "third"), rows.map { it.kind })
    }

    @Test fun pendingFor_filters_by_device_address() = runTest {
        deviceDao.upsert(sampleDevice(deviceA))
        deviceDao.upsert(sampleDevice(deviceB))
        dao.insert(sampleEvent(deviceA, kind = "a"))
        dao.insert(sampleEvent(deviceB, kind = "b"))

        assertEquals(listOf("a"), dao.pendingFor(deviceA).map { it.kind })
        assertEquals(listOf("b"), dao.pendingFor(deviceB).map { it.kind })
    }

    @Test fun clearAllFor_removes_only_matching_device_events() = runTest {
        deviceDao.upsert(sampleDevice(deviceA))
        deviceDao.upsert(sampleDevice(deviceB))
        dao.insert(sampleEvent(deviceA, kind = "drop1"))
        dao.insert(sampleEvent(deviceA, kind = "drop2"))
        dao.insert(sampleEvent(deviceB, kind = "keep"))

        dao.clearAllFor(deviceA)

        assertTrue(dao.pendingFor(deviceA).isEmpty())
        assertEquals(listOf("keep"), dao.pendingFor(deviceB).map { it.kind })
    }

    @Test fun delete_removes_specific_row() = runTest {
        deviceDao.upsert(sampleDevice(deviceA))
        val id = dao.insert(sampleEvent(deviceA, kind = "drop"))
        dao.insert(sampleEvent(deviceA, kind = "keep"))

        val toDelete = dao.pendingFor(deviceA).first { it.id == id }
        dao.delete(toDelete)

        assertEquals(listOf("keep"), dao.pendingFor(deviceA).map { it.kind })
    }

    @Test fun deleting_parent_device_cascades_to_event_log() = runTest {
        val device = sampleDevice(deviceA)
        deviceDao.upsert(device)
        dao.insert(sampleEvent(deviceA, kind = "a"))
        dao.insert(sampleEvent(deviceA, kind = "b"))

        deviceDao.delete(device)

        assertTrue(dao.pendingFor(deviceA).isEmpty())
    }

    private fun sampleDevice(address: String) = DeviceEntity(
        btAddress = address,
        alias = null,
        modelKey = "6to8",
        lastConnectedAt = 0L,
        firmwareVersion = 1.2,
        sampleRateHz = 48_000,
        is8VVersion = false,
        guid = null,
    )

    private fun sampleEvent(
        address: String,
        slotIndex: Int = 0,
        kind: String = "levels",
        payloadJson: String = "{}",
        at: Long = 0L,
    ) = EventLogEntity(
        deviceBtAddress = address,
        slotIndex = slotIndex,
        kind = kind,
        payloadJson = payloadJson,
        at = at,
    )
}
