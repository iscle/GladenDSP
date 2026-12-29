package com.github.iscle.gladendsp.data.repository

import app.cash.turbine.test
import com.github.iscle.gladendsp.domain.connection.ConnectionEvent
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.connection.SavedDevice
import com.github.iscle.gladendsp.domain.connection.offlineAddress
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.testing.FakeDspDevice
import com.github.iscle.gladendsp.testing.hexToBytes
import com.github.iscle.gladendsp.testing.toHex
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ConnectionRepositoryImplTest {

    private val devices = FakeDeviceRepository()
    private val usb = FakeDspDevice(DspModel.ModeD608)

    private fun TestScope.repository(bluetooth: FakeDspDevice) =
        ConnectionRepositoryImpl(bluetooth, usb, backgroundScope, devices, testScheduler.timeSource).also { runCurrent() }

    @Test fun `recognizes every model`() = runTest {
        for (model in DspModel.entries) {
            val repository = repository(FakeDspDevice(model))
            repository.connect(ADDRESS, alias = "Car")
            val state = repository.state.value as ConnectionState.Connected
            assertEquals(model, state.device.model)
            assertEquals(2.0, state.device.firmwareVersion, 0.0)
        }
        assertEquals(DspModel.Mode6to8Pro, devices.devices.value.single().model)
    }

    @Test fun `asks for the model seen last time first`() = runTest {
        devices.devices.value = listOf(SavedDevice(ADDRESS, null, DspModel.Mode6to8Pro, 0))
        val device = FakeDspDevice(DspModel.Mode6to8Pro)
        repository(device).connect(ADDRESS, alias = null)
        assertEquals("6t8P", device.requests.first().decodeToString(4, 8))
    }

    @Test fun `survives losing the first replies`() = runTest {
        val repository = repository(FakeDspDevice().apply { repliesToDrop = 1 })
        repository.connect(ADDRESS, alias = null)
        assertTrue(repository.state.value is ConnectionState.Connected)
    }

    @Test fun `picks the transport by address`() = runTest {
        val bluetooth = FakeDspDevice()
        val repository = repository(bluetooth)
        repository.connect("usb:1a86:7523", alias = null)
        assertEquals(DspModel.ModeD608, (repository.state.value as ConnectionState.Connected).device.model)
        assertTrue(bluetooth.connections.isEmpty())
    }

    @Test fun `explains why a connection failed`() = runTest {
        val off = repository(FakeDspDevice().apply { openError = IOException("Bluetooth is off") })
        off.connect(ADDRESS, alias = null)
        assertEquals(ConnectionState.Error("Could not connect: Bluetooth is off."), off.state.value)

        val silent = repository(FakeDspDevice().apply { isPowered = false })
        silent.connect(ADDRESS, alias = null)
        assertTrue((silent.state.value as ConnectionState.Error).message.contains("no DSP answered"))

        val stranger = FakeDspDevice().apply { isPowered = false }
        stranger.onRequest = { stranger.incoming.tryEmit("4F 4B 0D 0A".hexToBytes()) }
        val confused = repository(stranger)
        confused.connect(ADDRESS, alias = null)
        assertTrue((confused.state.value as ConnectionState.Error).message.contains("Something answered"))
    }

    @Test fun `a PIN keeps the device locked`() = runTest {
        val repository = repository(FakeDspDevice().apply { setPin("2580") })
        repository.connect(ADDRESS, alias = null)
        assertTrue(repository.state.value is ConnectionState.Locked)

        assertFalse(repository.unlock("1111"))
        assertTrue(repository.state.value is ConnectionState.Locked)
        assertTrue(repository.unlock("2580"))
        assertTrue((repository.state.value as ConnectionState.Connected).hasPin)
    }

    @Test fun `setting and removing the PIN reaches every preset`() = runTest {
        val device = FakeDspDevice()
        val repository = repository(device)
        repository.connect(ADDRESS, alias = null)

        repository.setPin("0042").getOrThrow()
        assertTrue((repository.state.value as ConnectionState.Connected).hasPin)
        device.slots.forEach { assertEquals("00000402", it.matrices[5].copyOf(4).toHex()) }

        repository.setPin(null).getOrThrow()
        assertFalse((repository.state.value as ConnectionState.Connected).hasPin)
        device.slots.forEach { assertEquals("FFFFFFFF", it.matrices[5].copyOf(4).toHex()) }
    }

    @Test fun `resets the remote for every preset`() = runTest {
        val device = FakeDspDevice()
        val repository = repository(device)
        repository.connect(ADDRESS, alias = null)
        repository.resetRemoteLevels().getOrThrow()
        assertEquals(PresetSlot.entries.size, device.remoteResets)
    }

    @Test fun `reports a dropped link once`() = runTest {
        val device = FakeDspDevice()
        val repository = repository(device)
        repository.connect(ADDRESS, alias = null)
        repository.events.test {
            device.dropLink("the USB adapter was unplugged")
            assertEquals(ConnectionEvent.Lost("the USB adapter was unplugged"), awaitItem())
            assertEquals(ConnectionState.Disconnected, repository.state.value)
            device.dropLink("again")
            expectNoEvents()
        }
    }

    @Test fun `notices a processor that is switched off while idle`() = runTest {
        val device = FakeDspDevice()
        val repository = repository(device)
        repository.connect(ADDRESS, alias = null)
        advanceTimeBy(60_000)
        assertTrue(repository.state.value is ConnectionState.Connected)

        device.isPowered = false
        repository.events.test {
            advanceTimeBy(30_000)
            assertEquals(ConnectionEvent.Lost("the DSP stopped answering"), awaitItem())
        }
        assertEquals(ConnectionState.Disconnected, repository.state.value)
    }

    @Test fun `disconnecting cancels a handshake`() = runTest {
        val repository = repository(FakeDspDevice().apply { isPowered = false })
        val connecting = launch { repository.connect(ADDRESS, alias = null) }
        advanceTimeBy(700)
        assertEquals(ConnectionState.Handshaking(ADDRESS), repository.state.value)
        repository.disconnect()
        connecting.join()
        advanceTimeBy(20_000)
        assertEquals(ConnectionState.Disconnected, repository.state.value)
    }

    @Test fun `offline mode closes the link and remembers the setup`() = runTest {
        val repository = repository(FakeDspDevice())
        repository.connect(ADDRESS, alias = null)
        repository.enterOfflineMode(DspModel.ModeD24)
        assertEquals(ConnectionState.OfflineEditing(DspModel.ModeD24), repository.state.value)
        assertEquals(DspModel.ModeD24.offlineAddress, devices.devices.value.last().address)
        assertNull(repository.pin)
    }

    private companion object {
        const val ADDRESS = "00:11:22:33:44:55"
    }
}
