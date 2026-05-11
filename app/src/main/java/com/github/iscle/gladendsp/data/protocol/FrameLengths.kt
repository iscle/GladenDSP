package com.github.iscle.gladendsp.data.protocol

/**
 * Per-opcode reply-length lookup, used by [com.github.iscle.gladendsp.data.transport.BluetoothSppTransport]
 * to delimit frames as they arrive over the byte stream.
 *
 * Because byte 0 is a constant `0x07` sync marker (see [Frame]), the transport
 * can't use it to find frame boundaries. Instead it peeks at the first four
 * received bytes — `[SOF, cmd, port, status]` — and asks this table how many
 * total bytes a frame of that kind should take.
 *
 * For most opcodes the reply size depends on whether the original request was
 * a *read* (status bit 4 set) or a *write* (cleared).
 *
 * Reference: `Gladen6to8/Communication/SerialCom.cs` — every `SendXxx` method
 * sets `_expectedNumberOfReceivedBytes` to one of the values returned here.
 */
object FrameLengths {

    /**
     * Total length the device will send back for an RX opcode with the given
     * status / port. Returns `null` if the opcode isn't recognized as a known
     * reply — the transport will skip the byte and resync.
     */
    fun replyLengthFor(cmd: Byte, status: StatusByte, port: Byte): Int? {
        return when (cmd) {
            Opcodes.IDENTIFICATION_RX -> 12
            Opcodes.PRESET_CHANGE_RX -> 7
            Opcodes.PHASE_SHIFT_RX -> 7
            Opcodes.VOLUME_ADAPTION_RX -> 7
            Opcodes.FACTORY_DEFAULTS_RX -> 7
            Opcodes.FIRMWARE -> 7
            Opcodes.TIME_DELAY_RX -> if (status.isReadRequest()) 22 else 7
            Opcodes.GAIN_LEVEL_RX -> if (status.isReadRequest()) 22 else 7
            // Filter read reply = 4 header + 12 payload + 2 footer = 18 bytes
            // (PC's `_expectedNumberOfReceivedBytes = 18`; only first 9 payload bytes used).
            Opcodes.FILTER_RX -> if (status.isReadRequest()) 18 else 7
            // Mixer reads always return a 22-byte frame (4 header + 16-byte payload + 2 footer).
            // Port 1..4 = mixer matrix; port 5 = password (4 ASCII chars + CRC8 in the first
            // 5 payload bytes, the rest is firmware padding the PC source ignores).
            Opcodes.MIXER_RX -> if (status.isReadRequest()) 22 else 7
            Opcodes.MIXER_THRESHOLD_RX -> if (status.isReadRequest()) 12 else 7
            Opcodes.GUID_RX -> if (status.isReadRequest()) 21 else 7
            else -> null
        }
    }
}
