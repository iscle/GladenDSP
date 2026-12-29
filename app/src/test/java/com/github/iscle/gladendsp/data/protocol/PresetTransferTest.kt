package com.github.iscle.gladendsp.data.protocol

import com.github.iscle.gladendsp.domain.model.EqBand
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.repository.UninitializedDeviceException
import com.github.iscle.gladendsp.testing.FakeDspDevice
import com.github.iscle.gladendsp.testing.asStoredOnDevice
import com.github.iscle.gladendsp.testing.desktopPreset
import com.github.iscle.gladendsp.testing.with
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PresetTransferTest {

    private suspend fun TestScope.transferTo(device: FakeDspDevice, sampleRateHz: Int = 48_000): PresetTransfer {
        device.connect("test")
        val exchanger = DataExchanger(
            device.incoming, device::send, backgroundScope, { 2.0 }, { sampleRateHz }, testScheduler.timeSource,
        )
        runCurrent()
        return PresetTransfer(exchanger)
    }

    @Test fun `everything written is read back`() = runTest {
        val device = FakeDspDevice(sampleRateCode = 2)
        val transfer = transferTo(device, sampleRateHz = 96_000)
        transfer.write(PresetSlot.Preset3, from = null, to = desktopPreset) {}
        assertEquals(desktopPreset.asStoredOnDevice(), transfer.read(PresetSlot.Preset3, volumeAdaption = device.volumeAdaption) {})
    }

    @Test fun `a factory-fresh device reads as the default preset`() = runTest {
        val preset = transferTo(FakeDspDevice()).read(PresetSlot.Preset1, volumeAdaption = false) {}
        val flat = Preset()
        assertEquals(flat.copy(eqs = preset.eqs), preset)
        assertTrue(preset.eqs.pairs.all { pair -> (pair.channelA + pair.channelB).all { it == EqBand() } })
    }

    @Test fun `the outputs stay silent until a preset is complete`() = runTest {
        val device = FakeDspDevice()
        val transfer = transferTo(device)
        var filterWrites = 0
        device.onRequest = { request ->
            if (request[1] == 0x62.toByte()) {
                filterWrites++
                assertTrue("device muted", device.isMuted)
                assertTrue("channels muted", device.slots[1].levels.take(8).all { it == 0xFF.toByte() })
            }
        }
        transfer.write(PresetSlot.Preset2, from = null, to = desktopPreset) {}
        assertEquals(191, filterWrites)
        assertEquals(0x67.toByte(), device.requests.last()[1])
    }

    @Test fun `reports as many steps as it announces`() = runTest {
        val transfer = transferTo(FakeDspDevice())
        var reads = 0
        var writes = 0
        transfer.read(PresetSlot.Preset1, volumeAdaption = false) { reads++ }
        transfer.write(PresetSlot.Preset1, from = null, to = Preset()) { writes++ }
        assertEquals(PresetTransfer.READ_STEPS, reads)
        assertEquals(PresetTransfer.WRITE_STEPS, writes)
    }

    @Test fun `refuses to read erased memory`() = runTest {
        val transfer = transferTo(FakeDspDevice(initialized = false))
        try {
            transfer.read(PresetSlot.Preset1, volumeAdaption = false) {}
            fail("Expected an exception")
        } catch (_: UninitializedDeviceException) {
        }
    }

    @Test fun `plans only what differs`() {
        val edited = desktopPreset
            .editEq(1, sides = 0..1) { it.with(3, it[3].copy(gainDb = 2f)) }
            .copy(levels = desktopPreset.levels.withLevel(0, 9))
        assertEquals(emptyList<PresetWrite>(), planWrites(desktopPreset, desktopPreset))
        val plan = planWrites(desktopPreset, edited)
        assertEquals(
            listOf(
                PresetWrite.Eq(1, 0, 3, edited.eq(1, 0)[3]),
                PresetWrite.Eq(1, 1, 3, edited.eq(1, 1)[3]),
                PresetWrite.Levels(edited.levels),
            ),
            plan,
        )
        assertEquals(edited, plan.fold(desktopPreset) { preset, write -> write.applyTo(preset) })
    }

    @Test fun `applying a full plan reproduces the preset`() {
        assertEquals(desktopPreset, planWrites(null, desktopPreset).fold(Preset()) { acc, write -> write.applyTo(acc) })
    }
}
