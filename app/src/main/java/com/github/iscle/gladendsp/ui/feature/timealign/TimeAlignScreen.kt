package com.github.iscle.gladendsp.ui.feature.timealign

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.ui.designsystem.FeatureScaffold
import kotlinx.coroutines.launch

@Composable
fun TimeAlignScreen(
    onBack: () -> Unit,
    viewModel: TimeAlignViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(state.toast) {
        val toast = state.toast ?: return@LaunchedEffect
        scope.launch { snackbar.showSnackbar(toast); viewModel.dismissToast() }
    }

    val raw = remember { mutableStateMapOf<Int, String>() }

    FeatureScaffold(
        title = "Time alignment",
        subtitle = "Computes per-channel delay from speaker distances",
        onBack = onBack,
    ) { innerPadding ->
        Column(
            Modifier.fillMaxSize().padding(innerPadding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Measure each speaker's distance to the listening position. The farthest" +
                    " channel becomes the reference (0 ms); everything else gets enough delay" +
                    " to arrive in sync.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            UnitToggle(state.unit, onChange = viewModel::setUnit)

            if (!state.isConnected) {
                Text(
                    "Not connected to a DSP — values are still computed but Apply will fail.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                state.visibleChannels.forEach { ch ->
                    DistanceRow(
                        channel = ch,
                        displayValue = raw[ch] ?: state.displayValue(ch),
                        unit = state.unit,
                        computedDelayUnits = state.previewDelays.unitsPerChannel[ch],
                        onValueChange = { txt ->
                            raw[ch] = txt
                            viewModel.setDistance(ch, txt)
                        },
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.isApplying) {
                    CircularProgressIndicator(modifier = Modifier.padding(end = 12.dp))
                }
                Button(
                    onClick = { viewModel.applyToActivePreset() },
                    enabled = state.isConnected && !state.isApplying,
                ) { Text("Apply to active preset") }
            }

            SnackbarHost(snackbar)
        }
    }
}

@Composable
private fun UnitToggle(current: DistanceUnit, onChange: (DistanceUnit) -> Unit) {
    SingleChoiceSegmentedButtonRow {
        SegmentedButton(
            selected = current == DistanceUnit.CM,
            onClick = { onChange(DistanceUnit.CM) },
            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
        ) { Text("cm") }
        SegmentedButton(
            selected = current == DistanceUnit.IN,
            onClick = { onChange(DistanceUnit.IN) },
            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
        ) { Text("in") }
    }
}

@Composable
private fun DistanceRow(
    channel: Int,
    displayValue: String,
    unit: DistanceUnit,
    computedDelayUnits: Int,
    onValueChange: (String) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Channel ${channel + 1}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    "Δ ${"%.2f".format(com.github.iscle.gladendsp.domain.model.TimeDelaySettings.unitsToMs(computedDelayUnits))} ms",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedTextField(
                value = displayValue,
                onValueChange = onValueChange,
                singleLine = true,
                label = { Text(if (unit == DistanceUnit.CM) "cm" else "in") },
                modifier = Modifier.weight(1f),
            )
        }
    }
}
