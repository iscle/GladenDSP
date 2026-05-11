package com.github.iscle.gladendsp.data.protocol

import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.LevelSettings
import com.github.iscle.gladendsp.domain.model.PhaseSettings
import com.github.iscle.gladendsp.domain.model.PresetSlot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * End-to-end of the protocol layer running against [FakeDspDevice]:
 * DataExchanger → Codec → Frame → fake → Frame → Codec → result.
 *
 * Validates that the request/response shape works without hardware.
 */
class DataExchangerMockTransportTest {

    private fun exchanger(
        fake: FakeDspDevice,
        backgroundScope: kotlinx.coroutines.CoroutineScope,
        fwVersion: Double = 1.2,
    ) = DataExchanger(
        incoming = fake.incoming,
        sendFrame = fake::handleSend,
        scope = backgroundScope,
        firmwareVersion = { fwVersion },
    )

    @Test fun `identify succeeds for the fake's pretend model`() = runTest {
        val fake = FakeDspDevice(pretendModel = DspModel.Mode6to8, firmwareVersion = 1.2)
        val exchanger = exchanger(fake, backgroundScope)
        testScheduler.runCurrent()

        val info = exchanger.identify(DspModel.Mode6to8).getOrThrow()
        assertEquals(DspModel.Mode6to8, info.model)
        assertEquals(1.2, info.firmwareVersion, 1e-9)
        assertEquals(48_000, info.sampleRateHz)
    }

    @Test fun `identify times out for a different model`() = runTest {
        val fake = FakeDspDevice(pretendModel = DspModel.Mode6to8)
        val exchanger = exchanger(fake, backgroundScope)
        testScheduler.runCurrent()

        val result = exchanger.identify(DspModel.ModeD24)
        assertTrue(result.isFailure)
    }

    @Test fun `level write round-trips through the fake`() = runTest {
        val fake = FakeDspDevice()
        val exchanger = exchanger(fake, backgroundScope)
        testScheduler.runCurrent()

        val target = LevelSettings(
            rawLevels = IntArray(8) { 30 + it },
            mutes = BooleanArray(8).also { it[3] = true },
        )
        val writeResult = exchanger.writeLevels(PresetSlot.Preset1, target)
        assertTrue(writeResult.isSuccess)

        val readBack = exchanger.readLevels(PresetSlot.Preset1).getOrThrow()
        assertEquals(target.mutes.toList(), readBack.mutes.toList())
        for (ch in 0 until 8) {
            if (!target.mutes[ch]) {
                assertEquals("channel $ch", target.rawLevels[ch], readBack.rawLevels[ch])
            }
        }
    }

    @Test fun `phase write round-trips through the fake`() = runTest {
        val fake = FakeDspDevice()
        val exchanger = exchanger(fake, backgroundScope)
        testScheduler.runCurrent()

        val target = PhaseSettings(invertMask = 0b10100101)
        assertTrue(exchanger.writePhase(PresetSlot.Preset2, target).isSuccess)
        val readBack = exchanger.readPhase(PresetSlot.Preset2).getOrThrow()
        assertEquals(target.invertMask, readBack.invertMask)
    }

    @Test fun `preset change updates state byte`() = runTest {
        val fake = FakeDspDevice()
        val exchanger = exchanger(fake, backgroundScope)
        testScheduler.runCurrent()

        val result = exchanger.changePreset(PresetSlot.Preset4)
        assertEquals(PresetSlot.Preset4, result.getOrThrow())
    }
}
