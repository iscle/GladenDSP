package com.github.iscle.gladendsp.data.transport

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import com.github.iscle.gladendsp.data.protocol.Frame
import com.github.iscle.gladendsp.data.protocol.FrameLengths
import com.github.iscle.gladendsp.data.protocol.StatusByte
import com.github.iscle.gladendsp.di.IoDispatcher
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * USB-host (OTG) serial transport to the DSP.
 *
 * Mirrors the public surface of [BluetoothSppTransport] so the
 * [com.github.iscle.gladendsp.data.protocol.DataExchanger] doesn't care which
 * physical layer is underneath. The hard work — finding the right driver
 * (CDC-ACM / FTDI / CP210x / PL2303), claiming the interface, doing the
 * vendor-specific control transfer to set line coding — is delegated to the
 * `usb-serial-for-android` library.
 *
 * Connect by passing a [usbAddressFor]-prefixed address (e.g. `usb:1234:5678`),
 * or use [openFirstAvailable] from the connection layer when the user picks
 * the on-screen "Connect over USB" option.
 *
 * Permissions: USB host doesn't need a manifest permission, but it does need
 * the user to grant per-device access at runtime. [connect] handles the
 * request → grant → open flow and waits up to [PERMISSION_TIMEOUT_MS] for the
 * dialog dismissal.
 */
@Singleton
class UsbSerialTransport @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val io: CoroutineDispatcher,
) {

    private val _incoming = MutableSharedFlow<Frame>(extraBufferCapacity = 128)
    val incoming: Flow<Frame> = _incoming.asSharedFlow()

    private val sendMutex = Mutex()
    @Volatile
    private var lastSendAt: Long = 0L

    @Volatile
    var unrecognizedRxSinceLastTx: Int = 0
        private set

    private val scope = CoroutineScope(SupervisorJob() + io)
    private var readerJob: Job? = null
    private var port: UsbSerialPort? = null
    private var permissionReceiver: BroadcastReceiver? = null

    /**
     * Emits when the read loop dies and we still owned the port — i.e. the
     * cable was pulled or the device crashed without an explicit [disconnect]
     * call. Repository code subscribes to surface a user-visible event.
     */
    private val _unexpectedDisconnects = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val unexpectedDisconnects: SharedFlow<String> = _unexpectedDisconnects.asSharedFlow()

    val isOpen: Boolean get() = port?.isOpen == true

    /** Build the address scheme this transport recognises: `usb:<vid>:<pid>`. */
    fun usbAddressFor(device: UsbDevice): String =
        "usb:%04x:%04x".format(device.vendorId, device.productId)

    /**
     * Open the first usable USB serial device matching the [address] (vid:pid
     * tail) and start the read loop. The library auto-detects whether the
     * peripheral is a CDC-ACM, FTDI, CP210x, or PL2303 chip.
     */
    suspend fun connect(address: String): Result<Unit> = withContext(io) {
        disconnect()
        val device = findDeviceForAddress(address) ?: return@withContext Result.failure(
            IOException("No attached USB serial device matches $address")
        )
        connect(device)
    }

    /**
     * Open the given [device] directly. Used by the UI when the user picks
     * a specific device from the discovered list (e.g. when multiple USB
     * serial adapters are attached at once).
     */
    suspend fun connect(device: UsbDevice): Result<Unit> = withContext(io) {
        disconnect()
        val manager = usbManager() ?: return@withContext Result.failure(
            IOException("USB host service unavailable")
        )
        val driver = UsbSerialProber.getDefaultProber().probeDevice(device)
            ?: return@withContext Result.failure(
                IOException("No usb-serial driver recognises device ${device.deviceName} (vid=0x%04x pid=0x%04x)".format(device.vendorId, device.productId))
            )

        if (!manager.hasPermission(device)) {
            val granted = requestPermissionAndWait(manager, device)
            if (!granted) return@withContext Result.failure(
                IOException("USB permission denied for ${device.deviceName}")
            )
        }

        val connection = manager.openDevice(device) ?: return@withContext Result.failure(
            IOException("openDevice returned null for ${device.deviceName}")
        )

        try {
            val serialPort = driver.ports.firstOrNull() ?: throw IOException(
                "Driver ${driver.javaClass.simpleName} exposes no ports"
            )
            serialPort.open(connection)
            serialPort.setParameters(
                BAUD_RATE,
                DATA_BITS,
                UsbSerialPort.STOPBITS_1,
                UsbSerialPort.PARITY_NONE,
            )
            port = serialPort
            readerJob = scope.launch { readLoop(serialPort) }
            Timber.i(
                "Connected: %s driver=%s vid=0x%04x pid=0x%04x baud=%d",
                device.deviceName,
                driver.javaClass.simpleName,
                device.vendorId,
                device.productId,
                BAUD_RATE,
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "USB connect failed")
            runCatching { connection.close() }
            port = null
            Result.failure(e)
        }
    }

    suspend fun disconnect() {
        if (port != null || readerJob != null) {
            Timber.i("Disconnecting USB")
        }
        readerJob?.cancel()
        readerJob = null
        port?.runCatching { close() }
        port = null
    }

    suspend fun send(frame: Frame): Result<Unit> = sendMutex.withLock {
        val p = port ?: run {
            Timber.w("send dropped — USB not connected")
            return@withLock Result.failure(IOException("USB not connected"))
        }
        gateBetweenFrames()
        runCatching {
            val bytes = frame.encode()
            Timber.d(
                "TX → cmd=0x%02X port=0x%02X status=0x%02X payload=%dB total=%dB raw=%s",
                frame.cmd.toInt() and 0xFF,
                frame.port.toInt() and 0xFF,
                frame.status.value.toInt() and 0xFF,
                frame.payload.size,
                bytes.size,
                hexPreview(bytes, bytes.size),
            )
            p.write(bytes, WRITE_TIMEOUT_MS)
            lastSendAt = System.currentTimeMillis()
            unrecognizedRxSinceLastTx = 0
        }.onFailure { Timber.w(it, "USB TX write failed") }
    }

    suspend fun sendRaw(bytes: ByteArray): Result<Unit> = sendMutex.withLock {
        val p = port ?: run {
            Timber.w("sendRaw dropped — USB not connected")
            return@withLock Result.failure(IOException("USB not connected"))
        }
        gateBetweenFrames()
        runCatching {
            Timber.d("TX raw → %dB", bytes.size)
            p.write(bytes, WRITE_TIMEOUT_MS)
            lastSendAt = System.currentTimeMillis()
        }.onFailure { Timber.w(it, "USB sendRaw failed") }
    }

    private suspend fun gateBetweenFrames() {
        val sinceLast = System.currentTimeMillis() - lastSendAt
        if (sinceLast in 0 until INTER_FRAME_GATE_MS) {
            delay(INTER_FRAME_GATE_MS - sinceLast)
        }
    }

    private suspend fun readLoop(p: UsbSerialPort) {
        val buf = ByteArray(MAX_READ_BYTES)
        var pending = ByteArray(0)
        var failureReason: String? = null
        try {
            while (true) {
                val n = p.read(buf, READ_TIMEOUT_MS)
                if (n <= 0) continue
                Timber.d("RX raw %dB %s", n, hexPreview(buf, n))
                pending += buf.copyOfRange(0, n)
                pending = drainFrames(pending)
            }
        } catch (e: IOException) {
            Timber.e(e, "USB read error")
            failureReason = e.message?.takeIf { it.isNotBlank() } ?: "USB read error"
        } finally {
            releaseIfStillOwned(
                owned = p,
                get = { port },
                set = { port = it },
                close = { it.close() },
                onReleased = {
                    // Only fires when the loop died unexpectedly — an explicit
                    // disconnect() would have already nulled out `port`.
                    _unexpectedDisconnects.tryEmit(failureReason ?: "USB device disconnected")
                },
            )
        }
    }

    private suspend fun drainFrames(buf: ByteArray): ByteArray {
        var remaining = buf
        while (true) {
            if (remaining.size < Frame.HEADER_BYTES) return remaining
            if (remaining[0] != Frame.SOF_MARKER) {
                Timber.w(
                    "Non-Gladen byte at frame start: 0x%02X",
                    remaining[0].toInt() and 0xFF,
                )
                unrecognizedRxSinceLastTx++
                remaining = remaining.copyOfRange(1, remaining.size)
                continue
            }
            val cmd = remaining[1]
            val portByte = remaining[2]
            val status = StatusByte(remaining[3])
            val expected = FrameLengths.replyLengthFor(cmd, status, portByte) ?: run {
                Timber.d("Unknown opcode 0x%02X, resyncing", cmd.toInt() and 0xFF)
                remaining = remaining.copyOfRange(1, remaining.size)
                continue
            }
            if (remaining.size < expected) return remaining

            when (val result = Frame.decode(remaining, length = expected)) {
                is Frame.DecodeResult.Ok -> {
                    val f = result.frame
                    Timber.d(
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
                    Timber.d("Skip %d bytes: %s", result.bytesToSkip, result.reason)
                    remaining = remaining.copyOfRange(result.bytesToSkip, remaining.size)
                }

                Frame.DecodeResult.Incomplete -> return remaining
            }
        }
    }

    private fun findDeviceForAddress(address: String): UsbDevice? {
        val manager = usbManager() ?: return null
        return manager.deviceList.values.firstOrNull { usbAddressFor(it) == address }
    }

    private suspend fun requestPermissionAndWait(
        manager: UsbManager,
        device: UsbDevice,
    ): Boolean {
        val granted = CompletableDeferred<Boolean>()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action != ACTION_USB_PERMISSION) return
                val ok = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                Timber.i(
                    "USB permission %s for %s",
                    if (ok) "granted" else "denied",
                    device.deviceName,
                )
                granted.complete(ok)
            }
        }
        val filter = IntentFilter(ACTION_USB_PERMISSION)
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(receiver, filter)
        }
        permissionReceiver = receiver

        val flags = if (Build.VERSION.SDK_INT >= 31) {
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val intent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(ACTION_USB_PERMISSION).setPackage(context.packageName),
            flags,
        )
        Timber.i("Requesting USB permission for %s", device.deviceName)
        manager.requestPermission(device, intent)

        val ok = withTimeoutOrNull(PERMISSION_TIMEOUT_MS) { granted.await() } ?: false
        runCatching { context.unregisterReceiver(receiver) }
        permissionReceiver = null
        return ok
    }

    private fun usbManager(): UsbManager? =
        context.getSystemService(Context.USB_SERVICE) as? UsbManager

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

    companion object {
        const val USB_ADDRESS_PREFIX = "usb:"

        private const val ACTION_USB_PERMISSION = "com.github.iscle.gladendsp.USB_PERMISSION"

        // 38400 8N1 matches the rate the PC `SerialCom.cs` opens the COM port at.
        private const val BAUD_RATE = 38_400
        private const val DATA_BITS = 8

        private const val WRITE_TIMEOUT_MS = 500
        private const val READ_TIMEOUT_MS = 50
        private const val MAX_READ_BYTES = 256
        private const val INTER_FRAME_GATE_MS = 20L
        private const val PERMISSION_TIMEOUT_MS = 30_000L
    }
}
