package com.github.iscle.gladendsp.data.transport

import kotlinx.coroutines.flow.Flow

/**
 * A raw byte pipe to the DSP. Framing, pacing and retries belong to
 * [com.github.iscle.gladendsp.data.protocol.DataExchanger].
 */
interface SerialTransport {

    /** Bytes as they arrive, in chunks of arbitrary size. */
    val incoming: Flow<ByteArray>

    /** Emits a reason when the link dies without a call to [disconnect]. */
    val unexpectedDisconnects: Flow<String>

    /** Opens the link, closing any earlier one first. */
    suspend fun connect(address: String): Result<Unit>

    /** Closes the link, aborting a [connect] in progress. Idempotent. */
    suspend fun disconnect()

    suspend fun send(bytes: ByteArray): Result<Unit>
}

/** Bytes as text for the log. */
internal fun ByteArray.toHex(length: Int = size): String =
    asList().subList(0, length).joinToString(" ") { "%02X".format(it) }
