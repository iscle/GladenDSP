package com.github.iscle.gladendsp.data.transport

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.github.iscle.gladendsp.di.IoDispatcher
import com.github.iscle.gladendsp.domain.model.Problem
import com.github.iscle.gladendsp.domain.model.ProblemException
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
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
import timber.log.Timber

/**
 * Bluetooth Classic SPP (RFCOMM) link to the DSP.
 *
 * The Gladen / Mosconi processors speak RS-232 over UART; on the other end is a
 * Bluetooth-to-serial bridge, which advertises the standard Serial Port Profile.
 *
 * Callers must already hold BLUETOOTH_CONNECT (API 31+) before invoking
 * [connect]; the request flow is the UI's responsibility.
 */
@Singleton
class BluetoothSppTransport @Inject constructor(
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
    private var socket: BluetoothSocket? = null

    @SuppressLint("MissingPermission")
    override suspend fun connect(address: String): Result<Unit> = withContext(io) {
        disconnect()

        if (!hasConnectPermission()) {
            return@withContext Result.failure(ProblemException(Problem.BluetoothPermissionMissing))
        }
        val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
        if (adapter == null || !adapter.isEnabled) {
            return@withContext Result.failure(ProblemException(Problem.BluetoothOff))
        }

        try {
            val device = adapter.getRemoteDevice(address)
            Timber.i("Opening RFCOMM to %s (bond=%d)", address, device.bondState)
            // Discovery slows an RFCOMM connection down to the point of failing.
            if (hasScanPermission()) adapter.cancelDiscovery()

            val sock = openRfcomm(device)
            readerJob = scope.launch { readLoop(sock) }
            Timber.i("Connected to %s", address)
            Result.success(Unit)
        } catch (e: IOException) {
            Timber.w(e, "RFCOMM connect to %s failed", address)
            disconnect()
            Result.failure(ProblemException(Problem.BluetoothUnreachable, e))
        }
    }

    /**
     * Some bridges insist on an unauthenticated link, so an insecure socket is
     * the second try. The socket is published before it connects so that
     * [disconnect] can abort the blocking call.
     */
    @SuppressLint("MissingPermission")
    private suspend fun openRfcomm(device: BluetoothDevice): BluetoothSocket {
        try {
            return device.createRfcommSocketToServiceRecord(SPP_UUID).also {
                socket = it
                it.connect()
            }
        } catch (e: IOException) {
            currentCoroutineContext().ensureActive()
            Timber.w(e, "Secure RFCOMM failed, retrying insecure")
            socket?.runCatching { close() }
        }
        return device.createInsecureRfcommSocketToServiceRecord(SPP_UUID).also {
            socket = it
            it.connect()
        }
    }

    override suspend fun disconnect() {
        readerJob?.cancel()
        readerJob = null
        val open = socket
        socket = null
        open?.runCatching { close() }
    }

    override suspend fun send(bytes: ByteArray): Result<Unit> = withContext(io) {
        val out = socket?.outputStream
            ?: return@withContext Result.failure(ProblemException(Problem.LinkBroken))
        try {
            Timber.d("TX %s", bytes.toHex())
            out.write(bytes)
            out.flush()
            Result.success(Unit)
        } catch (e: IOException) {
            Timber.w(e, "Bluetooth write failed")
            Result.failure(ProblemException(Problem.LinkBroken, e))
        }
    }

    private suspend fun readLoop(owned: BluetoothSocket) {
        val buf = ByteArray(READ_BUFFER_BYTES)
        try {
            val input = owned.inputStream
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                Timber.d("RX %s", buf.toHex(n))
                _incoming.emit(buf.copyOf(n))
            }
        } catch (e: IOException) {
            Timber.w(e, "Bluetooth read failed")
        } finally {
            releaseIfStillOwned(
                owned = owned,
                get = { socket },
                set = { socket = it },
                close = { it.close() },
                onReleased = { _unexpectedDisconnects.tryEmit(Problem.BluetoothLost) },
            )
        }
    }

    private fun hasConnectPermission() =
        Build.VERSION.SDK_INT < 31 || isGranted(Manifest.permission.BLUETOOTH_CONNECT)

    private fun hasScanPermission() =
        Build.VERSION.SDK_INT < 31 || isGranted(Manifest.permission.BLUETOOTH_SCAN)

    private fun isGranted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val READ_BUFFER_BYTES = 64
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }
}
