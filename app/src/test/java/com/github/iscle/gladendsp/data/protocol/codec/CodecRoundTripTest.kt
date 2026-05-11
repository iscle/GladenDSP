package com.github.iscle.gladendsp.data.protocol.codec

import com.github.iscle.gladendsp.data.protocol.Frame
import com.github.iscle.gladendsp.data.protocol.Opcodes
import com.github.iscle.gladendsp.data.protocol.StatusByte
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.LevelSettings
import com.github.iscle.gladendsp.domain.model.PhaseSettings
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.domain.model.TimeDelaySettings
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CodecRoundTripTest {

    @Test fun `identification request encodes the model's identTx`() {
        val frame = IdentificationCodec.encodeRequest(DspModel.Mode6to8)
        assertEquals(Opcodes.IDENTIFICATION_TX, frame.cmd)
        assertArrayEquals("6to8".toByteArray(Charsets.US_ASCII), frame.payload)
    }

    @Test fun `identification reply decodes firmware and sample rate`() {
        // Construct a fake 0x81 reply: "6to8" + 0x10 (FW 1.0) + 0x00 (48 kHz, no 8V)
        val reply = Frame(
            cmd = Opcodes.IDENTIFICATION_RX,
            port = 0,
            status = StatusByte.ZERO,
            payload = "6to8".toByteArray(Charsets.US_ASCII) + byteArrayOf(0x10, 0x00),
        )
        val decoded = IdentificationCodec.decodeReply(reply, DspModel.Mode6to8)
        assertTrue(decoded is IdentificationCodec.DecodedReply.Ok)
        val info = (decoded as IdentificationCodec.DecodedReply.Ok).deviceInfo
        assertEquals(1.0, info.firmwareVersion, 1e-9)
        assertEquals(48_000, info.sampleRateHz)
        assertEquals(false, info.is8VVersion)
    }

    @Test fun `identification reply with 8V flag bumps to Mode6to8V8`() {
        val reply = Frame(
            cmd = Opcodes.IDENTIFICATION_RX,
            port = 0,
            status = StatusByte.ZERO,
            payload = "6to8".toByteArray(Charsets.US_ASCII) + byteArrayOf(0x10, 0x80.toByte()),
        )
        val decoded = IdentificationCodec.decodeReply(reply, DspModel.Mode6to8)
        assertTrue(decoded is IdentificationCodec.DecodedReply.Ok)
        val info = (decoded as IdentificationCodec.DecodedReply.Ok).deviceInfo
        assertEquals(DspModel.Mode6to8V8, info.model)
        assertEquals(true, info.is8VVersion)
    }

    @Test fun `time delay write multiplies stored units by sample-rate ordinal`() {
        val delays = TimeDelaySettings(IntArray(8) { it + 1 })
        val frame = TimeDelayCodec.encodeWrite(
            preset = PresetSlot.Preset2,
            delays = delays,
            sampleRate = com.github.iscle.gladendsp.data.protocol.SampleRate.SF48,
        )
        assertEquals(TimeDelayCodec.PAYLOAD_BYTES, frame.payload.size)
        // Channel 0: 1 unit × SF48 ordinal (1) = 0x0001 big-endian.
        assertEquals(0x00.toByte(), frame.payload[0])
        assertEquals(0x01.toByte(), frame.payload[1])
        // Channel 7: 8 units × 1 = 0x0008.
        assertEquals(0x00.toByte(), frame.payload[14])
        assertEquals(0x08.toByte(), frame.payload[15])
        assertEquals(PresetSlot.Preset2, frame.status.preset())
    }

    @Test fun `time delay at 96 kHz doubles the wire value`() {
        val delays = TimeDelaySettings(IntArray(8) { 10 })
        val frame = TimeDelayCodec.encodeWrite(
            preset = PresetSlot.Preset1,
            delays = delays,
            sampleRate = com.github.iscle.gladendsp.data.protocol.SampleRate.SF96,
        )
        // 10 × SF96 ordinal (2) = 20 = 0x0014.
        assertEquals(0x00.toByte(), frame.payload[0])
        assertEquals(0x14.toByte(), frame.payload[1])
    }

    @Test fun `time delay read encodes a read-request frame with empty payload`() {
        val frame = TimeDelayCodec.encodeRead(PresetSlot.Preset3)
        assertTrue(frame.status.isReadRequest())
        assertEquals(0, frame.payload.size)
    }

    @Test fun `level write marks mute with 0xFF`() {
        val levels = LevelSettings().withMute(2, true)
        val frame = LevelCodec.encodeWrite(PresetSlot.Preset1, levels, firmwareVersion = 1.2)
        assertEquals(0xFF.toByte(), frame.payload[2])
        // Pre-mute level stored in byte[ch+8] on newer firmware.
        assertEquals(LevelSettings.DEFAULT_RAW.toByte(), frame.payload[10])
    }

    @Test fun `level read round-trips through reply`() {
        val levels = LevelSettings(
            rawLevels = IntArray(8) { 30 + it },
            mutes = BooleanArray(8).also { it[5] = true },
        )
        val write = LevelCodec.encodeWrite(PresetSlot.Preset1, levels, firmwareVersion = 1.2)
        // Simulate a reply that echoes the same bytes back from the device.
        val reply = Frame(
            cmd = Opcodes.GAIN_LEVEL_RX,
            port = 1,
            status = StatusByte(PresetSlot.Preset1),
            payload = write.payload,
        )
        val decoded = LevelCodec.decodeRead(reply)
        assertEquals(levels.mutes.toList(), decoded?.mutes?.toList())
    }

    @Test fun `phase write round-trip`() {
        val phase = PhaseSettings().withChannel(1, true).withChannel(6, true)
        val frame = PhaseShiftCodec.encodeWrite(PresetSlot.Preset1, phase)
        val reply = Frame(
            cmd = Opcodes.PHASE_SHIFT_RX,
            port = 1,
            status = StatusByte(PresetSlot.Preset1),
            payload = frame.payload,
        )
        val decoded = PhaseShiftCodec.decodeRead(reply)
        assertEquals(phase, decoded)
    }

    @Test fun `preset-change ack returns the new preset`() {
        val reply = Frame(
            cmd = Opcodes.PRESET_CHANGE_RX,
            port = 0,
            status = StatusByte(PresetSlot.Preset3),
            payload = byteArrayOf(0x00),
        )
        val decoded = PresetChangeCodec.decodeAck(reply)
        assertEquals(PresetSlot.Preset3, decoded.getOrThrow())
    }

    @Test fun `preset-change ack flags device errors`() {
        val reply = Frame(
            cmd = Opcodes.PRESET_CHANGE_RX,
            port = 0,
            status = StatusByte(PresetSlot.Preset1),
            payload = byteArrayOf(0x42),
        )
        val decoded = PresetChangeCodec.decodeAck(reply)
        assertTrue(decoded.isFailure)
    }
}
