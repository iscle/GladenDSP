package com.github.iscle.gladendsp.data.repository

import com.github.iscle.gladendsp.data.protocol.PresetTransfer
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.connection.offlineAddress
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.model.PresetSlot.Preset1
import com.github.iscle.gladendsp.domain.model.PresetSlot.Preset2
import com.github.iscle.gladendsp.domain.model.PresetSlot.Preset3
import com.github.iscle.gladendsp.domain.model.Problem
import com.github.iscle.gladendsp.domain.repository.SyncStatus
import com.github.iscle.gladendsp.domain.repository.TuningSession
import com.github.iscle.gladendsp.domain.repository.TuningSource
import com.github.iscle.gladendsp.domain.repository.UninitializedDeviceException
import com.github.iscle.gladendsp.testing.FakeDspDevice
import com.github.iscle.gladendsp.testing.asStoredOnDevice
import com.github.iscle.gladendsp.testing.desktopPreset
import com.github.iscle.gladendsp.testing.with
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TuningRepositoryImplTest {

    private val storage = FakePresetRepository()

    private inner class Setup(scope: TestScope, val device: FakeDspDevice) {
        val connection = ConnectionRepositoryImpl(
            device, FakeDspDevice(), scope.backgroundScope, FakeDeviceRepository(), scope.testScheduler.timeSource,
        )
        val tuning = TuningRepositoryImpl(connection, storage, scope.backgroundScope)
        val session: TuningSession get() = tuning.session.value!!
    }

    private suspend fun TestScope.connect(device: FakeDspDevice = FakeDspDevice()) = Setup(this, device).also {
        runCurrent()
        it.connection.connect(ADDRESS, alias = null)
        runCurrent()
    }

    private suspend fun TestScope.connectAndLoad(device: FakeDspDevice = FakeDspDevice()) = connect(device).also {
        it.tuning.loadFromDevice {}.getOrThrow()
        device.requests.clear()
    }

    private fun FakeDspDevice.opcodes() = requests.map { it[1].toInt() and 0xFF }

    // region Loading and sending

    @Test fun `loading opens a session with the state of the device`() = runTest {
        val device = FakeDspDevice().apply { activeSlot = 2; volumeAdaption = true }
        val setup = connect(device)
        assertNull(setup.tuning.session.value)

        val progress = mutableListOf<Float>()
        setup.tuning.loadFromDevice { progress += it }.getOrThrow()

        assertEquals(Preset3, setup.session.activeSlot)
        assertTrue(setup.session.isOnDevice)
        assertTrue(setup.session.presets.all { it.mixer.volumeAdaption })
        assertEquals(2, device.activeSlot)
        assertFalse(device.isMuted)
        assertEquals(PresetSlot.entries.size * PresetTransfer.READ_STEPS, progress.size)
        assertEquals(1f, progress.last(), 0f)
        assertEquals(4, storage.stored.size)
        assertTrue(storage.stored.values.none { it.unsent })
    }

    @Test fun `sending the phone's setup overwrites the device`() = runTest {
        storage.save(ADDRESS, Preset2, desktopPreset, unsent = true)
        val device = FakeDspDevice().apply { setPin("1234"); activeSlot = 1 }
        val setup = connect(device)
        setup.connection.unlock("1234")
        setup.tuning.sendToDevice(TuningSource.ThisDevice) {}.getOrThrow()

        assertEquals(desktopPreset.copy(mixer = desktopPreset.mixer.copy(volumeAdaption = false)), setup.session.preset)
        assertFalse(device.isMuted)
        assertEquals(1, device.activeSlot)
        assertEquals(desktopPreset.phase.invertMask, device.slots[1].phase.toInt() and 0xFF)

        // A second phone reads the same tuning and is asked for the same PIN.
        setup.connection.disconnect()
        setup.connection.connect(ADDRESS, null)
        assertTrue(setup.connection.unlock("1234"))
        setup.tuning.loadFromDevice {}.getOrThrow()
        assertEquals(desktopPreset.asStoredOnDevice().filters, setup.session.preset.filters)
    }

    @Test fun `an erased device can only be written`() = runTest {
        val setup = connect(FakeDspDevice(DspModel.Mode6to8V8, initialized = false))
        assertTrue(setup.tuning.loadFromDevice {}.exceptionOrNull() is UninitializedDeviceException)
        assertNull(setup.tuning.session.value)

        setup.tuning.sendToDevice(TuningSource.Defaults) {}.getOrThrow()
        assertEquals(Preset.defaultsFor(DspModel.Mode6to8V8), setup.session.preset)
        setup.tuning.loadFromDevice {}.getOrThrow()
        assertEquals(12, setup.session.preset.levels.rawLevels[0])
    }

    @Test fun `a failed upload leaves the unfinished preset muted`() = runTest {
        val device = FakeDspDevice().apply { rejectedOpcode = 0x64 }
        val setup = connect(device)
        assertTrue(setup.tuning.sendToDevice(TuningSource.Defaults) {}.isFailure)
        assertTrue(device.slots[0].levels.take(8).all { it == 0xFF.toByte() })
        assertFalse(device.isMuted)
        assertNull(setup.tuning.session.value)
    }

    @Test fun `offers what the phone has stored`() = runTest {
        storage.save(ADDRESS, Preset1, Preset(), unsent = true)
        val setup = connect()
        val copies = setup.tuning.phoneCopies()
        assertEquals(1L, copies.thisDeviceEditedAt)
        assertTrue(copies.thisDeviceUnsent)
        assertNull(copies.offlineEditedAt)
    }

    // endregion

    // region Editing

    @Test fun `an edit sends just what changed`() = runTest {
        val setup = connectAndLoad()
        setup.tuning.edit { preset -> preset.editEq(0, listOf(1)) { it.with(4, it[4].copy(gainDb = -3f)) } }
        assertEquals(-3f, setup.session.preset.eq(0, 1)[4].gainDb)
        advanceTimeBy(100)
        assertEquals(listOf(0x62), setup.device.opcodes())
        assertEquals(37 + 30 + 4, setup.device.requests.single()[2].toInt() and 0xFF)
        assertEquals(SyncStatus.InSync, setup.session.sync)
    }

    @Test fun `a dragged slider skips the values the link has no time for`() = runTest {
        val setup = connectAndLoad()
        repeat(100) { step ->
            setup.tuning.edit { it.copy(levels = it.levels.withLevel(0, step)) }
            advanceTimeBy(1)
        }
        advanceTimeBy(100)
        assertEquals(99, setup.device.slots[0].levels[0].toInt())
        assertTrue("${setup.device.requests.size} writes", setup.device.requests.size <= 8)
    }

    @Test fun `muting overtakes other pending changes`() = runTest {
        val setup = connectAndLoad()
        setup.tuning.edit { preset ->
            preset.editEq(0, 0..1) { it.with(0, it[0].copy(gainDb = 1f)) }.copy(levels = preset.levels.withMute(0, true))
        }
        advanceTimeBy(200)
        assertEquals(listOf(0x67, 0x62, 0x62), setup.device.opcodes())
    }

    @Test fun `big changes are written with the outputs muted`() = runTest {
        val setup = connectAndLoad()
        setup.tuning.edit { preset -> preset.editEq(0, 0..1) { bands -> bands.map { it.copy(gainDb = 1f) } } }
        setup.device.onRequest = { if (it[1] == 0x62.toByte()) assertTrue(setup.device.isMuted) }
        advanceTimeBy(5_000)
        assertFalse(setup.device.isMuted)
        assertEquals(SyncStatus.InSync, setup.session.sync)
        assertEquals(60, setup.device.opcodes().count { it == 0x62 })
    }

    @Test fun `switching presets sends pending edits to the old one first`() = runTest {
        val setup = connectAndLoad()
        setup.tuning.edit { it.copy(levels = it.levels.withLevel(0, 7)) }
        setup.tuning.selectSlot(Preset2).getOrThrow()
        setup.tuning.edit { it.copy(levels = it.levels.withLevel(0, 9)) }
        advanceTimeBy(200)
        assertEquals(7, setup.device.slots[0].levels[0].toInt())
        assertEquals(9, setup.device.slots[1].levels[0].toInt())
        assertEquals(1, setup.device.activeSlot)
    }

    @Test fun `replacing another preset keeps the active one playing`() = runTest {
        val setup = connectAndLoad()
        setup.tuning.replaceSlot(Preset3, desktopPreset).getOrThrow()
        assertEquals(0, setup.device.activeSlot)
        assertFalse(setup.device.isMuted)
        assertEquals(desktopPreset, setup.session.presets[2])
        assertEquals(desktopPreset.phase.invertMask, setup.device.slots[2].phase.toInt() and 0xFF)
        assertTrue("one flag for the whole device", setup.session.presets.all { it.mixer.volumeAdaption })
        assertTrue(setup.device.volumeAdaption)
    }

    @Test fun `volume adaption is written once and applies to all presets`() = runTest {
        val setup = connectAndLoad()
        setup.tuning.setVolumeAdaption(true)
        advanceTimeBy(200)
        assertEquals(listOf(0x41), setup.device.opcodes())
        assertTrue(setup.session.presets.all { it.mixer.volumeAdaption })
    }

    @Test fun `a failed write can be retried and is remembered as unsent`() = runTest {
        val setup = connectAndLoad()
        setup.device.rejectedOpcode = 0x67
        setup.tuning.edit { it.copy(levels = it.levels.withLevel(0, 7)) }
        advanceTimeBy(1_500)
        assertEquals(SyncStatus.Failed(Problem.Rejected(2)), setup.session.sync)
        assertTrue(storage.stored.getValue(ADDRESS to Preset1).unsent)

        setup.device.rejectedOpcode = null
        setup.tuning.retry()
        advanceTimeBy(1_500)
        assertEquals(SyncStatus.InSync, setup.session.sync)
        assertEquals(7, setup.device.slots[0].levels[0].toInt())
        assertFalse(storage.stored.getValue(ADDRESS to Preset1).unsent)
    }

    @Test fun `edits made while the link drops survive on the phone`() = runTest {
        val setup = connectAndLoad()
        setup.device.isPowered = false
        setup.tuning.edit { it.copy(levels = it.levels.withLevel(0, 7)) }
        advanceTimeBy(10_000)
        assertEquals(ConnectionState.Disconnected, setup.connection.state.value)
        assertNull(setup.tuning.session.value)
        val saved = storage.stored.getValue(ADDRESS to Preset1)
        assertEquals(7, saved.preset.levels.rawLevels[0])
        assertTrue(saved.unsent)
    }

    // endregion

    // region Offline

    @Test fun `offline edits are stored and can be sent to a device later`() = runTest {
        val setup = Setup(this, FakeDspDevice(DspModel.ModeD24))
        setup.connection.enterOfflineMode(DspModel.ModeD24)
        runCurrent()
        assertFalse(setup.session.isOnDevice)
        assertEquals(Preset.defaultsFor(DspModel.ModeD24), setup.session.preset)
        assertTrue("nothing to store yet", storage.stored.isEmpty())

        setup.tuning.selectSlot(Preset2).getOrThrow()
        setup.tuning.edit { it.copy(phase = it.phase.withChannel(3, true)) }
        advanceTimeBy(1_000)
        assertEquals(setOf(DspModel.ModeD24.offlineAddress to Preset2), storage.stored.keys)

        setup.connection.connect(ADDRESS, alias = null)
        runCurrent()
        assertTrue(setup.tuning.phoneCopies().offlineEditedAt != null)
        setup.tuning.sendToDevice(TuningSource.Offline) {}.getOrThrow()
        assertEquals(8, setup.device.slots[1].phase.toInt())
    }

    // endregion

    @Test fun `a full download takes as long as the pacing demands`() = runTest {
        val setup = connect()
        val start = currentTime
        setup.tuning.loadFromDevice {}.getOrThrow()
        assertTrue("${currentTime - start} ms", currentTime - start < 20_000)
    }

    private companion object {
        const val ADDRESS = "00:11:22:33:44:55"
    }
}
