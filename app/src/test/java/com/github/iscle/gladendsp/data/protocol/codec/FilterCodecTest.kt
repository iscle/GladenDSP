package com.github.iscle.gladendsp.data.protocol.codec

import com.github.iscle.gladendsp.data.protocol.Frame
import com.github.iscle.gladendsp.data.protocol.Opcodes
import com.github.iscle.gladendsp.data.protocol.StatusByte
import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.PresetSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class FilterCodecTest {

    @Test fun `encodeRead sets read flag and uses componentIndex as port`() {
        val frame = FilterCodec.encodeRead(PresetSlot.Preset1, componentIndex = 42)
        assertEquals(Opcodes.FILTER_TX, frame.cmd)
        assertEquals(42.toByte(), frame.port)
        assertEquals(true, frame.status.isReadRequest())
        assertEquals(0, frame.payload.size)
    }

    @Test fun `encodeWrite produces a 29-byte payload (coefficients + real values)`() {
        val filter = BiQuadFilter(
            enabled = true,
            type = BiQuadFilter.FilterType.LowPass,
            slewRate = BiQuadFilter.SlewRate.SR24dB,
            frequencyHz = 2_500,
            q = 0.707,
            gainDb = 0f,
            qSelection = BiQuadFilter.QSelection.Butterworth,
        )
        val frame = FilterCodec.encodeWrite(
            preset = PresetSlot.Preset2,
            componentIndex = 5,
            filter = filter,
            sampleRateHz = 48_000.0,
        )
        assertEquals(Opcodes.FILTER_TX, frame.cmd)
        assertEquals(5.toByte(), frame.port)
        assertEquals(false, frame.status.isReadRequest())
        assertEquals(FilterCodec.WRITE_PAYLOAD_BYTES, frame.payload.size)
        // High bit of real-values byte 0 (offset COEFFICIENT_BYTES) encodes "enabled".
        val realValuesStart = FilterCodec.COEFFICIENT_BYTES
        assertEquals(0x80.toByte(), (frame.payload[realValuesStart].toInt() and 0x80).toByte())
    }

    @Test fun `decodeReply round-trips a peaking EQ band`() {
        val filter = BiQuadFilter(
            enabled = true,
            type = BiQuadFilter.FilterType.EQ,
            frequencyHz = 1_000,
            q = 1.0,
            gainDb = 3.0f,
        )
        val write = FilterCodec.encodeWrite(
            preset = PresetSlot.Preset1,
            componentIndex = 37,
            filter = filter,
            sampleRateHz = 48_000.0,
        )
        // Reply payload is the 9-byte real-values block (offset 20..28 of the write) +
        // 3 bytes of firmware padding — only the first 9 carry data.
        val replyPayload = write.payload.copyOfRange(
            FilterCodec.COEFFICIENT_BYTES,
            FilterCodec.WRITE_PAYLOAD_BYTES,
        ) + ByteArray(3)
        val reply = Frame(Opcodes.FILTER_RX, 37, StatusByte(PresetSlot.Preset1), replyPayload)
        val decoded = FilterCodec.decodeReply(reply)
        assertNotNull(decoded)
        decoded!!
        assertEquals(filter.enabled, decoded.enabled)
        assertEquals(filter.type, decoded.type)
        assertEquals(filter.frequencyHz, decoded.frequencyHz)
        // q/gain go through 1.10 fixed-point — accept a small rounding error.
        assertEquals(filter.q, decoded.q, 1e-2)
        assertEquals(filter.gainDb, decoded.gainDb, 1e-2f)
    }
}
