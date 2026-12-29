package com.github.iscle.gladendsp.data.protocol

import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.PhaseSettings
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.model.Problem
import com.github.iscle.gladendsp.domain.model.problem
import com.github.iscle.gladendsp.testing.FakeDspDevice
import com.github.iscle.gladendsp.testing.hexToBytes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DataExchangerTest {

    private val device = FakeDspDevice()

    private suspend fun TestScope.exchanger(): DataExchanger {
        device.connect("test")
        return DataExchanger(
            incoming = device.incoming,
            send = device::send,
            scope = backgroundScope,
            firmwareVersion = { 2.0 },
            sampleRateHz = { 48_000 },
            time = testScheduler.timeSource,
        ).also { runCurrent() }
    }

    @Test fun `retries when a reply gets lost`() = runTest {
        val exchanger = exchanger()
        device.repliesToDrop = 2
        assertTrue(exchanger.writePhase(PresetSlot.Preset1, PhaseSettings(5)).isSuccess)
        assertEquals(3, device.requests.size)
    }

    @Test fun `gives up after three attempts of half a second`() = runTest {
        val exchanger = exchanger()
        device.isPowered = false
        assertTrue(exchanger.readPhase(PresetSlot.Preset1).isFailure)
        assertEquals(3, device.requests.size)
        assertEquals(3 * 500L + 2 * 100L, currentTime)
        assertFalse(exchanger.receivedNoise)
    }

    @Test fun `waits longer for the EEPROM behind a remote reset`() = runTest {
        val exchanger = exchanger()
        device.isPowered = false
        exchanger.writeFactoryDefaults(PresetSlot.Preset1)
        assertEquals(3 * 2_500L + 2 * 100L, currentTime)
    }

    @Test fun `a rejected write is a failure`() = runTest {
        val exchanger = exchanger()
        device.rejectedOpcode = 0x70
        val result = exchanger.writePhase(PresetSlot.Preset1, PhaseSettings(5))
        assertEquals(Problem.Rejected(2), result.exceptionOrNull()?.problem)
    }

    @Test fun `leaves 20 ms between requests`() = runTest {
        val exchanger = exchanger()
        repeat(4) { exchanger.readPhase(PresetSlot.Preset1).getOrThrow() }
        assertEquals(60L, currentTime)
    }

    @Test fun `concurrent requests are answered one after the other`() = runTest {
        val exchanger = exchanger()
        PresetSlot.entries.forEach { device.slots[it.ordinal].phase = it.number.toByte() }
        val phases = PresetSlot.entries.map { async { exchanger.readPhase(it).getOrThrow().invertMask } }.awaitAll()
        assertEquals(listOf(1, 2, 3, 4), phases)
    }

    @Test fun `ignores bytes that were already waiting`() = runTest {
        val exchanger = exchanger()
        device.slots[0].phase = 1
        val stale = Frame(Opcodes.PHASE_SHIFT_RX, 1, StatusByte.ZERO, byteArrayOf(7)).encode()
        device.incoming.emit(stale)
        runCurrent()
        assertEquals(PhaseSettings(1), exchanger.readPhase(PresetSlot.Preset1).getOrThrow())
    }

    @Test fun `works through line noise and reports it`() = runTest {
        val exchanger = exchanger()
        device.noise = "00 07 F0 07".hexToBytes()
        assertTrue(exchanger.readPhase(PresetSlot.Preset1).isSuccess)
        assertTrue(exchanger.identify(DspModel.Mode6to8).isSuccess)
        assertTrue(exchanger.receivedNoise)
    }

    @Test fun `counts the silence since the last reply`() = runTest {
        val exchanger = exchanger()
        exchanger.readPhase(PresetSlot.Preset1)
        testScheduler.advanceTimeBy(7_000)
        assertEquals(7.seconds, exchanger.silence())
    }
}
