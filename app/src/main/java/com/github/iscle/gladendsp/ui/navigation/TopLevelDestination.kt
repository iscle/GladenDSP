package com.github.iscle.gladendsp.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector

enum class TopLevelDestination(
    val route: Route,
    val label: String,
    val icon: ImageVector,
) {
    Home(Route.Home, "Home", Icons.Filled.Home),
    Devices(Route.Devices, "Devices", Icons.Filled.Bluetooth),
    Presets(Route.Presets, "Presets", Icons.Filled.GraphicEq),
    Settings(Route.Settings, "Settings", Icons.Filled.Settings),
}
