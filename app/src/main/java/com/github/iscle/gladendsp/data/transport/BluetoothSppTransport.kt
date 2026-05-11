package com.github.iscle.gladendsp.data.transport

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.github.iscle.gladendsp.data.protocol.Frame
import com.github.iscle.gladendsp.data.protocol.FrameLengths
import com.github.iscle.gladendsp.data.protocol.StatusByte
import com.github.iscle.gladendsp.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Bluetooth Classic SPP (RFCOMM) link to the DSP.
 *
 * The Gladen / Mosconi processors speak RS-232 over UART; we assume a paired
 * Bluetooth-to-serial bridge (or a BT-equipped board) on the other end. The
 * SPP service UUID `00001101-…` is the standard Serial Port Profile and is
 * what every commodity BT-serial dongle advertises.
 *
 * Threading:
 *   - one read coroutine on [IoDispatcher] decodes wire frames byte-by-byte
 *     from [BluetoothSocket.inputStream] and emits them on [incoming],
 *   - writes go through [sendMutex] with a 20 ms inter-frame gate.
 *
 * Permissions: callers must already hold BLUETOOTH_CONNECT (API 31+) before
 * invoking [connect]; the request flow is the UI's responsibility.
 */
@Singleton
class BluetoothSppTransport @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val io: CoroutineDispatcher,
) {

    private val _incoming = MutableSharedFlow<Frame>(extraBufferCapacity = 128)
    val incoming: Flow<Frame> = _incoming.asSharedFlow()

    private val sendMutex = Mutex()
    @Volatile
    private var lastSendAt: Long = 0L

    private val scope = CoroutineScope(SupervisorJob() + io)
    private var readerJob: Job? = null
    private var socket: BluetoothSocket? = null

    /** Whether [connect] has succeeded and the socket is still open. */
    val isOpen: Boolean get() = socket?.isConnected == true

    /**
     * Open an RFCOMM SPP socket to the device at [address] and start the read
     * loop. Returns `failure` on permission denial, BT off, or socket errors —
     * `success` after the socket is connected and the reader is running.
     */
    suspend fun connect(address: String): Result<Unit> = withContext(io) {
        disconnect()

        if (!hasConnectPermission()) {
            return@withContext Result.failure(SecurityException("BLUETOOTH_CONNECT permission not granted"))
        }
        val adapter = bluetoothAdapter()
        if (adapter == null || !adapter.isEnabled) {
            return@withContext Result.failure(IOException("Bluetooth is off or unavailable"))
        }

        try {
            @SuppressLint("MissingPermission")
            val device = adapter.getRemoteDevice(address)

            @SuppressLint("MissingPermission")
            val sock = device.createRfcommSocketToServiceRecord(SPP_UUID)
            @SuppressLint("MissingPermission")
            adapter.cancelDiscovery()
            sock.connect()
            socket = sock
            readerJob = scope.launch { readLoop(sock.inputStream) }
            Timber.tag(TAG).i("Connected to %s", address)
            Result.success(Unit)
        } catch (e: IOException) {
            Timber.tag(TAG).e(e, "BT connect failed")
            socket?.runCatching { close() }
            socket = null
            Result.failure(e)
        } catch (e: SecurityException) {
            Timber.tag(TAG).e(e, "BT permission denied")
            Result.failure(e)
        }
    }

    /** Close the socket and stop the read loop. Idempotent. */
    suspend fun disconnect() {
        readerJob?.cancel()
        readerJob = null
        socket?.runCatching { close() }
        socket = null
    }

    /** Send one frame, observing the inter-frame pacing the PC source uses. */
    suspend fun send(frame: Frame): Result<Unit> = sendMutex.withLock {
        val out: OutputStream = socket?.outputStream
            ?: return@withLock Result.failure(IOException("not connected"))
        gateBetweenFrames()
        runCatching {
            out.write(frame.encode())
            out.flush()
            lastSendAt = System.currentTimeMillis()
        }
    }

    /**
     * Send raw bytes without the wire-protocol framing. Only used by the
     * firmware uploader — PC's `SerialCom.SendFirmware` writes each line of
     * the firmware file directly to the serial port, with no SOF/checksum.
     */
    suspend fun sendRaw(bytes: ByteArray): Result<Unit> = sendMutex.withLock {
        val out: OutputStream = socket?.outputStream
            ?: return@withLock Result.failure(IOException("not connected"))
        gateBetweenFrames()
        runCatching {
            out.write(bytes)
            out.flush()
            lastSendAt = System.currentTimeMillis()
        }
    }

    private suspend fun gateBetweenFrames() {
        val sinceLast = System.currentTimeMillis() - lastSendAt
        if (sinceLast in 0 until INTER_FRAME_GATE_MS) {
            delay(INTER_FRAME_GATE_MS - sinceLast)
        }
    }

    /**
     * Byte-level reader. Buffers raw bytes and tries to decode after each
     * read — invalid frames are skipped one byte at a time to resync.
     */
    private suspend fun readLoop(input: InputStream) {
        val buf = ByteArray(MAX_FRAME_BYTES)
        var pending = ByteArray(0)
        try {
            while (true) {
                val n = input.read(buf)
                if (n < 0) {
                    Timber.tag(TAG).w("BT stream closed")
                    break
                }
                if (n == 0) continue
                pending += buf.copyOfRange(0, n)
                pending = drainFrames(pending)
            }
        } catch (e: IOException) {
            Timber.tag(TAG).e(e, "BT read error")
        } finally {
            socket?.runCatching { close() }
            socket = null
        }
    }

    /**
     * Extract zero-or-more standard-format frames from the front of [buf].
     *
     * Because byte 0 is a constant `0x07` sync marker (not a length), we peek
     * at the next three bytes (cmd + port + status), look up the expected
     * total length via [FrameLengths], and only then try to decode. If the
     * head bytes don't form a known frame we drop one byte and resync.
     */
    private suspend fun drainFrames(buf: ByteArray): ByteArray {
        var remaining = buf
        while (true) {
            if (remaining.size < Frame.HEADER_BYTES) return remaining
            if (remaining[0] != Frame.SOF_MARKER) {
                remaining = remaining.copyOfRange(1, remaining.size)
                continue
            }
            val cmd = remaining[1]
            val port = remaining[2]
            val status = StatusByte(remaining[3])
            val expected = FrameLengths.replyLengthFor(cmd, status, port) ?: run {
                Timber.tag(TAG).d("unknown opcode 0x%02X, resyncing", cmd.toInt() and 0xFF)
                remaining = remaining.copyOfRange(1, remaining.size)
                continue
            }
            if (remaining.size < expected) return remaining

            when (val result = Frame.decode(remaining, length = expected)) {
                is Frame.DecodeResult.Ok -> {
                    _incoming.emit(result.frame)
                    remaining = remaining.copyOfRange(expected, remaining.size)
                }

                is Frame.DecodeResult.Invalid -> {
                    Timber.tag(TAG).d("skip %d bytes: %s", result.bytesToSkip, result.reason)
                    remaining = remaining.copyOfRange(result.bytesToSkip, remaining.size)
                }

                Frame.DecodeResult.Incomplete -> return remaining
            }
        }
    }

    private fun bluetoothAdapter(): BluetoothAdapter? {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return manager?.adapter
    }

    private fun hasConnectPermission(): Boolean = if (android.os.Build.VERSION.SDK_INT >= 31) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
    } else {
        true
    }

    private companion object {
        const val TAG = "BluetoothSpp"
        const val INTER_FRAME_GATE_MS = 20L
        const val MAX_FRAME_BYTES = 64
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }
}
