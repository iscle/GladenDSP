package com.github.iscle.gladendsp.ui.feature.phase

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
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
import com.github.iscle.gladendsp.ui.designsystem.FeatureScaffold

@Composable
fun PhaseScreen(
    onBack: () -> Unit,
    viewModel: PhaseViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    FeatureScaffold(
        title = "Phase invert",
        subtitle = "Flip polarity per output channel",
        onBack = onBack,
    ) { innerPadding ->
        Column(
            Modifier.fillMaxSize().padding(innerPadding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!state.isEditable) {
                NotReadyMessage()
            } else {
                ChannelGrid(state, onToggle = viewModel::setInverted)
            }
        }
    }
}

@Composable
private fun NotReadyMessage() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            "Connect a DSP or pick a model to edit offline.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ChannelGrid(state: PhaseUiState, onToggle: (Int, Boolean) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        state.visibleChannels.chunked(2).forEach { rowChannels ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowChannels.forEach { ch ->
                    PhaseRow(
                        channel = ch,
                        inverted = state.phase.isInverted(ch),
                        onToggle = { onToggle(ch, it) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (rowChannels.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PhaseRow(
    channel: Int,
    inverted: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Channel ${channel + 1}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    if (inverted) "Inverted (180°)" else "Normal (0°)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = inverted, onCheckedChange = onToggle)
        }
    }
}
