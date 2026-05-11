package com.github.iscle.gladendsp.ui.feature.levels

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.core.layout.WindowSizeClass.Companion.WIDTH_DP_MEDIUM_LOWER_BOUND
import com.github.iscle.gladendsp.domain.model.LevelSettings
import com.github.iscle.gladendsp.domain.model.PresetSlot
import com.github.iscle.gladendsp.ui.designsystem.FeatureScaffold
import kotlinx.coroutines.launch

@Composable
fun LevelsScreen(
    onBack: () -> Unit,
    viewModel: LevelsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(state.errorMessage) {
        val message = state.errorMessage ?: return@LaunchedEffect
        scope.launch {
            snackbarState.showSnackbar(message)
            viewModel.dismissError()
        }
    }

    FeatureScaffold(
        title = "Levels",
        subtitle = state.subtitleText(),
        onBack = onBack,
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            PresetRow(state.activePreset, onSelect = viewModel::setPreset, enabled = state.isEditable)
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

            if (state.isEditable) {
                LevelsContent(
                    state = state,
                    onLevelChange = viewModel::setLevel,
                    onMuteToggle = viewModel::setMuted,
                )
            } else {
                DisconnectedContent()
            }

            SnackbarHost(snackbarState, modifier = Modifier.padding(8.dp))
        }
    }
}

@Composable
private fun LevelsUiState.subtitleText(): String = when {
    isOnDeviceConnected -> connectedSubtitle
    isOfflineEditing -> offlineSubtitle
    else -> "Not connected"
}

private val LevelsUiState.isOnDeviceConnected: Boolean
    get() = connection is com.github.iscle.gladendsp.domain.connection.ConnectionState.Connected
private val LevelsUiState.isOfflineEditing: Boolean
    get() = connection is com.github.iscle.gladendsp.domain.connection.ConnectionState.OfflineEditing
private val LevelsUiState.connectedSubtitle: String
    get() {
        val c = connection as com.github.iscle.gladendsp.domain.connection.ConnectionState.Connected
        return "${c.device.model.displayName} • FW ${c.device.firmwareVersion} • ${c.device.sampleRateHz / 1000} kHz"
    }
private val LevelsUiState.offlineSubtitle: String
    get() {
        val o = connection as com.github.iscle.gladendsp.domain.connection.ConnectionState.OfflineEditing
        return "Offline · ${o.model.displayName}"
    }

@Composable
private fun PresetRow(active: PresetSlot, onSelect: (PresetSlot) -> Unit, enabled: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Preset", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.width(4.dp))
        PresetSlot.entries.forEach { slot ->
            FilterChip(
                selected = slot == active,
                enabled = enabled,
                onClick = { onSelect(slot) },
                label = { Text("${slot.ordinal + 1}") },
            )
        }
    }
}

@Composable
private fun DisconnectedContent() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            "Connect a DSP from the Devices screen, or pick a model to edit offline.",
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
private fun LevelsContent(
    state: LevelsUiState,
    onLevelChange: (Int, Int) -> Unit,
    onMuteToggle: (Int, Boolean) -> Unit,
) {
    val sizeClass = currentWindowAdaptiveInfo().windowSizeClass
    val singleRow = sizeClass.isWidthAtLeastBreakpoint(WIDTH_DP_MEDIUM_LOWER_BOUND)
    val channels = state.visibleChannels

    if (singleRow) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            channels.forEach { ch ->
                ChannelStrip(
                    channel = ch,
                    raw = state.levels.rawLevels[ch],
                    muted = state.levels.mutes[ch],
                    onLevelChange = { onLevelChange(ch, it) },
                    onMuteToggle = { onMuteToggle(ch, it) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            channels.chunked(4).forEach { row ->
                Row(
                    Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    row.forEach { ch ->
                        ChannelStrip(
                            channel = ch,
                            raw = state.levels.rawLevels[ch],
                            muted = state.levels.mutes[ch],
                            onLevelChange = { onLevelChange(ch, it) },
                            onMuteToggle = { onMuteToggle(ch, it) },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelStrip(
    channel: Int,
    raw: Int,
    muted: Boolean,
    onLevelChange: (Int) -> Unit,
    onMuteToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Ch ${channel + 1}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            AssistChip(
                onClick = {},
                enabled = false,
                label = { Text(displayDb(raw)) },
                colors = AssistChipDefaults.assistChipColors(
                    disabledLabelColor = MaterialTheme.colorScheme.onSurface,
                    disabledContainerColor = Color.Transparent,
                ),
            )

            Slider(
                value = raw.toFloat(),
                onValueChange = { onLevelChange(it.toInt()) },
                valueRange = 0f..MAX_RAW.toFloat(),
                steps = MAX_RAW - 1,
                modifier = Modifier.fillMaxWidth().weight(1f),
            )

            IconButton(onClick = { onMuteToggle(!muted) }) {
                Icon(
                    imageVector = if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = if (muted) "Unmute" else "Mute",
                )
            }
        }
    }
}

private const val MAX_RAW = 80

/**
 * Provisional dB readout. The PC source uses raw `0x28 = 40` as the 0 dB
 * reference, so we surface that anchor and show raw values around it for now;
 * the full piecewise curve will land with the Filters/EQ work.
 */
private fun displayDb(raw: Int): String = when {
    raw == 0 -> "−∞ dB"
    raw == LevelSettings.DEFAULT_RAW -> "0.0 dB"
    raw < LevelSettings.DEFAULT_RAW -> "${"%.1f".format(-(40 - raw) * 0.5)} dB"
    else -> "+${"%.1f".format((raw - 40) * 0.3)} dB"
}
