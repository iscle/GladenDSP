package com.github.iscle.gladendsp.data.transport

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression coverage for the disconnect-then-reconnect freeze: when the
 * cancelled read loop's `finally` ran *after* a new connect had already
 * swapped a fresh socket/port into the shared field, the naive version would
 * null out the new session and the UI got stuck on "Starting…". The helper
 * has to clear the field only when it still points at the loop's own resource.
 */
class OwnedResourceTest {

    private class Resource {
        var closed = false
        fun close() { closed = true }
    }

    @Test fun `clears the shared ref and closes the resource when still owned`() {
        val r = Resource()
        var current: Resource? = r
        releaseIfStillOwned(owned = r, get = { current }, set = { current = it }, close = { it.close() })
        assertNull(current)
        assertTrue("resource should be closed", r.closed)
    }

    @Test fun `leaves the new session alone when ownership has moved on`() {
        val old = Resource()
        val newer = Resource()
        var current: Resource? = newer
        releaseIfStillOwned(
            owned = old,
            get = { current },
            set = { current = it },
            close = { it.close() },
        )
        assertSame("must not clobber the new session", newer, current)
        assertFalse("must not close the new resource", newer.closed)
        // Old resource is also left untouched — disconnect() already closed it
        // and the helper is intentionally only responsible for shared state.
        assertFalse("must not double-close the old resource", old.closed)
    }

    @Test fun `is a no-op when the shared ref has already been cleared`() {
        val r = Resource()
        var current: Resource? = null
        releaseIfStillOwned(owned = r, get = { current }, set = { current = it }, close = { it.close() })
        assertNull(current)
        assertFalse(r.closed)
    }

    @Test fun `swallows exceptions thrown by the close callback`() {
        val r = Resource()
        var current: Resource? = r
        // Should not throw — Timber-logged warning is acceptable; what matters
        // is the shared ref still gets cleared so the next connect can run.
        releaseIfStillOwned(
            owned = r,
            get = { current },
            set = { current = it },
            close = { error("device hardware threw on close") },
        )
        assertNull(current)
    }
}
