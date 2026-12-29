package com.github.iscle.gladendsp.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ReconcileTest {

    private val connecting = listOf(Route.Devices, Route.Connecting("usb:1", null))

    @Test fun `a connection leads to the presets, an open session to the workspace`() {
        assertEquals(listOf(Route.Sync), reconcile(connecting, isLinked = true, hasSession = false))
        assertEquals(listOf(Route.Workspace), reconcile(listOf(Route.Sync), isLinked = true, hasSession = true))
        assertEquals(listOf(Route.Workspace), reconcile(listOf(Route.Devices, Route.PickModel), isLinked = false, hasSession = true))
    }

    @Test fun `losing the connection leaves the session's screens`() {
        val stack = listOf(Route.Workspace, Route.Settings)
        assertEquals(listOf(Route.Devices), reconcile(stack, isLinked = false, hasSession = false))
        assertEquals(listOf(Route.Devices), reconcile(listOf(Route.Sync), isLinked = false, hasSession = false))
    }

    @Test fun `choosing a device is not interrupted`() {
        assertSame(connecting, reconcile(connecting, isLinked = false, hasSession = false))
    }

    @Test fun `moving around within a session is not interrupted`() {
        val stack = listOf(Route.Workspace, Route.Settings, Route.Sync)
        assertSame(stack, reconcile(stack, isLinked = true, hasSession = true))
        // Sending presets closes the session while it runs.
        assertSame(stack, reconcile(stack, isLinked = true, hasSession = false))
    }
}
