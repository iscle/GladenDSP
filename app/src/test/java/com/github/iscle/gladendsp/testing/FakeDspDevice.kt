package com.github.iscle.gladendsp.testing

import com.github.iscle.gladendsp.data.protocol.Checksum
import com.github.iscle.gladendsp.data.transport.SerialTransport
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.Problem
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * A DSP at the far end of a serial link.
 *
 * It is written against the frames of `SerialCom.cs` and shares nothing with the
 * app's codecs, so an encoder and a decoder that are wrong in the same way fail
 * here. Every slot remembers the raw bytes written to it and answers reads with
 * them; a malformed request gets no answer.
 */
class FakeDspDevice(
    private val model: DspModel = DspModel.Mode6to8,
    private val firmware: Int = 0x20,
    private val sampleRateCode: Int = 1,
    /** False leaves the memory erased, as on a unit that has never been written. */
    initialized: Boolean = true,
) : SerialTransport {

    class Slot {
        val sections = Array(SECTIONS + 1) { ByteArray(9) { ERASED } }
        val coefficients = arrayOfNulls<ByteArray>(SECTIONS + 1)
        val matrices = Array(6) { ByteArray(16) { ERASED } }
        val triggers = ByteArray(4) { ERASED }
        val levels = ByteArray(16) { ERASED }
        val delays = ByteArray(16) { ERASED }
        var phase: Byte = 0
    }

    val slots = List(4) { Slot().also { if (initialized) it.initialize() } }

    var activeSlot = 0
    var isMuted = false
        private set
    var volumeAdaption = false
    var remoteResets = 0
        private set

    /** Every request received, checksum included. */
    val requests = mutableListOf<ByteArray>()
    val connections = mutableListOf<String>()

    // Faults to inject.
    var isPowered = true
    var openError: IOException? = null
    /** Drops this many of the next replies. */
    var repliesToDrop = 0
    /** Result code for the acknowledgement of every write with this opcode. */
    var rejectedOpcode: Int? = null
    /** Sent before each reply, like line noise. */
    var noise = ByteArray(0)
    /** Called when a request arrives, before it is processed. */
    var onRequest: (ByteArray) -> Unit = {}

    override val incoming = MutableSharedFlow<ByteArray>(extraBufferCapacity = 1024)
    private val disconnects = MutableSharedFlow<Problem>(extraBufferCapacity = 4)
    override val unexpectedDisconnects: Flow<Problem> = disconnects
    private var isOpen = false

    override suspend fun connect(address: String): Result<Unit> {
        openError?.let { return Result.failure(it) }
        connections += address
        isOpen = true
        return Result.success(Unit)
    }

    override suspend fun disconnect() {
        isOpen = false
    }

    /** The cable is pulled or the phone walks out of range. */
    fun dropLink(reason: Problem) {
        isOpen = false
        disconnects.tryEmit(reason)
    }

    override suspend fun send(bytes: ByteArray): Result<Unit> {
        if (!isOpen) return Result.failure(IOException("link is closed"))
        requests += bytes
        onRequest(bytes)
        if (!isPowered) return Result.success(Unit)
        val reply = process(bytes) ?: return Result.success(Unit)
        if (repliesToDrop > 0) {
            repliesToDrop--
            return Result.success(Unit)
        }
        // Serial bridges cut a reply wherever they like.
        (noise + reply).toList().chunked(5).forEach { incoming.emit(it.toByteArray()) }
        return Result.success(Unit)
    }

    private fun process(request: ByteArray): ByteArray? {
        val opcode = request[1].toInt() and 0xFF
        val port = request[2].toInt() and 0xFF
        val status = request[3].toInt()
        if (request[0] != 0x07.toByte() || request.last() != Checksum.simpleCheck(request, request.size - 1)) return null
        if (opcode == 0x80) return identify(request.copyOfRange(4, request.size - 1).decodeToString())
        if (request[request.size - 2] != 0x0D.toByte()) return null

        val payload = request.copyOfRange(4, request.size - 2)
        val slot = slots[status and 0x03]
        val isRead = status and 0x10 != 0
        val data = if (isRead) read(slot, opcode, port, payload.size) else write(slot, opcode, port, payload)
        return data?.let { frame(opcode or 0x80, port, status, it) }
    }

    private fun identify(tag: String): ByteArray? {
        if (tag != model.identTx) return null
        val status = activeSlot or if (volumeAdaption) 0x08 else 0
        val rate = sampleRateCode or if (model == DspModel.Mode6to8V8) 0x80 else 0
        return frame(0x81, 0, status, model.identRx.toByteArray() + firmware.toByte() + rate.toByte())
    }

    private fun read(slot: Slot, opcode: Int, port: Int, payloadSize: Int): ByteArray? {
        if (payloadSize != if (opcode == 0x70) 1 else 0) return null
        return when (opcode) {
            0x62 -> slot.sections[port] + ByteArray(3)
            0x64 -> slot.delays
            0x67 -> slot.levels
            0x6D -> slot.matrices[port]
            0x70 -> byteArrayOf(slot.phase)
            0x4F -> slot.triggers + ByteArray(2)
            else -> null
        }
    }

    private fun write(slot: Slot, opcode: Int, port: Int, payload: ByteArray): ByteArray? {
        if (opcode == rejectedOpcode) return byteArrayOf(2)
        fun store(target: ByteArray): Boolean = (payload.size == target.size).also { if (it) payload.copyInto(target) }
        val accepted = when (opcode) {
            0x62 -> (payload.size == 29).also {
                if (it) {
                    slot.coefficients[port] = payload.copyOf(20)
                    slot.sections[port] = payload.copyOfRange(20, 29)
                }
            }
            0x64 -> store(slot.delays)
            0x67 -> store(slot.levels)
            0x6D -> store(slot.matrices[port])
            0x4F -> store(slot.triggers)
            0x70 -> { slot.phase = payload.single(); true }
            0x41 -> { volumeAdaption = payload.single() == 1.toByte(); true }
            0x44 -> { remoteResets++; payload.single() == ERASED }
            0x50 -> {
                activeSlot = payload.single().toInt() and 0x03
                isMuted = payload.single().toInt() and 0x80 != 0
                true
            }
            else -> false
        }
        return if (accepted) byteArrayOf(0) else null
    }

    private fun frame(opcode: Int, port: Int, status: Int, payload: ByteArray): ByteArray {
        val body = byteArrayOf(0x07, opcode.toByte(), port.toByte(), status.toByte()) + payload + 0x0D
        return body + Checksum.simpleCheck(body)
    }

    fun setPin(pin: String) = slots.forEach { slot ->
        val digits = pin.map { it.digitToInt().toByte() }.toByteArray()
        slot.matrices[5] = (digits + Checksum.crc8(digits)).copyOf(16)
    }

    private fun Slot.initialize() {
        for (i in 1..SECTIONS) sections[i] = if (i <= 36) UNUSED_FILTER.copyOf() else FLAT_BAND.copyOf()
        matrices.forEach { it.fill(0) }
        matrices[5].fill(ERASED, 0, 4)
        for (output in 0..3) matrices[1][output * 4] = 0x80.toByte()
        byteArrayOf(6, ERASED, ERASED, ERASED).copyInto(triggers)
        for (i in 0..7) {
            levels[i] = 0
            levels[i + 8] = 0x28
            delays[i * 2] = 0
            delays[i * 2 + 1] = sampleRateCode.toByte()
        }
    }

    private companion object {
        const val SECTIONS = 191
        const val ERASED: Byte = 0xFF.toByte()

        /** What the desktop app writes for a filter set to "Flat". */
        val UNUSED_FILTER = "06FEFF000000000000".hexToBytes()

        /** An enabled equalizer band at 1 kHz, Q 4, 0 dB. */
        val FLAT_BAND = "86FE0403E810000000".hexToBytes()
    }
}
