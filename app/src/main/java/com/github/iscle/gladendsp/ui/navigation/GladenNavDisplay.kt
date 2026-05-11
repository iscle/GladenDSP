package com.github.iscle.gladendsp.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import androidx.window.core.layout.WindowSizeClass.Companion.WIDTH_DP_MEDIUM_LOWER_BOUND
import com.github.iscle.gladendsp.ui.feature.chart.ChartScreen
import com.github.iscle.gladendsp.ui.feature.delay.DelayScreen
import com.github.iscle.gladendsp.ui.feature.devices.DevicesScreen
import com.github.iscle.gladendsp.ui.feature.eq.EqScreen
import com.github.iscle.gladendsp.ui.feature.filters.FiltersScreen
import com.github.iscle.gladendsp.ui.feature.firmware.FirmwareScreen
import com.github.iscle.gladendsp.ui.feature.home.HomeScreen
import com.github.iscle.gladendsp.ui.feature.levels.LevelsScreen
import com.github.iscle.gladendsp.ui.feature.mixer.MixerScreen
import com.github.iscle.gladendsp.ui.feature.phase.PhaseScreen
import com.github.iscle.gladendsp.ui.feature.pickmodel.PickModelScreen
import com.github.iscle.gladendsp.ui.feature.presets.PresetsScreen
import com.github.iscle.gladendsp.ui.feature.settings.SettingsScreen
import com.github.iscle.gladendsp.ui.feature.terminal.TerminalScreen
import com.github.iscle.gladendsp.ui.feature.timealign.TimeAlignScreen
import com.github.iscle.gladendsp.ui.feature.wizard.CrossoverWizardScreen

@Composable
fun GladenNavDisplay(modifier: Modifier = Modifier) {
    val backStack = remember { mutableStateListOf<Any>(Route.Home) }
    val windowSize = currentWindowAdaptiveInfo().windowSizeClass
    val useRail = windowSize.isWidthAtLeastBreakpoint(WIDTH_DP_MEDIUM_LOWER_BOUND)

    val topLevel = remember {
        derivedStateOf {
            val current = backStack.lastOrNull()
            TopLevelDestination.entries.firstOrNull { it.route == current }
        }
    }.value

    Scaffold(
        modifier = modifier.fillMaxSize(),
        bottomBar = {
            if (!useRail && topLevel != null) {
                NavigationBar {
                    TopLevelDestination.entries.forEach { dest ->
                        NavigationBarItem(
                            selected = dest == topLevel,
                            onClick = { backStack.navigateTopLevel(dest.route) },
                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                            label = { Text(dest.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Row(Modifier.padding(innerPadding).fillMaxSize()) {
            if (useRail && topLevel != null) {
                NavigationRail {
                    TopLevelDestination.entries.forEach { dest ->
                        NavigationRailItem(
                            selected = dest == topLevel,
                            onClick = { backStack.navigateTopLevel(dest.route) },
                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                            label = { Text(dest.label) },
                        )
                    }
                }
            }

            NavDisplay(
                backStack = backStack,
                onBack = { backStack.removeLastOrNull() },
                entryProvider = { key ->
                    val popBack: () -> Unit = { backStack.removeLastOrNull() }
                    when (key) {
                        is Route.Home -> NavEntry(key) {
                            HomeScreen(
                                onOpenLevels = { backStack.add(Route.Levels) },
                                onOpenPhase = { backStack.add(Route.Phase) },
                                onOpenDelay = { backStack.add(Route.Delay) },
                                onOpenTimeAlign = { backStack.add(Route.TimeAlign) },
                                onOpenEq = { backStack.add(Route.Eq) },
                                onOpenFilters = { backStack.add(Route.Filters) },
                                onOpenMixer = { backStack.add(Route.Mixer) },
                                onOpenChart = { backStack.add(Route.Chart) },
                                onOpenFirmware = { backStack.add(Route.Firmware) },
                                onOpenTerminal = { backStack.add(Route.Terminal) },
                                onOpenDevices = { backStack.navigateTopLevel(Route.Devices) },
                                onOpenPickModel = { backStack.add(Route.PickModel) },
                                onOpenWizard = { backStack.add(Route.CrossoverWizard) },
                            )
                        }
                        is Route.Devices -> NavEntry(key) {
                            DevicesScreen(
                                onConnected = { backStack.navigateTopLevel(Route.Home) },
                                onPickModel = { backStack.add(Route.PickModel) },
                            )
                        }
                        is Route.Presets -> NavEntry(key) { PresetsScreen() }
                        is Route.Settings -> NavEntry(key) { SettingsScreen() }
                        is Route.DeviceDetail -> NavEntry(key) { PlaceholderScreen("Device ${key.btAddress}") }
                        is Route.Eq -> NavEntry(key) { EqScreen(onBack = popBack) }
                        is Route.Filters -> NavEntry(key) { FiltersScreen(onBack = popBack) }
                        is Route.Mixer -> NavEntry(key) { MixerScreen(onBack = popBack) }
                        is Route.Delay -> NavEntry(key) { DelayScreen(onBack = popBack) }
                        is Route.Levels -> NavEntry(key) { LevelsScreen(onBack = popBack) }
                        is Route.Phase -> NavEntry(key) { PhaseScreen(onBack = popBack) }
                        is Route.Chart -> NavEntry(key) { ChartScreen(onBack = popBack) }
                        is Route.TimeAlign -> NavEntry(key) { TimeAlignScreen(onBack = popBack) }
                        is Route.Firmware -> NavEntry(key) { FirmwareScreen(onBack = popBack) }
                        is Route.Terminal -> NavEntry(key) { TerminalScreen(onBack = popBack) }
                        is Route.CrossoverWizard -> NavEntry(key) { CrossoverWizardScreen(onBack = popBack) }
                        is Route.PickModel -> NavEntry(key) {
                            PickModelScreen(
                                onBack = popBack,
                                onModelChosen = { backStack.navigateTopLevel(Route.Home) },
                            )
                        }
                        else -> error("Unknown route: $key")
                    }
                },
            )
        }
    }
}

private fun MutableList<Any>.navigateTopLevel(route: Route) {
    clear()
    add(route)
}

@Composable
private fun PlaceholderScreen(title: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(title)
    }
}
