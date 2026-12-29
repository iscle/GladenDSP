package com.github.iscle.gladendsp.domain.connection

import com.github.iscle.gladendsp.domain.model.Problem

/**
 * One-shot events from the connection layer that don't fit cleanly into the
 * level-triggered [ConnectionState] flow.
 *
 * State transitions (e.g. *Connected → Disconnected*) are always observable
 * via [com.github.iscle.gladendsp.domain.repository.ConnectionRepository.state],
 * but the *reason* for a transition isn't preserved there — these events
 * carry it through so the UI can notify the user (e.g. "USB unplugged").
 */
sealed interface ConnectionEvent {

    /**
     * The transport went down without an explicit `disconnect()` call —
     * cable unplugged, BT out of range, peer firmware crash, etc. The UI
     * should surface [reason] to the user and bounce them back to device
     * selection.
     */
    data class Lost(val reason: Problem) : ConnectionEvent
}
