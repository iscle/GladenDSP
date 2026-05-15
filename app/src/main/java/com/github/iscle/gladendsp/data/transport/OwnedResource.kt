package com.github.iscle.gladendsp.data.transport

import timber.log.Timber

/**
 * Race-safe cleanup for a shared "currently open" reference (the BT socket
 * or USB serial port held by the transport singleton).
 *
 * The transport launches a long-running read loop against [owned]. If the
 * user issues `disconnect()` and then immediately `connect()`, the cancelled
 * read loop's `finally` runs **after** the new connect has already swapped a
 * fresh resource into the shared field. A naive `socket = null` in the finally
 * would then null out the new session and freeze it (reconnect-stuck-on-
 * "Starting…" regression — see `BluetoothSppTransport`/`UsbSerialTransport`).
 *
 * Callers wire [get] and [set] to the shared field and only clear it if
 * [get] still returns the value the loop was originally given.
 */
internal inline fun <T : Any> releaseIfStillOwned(
    owned: T,
    get: () -> T?,
    set: (T?) -> Unit,
    close: (T) -> Unit,
    onReleased: () -> Unit = {},
) {
    if (get() === owned) {
        runCatching { close(owned) }.onFailure { Timber.w(it, "release close failed") }
        set(null)
        // Loop exited without an explicit disconnect having cleared us first —
        // this is the "transport died on us" case and the transport will
        // typically want to surface it as an unexpected-disconnect event.
        onReleased()
    }
}
