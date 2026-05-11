package com.github.iscle.gladendsp.ui.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.github.iscle.gladendsp.domain.model.PresetSlot

/**
 * Landing screen. The status card up top tells the user what session they're in
 * (connected, offline-editing, or nothing). Below it: preset switcher (active
 * only when there's a workspace), then the editor tiles, then advanced tools.
 *
 * Top-level routes (Devices, Presets, Settings) live in the navigation rail —
 * Home doesn't duplicate them as tiles.
 */
@Composable
fun HomeScreen(
    onOpenLevels: () -> Unit,
    onOpenPhase: () -> Unit,
    onOpenDelay: () -> Unit,
    onOpenTimeAlign: () -> Unit,
    onOpenEq: () -> Unit,
    onOpenFilters: () -> Unit,
    onOpenMixer: () -> Unit,
    onOpenChart: () -> Unit,
    onOpenFirmware: () -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenDevices: () -> Unit,
    onOpenPickModel: () -> Unit,
    onOpenWizard: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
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
                onDisconnect = viewModel::disconnect,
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
                onOpenLevels = onOpenLevels,
                onOpenDelay = onOpenDelay,
                onOpenPhase = onOpenPhase,
                onOpenEq = onOpenEq,
                onOpenFilters = onOpenFilters,
                onOpenMixer = onOpenMixer,
                onOpenChart = onOpenChart,
                onOpenTimeAlign = onOpenTimeAlign,
                onOpenWizard = onOpenWizard,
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
        colors = CardDefaults.elevatedCardColors(containerColor = container, contentColor = onContainer),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(icon, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                Column(Modifier.weight(1f)) {
                    Text(headline, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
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
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Active preset", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PresetSlot.entries.forEach { slot ->
                    FilterChip(
                        selected = slot == active,
                        onClick = { onSelect(slot) },
                        label = { Text("Preset ${slot.ordinal + 1}") },
                    )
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
    onOpenLevels: () -> Unit,
    onOpenDelay: () -> Unit,
    onOpenPhase: () -> Unit,
    onOpenEq: () -> Unit,
    onOpenFilters: () -> Unit,
    onOpenMixer: () -> Unit,
    onOpenChart: () -> Unit,
    onOpenTimeAlign: () -> Unit,
    onOpenWizard: () -> Unit,
) {
    val tiles = listOf(
        EditorTile("Levels", "Per-channel gain & mute", Icons.Default.Build, onOpenLevels),
        EditorTile("Delay", "Per-channel time delay", Icons.Default.Build, onOpenDelay),
        EditorTile("Phase", "Flip polarity", Icons.Default.Build, onOpenPhase),
        EditorTile("EQ", "Parametric bands", Icons.Default.Build, onOpenEq),
        EditorTile("Filters", "Crossovers per channel", Icons.Default.Build, onOpenFilters),
        EditorTile("Mixer", "Routing & thresholds", Icons.Default.Build, onOpenMixer),
        EditorTile("Chart", "Frequency response", Icons.Default.Build, onOpenChart),
        EditorTile("Time alignment", "Distance → delay", Icons.Default.Build, onOpenTimeAlign),
        EditorTile("Wizard", "Crossover templates", Icons.Default.Build, onOpenWizard),
    )
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        tiles.forEach { tile ->
            EditorTileCard(tile)
        }
    }
}

private data class EditorTile(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

@Composable
private fun EditorTileCard(tile: EditorTile) {
    Card(
        onClick = tile.onClick,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.width(160.dp),
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(tile.icon, contentDescription = null)
            Text(tile.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                tile.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AdvancedCard(
    onOpenFirmware: () -> Unit,
    onOpenTerminal: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
