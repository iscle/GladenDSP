package com.github.iscle.gladendsp.data.db.dao

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.github.iscle.gladendsp.data.db.GladenDatabase
import com.github.iscle.gladendsp.data.db.entity.DeviceEntity
import com.github.iscle.gladendsp.data.db.entity.PresetLibraryEntity
import com.github.iscle.gladendsp.data.db.entity.PresetSlotEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PresetDaoTest {

    private lateinit var db: GladenDatabase
    private lateinit var dao: PresetDao
    private lateinit var deviceDao: DeviceDao

    private val deviceA = "AA:BB:CC:DD:EE:01"
    private val deviceB = "AA:BB:CC:DD:EE:02"

    @Before fun setUp() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(ctx, GladenDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.presetDao()
        deviceDao = db.deviceDao()
    }

    @After fun tearDown() {
        db.close()
    }

    // --- preset_slot ---

    @Test fun upsertSlot_then_getSlot_round_trips() = runTest {
        deviceDao.upsert(sampleDevice(deviceA))
        val slot = sampleSlot(deviceA, slotIndex = 0, presetJson = "{\"v\":1}", dirty = true)

        dao.upsertSlot(slot)

        assertEquals(slot, dao.getSlot(deviceA, 0))
    }

    @Test fun upsertSlot_replaces_existing_row_keyed_by_composite_pk() = runTest {
        deviceDao.upsert(sampleDevice(deviceA))
        dao.upsertSlot(sampleSlot(deviceA, slotIndex = 0, presetJson = "v1"))
        dao.upsertSlot(sampleSlot(deviceA, slotIndex = 0, presetJson = "v2"))

        assertEquals("v2", dao.getSlot(deviceA, 0)?.presetJson)
        assertEquals(1, dao.observeSlotsFor(deviceA).first().size)
    }

    @Test fun observeSlotsFor_returns_only_matching_device_ordered_by_slotIndex() = runTest {
        deviceDao.upsert(sampleDevice(deviceA))
        deviceDao.upsert(sampleDevice(deviceB))
        dao.upsertSlot(sampleSlot(deviceA, slotIndex = 3))
        dao.upsertSlot(sampleSlot(deviceA, slotIndex = 0))
        dao.upsertSlot(sampleSlot(deviceA, slotIndex = 2))
        dao.upsertSlot(sampleSlot(deviceB, slotIndex = 1))

        val rows = dao.observeSlotsFor(deviceA).first()
        assertEquals(listOf(0, 2, 3), rows.map { it.slotIndex })
    }

    @Test fun getDirtySlots_filters_on_boolean_column() = runTest {
        deviceDao.upsert(sampleDevice(deviceA))
        dao.upsertSlot(sampleSlot(deviceA, slotIndex = 0, dirty = false))
        dao.upsertSlot(sampleSlot(deviceA, slotIndex = 1, dirty = true))
        dao.upsertSlot(sampleSlot(deviceA, slotIndex = 2, dirty = true))

        val dirty = dao.getDirtySlots(deviceA)
        assertEquals(setOf(1, 2), dirty.map { it.slotIndex }.toSet())
    }

    @Test fun markSynced_clears_dirty_and_writes_timestamp() = runTest {
        deviceDao.upsert(sampleDevice(deviceA))
        dao.upsertSlot(
            sampleSlot(deviceA, slotIndex = 1, dirty = true, lastSyncedAt = 0L),
        )

        dao.markSynced(deviceA, slot = 1, timestamp = 12_345L)

        val row = dao.getSlot(deviceA, 1)
        assertEquals(false, row?.dirty)
        assertEquals(12_345L, row?.lastSyncedAt)
    }

    @Test fun markSynced_no_op_when_slot_missing() = runTest {
        deviceDao.upsert(sampleDevice(deviceA))
        // Should not throw — UPDATE matches zero rows.
        dao.markSynced(deviceA, slot = 0, timestamp = 1L)
        assertNull(dao.getSlot(deviceA, 0))
    }

    @Test fun deleteSlot_removes_only_target_row() = runTest {
        deviceDao.upsert(sampleDevice(deviceA))
        dao.upsertSlot(sampleSlot(deviceA, slotIndex = 0))
        dao.upsertSlot(sampleSlot(deviceA, slotIndex = 1))

        dao.deleteSlot(deviceA, slot = 0)

        assertNull(dao.getSlot(deviceA, 0))
        assertNotNull(dao.getSlot(deviceA, 1))
    }

    @Test fun deleting_parent_device_cascades_to_slots() = runTest {
        val device = sampleDevice(deviceA)
        deviceDao.upsert(device)
        dao.upsertSlot(sampleSlot(deviceA, slotIndex = 0))
        dao.upsertSlot(sampleSlot(deviceA, slotIndex = 1))

        deviceDao.delete(device)

        assertTrue(dao.observeSlotsFor(deviceA).first().isEmpty())
    }

    // --- preset_library ---

    @Test fun upsertLibraryEntry_assigns_autoincrement_id() = runTest {
        val firstId = dao.upsertLibraryEntry(sampleLibraryEntry(name = "A"))
        val secondId = dao.upsertLibraryEntry(sampleLibraryEntry(name = "B"))

        assertTrue("first id should be positive", firstId > 0)
        assertTrue("ids should be unique", secondId != firstId)
    }

    @Test fun observeLibrary_with_null_modelKey_returns_all_entries() = runTest {
        dao.upsertLibraryEntry(sampleLibraryEntry(name = "A", modelKey = "6to8", createdAt = 100L))
        dao.upsertLibraryEntry(sampleLibraryEntry(name = "B", modelKey = "8to12", createdAt = 200L))

        val rows = dao.observeLibrary(modelKey = null).first()
        assertEquals(2, rows.size)
        // createdAt DESC
        assertEquals(listOf("B", "A"), rows.map { it.name })
    }

    @Test fun observeLibrary_with_modelKey_filters_entries() = runTest {
        dao.upsertLibraryEntry(sampleLibraryEntry(name = "Keep", modelKey = "6to8"))
        dao.upsertLibraryEntry(sampleLibraryEntry(name = "Drop", modelKey = "8to12"))

        val rows = dao.observeLibrary(modelKey = "6to8").first()
        assertEquals(listOf("Keep"), rows.map { it.name })
    }

    @Test fun deleteLibraryEntry_removes_only_target() = runTest {
        val keepId = dao.upsertLibraryEntry(sampleLibraryEntry(name = "Keep"))
        val dropId = dao.upsertLibraryEntry(sampleLibraryEntry(name = "Drop"))

        val drop = dao.observeLibrary(modelKey = null).first().first { it.id == dropId }
        dao.deleteLibraryEntry(drop)

        val remaining = dao.observeLibrary(modelKey = null).first()
        assertEquals(listOf(keepId), remaining.map { it.id })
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

    private fun sampleSlot(
        address: String,
        slotIndex: Int,
        presetJson: String = "{}",
        lastEditedAt: Long = 0L,
        lastSyncedAt: Long = 0L,
        dirty: Boolean = false,
    ) = PresetSlotEntity(
        deviceBtAddress = address,
        slotIndex = slotIndex,
        presetJson = presetJson,
        lastEditedAt = lastEditedAt,
        lastSyncedAt = lastSyncedAt,
        dirty = dirty,
    )

    private fun sampleLibraryEntry(
        name: String,
        modelKey: String = "6to8",
        createdAt: Long = 0L,
    ) = PresetLibraryEntity(
        name = name,
        modelKey = modelKey,
        presetJson = "{}",
        source = "user",
        createdAt = createdAt,
    )
}
