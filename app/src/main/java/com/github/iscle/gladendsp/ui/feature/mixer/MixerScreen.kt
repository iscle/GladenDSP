package com.github.iscle.gladendsp.ui.feature.mixer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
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
import com.github.iscle.gladendsp.domain.model.MixerSettings
import com.github.iscle.gladendsp.ui.designsystem.FeatureScaffold
import com.github.iscle.gladendsp.ui.designsystem.LongPressHint

@Composable
fun MixerScreen(
    onBack: () -> Unit,
    viewModel: MixerViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    FeatureScaffold(
        title = "Mixer",
        subtitle = "Per-input 4×4 routing, thresholds, volume adaption",
        onBack = onBack,
    ) { innerPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                !state.isEditable -> NotReadyMessage("Connect a DSP or pick a model to edit offline.")
                !state.mixerSupported -> NotReadyMessage("This DSP variant does not expose a mixer.")
                else -> MixerContent(state = state, viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun NotReadyMessage(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MixerContent(state: MixerUiState, viewModel: MixerViewModel) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Volume adaption",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f)
            )
            LongPressHint(
                text = "Compensate per-channel gain automatically as the head-unit volume changes",
            ) {
                Switch(
                    checked = state.mixer.volumeAdaption,
                    onCheckedChange = viewModel::setVolumeAdaption,
                )
            }
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        (0 until MixerSettings.INPUT_COUNT).forEach { i ->
            FilterChip(
                selected = i == state.selectedInput,
                onClick = { viewModel.selectInput(i) },
                label = { Text("Input ${i + 1}") },
            )
        }
    }

    val input = state.mixer.inputs[state.selectedInput]

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Input ${state.selectedInput + 1} active", modifier = Modifier.weight(1f))
                Switch(
                    checked = input.enabled,
                    onCheckedChange = { viewModel.setInputEnabled(state.selectedInput, it) },
                )
            }
            Text("Threshold: ${input.threshold}", style = MaterialTheme.typography.bodySmall)
            Slider(
                value = input.threshold.toFloat(),
                onValueChange = { viewModel.setInputThreshold(state.selectedInput, it.toInt()) },
                valueRange = 0f..255f,
                enabled = input.enabled,
            )
        }
    }

    Text(
        "Routing matrix (4×4)",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold
    )
    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        items((0 until MixerSettings.MATRIX_BYTES).toList()) { cell ->
            MatrixCell(
                value = input.matrix[cell],
                onChange = { viewModel.setMatrixCell(state.selectedInput, cell, it) },
            )
        }
    }
}

@Composable
private fun MatrixCell(value: Int, onChange: (Int) -> Unit) {
    Card {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(value.toString(), style = MaterialTheme.typography.titleMedium)
            Slider(
                value = (value + 128).toFloat(),
                onValueChange = { onChange(it.toInt() - 128) },
                valueRange = 0f..255f,
            )
        }
    }
}
