package com.github.iscle.gladendsp.ui.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
sealed interface Route : NavKey {
    @Serializable
    data object Onboarding : Route

    @Serializable
    data object Devices : Route

    @Serializable
    data class Connecting(val address: String, val name: String?) : Route

    @Serializable
    data object PickModel : Route

    /** Loading presets from the processor, or sending them to it. */
    @Serializable
    data object Sync : Route

    @Serializable
    data object Workspace : Route

    @Serializable
    data object Settings : Route
}

/**
 * Where the app has to be, given the connection and whether presets are open.
 * Returns [stack] itself when it already fits.
 *
 * Screens never navigate into or out of a session themselves: a cable can be
 * pulled at any time, so the connection decides.
 */
fun reconcile(stack: List<Route>, isLinked: Boolean, hasSession: Boolean): List<Route> {
    val isInside = stack.any { it in SessionRoutes }
    return when {
        hasSession -> if (Route.Workspace in stack) stack else listOf(Route.Workspace)
        isLinked -> if (stack.lastOrNull() == Route.Sync) stack else listOf(Route.Sync)
        isInside -> listOf(Route.Devices)
        else -> stack
    }
}

private val SessionRoutes = setOf(Route.Sync, Route.Workspace, Route.Settings)
