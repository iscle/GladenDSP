package com.github.iscle.gladendsp.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import com.github.iscle.gladendsp.domain.connection.ConnectionEvent
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.ui.feature.channel.ChannelInspectorScreen
import com.github.iscle.gladendsp.ui.feature.chart.ChartScreen
import com.github.iscle.gladendsp.ui.feature.connecting.ConnectingScreen
import com.github.iscle.gladendsp.ui.feature.delay.DelayScreen
import com.github.iscle.gladendsp.ui.feature.devices.DevicesScreen
import com.github.iscle.gladendsp.ui.feature.eq.EqScreen
import com.github.iscle.gladendsp.ui.feature.filters.FiltersScreen
import com.github.iscle.gladendsp.ui.feature.firmware.FirmwareScreen
import com.github.iscle.gladendsp.ui.feature.home.HomeScreen
import com.github.iscle.gladendsp.ui.feature.levels.LevelsScreen
import com.github.iscle.gladendsp.ui.feature.mixer.MixerScreen
import com.github.iscle.gladendsp.ui.feature.onboarding.OnboardingScreen
import com.github.iscle.gladendsp.ui.feature.pickmodel.PickModelScreen
import com.github.iscle.gladendsp.ui.feature.presets.PresetsScreen
import com.github.iscle.gladendsp.ui.feature.settings.SettingsScreen
import com.github.iscle.gladendsp.ui.feature.sync.SyncOnConnectScreen
import com.github.iscle.gladendsp.ui.feature.terminal.TerminalScreen

@Composable
fun GladenNavDisplay(
    startRoute: Route,
    modifier: Modifier = Modifier,
    monitor: ConnectionMonitorViewModel = hiltViewModel(),
) {
    val backStack = remember { mutableStateListOf<Any>(startRoute) }
    val popBack: () -> Unit = { backStack.removeLastOrNull() }
    val snackbarHostState = remember { SnackbarHostState() }

    val connectionState by monitor.state.collectAsStateWithLifecycle()
    val previousConnection = remember { mutableStateOf(connectionState) }
    LaunchedEffect(connectionState) {
        val prev = previousConnection.value
        // Only bounce back when an active session ends — Connected/Handshaking/
        // Connecting -> Disconnected. Starting from Disconnected (cold start)
        // must not auto-route or we'd overwrite the post-onboarding flow.
        val wasActive = prev is ConnectionState.Connected ||
            prev is ConnectionState.Handshaking ||
            prev is ConnectionState.Connecting
        if (wasActive && connectionState is ConnectionState.Disconnected) {
            val current = backStack.lastOrNull()
            if (current != Route.Devices &&
                current != Route.PickModel &&
                current != Route.Onboarding
            ) {
                backStack.resetTo(Route.Devices)
            }
        }
        previousConnection.value = connectionState
    }
    LaunchedEffect(Unit) {
        monitor.events.collect { event ->
            when (event) {
                is ConnectionEvent.Lost -> snackbarHostState.showSnackbar(
                    "Connection lost: ${event.reason}",
                )
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        NavDisplay(
            modifier = Modifier.fillMaxSize(),
            backStack = backStack,
            onBack = popBack,
        entryProvider = entryProvider {
            entry<Route.Onboarding> {
                OnboardingScreen(onContinue = { backStack.resetTo(Route.Devices) })
            }
            entry<Route.Devices> {
                DevicesScreen(
                    onConnect = { address, alias ->
                        backStack.add(Route.Connecting(address, alias))
                    },
                    onPickModel = { backStack.add(Route.PickModel) },
                )
            }
            entry<Route.Connecting> { key ->
                ConnectingScreen(
                    address = key.address,
                    alias = key.alias,
                    onConnected = { backStack.resetTo(Route.SyncOnConnect) },
                    onCancelled = popBack,
                )
            }
            entry<Route.SyncOnConnect> {
                SyncOnConnectScreen(
                    onCompleted = { backStack.resetTo(Route.Home) },
                    onCancelled = { backStack.resetTo(Route.Devices) },
                )
            }
            entry<Route.Home> {
                HomeScreen(
                    onOpenLevels = { backStack.add(Route.Levels) },
                    onOpenChannel = { backStack.add(Route.ChannelInspector) },
                    onOpenDelay = { backStack.add(Route.Delay) },
                    onOpenEq = { backStack.add(Route.Eq) },
                    onOpenFilters = { backStack.add(Route.Filters) },
                    onOpenMixer = { backStack.add(Route.Mixer) },
                    onOpenChart = { backStack.add(Route.Chart) },
                    onOpenFirmware = { backStack.add(Route.Firmware) },
                    onOpenTerminal = { backStack.add(Route.Terminal) },
                    onOpenDevices = { backStack.add(Route.Devices) },
                    onOpenPresets = { backStack.add(Route.Presets) },
                    onOpenSettings = { backStack.add(Route.Settings) },
                    onOpenPickModel = { backStack.add(Route.PickModel) },
                    onDisconnected = { backStack.resetTo(Route.Devices) },
                )
            }
            entry<Route.Presets> { PresetsScreen(onBack = popBack) }
            entry<Route.Settings> { SettingsScreen(onBack = popBack) }
            entry<Route.DeviceDetail> { key -> PlaceholderScreen("Device ${key.btAddress}") }
            entry<Route.Eq> { EqScreen(onBack = popBack) }
            entry<Route.Filters> { FiltersScreen(onBack = popBack) }
            entry<Route.Mixer> { MixerScreen(onBack = popBack) }
            entry<Route.Delay> { DelayScreen(onBack = popBack) }
            entry<Route.Levels> { LevelsScreen(onBack = popBack) }
            entry<Route.ChannelInspector> { ChannelInspectorScreen(onBack = popBack) }
            entry<Route.Chart> { ChartScreen(onBack = popBack) }
            entry<Route.Firmware> { FirmwareScreen(onBack = popBack) }
            entry<Route.Terminal> { TerminalScreen(onBack = popBack) }
            entry<Route.PickModel> {
                PickModelScreen(
                    onBack = popBack,
                    onModelChosen = { backStack.resetTo(Route.Home) },
                )
            }
        },
        )
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

private fun MutableList<Any>.resetTo(route: Route) {
    clear()
    add(route)
}

@Composable
private fun PlaceholderScreen(title: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(title)
    }
}
