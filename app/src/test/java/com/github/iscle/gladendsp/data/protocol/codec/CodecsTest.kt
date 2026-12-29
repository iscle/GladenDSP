package com.github.iscle.gladendsp.data.protocol.codec

import com.github.iscle.gladendsp.data.protocol.Frame
import com.github.iscle.gladendsp.data.protocol.SampleRate
import com.github.iscle.gladendsp.data.protocol.StatusByte
import com.github.iscle.gladendsp.domain.model.DeviceInfo
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.LevelSettings
import com.github.iscle.gladendsp.domain.model.MixerSettings
import com.github.iscle.gladendsp.domain.model.MixerSource
import com.github.iscle.gladendsp.domain.model.PhaseSettings
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.model.PresetSlot.Preset1
import com.github.iscle.gladendsp.domain.model.PresetSlot.Preset2
import com.github.iscle.gladendsp.domain.model.PresetSlot.Preset3
import com.github.iscle.gladendsp.domain.model.PresetSlot.Preset4
import com.github.iscle.gladendsp.domain.model.TimeDelaySettings
import com.github.iscle.gladendsp.testing.hexToBytes
import com.github.iscle.gladendsp.testing.toHex
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/** Byte-exact checks of every opcode against the frames `SerialCom.cs` builds. */
class CodecsTest {

    private fun assertFrame(expected: String, frame: Frame) {
        val body = expected.replace(" ", "")
        val checksum = "%02X".format(body.hexToBytes().sumOf { it.toInt() and 0xFF } and 0xFF)
        assertEquals(body + checksum, frame.encode().toHex())
    }

    private fun reply(payload: String, status: Int = 0) = Frame(0, 0, StatusByte(status.toByte()), payload.hexToBytes())

    // region Identification

    @Test fun `identification asks for a model without a terminator`() {
        assertFrame("07 80 00 00 36 74 6F 38", IdentificationCodec.encodeRequest(DspModel.Mode6to8))
        assertFrame("07 80 00 00 44 32 54", IdentificationCodec.encodeRequest(DspModel.ModeD26))
    }

    @Test fun `identification reply carries the state of the device`() {
        assertEquals(
            DeviceInfo(DspModel.Mode6to8V8, firmwareVersion = 2.3, sampleRateHz = 96_000, Preset3, volumeAdaption = true),
            IdentificationCodec.decodeReply(reply("36 74 6F 38 23 82", status = 0x0A)),
        )
        assertEquals(
            DeviceInfo(DspModel.ModeD26, firmwareVersion = 1.1, sampleRateHz = 48_000, Preset1, volumeAdaption = false),
            IdentificationCodec.decodeReply(reply("44 32 2D 36 11 01")),
        )
        assertNull(IdentificationCodec.decodeReply(reply("41 42 43 44 11 01")))
    }

    // endregion

    // region Presets and flags

    @Test fun `preset change repeats the preset and flags the mute`() {
        assertFrame("07 50 00 02 02 0D", PresetChangeCodec.encodeWrite(Preset3, mute = false))
        assertFrame("07 50 00 01 81 0D", PresetChangeCodec.encodeWrite(Preset2, mute = true))
    }

    @Test fun `volume adaption`() {
        assertFrame("07 41 01 00 01 0D", VolumeAdaptionCodec.encodeWrite(Preset1, enabled = true))
        assertFrame("07 41 01 03 00 0D", VolumeAdaptionCodec.encodeWrite(Preset4, enabled = false))
    }

    @Test fun `remote control reset`() {
        assertFrame("07 44 01 01 FF 0D", FactoryDefaultsCodec.encodeWrite(Preset2))
    }

    // endregion

    // region Channels

    @Test fun `a millisecond is a millisecond at every sample rate`() {
        val delays = TimeDelaySettings().withChannel(1, TimeDelaySettings.unitsFromMs(1.0))
        for (rate in SampleRate.entries) {
            val wire = TimeDelayCodec.encodeWrite(Preset1, delays, rate).payload.map { it.toInt() and 0xFF }
            val samples = (wire[2] * 256 + wire[3]) - (wire[0] * 256 + wire[1])
            assertEquals(rate.hz / 1_000, samples)
        }
    }

    @Test fun `delays are sent as samples at the device's rate`() {
        val delays = TimeDelaySettings().withChannel(1, 751).withChannel(7, 2)
        assertFrame(
            "07 64 01 00 0001 02EF 0001 0001 0001 0001 0001 0002 0D",
            TimeDelayCodec.encodeWrite(Preset1, delays, SampleRate.SF48),
        )
        val at96k = TimeDelayCodec.encodeWrite(Preset1, delays, SampleRate.SF96)
        assertEquals("000205DE00020002000200020002" + "0004", at96k.payload.toHex())
        assertEquals(delays, TimeDelayCodec.decodeRead(reply(at96k.payload.toHex()), SampleRate.SF96))
    }

    @Test fun `levels carry the attenuation and a filler`() {
        assertFrame(
            "07 67 01 00 00 05 0A 0F 14 19 1E 23 28 28 28 28 28 28 28 28 0D",
            LevelCodec.encodeWrite(Preset1, LevelSettings(IntArray(8) { it * 5 }), firmwareVersion = 2.0),
        )
    }

    @Test fun `a muted channel keeps its level next to the mute on newer firmware`() {
        val levels = LevelSettings(IntArray(8) { 12 }).withMute(2, true)
        val current = LevelCodec.encodeWrite(Preset1, levels, firmwareVersion = 1.2)
        assertEquals("0C0CFF0C0C0C0C0C" + "28280C2828282828", current.payload.toHex())
        assertEquals(levels, LevelCodec.decodeRead(reply(current.payload.toHex())))

        val old = LevelCodec.encodeWrite(Preset1, levels, firmwareVersion = 1.1)
        assertEquals("0C0CFF0C0C0C0C0C" + "2828282828282828", old.payload.toHex())
    }

    @Test fun `phase is a bit per channel, also in the read request`() {
        assertFrame("07 70 01 00 92 0D", PhaseShiftCodec.encodeWrite(Preset1, PhaseSettings(0x92)))
        assertFrame("07 70 01 11 00 0D", PhaseShiftCodec.encodeRead(Preset2))
        assertEquals(PhaseSettings(0x92), PhaseShiftCodec.decodeRead(reply("92")))
    }

    @Test fun `reads are addressed like writes, with the read flag and no payload`() {
        assertFrame("07 64 01 10 0D", TimeDelayCodec.encodeRead(Preset1))
        assertFrame("07 67 01 13 0D", LevelCodec.encodeRead(Preset4))
        assertFrame("07 6D 04 11 0D", MixerCodec.encodeReadMatrix(Preset2, mixerInput = 4))
        assertFrame("07 4F 00 12 0D", MixerThresholdCodec.encodeRead(Preset3))
        assertFrame("07 6D 05 10 0D", PinCodec.encodeRead(Preset1))
    }

    // endregion

    // region Mixer

    @Test fun `the matrix is sent output by output in 128ths`() {
        val matrix = MixerSettings.MixerInput()
            .withCell(output = 0, input = 0, percent = 100)
            .withCell(output = 1, input = 2, percent = 55)
            .withCell(output = 3, input = 3, percent = 1)
            .matrix
        assertFrame(
            "07 6D 02 00 80 00 00 00 00 00 46 00 00 00 00 00 00 00 00 01 0D",
            MixerCodec.encodeWriteMatrix(Preset1, mixerInput = 2, matrix),
        )
    }

    @Test fun `every percentage survives a round trip`() {
        for (percent in 0..100) {
            val sent = MixerCodec.encodeWriteMatrix(Preset1, 1, IntArray(16) { percent })
            assertArrayEquals(IntArray(16) { percent }, MixerCodec.decodeMatrix(reply(sent.payload.toHex())))
        }
    }

    @Test fun `triggers send the hold time and 0xFF for sources that are off`() {
        val mixer = MixerSettings(offDelaySteps = 60)
            .withInput(MixerSource.AuxB) { it.copy(enabled = true, threshold = 194) }
        assertFrame("07 4F 00 01 3C FF C2 FF 0D", MixerThresholdCodec.encodeWrite(Preset2, mixer))
    }

    @Test fun `triggers are read into the sources they belong to`() {
        val decoded = MixerThresholdCodec.decodeRead(reply("3C FF C2 FF 00 00"))!!
        val mixer = decoded.applyTo(MixerSettings())
        assertEquals(60, mixer.offDelaySteps)
        assertEquals(listOf(true, false, true, false), mixer.inputs.map { it.enabled })
        assertEquals(194, mixer.inputs[2].threshold)
        assertEquals(MixerSettings.THRESHOLD_DEFAULT, mixer.inputs[1].threshold)
    }

    // endregion

    // region PIN

    @Test fun `a PIN travels as digit values with their CRC`() {
        val frame = PinCodec.encodeWrite(Preset1, "2580")
        assertEquals("02050800", frame.payload.copyOf(4).toHex())
        assertEquals("2580", PinCodec.decode(reply(frame.payload.toHex())))
    }

    @Test fun `removing the PIN writes digits that fail the CRC`() {
        val frame = PinCodec.encodeWrite(Preset1, null)
        assertFrame("07 6D 05 00 FFFFFFFF 000000000000000000000000 0D", frame)
        assertNull(PinCodec.decode(reply(frame.payload.toHex())))
    }

    @Test fun `erased or damaged memory is no PIN`() {
        assertNull(PinCodec.decode(reply("FF".repeat(16))))
        assertNull(PinCodec.decode(reply("01020304" + "00".repeat(12))))
        assertThrows(IllegalArgumentException::class.java) { PinCodec.encodeWrite(Preset1, "12a4") }
        assertThrows(IllegalArgumentException::class.java) { PinCodec.encodeWrite(Preset1, "123") }
    }

    // endregion

    @Test fun `every write names its preset`() {
        for (slot in PresetSlot.entries) {
            assertEquals(slot, LevelCodec.encodeWrite(slot, LevelSettings(), 2.0).status.preset())
        }
    }
}
