package com.github.iscle.gladendsp.ui.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.connection.activeModel
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.PresetSlot

/**
 * Landing screen reached after the user picks a device or offline mode on the
 * Devices screen. Status card up top, then preset switcher when a workspace is
 * active, then tune/manage/advanced tiles — all navigation happens by tapping
 * a tile, there is no nav bar or rail.
 */
@Composable
fun HomeScreen(
    onOpenLevels: () -> Unit,
    onOpenChannel: () -> Unit,
    onOpenDelay: () -> Unit,
    onOpenEq: () -> Unit,
    onOpenFilters: () -> Unit,
    onOpenMixer: () -> Unit,
    onOpenChart: () -> Unit,
    onOpenFirmware: () -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenDevices: () -> Unit,
    onOpenPresets: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPickModel: () -> Unit,
    onDisconnected: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Text(
                    "Gladen DSP",
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            item {
                StatusCard(
                    state = state.connection,
                    onConnect = onOpenDevices,
                    onPickModel = onOpenPickModel,
                    onDisconnect = {
                        viewModel.disconnect()
                        onDisconnected()
                    },
                )
            }

            if (state.connection is ConnectionState.Connected ||
                state.connection is ConnectionState.OfflineEditing
            ) {
                item {
                    PresetCard(active = state.activePreset, onSelect = viewModel::setPreset)
                }
            }

            item {
                SectionLabel("Tune")
            }
            item {
                EditorGrid(
                    capabilities = state.connection.activeModel?.capabilities,
                    onOpenChannel = onOpenChannel,
                    onOpenLevels = onOpenLevels,
                    onOpenDelay = onOpenDelay,
                    onOpenEq = onOpenEq,
                    onOpenFilters = onOpenFilters,
                    onOpenMixer = onOpenMixer,
                    onOpenChart = onOpenChart,
                )
            }

            item {
                SectionLabel("Manage")
            }
            item {
                ManageGrid(
                    onOpenDevices = onOpenDevices,
                    onOpenPresets = onOpenPresets,
                    onOpenSettings = onOpenSettings,
                )
            }

            item {
                SectionLabel("Advanced")
            }
            item {
                AdvancedCard(
                    onOpenFirmware = onOpenFirmware,
                    onOpenTerminal = onOpenTerminal,
                )
            }
        }
    }
}

@Composable
private fun ManageGrid(
    onOpenDevices: () -> Unit,
    onOpenPresets: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    TileListCard(
        listOf(
            EditorTile("Devices", "Connect or switch", Icons.Default.Bluetooth, onOpenDevices),
            EditorTile("Presets", "Saved tunings", Icons.Default.Bookmarks, onOpenPresets),
            EditorTile("Settings", "App preferences", Icons.Default.Settings, onOpenSettings),
        )
    )
}

@Composable
private fun StatusCard(
    state: ConnectionState,
    onConnect: () -> Unit,
    onPickModel: () -> Unit,
    onDisconnect: () -> Unit,
) {
    val container = when (state) {
        is ConnectionState.Connected -> MaterialTheme.colorScheme.primaryContainer
        is ConnectionState.OfflineEditing -> MaterialTheme.colorScheme.secondaryContainer
        is ConnectionState.Error -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val onContainer = when (state) {
        is ConnectionState.Connected -> MaterialTheme.colorScheme.onPrimaryContainer
        is ConnectionState.OfflineEditing -> MaterialTheme.colorScheme.onSecondaryContainer
        is ConnectionState.Error -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val (icon, headline, subline) = statusCopy(state)

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(
            containerColor = container,
            contentColor = onContainer
        ),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        headline,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(subline, style = MaterialTheme.typography.bodyMedium)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when (state) {
                    is ConnectionState.Connected -> {
                        OutlinedButton(onClick = onDisconnect) { Text("Disconnect") }
                    }

                    is ConnectionState.OfflineEditing -> {
                        Button(onClick = onConnect) { Text("Connect a device") }
                        OutlinedButton(onClick = onPickModel) { Text("Switch model") }
                    }

                    else -> {
                        Button(onClick = onConnect) { Text("Connect a device") }
                        OutlinedButton(onClick = onPickModel) { Text("Use without a device") }
                    }
                }
            }
        }
    }
}

private fun statusCopy(state: ConnectionState): Triple<ImageVector, String, String> = when (state) {
    is ConnectionState.Connected -> Triple(
        Icons.Default.Bluetooth,
        "Connected · ${state.device.model.displayName}",
        "FW ${state.device.firmwareVersion} • ${state.device.sampleRateHz / 1000} kHz",
    )

    is ConnectionState.OfflineEditing -> Triple(
        Icons.Default.CloudOff,
        "Editing offline · ${state.model.displayName}",
        "Edits stay on this phone — sync on next connect.",
    )

    is ConnectionState.Connecting -> Triple(
        Icons.Default.Bluetooth,
        "Connecting…",
        state.address,
    )

    is ConnectionState.Handshaking -> Triple(
        Icons.Default.Bluetooth,
        "Looking for DSP…",
        state.address,
    )

    is ConnectionState.Error -> Triple(
        Icons.Default.Error,
        "Something went wrong",
        state.message,
    )

    ConnectionState.Disconnected -> Triple(
        Icons.Default.BluetoothDisabled,
        "No device",
        "Pair a DSP over Bluetooth, or pick a model to set up presets offline.",
    )
}

@Composable
private fun PresetCard(active: PresetSlot, onSelect: (PresetSlot) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "Active preset",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                PresetSlot.entries.forEachIndexed { index, slot ->
                    SegmentedButton(
                        selected = slot == active,
                        onClick = { onSelect(slot) },
                        shape = SegmentedButtonDefaults.itemShape(index, PresetSlot.entries.size),
                    ) { Text("${slot.ordinal + 1}") }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp),
    )
}

@Composable
private fun EditorGrid(
    capabilities: DspModel.Capabilities?,
    onOpenChannel: () -> Unit,
    onOpenLevels: () -> Unit,
    onOpenDelay: () -> Unit,
    onOpenEq: () -> Unit,
    onOpenFilters: () -> Unit,
    onOpenMixer: () -> Unit,
    onOpenChart: () -> Unit,
) {
    // When no model is active yet (e.g. before the user picks one) we show
    // every tile so they can poke around offline. Once a model is active,
    // tiles for unsupported features are dropped entirely rather than being
    // shown with an in-screen "not supported" placeholder.
    val tiles = buildList {
        add(
            EditorTile(
                "Channel",
                "Tune one speaker — gain, mute, polarity, delay",
                Icons.Default.Speaker,
                onOpenChannel,
            )
        )
        add(EditorTile("Levels", "All channels: gain, mute, invert", Icons.Default.Tune, onOpenLevels))
        add(EditorTile("Delay", "Time delay & distance calc", Icons.Default.Timer, onOpenDelay))
        add(EditorTile("EQ", "Parametric bands", Icons.Default.GraphicEq, onOpenEq))
        add(EditorTile("Filters", "Crossovers & templates", Icons.Default.FilterAlt, onOpenFilters))
        if (capabilities == null || capabilities.supportsMixer) {
            add(EditorTile("Mixer", "Routing & thresholds", Icons.Default.Hub, onOpenMixer))
        }
        add(EditorTile("Chart", "Frequency response", Icons.AutoMirrored.Filled.ShowChart, onOpenChart))
    }
    TileListCard(tiles)
}

private data class EditorTile(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

@Composable
private fun TileListCard(tiles: List<EditorTile>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
    ) {
        tiles.forEachIndexed { index, tile ->
            TileListRow(tile)
            if (index < tiles.lastIndex) {
                HorizontalDivider(modifier = Modifier.padding(start = 56.dp))
            }
        }
    }
}

@Composable
private fun TileListRow(tile: EditorTile) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = tile.onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(tile.icon, contentDescription = null)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                tile.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                tile.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AdvancedCard(
    onOpenFirmware: () -> Unit,
    onOpenTerminal: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "Use these only with a real device.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onOpenFirmware) {
                    Icon(Icons.Default.Update, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Firmware")
                }
                FilledTonalButton(onClick = onOpenTerminal) {
                    Icon(Icons.Default.Terminal, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Terminal")
                }
            }
        }
    }
}
