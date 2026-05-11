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

    /**
     * Bytes received since the last successful TX that did *not* form a valid
     * Gladen frame. A non-zero count after a handshake failure usually means
     * "BT bridge is talking but the DSP isn't speaking Gladen" — different
     * from `0`, which means the device sent literally nothing.
     */
    @Volatile
    var unrecognizedRxSinceLastTx: Int = 0
        private set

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
        Timber.tag(TAG).i("connect(%s) requested", address)
        disconnect()

        if (!hasConnectPermission()) {
            Timber.tag(TAG).w("connect denied — missing BLUETOOTH_CONNECT")
            return@withContext Result.failure(SecurityException("BLUETOOTH_CONNECT permission not granted"))
        }
        val adapter = bluetoothAdapter()
        if (adapter == null || !adapter.isEnabled) {
            Timber.tag(TAG).w("connect denied — Bluetooth off or unavailable")
            return@withContext Result.failure(IOException("Bluetooth is off or unavailable"))
        }

        try {
            @SuppressLint("MissingPermission")
            val device = adapter.getRemoteDevice(address)
            val bondLabel = when (device.bondState) {
                android.bluetooth.BluetoothDevice.BOND_BONDED -> "BONDED"
                android.bluetooth.BluetoothDevice.BOND_BONDING -> "BONDING"
                android.bluetooth.BluetoothDevice.BOND_NONE -> "NONE"
                else -> "UNKNOWN(${device.bondState})"
            }
            Timber.tag(TAG).i(
                "Opening RFCOMM SPP socket to %s (name=%s, bond=%s)",
                address,
                runCatching { device.name }.getOrNull() ?: "?",
                bondLabel,
            )

            // Log every SDP record so we can verify the BT-Stick advertises the
            // standard SPP UUID we're using (and discover any vendor service we
            // could try as a fallback if SPP isn't the right pipe).
            @SuppressLint("MissingPermission")
            val advertised = runCatching { device.uuids?.map { it.uuid } }.getOrNull().orEmpty()
            if (advertised.isEmpty()) {
                Timber.tag(TAG).w("Device exposes no cached SDP UUIDs — Android may not have discovered services yet")
            } else {
                Timber.tag(TAG).i("Advertised UUIDs (%d):", advertised.size)
                advertised.forEach { uuid ->
                    val label = when (uuid) {
                        SPP_UUID -> " (standard SPP)"
                        else -> ""
                    }
                    Timber.tag(TAG).i("  • %s%s", uuid, label)
                }
                if (SPP_UUID !in advertised) {
                    Timber.tag(TAG).w(
                        "Standard SPP UUID %s is NOT in the advertised list — the device may use a vendor-specific RFCOMM service",
                        SPP_UUID,
                    )
                }
            }

            @SuppressLint("MissingPermission")
            adapter.cancelDiscovery()

            // Try the standard secure SPP socket first; if the BT bridge insists
            // on an unauthenticated link, fall back to insecure RFCOMM. For an
            // already-bonded device this almost always gives the same socket,
            // but a handful of vendor firmwares only accept one of the two.
            val sock = runCatching { openRfcomm(device, SPP_UUID, secure = true) }
                .getOrElse { primaryError ->
                    Timber.tag(TAG).w(primaryError, "Secure RFCOMM failed, retrying insecure")
                    openRfcomm(device, SPP_UUID, secure = false)
                }
            socket = sock
            readerJob = scope.launch { readLoop(sock.inputStream) }
            Timber.tag(TAG).i("Connected to %s — reader started", address)
            Result.success(Unit)
        } catch (e: IOException) {
            Timber.tag(TAG).e(e, "RFCOMM connect to %s failed", address)
            socket?.runCatching { close() }
            socket = null
            Result.failure(e)
        } catch (e: SecurityException) {
            Timber.tag(TAG).e(e, "BT permission denied while connecting to %s", address)
            Result.failure(e)
        }
    }

    @SuppressLint("MissingPermission")
    private fun openRfcomm(
        device: android.bluetooth.BluetoothDevice,
        uuid: UUID,
        secure: Boolean,
    ): BluetoothSocket {
        val sock = if (secure) {
            device.createRfcommSocketToServiceRecord(uuid)
        } else {
            device.createInsecureRfcommSocketToServiceRecord(uuid)
        }
        Timber.tag(TAG).d("RFCOMM connect attempt: secure=%s uuid=%s", secure, uuid)
        sock.connect()
        return sock
    }

    /** Close the socket and stop the read loop. Idempotent. */
    suspend fun disconnect() {
        if (socket != null || readerJob != null) {
            Timber.tag(TAG).i("Disconnecting")
        }
        readerJob?.cancel()
        readerJob = null
        socket?.runCatching { close() }
        socket = null
    }

    /** Send one frame, observing the inter-frame pacing the PC source uses. */
    suspend fun send(frame: Frame): Result<Unit> = sendMutex.withLock {
        val out: OutputStream = socket?.outputStream
            ?: run {
                Timber.tag(TAG).w("send dropped — socket not connected")
                return@withLock Result.failure(IOException("not connected"))
            }
        gateBetweenFrames()
        runCatching {
            val bytes = frame.encode()
            Timber.tag(TAG).d(
                "TX → cmd=0x%02X port=0x%02X status=0x%02X payload=%dB total=%dB raw=%s",
                frame.cmd.toInt() and 0xFF,
                frame.port.toInt() and 0xFF,
                frame.status.value.toInt() and 0xFF,
                frame.payload.size,
                bytes.size,
                hexPreview(bytes, bytes.size),
            )
            out.write(bytes)
            out.flush()
            lastSendAt = System.currentTimeMillis()
            unrecognizedRxSinceLastTx = 0
        }.onFailure { Timber.tag(TAG).w(it, "TX write failed") }
    }

    /**
     * Send raw bytes without the wire-protocol framing. Only used by the
     * firmware uploader — PC's `SerialCom.SendFirmware` writes each line of
     * the firmware file directly to the serial port, with no SOF/checksum.
     */
    suspend fun sendRaw(bytes: ByteArray): Result<Unit> = sendMutex.withLock {
        val out: OutputStream = socket?.outputStream
            ?: run {
                Timber.tag(TAG).w("sendRaw dropped — socket not connected")
                return@withLock Result.failure(IOException("not connected"))
            }
        gateBetweenFrames()
        runCatching {
            Timber.tag(TAG).d("TX raw → %dB", bytes.size)
            out.write(bytes)
            out.flush()
            lastSendAt = System.currentTimeMillis()
        }.onFailure { Timber.tag(TAG).w(it, "sendRaw write failed") }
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
                Timber.tag(TAG).d("RX raw %dB %s", n, hexPreview(buf, n))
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

    /** Hex preview of up to 16 bytes — handy for diagnosing "did the device send anything?". */
    private fun hexPreview(buf: ByteArray, len: Int): String {
        val n = minOf(len, 16)
        val sb = StringBuilder(n * 3 + 4)
        for (i in 0 until n) {
            if (i > 0) sb.append(' ')
            sb.append("%02X".format(buf[i].toInt() and 0xFF))
        }
        if (len > n) sb.append(" …")
        return sb.toString()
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
                Timber.tag(TAG).w(
                    "Non-Gladen byte at frame start: 0x%02X — DSP may be off, BT bridge talking back, or baud mismatch",
                    remaining[0].toInt() and 0xFF,
                )
                unrecognizedRxSinceLastTx++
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
                    val f = result.frame
                    Timber.tag(TAG).d(
                        "RX ← cmd=0x%02X port=0x%02X status=0x%02X payload=%dB",
                        f.cmd.toInt() and 0xFF,
                        f.port.toInt() and 0xFF,
                        f.status.value.toInt() and 0xFF,
                        f.payload.size,
                    )
                    _incoming.emit(f)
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
