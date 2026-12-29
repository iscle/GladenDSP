package com.github.iscle.gladendsp.data.transport

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.github.iscle.gladendsp.di.IoDispatcher
import com.github.iscle.gladendsp.domain.model.Problem
import com.github.iscle.gladendsp.domain.model.ProblemException
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber

/**
 * USB-host (OTG) serial link to the DSP.
 *
 * Finding the driver (CDC-ACM, FTDI, CP210x, PL2303), claiming the interface and
 * setting the line coding is delegated to `usb-serial-for-android`.
 *
 * Addresses look like `usb:1a86:7523` (see [usbAddress]). USB host needs no
 * manifest permission, but the user has to grant access to each device:
 * [connect] asks and waits up to [PERMISSION_TIMEOUT_MS] for the answer.
 */
@Singleton
class UsbSerialTransport @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : SerialTransport {

    private val _incoming = MutableSharedFlow<ByteArray>(extraBufferCapacity = 128)
    override val incoming: Flow<ByteArray> = _incoming.asSharedFlow()

    private val _unexpectedDisconnects = MutableSharedFlow<Problem>(extraBufferCapacity = 4)
    override val unexpectedDisconnects: Flow<Problem> = _unexpectedDisconnects.asSharedFlow()

    private val scope = CoroutineScope(SupervisorJob() + io)
    private var readerJob: Job? = null

    @Volatile
    private var port: UsbSerialPort? = null

    override suspend fun connect(address: String): Result<Unit> = withContext(io) {
        disconnect()
        try {
            val opened = open(address)
            port = opened
            readerJob = scope.launch { readLoop(opened) }
            Timber.i("Connected to %s with %s", address, opened.driver.javaClass.simpleName)
            Result.success(Unit)
        } catch (e: IOException) {
            Timber.w(e, "USB connect to %s failed", address)
            Result.failure(e)
        }
    }

    private suspend fun open(address: String): UsbSerialPort {
        val manager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
            ?: throw ProblemException(Problem.UsbUnsupportedByPhone)
        val device = manager.deviceList.values.firstOrNull { it.usbAddress == address }
            ?: throw ProblemException(Problem.UsbNotPluggedIn)
        val serialPort = UsbSerialProber.getDefaultProber().probeDevice(device)?.ports?.firstOrNull()
            ?: throw ProblemException(Problem.UsbAdapterUnsupported)
        if (!manager.hasPermission(device) && !requestPermission(manager, device)) {
            throw ProblemException(Problem.UsbAccessDenied)
        }
        val connection = manager.openDevice(device)
            ?: throw ProblemException(Problem.UsbOpenFailed)
        try {
            serialPort.open(connection)
            serialPort.setParameters(BAUD_RATE, DATA_BITS, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)
        } catch (e: IOException) {
            connection.close()
            throw ProblemException(Problem.UsbOpenFailed, e)
        }
        return serialPort
    }

    override suspend fun disconnect() {
        readerJob?.cancel()
        readerJob = null
        val open = port
        port = null
        open?.runCatching { close() }
    }

    override suspend fun send(bytes: ByteArray): Result<Unit> = withContext(io) {
        val open = port ?: return@withContext Result.failure(ProblemException(Problem.LinkBroken))
        try {
            Timber.d("TX %s", bytes.toHex())
            open.write(bytes, WRITE_TIMEOUT_MS)
            Result.success(Unit)
        } catch (e: IOException) {
            Timber.w(e, "USB write failed")
            Result.failure(ProblemException(Problem.LinkBroken, e))
        }
    }

    private suspend fun readLoop(owned: UsbSerialPort) {
        val buf = ByteArray(READ_BUFFER_BYTES)
        try {
            while (true) {
                currentCoroutineContext().ensureActive()
                val n = owned.read(buf, READ_TIMEOUT_MS)
                if (n <= 0) continue
                Timber.d("RX %s", buf.toHex(n))
                _incoming.emit(buf.copyOf(n))
            }
        } catch (e: IOException) {
            Timber.w(e, "USB read failed")
        } finally {
            releaseIfStillOwned(
                owned = owned,
                get = { port },
                set = { port = it },
                close = { it.close() },
                onReleased = { _unexpectedDisconnects.tryEmit(Problem.UsbUnplugged) },
            )
        }
    }

    private suspend fun requestPermission(manager: UsbManager, device: UsbDevice): Boolean {
        val granted = CompletableDeferred<Boolean>()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                granted.complete(intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false))
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(ACTION_USB_PERMISSION),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        try {
            // Mutable because the system adds the answer to the intent.
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            val intent = Intent(ACTION_USB_PERMISSION).setPackage(context.packageName)
            manager.requestPermission(device, PendingIntent.getBroadcast(context, 0, intent, flags))
            return withTimeoutOrNull(PERMISSION_TIMEOUT_MS) { granted.await() } ?: false
        } finally {
            context.unregisterReceiver(receiver)
        }
    }

    companion object {
        const val USB_ADDRESS_PREFIX = "usb:"

        /** Stable across re-plugging, unlike [UsbDevice.getDeviceName]. */
        val UsbDevice.usbAddress: String
            get() = "$USB_ADDRESS_PREFIX%04x:%04x".format(vendorId, productId)

        private const val ACTION_USB_PERMISSION = "com.github.iscle.gladendsp.USB_PERMISSION"

        // 38400 8N1 matches the rate the PC `SerialCom.cs` opens the COM port at.
        private const val BAUD_RATE = 38_400
        private const val DATA_BITS = 8

        private const val WRITE_TIMEOUT_MS = 500
        private const val READ_TIMEOUT_MS = 50
        private const val READ_BUFFER_BYTES = 256
        private const val PERMISSION_TIMEOUT_MS = 30_000L
    }
}
