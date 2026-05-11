package com.github.iscle.gladendsp.ui.feature.channel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.domain.model.LevelSettings
import com.github.iscle.gladendsp.domain.model.TimeDelaySettings
import com.github.iscle.gladendsp.ui.designsystem.FeatureScaffold

/**
 * Per-channel inspector: pick a channel from the chip row at the top, then
 * tune gain, mute, polarity, and delay together. The "tune one speaker" path.
 *
 * Crossover slots and EQ bands stay on their dedicated screens — they need
 * more space than fits next to four other controls.
 */
@Composable
fun ChannelInspectorScreen(
    onBack: () -> Unit,
    viewModel: ChannelInspectorViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    FeatureScaffold(
        title = "Channel inspector",
        subtitle = if (state.isEditable) "Tune one channel at a time" else "Connect a device to start",
        onBack = onBack,
    ) { innerPadding ->
        Box(Modifier
            .fillMaxSize()
            .padding(innerPadding)) {
            if (!state.isEditable) {
                NotReadyMessage()
            } else {
                InspectorBody(state = state, viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun NotReadyMessage() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            "Open Devices to connect a DSP, or pick a model to edit offline.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun InspectorBody(
    state: ChannelInspectorUiState,
    viewModel: ChannelInspectorViewModel,
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ChannelChips(
            channels = state.visibleChannels,
            selected = state.selectedChannel,
            onSelect = viewModel::selectChannel,
        )

        val ch = state.selectedChannel

        GainAndMuteCard(
            raw = state.levels.rawLevels[ch],
            muted = state.levels.mutes[ch],
            onLevelChange = { viewModel.setLevel(ch, it) },
            onMuteToggle = { viewModel.setMuted(ch, it) },
        )

        PolarityCard(
            inverted = state.phase.isInverted(ch),
            onInvertToggle = { viewModel.setInverted(ch, it) },
        )

        DelayCard(
            units = state.delays.unitsPerChannel[ch],
            sampleRateHz = state.sampleRateHz,
            onChange = { viewModel.setDelayUnits(ch, it) },
        )
    }
}

@Composable
private fun ChannelChips(channels: List<Int>, selected: Int, onSelect: (Int) -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        channels.forEach { ch ->
            FilterChip(
                selected = ch == selected,
                onClick = { onSelect(ch) },
                label = { Text("Ch ${ch + 1}") },
            )
        }
    }
}

@Composable
private fun GainAndMuteCard(
    raw: Int,
    muted: Boolean,
    onLevelChange: (Int) -> Unit,
    onMuteToggle: (Boolean) -> Unit,
) {
    SectionCard(
        title = "Gain & mute",
        trailing = {
            Text(
                if (muted) "Muted" else displayDb(raw),
                style = MaterialTheme.typography.titleMedium,
            )
        },
    ) {
        Slider(
            value = raw.toFloat(),
            onValueChange = { onLevelChange(it.toInt()) },
            valueRange = 0f..MAX_RAW.toFloat(),
            steps = MAX_RAW - 1,
            enabled = !muted,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = null,
            )
            Text(
                if (muted) "Muted" else "Mute",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Switch(checked = muted, onCheckedChange = onMuteToggle)
        }
    }
}

@Composable
private fun PolarityCard(inverted: Boolean, onInvertToggle: (Boolean) -> Unit) {
    SectionCard(title = "Polarity") {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Default.SwapVert, contentDescription = null)
            Column(Modifier.weight(1f)) {
                Text(
                    if (inverted) "Inverted (180°)" else "Normal (0°)",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "Use when a driver is wired out of phase or you need to time-align two overlapping cones.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = inverted, onCheckedChange = onInvertToggle)
        }
    }
}

@Composable
private fun DelayCard(
    units: Int,
    sampleRateHz: Int,
    onChange: (Int) -> Unit,
) {
    SectionCard(
        title = "Time delay",
        trailing = {
            Text(formatDelay(units), style = MaterialTheme.typography.titleMedium)
        },
    ) {
        Slider(
            value = units.toFloat(),
            onValueChange = { onChange(it.toInt()) },
            valueRange = 0f..MAX_DELAY_UNITS.toFloat(),
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            "Device sample rate ${sampleRateHz / 1000} kHz · wire multiplier ×${sampleRateHz / 48_000}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    trailing: @Composable (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (trailing != null) trailing()
            }
            content()
        }
    }
}

private const val MAX_RAW = 80
private const val MAX_DELAY_UNITS = 720

private fun displayDb(raw: Int): String = when {
    raw == 0 -> "−∞ dB"
    raw == LevelSettings.DEFAULT_RAW -> "0.0 dB"
    raw < LevelSettings.DEFAULT_RAW -> "${"%.1f".format(-(40 - raw) * 0.5)} dB"
    else -> "+${"%.1f".format((raw - 40) * 0.3)} dB"
}

private fun formatDelay(units: Int): String {
    val ms = TimeDelaySettings.unitsToMs(units)
    val cm = TimeDelaySettings.unitsToMillimetres(units) / 10.0
    return "${"%.2f".format(ms)} ms · ${"%.1f".format(cm)} cm"
}
