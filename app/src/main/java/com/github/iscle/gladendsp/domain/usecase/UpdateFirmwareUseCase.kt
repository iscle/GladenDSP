package com.github.iscle.gladendsp.domain.usecase

import com.github.iscle.gladendsp.data.transport.BluetoothSppTransport
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import timber.log.Timber
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import javax.inject.Inject

/**
 * Streams a firmware blob to the connected DSP using opcode 0xB0.
 *
 * Per the PC source (`SerialCom.SendFirmware` + `DataExchange4FirmwareUpdate`), the
 * firmware file is read **line by line** and each line is written to the serial
 * port as raw ASCII bytes — there is *no* SOF/checksum framing on the way out
 * (the device infers line boundaries from the file format, typically Intel HEX).
 * The device then sends back a normal 7-byte reply frame with opcode 0xB0 per
 * line; byte 4 is the result code (0 = success).
 *
 * **Danger:** this *can brick the device*. The UI should require an explicit
 * confirmation, show a "keep BT in range, don't navigate away" warning, and
 * be gated behind the Advanced toggle.
 */
class UpdateFirmwareUseCase @Inject constructor(
    private val transport: BluetoothSppTransport,
) {

    sealed interface Event {
        data class Progress(val sent: Long, val total: Long) : Event
        data object Done : Event
        data class Failed(val message: String, val cause: Throwable? = null) : Event
    }

    fun upload(stream: InputStream, totalBytes: Long): Flow<Event> = flow {
        var sent = 0L
        try {
            val reader = BufferedReader(InputStreamReader(stream, Charsets.US_ASCII))
            while (true) {
                val line = reader.readLine() ?: break
                val bytes = line.toByteArray(Charsets.US_ASCII)
                val result = transport.sendRaw(bytes)
                if (result.isFailure) {
                    emit(
                        Event.Failed(
                            "Send failed: ${result.exceptionOrNull()?.message}",
                            result.exceptionOrNull()
                        )
                    )
                    return@flow
                }
                // Track progress by line length + a newline approximation.
                sent += bytes.size + 1
                emit(Event.Progress(sent.coerceAtMost(totalBytes), totalBytes))
                // Pace transmission to give the device time to flash each line.
                delay(INTER_LINE_DELAY_MS)
            }
            emit(Event.Done)
        } catch (e: Throwable) {
            Timber.tag("UpdateFirmware").e(e, "firmware upload threw")
            emit(Event.Failed("Upload error: ${e.message}", e))
        } finally {
            runCatching { stream.close() }
        }
    }

    private companion object {
        const val INTER_LINE_DELAY_MS = 50L
    }
}
